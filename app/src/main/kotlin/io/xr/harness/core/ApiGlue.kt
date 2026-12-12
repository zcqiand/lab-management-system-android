package io.xr.harness.core

import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.cio.CIO
import io.ktor.client.engine.cio.CIOEngineConfig
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.providers.BearerTokens
import io.ktor.client.plugins.auth.providers.bearer
import io.ktor.http.HttpStatusCode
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

  /** 登录端点路径（refreshTokens 排除段：登录自身 401 是凭据错不是会话过期，不接火）。 */
  private const val NATIVE_LOGIN_PATH = "/api/auth/native-login"

  /**
   * 生成 Api 类组装配置：token 经 ktor Auth bearer 插件注入——生成层 `authentications` 为 null（jvm-ktor client
   * 模式未注册鉴权方案），`setBearerToken` 是死路，实证 2026-10-19。 生成 Api 类（AuthApi 等）即 ApiClient 子类，构造传 baseUrl +
   * 本配置即可，无需外层 ApiClient。 baseUrl 供 refreshTokens 回调（authRefresh 端点域随会话后端）。
   *
   * 过期自动续期链（401 语义批 T2，react http-client 正典移植）：ktor 插件在 401+`WWW-Authenticate` 挑战头时调
   * refreshTokens——返回 BearerTokens 即自动重放原请求，返回 null 则 401 原样上浮；重放再 401 由插件 AuthCircuitBreaker
   * 终止（不二次 refresh）。 native-login 自身 401 在此排除（登录失败不触发会话失效回路，D2 评审 焦点；refresh 端点重入由内层 client 无
   * bearer 配置结构性排除）。 全链行为 BearerRefreshChainTest 钉。
   */
  fun bearerClientConfig(tokens: TokenHolder, baseUrl: String): (HttpClientConfig<*>) -> Unit =
      { config ->
        config.install(Auth) {
          bearer {
            loadTokens {
              tokens.accessToken?.let { BearerTokens(accessToken = it, refreshToken = "") }
            }
            // K2 2.2.10 × ktor 3.6.0（metadata mv 2.3.0）尾随 lambda 直传时 refreshTokens 形参类型推不出
            // （SuspendFunction2/1 假性失配，本任务实证）；期望类型改由本地 val 显式注解提供绕开。
            val refreshBlock:
                suspend (
                    io.ktor.client.plugins.auth.providers.RefreshTokensParams
                ) -> BearerTokens? =
                { params ->
                  // 登录自身 401（凭据错）不接火：按请求路径排除，登录失败不触发会话失效回路。
                  if (params.response.call.request.url.encodedPath == NATIVE_LOGIN_PATH) {
                    null
                  } else {
                    // 内层 AuthApi 复用外层 client 引擎（同 CIO keepAlive 配置；测试面=同一 MockEngine 可观测）
                    refreshWithSingleFlight(params.client.engine, tokens, baseUrl)
                  }
                }
            refreshTokens(refreshBlock)
          }
        }
      }

  /**
   * refresh 单飞段：进锁前快照调用时 accessToken；锁内现值不同=已被并发刷新轮换 → 零网络直返现值，否则发 authRefresh。 全局 Mutex 覆盖跨 client
   * 的并发窗（单屏各自起 client 的家族 seam 形态）。
   */
  private suspend fun refreshWithSingleFlight(
      engine: HttpClientEngine,
      tokens: TokenHolder,
      baseUrl: String,
  ): BearerTokens? {
    val observedAccess = tokens.accessToken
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
