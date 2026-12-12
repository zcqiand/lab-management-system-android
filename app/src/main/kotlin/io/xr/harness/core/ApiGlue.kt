package io.xr.harness.core

import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.cio.CIO
import io.ktor.client.engine.cio.CIOEngineConfig
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.providers.BearerTokens
import io.ktor.client.plugins.auth.providers.bearer
import io.ktor.http.HttpStatusCode
import io.xr.lab.shared.models.ErrorResponse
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

  /**
   * 生成 Api 类组装配置：token 经 ktor Auth bearer 插件注入——生成层 `authentications` 为 null（jvm-ktor client
   * 模式未注册鉴权方案），`setBearerToken` 是死路，实证 2026-10-19。 生成 Api 类（AuthApi 等）即 ApiClient 子类，构造传 baseUrl +
   * 本配置即可，无需外层 ApiClient。
   */
  fun bearerClientConfig(tokens: TokenHolder): (HttpClientConfig<*>) -> Unit = { config ->
    config.install(Auth) {
      bearer {
        loadTokens { tokens.accessToken?.let { BearerTokens(accessToken = it, refreshToken = "") } }
      }
    }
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
