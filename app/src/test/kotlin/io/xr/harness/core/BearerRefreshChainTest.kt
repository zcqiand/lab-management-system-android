package io.xr.harness.core

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.headersOf
import io.xr.harness.Fn
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * bearer 手解刷新链测试（401 语义区分批 T2 修复波，react http-client-401 回归同形）。 锚：M01.F05.I04（刷新 token 链）+
 * M01.F05.I06（原生登录 401 不接火面）。
 *
 * // fn: M01.F05.I04 / M01.F05.I06 —— 锚实挂于各 @Test @Fn 注解（trace_cmd 经 HarnessTraceListener 建映射）。
 *
 * MockEngine 按请求路径分流（refresh / native-login / 业务三面）+ 命中计数； **401 一律裸响应**（零
 * `WWW-Authenticate`）——评审裁定 B 案（脱 ktor Auth bearer 插件换 Send 钩子）后「裸 401 也能刷」正是 prod 不休眠的证明
 * （插件路线因挑战头硬约束对现行后端永久休眠，javap 实证在案）。
 */
class BearerRefreshChainTest {

  private companion object {
    const val BASE_URL = "http://mock"
    const val STALE_ACCESS = "stale-access-token"
    const val NEW_ACCESS = "new-access-token"
    const val ROTATED_REFRESH = "rt-rotated"
    const val BUSINESS_PATH = "/api/receipts/IP-0001"
    const val REFRESH_PATH = "/api/auth/refresh"
    const val LOGIN_PATH = "/api/auth/native-login"
    const val ERROR_BODY = """{"code":"UNAUTHORIZED","message":"token 已过期"}"""

    /** refresh 200 假体：LoginResponse 契约切片（token/user/tenants 必填，refreshToken 可空）。 */
    const val LOGIN_BODY_OK =
        """{"token":"$NEW_ACCESS","refreshToken":"$ROTATED_REFRESH",""" +
            """"user":{"id":"u-1","username":"alice"},"tenants":[]}"""
  }

  /** MockEngine 分流 fixture：按请求路径序列响应 + 三面命中计数 + 业务面 Authorization 头采集。 */
  private class Fixture(
      private val refreshStatus: HttpStatusCode = HttpStatusCode.OK,
      // true=业务面连新 token 也拒（重放再 401 终止测的拒绝面）。
      private val alwaysRejectBusiness: Boolean = false,
      // 非 null=掉队测：/api/receipts/B 首发挂起，直到 A 的重放（已轮换）到达才放行 B 的 401。
      private val deferredB: CompletableDeferred<Unit>? = null,
  ) {
    val refreshCalls = AtomicInteger(0)
    val loginCalls = AtomicInteger(0)
    val businessCalls = AtomicInteger(0)
    val businessAuthHeaders: MutableList<String> = Collections.synchronizedList(mutableListOf())

    fun engine(): HttpClientEngine = MockEngine { request ->
      val path = request.url.encodedPath
      when {
        path.startsWith(REFRESH_PATH) -> {
          refreshCalls.incrementAndGet()
          if (refreshStatus == HttpStatusCode.OK) {
            respond(LOGIN_BODY_OK, HttpStatusCode.OK, jsonHeaders())
          } else {
            respond(ERROR_BODY, refreshStatus, jsonHeaders())
          }
        }
        path.startsWith(LOGIN_PATH) -> {
          loginCalls.incrementAndGet()
          respond(ERROR_BODY, HttpStatusCode.Unauthorized, jsonHeaders())
        }
        else -> {
          // 业务面：新 token 的重放 200（alwaysReject 除外），其余（含无头/旧 token）一律裸 401。
          businessCalls.incrementAndGet()
          val authHeader = request.headers[HttpHeaders.Authorization]
          val accepted = !alwaysRejectBusiness && authHeader == "Bearer $NEW_ACCESS"
          if (accepted) {
            // A 的重放到达=轮换完成且单飞锁已释放——此刻放行 B 的挂起 401（掉队处理时点确定性钉）。
            deferredB?.complete(Unit)
            respond("""{"ok":true}""", HttpStatusCode.OK, jsonHeaders())
          } else {
            if (path == "/api/receipts/B" && deferredB != null) {
              deferredB.await()
            }
            businessAuthHeaders.add(authHeader ?: "")
            respond(ERROR_BODY, HttpStatusCode.Unauthorized, jsonHeaders())
          }
        }
      }
    }

    /** 裸 JSON 头（零 `WWW-Authenticate`——现行后端 401 真实形状）。 */
    private fun jsonHeaders() =
        headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
  }

  /** 业务 401 → refresh 200 → 同引擎见原路径新 Authorization 重放且终 200，token 对轮换，零 onUnauthorized。 */
  @Test
  @Fn(["M01.F05.I04"])
  fun `业务 401 refresh 成功——原请求新 Authorization 重放一次终 200`() {
    val fixture = Fixture()
    val holder =
        TokenHolder().apply {
          accessToken = STALE_ACCESS
          refreshToken = "rt-1"
        }
    val unauthorized = AtomicInteger(0)
    ApiGlue.onUnauthorized = { unauthorized.incrementAndGet() }
    try {
      val client = HttpClient(fixture.engine(), ApiGlue.bearerClientConfig(holder, BASE_URL))
      val resp = runBlocking { client.get("$BASE_URL$BUSINESS_PATH") }
      assertEquals(HttpStatusCode.OK, resp.status)
      assertEquals(1, fixture.refreshCalls.get(), "refresh 恰一次")
      // 采集面只记 401 分支：首击 stale 入列；重放带新 token 落 200 分支不入列——
      // [stale] 单条 + 终态 200 + refresh 恰一次 = 重放带新 token 的成功形状。
      assertEquals(
          listOf("Bearer $STALE_ACCESS"),
          fixture.businessAuthHeaders,
          "首击必带旧 token 401；重放带新 token 落 200 不入列",
      )
      assertEquals(NEW_ACCESS, holder.accessToken)
      assertEquals(ROTATED_REFRESH, holder.refreshToken)
      assertEquals(0, unauthorized.get(), "refresh 成功不得触发会话失效")
    } finally {
      ApiGlue.onUnauthorized = null
    }
  }

  /** refresh 401 失败 → onUnauthorized 计数 1 + 原请求 401 上浮（零重放），token 对不动。 */
  @Test
  @Fn(["M01.F05.I04"])
  fun `业务 401 refresh 401 失败——onUnauthorized 触发且原请求 401 上浮零重放`() {
    val fixture = Fixture(refreshStatus = HttpStatusCode.Unauthorized)
    val holder =
        TokenHolder().apply {
          accessToken = STALE_ACCESS
          refreshToken = "rt-1"
        }
    val unauthorized = AtomicInteger(0)
    ApiGlue.onUnauthorized = { unauthorized.incrementAndGet() }
    try {
      val client = HttpClient(fixture.engine(), ApiGlue.bearerClientConfig(holder, BASE_URL))
      val resp = runBlocking { client.get("$BASE_URL$BUSINESS_PATH") }
      assertEquals(HttpStatusCode.Unauthorized, resp.status)
      assertEquals(1, fixture.refreshCalls.get(), "refresh 自身 401 不重入")
      assertEquals(1, unauthorized.get(), "refresh 失败必须触发会话失效回调")
      assertEquals(1, fixture.businessCalls.get(), "refresh 失败无重放")
      assertEquals(STALE_ACCESS, holder.accessToken)
      assertEquals("rt-1", holder.refreshToken)
    } finally {
      ApiGlue.onUnauthorized = null
    }
  }

  /** 并发双 401 → refresh 路径只命中 1 次（单飞锁），两请求最终都 200。 */
  @Test
  @Fn(["M01.F05.I04"])
  fun `并发双 401——refresh 单飞只命中一次且两请求都终 200`() {
    val fixture = Fixture()
    val holder =
        TokenHolder().apply {
          accessToken = STALE_ACCESS
          refreshToken = "rt-1"
        }
    val unauthorized = AtomicInteger(0)
    ApiGlue.onUnauthorized = { unauthorized.incrementAndGet() }
    try {
      val client = HttpClient(fixture.engine(), ApiGlue.bearerClientConfig(holder, BASE_URL))
      runBlocking {
        val a = async { client.get("$BASE_URL/api/receipts/A") }
        val b = async { client.get("$BASE_URL/api/receipts/B") }
        assertEquals(HttpStatusCode.OK, a.await().status)
        assertEquals(HttpStatusCode.OK, b.await().status)
      }
      assertEquals(1, fixture.refreshCalls.get(), "单飞锁：并发 401 只触发一次 authRefresh")
      assertEquals(0, unauthorized.get())
    } finally {
      ApiGlue.onUnauthorized = null
    }
  }

  /** 无 refreshToken（未登录残留态）→ refresh 路径零命中 + onUnauthorized 计数 1，原请求 401 上浮。 */
  @Test
  @Fn(["M01.F05.I04"])
  fun `无 refreshToken——refresh 路径零命中且 onUnauthorized 计数 1`() {
    val fixture = Fixture()
    val holder = TokenHolder().apply { accessToken = STALE_ACCESS }
    val unauthorized = AtomicInteger(0)
    ApiGlue.onUnauthorized = { unauthorized.incrementAndGet() }
    try {
      val client = HttpClient(fixture.engine(), ApiGlue.bearerClientConfig(holder, BASE_URL))
      val resp = runBlocking { client.get("$BASE_URL$BUSINESS_PATH") }
      assertEquals(HttpStatusCode.Unauthorized, resp.status)
      assertEquals(0, fixture.refreshCalls.get(), "无 refreshToken 不发 refresh 网络")
      assertEquals(1, unauthorized.get())
      assertEquals(1, fixture.businessCalls.get())
    } finally {
      ApiGlue.onUnauthorized = null
    }
  }

  /** 原生登录 401（未登录空 token 面，裸 401）→ 零 refresh 零 onUnauthorized——登录失败不该触发会话失效回路。 */
  @Test
  @Fn(["M01.F05.I06"])
  fun `原生登录 401——零 refresh 零 onUnauthorized 插件不接火空 token 面`() {
    val fixture = Fixture()
    val holder = TokenHolder()
    val unauthorized = AtomicInteger(0)
    ApiGlue.onUnauthorized = { unauthorized.incrementAndGet() }
    try {
      val client = HttpClient(fixture.engine(), ApiGlue.bearerClientConfig(holder, BASE_URL))
      val resp = runBlocking {
        client.post("$BASE_URL$LOGIN_PATH") {
          contentType(ContentType.Application.Json)
          setBody("""{"username":"alice","password":"wrong"}""")
        }
      }
      assertEquals(HttpStatusCode.Unauthorized, resp.status)
      assertEquals(1, fixture.loginCalls.get())
      assertEquals(0, fixture.refreshCalls.get())
      assertEquals(0, unauthorized.get(), "登录 401 不触发会话失效回调")
    } finally {
      ApiGlue.onUnauthorized = null
    }
  }

  /** 重放再 401 终止（重放风暴钉，Review Focus）：refresh 成功但业务仍拒新 token——重放恰一次，401 上浮，零二次刷新。 */
  @Test
  @Fn(["M01.F05.I04"])
  fun `重放再 401 终止——重放恰一次且二次刷新为零`() {
    val fixture = Fixture(alwaysRejectBusiness = true)
    val holder =
        TokenHolder().apply {
          accessToken = STALE_ACCESS
          refreshToken = "rt-1"
        }
    val unauthorized = AtomicInteger(0)
    ApiGlue.onUnauthorized = { unauthorized.incrementAndGet() }
    try {
      val client = HttpClient(fixture.engine(), ApiGlue.bearerClientConfig(holder, BASE_URL))
      val resp = runBlocking { client.get("$BASE_URL$BUSINESS_PATH") }
      assertEquals(HttpStatusCode.Unauthorized, resp.status)
      assertEquals(1, fixture.refreshCalls.get(), "重放再 401 不得二次刷新（重放恰一次防风暴）")
      assertEquals(2, fixture.businessCalls.get(), "首发 + 一次重放，无更多")
      assertEquals(
          listOf("Bearer $STALE_ACCESS", "Bearer $NEW_ACCESS"),
          fixture.businessAuthHeaders,
          "重放确带新 token 后仍拒 → 终止",
      )
      assertEquals(0, unauthorized.get(), "refresh 自身成功不得触发会话失效回调")
      assertEquals(NEW_ACCESS, holder.accessToken)
      assertEquals(ROTATED_REFRESH, holder.refreshToken)
    } finally {
      ApiGlue.onUnauthorized = null
    }
  }

  /**
   * 掉队 401（复审 round 2 钉）：B 的陈旧 401 处理晚于 A 的轮换完成——快照必须按**该请求发送时**携带的 token （STALE≠现值 NEW → fast-path
   * 零网络），不得按 401 处理时刻现值（==现值 → 二次真实 authRefresh）。 时序确定性由 fixture 闩钉：B 首发挂起，直到 A 重放（=轮换完成且锁已释放）到达才放行
   * B 的 401。
   */
  @Test
  @Fn(["M01.F05.I04"])
  fun `掉队 401 晚于轮换完成处理——按发送时 token 快照零二次刷新`() {
    val deferredB = CompletableDeferred<Unit>()
    val fixture = Fixture(deferredB = deferredB)
    val holder =
        TokenHolder().apply {
          accessToken = STALE_ACCESS
          refreshToken = "rt-1"
        }
    val unauthorized = AtomicInteger(0)
    ApiGlue.onUnauthorized = { unauthorized.incrementAndGet() }
    try {
      val client = HttpClient(fixture.engine(), ApiGlue.bearerClientConfig(holder, BASE_URL))
      runBlocking {
        val b = async { client.get("$BASE_URL/api/receipts/B") }
        val a = async { client.get("$BASE_URL/api/receipts/A") }
        assertEquals(HttpStatusCode.OK, a.await().status)
        assertEquals(HttpStatusCode.OK, b.await().status, "掉队 B 走 fast-path 拿新 token 重放终 200")
      }
      assertEquals(
          1,
          fixture.refreshCalls.get(),
          "掉队 401 处理晚于轮换完成：不得发起第二次真实 authRefresh",
      )
      assertEquals(0, unauthorized.get())
    } finally {
      ApiGlue.onUnauthorized = null
    }
  }
}
