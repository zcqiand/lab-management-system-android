package io.xr.harness.core

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.call.HttpClientCall
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.cio.CIO
import io.ktor.client.engine.cio.CIOEngineConfig
import io.ktor.client.plugins.HttpClientPlugin
import io.ktor.client.plugins.HttpSend
import io.ktor.client.plugins.Sender
import io.ktor.client.plugins.auth.providers.BearerTokens
import io.ktor.client.plugins.plugin
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.util.AttributeKey
import io.xr.lab.shared.api.AuthApi
import io.xr.lab.shared.models.ErrorResponse
import io.xr.lab.shared.models.RefreshTokenRequest
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

/**
 * 登录/请求失败的类型化错误——ViewModel 据此映射用户可读文案（swift AuthError 同构）。 生成 client 非 2xx 不抛（expectSuccess
 * 未开），HTTP 侧错误由 mapHttpError 归一到这里。
 */
sealed class AuthError(message: String) : Exception(message) {
  class ClientNotConfigured : AuthError("API 地址未配置，请先在配置页填写")

  /** detail=服务器 message 真值（可空，缺省 fallback 常量）——登录 401 专用。 */
  class InvalidCredentials(val detail: String? = null) : AuthError(detail ?: "用户名或密码无效")

  class Locked : AuthError("尝试次数过多，账号已锁定，请稍后再试")

  /** detail=服务器 message 真值（可空，缺省 fallback 常量）——业务端点 401（会话过期）专用。 */
  class SessionExpired(val detail: String? = null) : AuthError(detail ?: "登录已过期，请重新登录")

  class Server(message: String) : AuthError(message)

  class Unreachable(cause: Throwable) :
      AuthError("无法连接服务器：${cause.message ?: cause::class.simpleName}")
}

sealed interface LoginOutcome {
  /** accessToken 必非空（seam 对 null 显式失败，禁静默收编空会话）；refreshToken 可空。 */
  data class Success(
      val username: String,
      val accessToken: String,
      val refreshToken: String?,
      val tenantId: String?,
  ) : LoginOutcome

  data class Failure(val error: AuthError) : LoginOutcome
}

/** whoami 归一结果（swift CurrentUser 展示位）：失败由 seam 返回 null，不兜底字面量。 */
data class WhoamiUser(val username: String, val displayName: String?, val tenantId: String?)

/** 租户成员归一展示位（swift 账户页租户段行同构）：saas 成员关系无租户名，name 富化归 admin 刀。 */
data class TenantItem(val tenantId: String, val name: String?, val detail: String?)

/** 切租户归一结果：token 对由 seam 直写 TokenHolder（core 不持内存 token），VM 只收编身份位。 */
sealed interface SwitchOutcome {
  data class Success(val tenantId: String) : SwitchOutcome

  data class Failure(val error: AuthError) : SwitchOutcome
}

/** token 内存持有（进程内即时生效位；持久化归 TokenStoring，启动时由 UI 预载进来）。 */
class TokenHolder {
  @Volatile var accessToken: String? = null

  @Volatile var refreshToken: String? = null
}

/** 组合根（swift APIClient 同构）：normalize + 生成 Api 类组装配置，手写代码零手写 API 面（§4）。 */
object ApiGlue {
  val json = Json { ignoreUnknownKeys = true }

  /**
   * 会话失效回调缝（swift APIGlue.onUnauthorized 同构，401 语义批 T2/T3）： refresh 链失败（含 refresh 端点自身 401）或无
   * refreshToken 时由 bearer refreshTokens 触发； App 层注入清密态回登录（接线归 D3/Task 3，本任务只定义缝）。 @Volatile： UI
   * 线程写、ktor 请求协程读。
   */
  @Volatile var onUnauthorized: (() -> Unit)? = null

  private const val SCHEME_DELIMITER_LEN = 3

  /**
   * 连接池 keepAlive 钉 4s（infra，2026-12-11 死连接缺陷修复）：node 系后端（nextjs/fastapi）默认 5s 关空闲连接， CIO 默认
   * keepAliveTime 恰也是 5000ms（javap ktor 3.6.0 实证），同界竞速 + 模拟器 NAT 吞服务器半关信号 → 池中死连接被反复复用 → 10s
   * 读超时（「登录成功、后续请求全超时」）。 4s < 5s：池先于服务器淘汰；Kestrel（5204 dotnet，130s keep-alive）不受影响。
   * ApiGlueKeepAliveTest 守此界。
   */
  private const val CONNECTION_KEEP_ALIVE_MS = 4_000L

  /** CIO 引擎配置单源：keepAlive 钉死，其余照默认（connectTimeout/socketTimeout 不动）。 */
  fun applyCioEngineConfig(config: CIOEngineConfig) {
    config.endpoint.keepAliveTime = CONNECTION_KEEP_ALIVE_MS
  }

  /** 生成 Api 的 engine 位：默认引擎（无 engine）与 node 系后端同界，各 Wire 传本工厂产自有 engine（随 client 生灭无共享态）。 */
  fun httpClientEngine(): HttpClientEngine = CIO.create { applyCioEngineConfig(this) }

  /** swift normalizeBaseURL 同构：trim、去尾斜杠、scheme+host 必需，非法即抛。 */
  fun normalizeBaseURL(raw: String): String {
    val noTrail = raw.trim().trimEnd('/')
    val schemeEnd = noTrail.indexOf("://")
    require(schemeEnd > 0) { "baseURL 缺 scheme：$raw" }
    val rest = noTrail.substring(schemeEnd + SCHEME_DELIMITER_LEN)
    require(rest.isNotEmpty() && !rest.startsWith('/')) { "baseURL 缺 host：$raw" }
    return noTrail
  }

  /** refresh 单飞锁（全局单例）：并发多 401 跨 client 只触发一次 authRefresh，其余等锁后走 fast-path 吃现值。 */
  private val refreshMutex = Mutex()

  /** 登录端点路径（刷新排除段：登录自身 401 是凭据错不是会话过期，不接火）。 */
  private const val NATIVE_LOGIN_PATH = "/api/auth/native-login"

  /** refresh 端点路径（刷新排除段双保险：内层 AuthApi 无装配结构性排除之外的路径级防重入）。 */
  private const val REFRESH_PATH = "/api/auth/refresh"

  /**
   * 生成 Api 类组装配置：token 手解注入（Send 钩子承载，2026-12-12 评审裁定 B 案——脱 ktor Auth bearer 插件）。 生成层
   * `authentications` 为 null（jvm-ktor client 模式未注册鉴权方案），`setBearerToken` 是死路，实证 2026-10-19。 生成 Api
   * 类（AuthApi 等）即 ApiClient 子类，构造传 baseUrl + 本配置即可，无需外层 ApiClient。 baseUrl=刷新域基址：authRefresh
   * 端点属会话后端， **异构域（print/rules 等）一律传会话基址**，请求基址由调用方自定。
   *
   * 过期自动续期链（401 语义批 T2，react http-client 正典移植）：钩子 ①发前注入现值 Authorization； ②裸 401（无
   * `WWW-Authenticate` 要求——ktor Auth 插件因挑战头硬约束对现行后端永久休眠，javap 实证，故换载体）且非排除段、无重放标记 → 单飞刷新； ③成功 →
   * 原请求换新 Authorization 重放恰一次，再 401 终止上浮走 mapHttpError（标记防风暴）； ④排除段 （native-login/refresh）401
   * 原样上浮（登录失败=凭据错，D2 评审焦点）。 全链行为 BearerRefreshChainTest 钉。
   */
  fun bearerClientConfig(tokens: TokenHolder, baseUrl: String): (HttpClientConfig<*>) -> Unit =
      { config ->
        config.install(BearerSendHook(tokens, baseUrl))
      }

  /** 重放标记（attribute，不外发）：带标记的请求 401 终止——重放恰一次防风暴。 */
  private val retriedOnce = AttributeKey<Boolean>("xr-bearer-retried-once")

  /**
   * 手解 bearer 装配插件（单 client 一件，随 config 生灭）：install 时在 client **默认已装**的 HttpSend 实例上注册 Send 钩子
   * （Config 无 intercept 注册 API，注册面在插件实例上——javap HttpSend/Config 实证；不可重装，见 install 注记）。 裸 401
   * 即刷=prod 不休眠的证明。
   */
  private class BearerSendHook(
      private val tokens: TokenHolder,
      private val baseUrl: String,
  ) : HttpClientPlugin<Unit, Unit> {

    override val key: AttributeKey<Unit> = AttributeKey("xr-bearer-send-hook")

    override fun prepare(block: Unit.() -> Unit): Unit = Unit

    override fun install(plugin: Unit, scope: HttpClient) {
      // HttpSend 是 client 默认已装的发送机制本体，**不可重装**（双装=双 Send 拦截器，第二遍把 proceed 后的
      // call 当 builder 再跑 → "Fail to prepare request body"，本任务实付）；只在其既有实例上注册钩子。
      val send = scope.plugin(HttpSend.Plugin)
      // K2 2.2.10 × ktor 3.6.0（metadata mv 2.3.0）suspend 函数类型尾随 lambda 直传形参推不出
      // （refreshTokens 同坑 T2 实证）；期望类型一律本地 val 显式注解提供（构造在源码侧，不经依赖 metadata）。
      val hook: suspend (Sender, HttpRequestBuilder) -> HttpClientCall = { sender, request ->
        // ① 注入现值 token（非 null 即注入——原 bearer loadTokens 等价语义）
        tokens.accessToken?.let { request.headers[HttpHeaders.Authorization] = "Bearer $it" }
        // 快照=该请求**发送时**携带的 token（复审 round 2）：掉队 401 的处理时刻可能晚于他人轮换完成，
        // 处理时现值≠发送时 token → fast-path 零网络；按处理时刻捕获会误判「没人刷过」多耗一次真实 refresh。
        val sentToken = request.headers[HttpHeaders.Authorization]?.removePrefix("Bearer ")
        // ② 首发实发（钩子内 execute=下一环节真发送，不重入本钩子）
        val first = sender.execute(request)
        if (passthrough(first, request)) {
          // ④ 排除段/重放再 401：原样上浮（登录 401=凭据错走 mapHttpError；重放终止=标记防风暴）
          first
        } else {
          // ③ 单飞刷新（Mutex + 快路径 + onUnauthorized 归 refreshWithSingleFlight）
          val refreshed = refreshWithSingleFlight(sentToken, first.client.engine, tokens, baseUrl)
          if (refreshed == null) {
            first
          } else {
            // 被弃 401 响应体排空（错误 JSON 小体；错误吞掉不碍续期已成功）
            runCatching { first.response.bodyAsText() }
                .onFailure { e -> if (e is CancellationException) throw e }
            val retry = HttpRequestBuilder().takeFrom(request)
            retry.headers[HttpHeaders.Authorization] = "Bearer ${refreshed.accessToken}"
            retry.attributes.put(retriedOnce, true)
            sender.execute(retry)
          }
        }
      }
      send.intercept(hook)
    }

    /** 上浮判定（detekt ComplexCondition 拆段）：非 401、排除段路径、重放标记在场 → 原样上浮不接火。 */
    private fun passthrough(first: HttpClientCall, request: HttpRequestBuilder): Boolean =
        first.response.status != HttpStatusCode.Unauthorized ||
            excludedRefreshPath(request) ||
            request.attributes.contains(retriedOnce)

    /** 排除段（native-login/refresh）：登录 401=凭据错；refresh 401=防重入。 */
    private fun excludedRefreshPath(request: HttpRequestBuilder): Boolean {
      val path = request.url.build().encodedPath
      return path == NATIVE_LOGIN_PATH || path == REFRESH_PATH
    }
  }

  /**
   * refresh 单飞段：快照=该请求发送时携带的 token（钩子注入后捕获，复审 round 2 修——不得按 401 处理时刻现值捕获， 否则掉队 401
   * 晚于他人轮换完成时误判并多耗一次真实 refresh）；锁内现值≠快照=已被并发刷新轮换 → 零网络直返现值， 否则发 authRefresh。 全局 Mutex 覆盖跨 client
   * 的并发窗（单屏各自起 client 的家族 seam 形态）。
   */
  private suspend fun refreshWithSingleFlight(
      observedAccess: String?,
      engine: HttpClientEngine,
      tokens: TokenHolder,
      baseUrl: String,
  ): BearerTokens? {
    return refreshMutex.withLock {
      val currentAccess = tokens.accessToken
      if (currentAccess != null && currentAccess != observedAccess) {
        BearerTokens(accessToken = currentAccess, refreshToken = tokens.refreshToken ?: "")
      } else {
        refreshViaAuthApi(engine, tokens, baseUrl)
      }
    }
  }

  /**
   * authRefresh 回调段：无 refreshToken（未登录残留态）不发网络，直接 onUnauthorized + null（插件使 401 上浮，调用方 mapHttpError
   * 落 SessionExpired）； authRefresh 走内层 AuthApi **无 bearer 配置**（防死循环——refresh 端点自身 401 不重入 refresh）；
   * 非 200/异常统一 onUnauthorized + null（会话清密回登录归 D3 的回调接线）。 CancellationException 原样重抛（runCatching
   * 不吞协程取消）。
   */
  private suspend fun refreshViaAuthApi(
      engine: HttpClientEngine,
      tokens: TokenHolder,
      baseUrl: String,
  ): BearerTokens? {
    val refreshToken = tokens.refreshToken
    if (refreshToken.isNullOrBlank()) {
      ApiGlue.onUnauthorized?.invoke()
      return null
    }
    return runCatching {
          AuthApi(baseUrl = baseUrl, httpClientEngine = engine)
              .authRefresh(RefreshTokenRequest(refreshToken))
        }
        .fold(
            onSuccess = { resp ->
              if (!resp.success) {
                ApiGlue.onUnauthorized?.invoke()
                null
              } else {
                val body = resp.body()
                tokens.accessToken = body.token
                // 服务器可省略 refreshToken（契约可空）：缺省保存量，不让下次续期无谓失效
                tokens.refreshToken = body.refreshToken ?: tokens.refreshToken
                BearerTokens(accessToken = body.token, refreshToken = tokens.refreshToken ?: "")
              }
            },
            onFailure = { e ->
              if (e is CancellationException) {
                throw e
              }
              ApiGlue.onUnauthorized?.invoke()
              null
            },
        )
  }

  /**
   * 非 2xx → AuthError：429 定型；401 按 isAuthEndpoint 分流（2026-12-12 批 T1）——登录端点自身 401=
   * InvalidCredentials（凭据错），其余 401=SessionExpired（会话过期）。 两者与 Server 同解 bodyText 的
   * ErrorResponse.message 真值优先，空则类 fallback 常量（禁硬编码覆盖服务器可读文案）；解不动报状态码。
   */
  fun mapHttpError(status: Int, bodyText: String?, isAuthEndpoint: Boolean = false): AuthError {
    val serverMessage =
        bodyText
            ?.let { runCatching { json.decodeFromString<ErrorResponse>(it).message }.getOrNull() }
            ?.takeIf { it.isNotBlank() }
    return when (status) {
      HttpStatusCode.Unauthorized.value ->
          if (isAuthEndpoint) {
            AuthError.InvalidCredentials(serverMessage)
          } else {
            AuthError.SessionExpired(serverMessage)
          }
      HttpStatusCode.TooManyRequests.value -> AuthError.Locked()
      else -> AuthError.Server(serverMessage ?: "服务器错误（HTTP $status）")
    }
  }
}
