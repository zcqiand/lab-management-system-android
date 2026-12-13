package io.xr.harness.core

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import io.ktor.http.headersOf
import io.xr.lab.shared.api.InspectionDictionaryApi
import io.xr.lab.shared.api.ReportNamesApi
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * 三源字典装载测试（spec 2026-12-12「三源字典启动加载」：report-names 200 / standards 200 / parameters **1000**——>500
 * 条截断坑钉死在 wire query 上）。MockEngine 按路径分流 （BearerRefreshChainTest 同形），穿生成 ReportNamesApi /
 * InspectionDictionaryApi 真 wire。
 *
 * 容错契约：任一源失败（非 2xx 或网络异常）→ 该源空列表 + failed=true，其余两源照常装载 （合并错误条 + 表单仍可用，不停加载态）。
 */
class ReceiptFormSourcesTest {

  private companion object {
    const val REPORT_NAMES_OK =
        """{"items":[{"code":"RN-1","name":"抗压","sortOrder":1,""" +
            """"createdAt":"2026-12-12T00:00:00Z","updatedAt":"2026-12-12T00:00:00Z"}],""" +
            """"page":1,"pageSize":200,"total":1}"""
    const val STANDARDS_OK =
        """{"items":[{"code":"GB-1","name":"GB/T 50081-2019","status":"active","sortOrder":1,""" +
            """"createdAt":"2026-12-12T00:00:00Z","updatedAt":"2026-12-12T00:00:00Z"}],""" +
            """"page":1,"pageSize":200,"total":1}"""
    const val PARAMETERS_OK =
        """{"items":[{"code":"P-1","name":"抗压强度","sourceType":"official","sortOrder":1,""" +
            """"createdAt":"2026-12-12T00:00:00Z","updatedAt":"2026-12-12T00:00:00Z"}],""" +
            """"page":1,"pageSize":1000,"total":1}"""
    const val ERR = """{"code":"INTERNAL","message":"boom"}"""

    const val PATH_REPORT_NAMES = "/api/report-names"
    const val PATH_STANDARDS = "/api/inspection/standards"
    const val PATH_PARAMETERS = "/api/inspection/parameters"
  }

  /** 按路径分流 fixture：standardsStatus / reportNamesStatus 可注 500；standardsThrow=true 模拟网络异常。 */
  private class Fixture(
      private val standardsStatus: HttpStatusCode = HttpStatusCode.OK,
      private val reportNamesStatus: HttpStatusCode = HttpStatusCode.OK,
      private val standardsThrow: Boolean = false,
  ) {
    val queryByPath = mutableMapOf<String, Parameters>()

    fun engine(): HttpClientEngine = MockEngine { request ->
      val path = request.url.encodedPath
      queryByPath[path] = request.url.parameters
      if (path == PATH_STANDARDS && standardsThrow) {
        error("network down")
      }
      val status: HttpStatusCode
      val body: String
      when (path) {
        PATH_REPORT_NAMES -> {
          status = reportNamesStatus
          body = if (reportNamesStatus == HttpStatusCode.OK) REPORT_NAMES_OK else ERR
        }
        PATH_STANDARDS -> {
          status = standardsStatus
          body = if (standardsStatus == HttpStatusCode.OK) STANDARDS_OK else ERR
        }
        PATH_PARAMETERS -> {
          status = HttpStatusCode.OK
          body = PARAMETERS_OK
        }
        else -> {
          status = HttpStatusCode.NotFound
          body = ERR
        }
      }
      respond(
          content = body,
          status = status,
          headers = headersOf(HttpHeaders.ContentType, "application/json"),
      )
    }

    /** 断言用：该路径请求的单值 query（缺=null）。 */
    fun queryOf(path: String): Parameters = queryByPath[path] ?: Parameters.Empty
  }

  /** 双 API 共享同一 MockEngine（装载函数跨两生成 client，捕获面须同源）。 */
  private fun load(fixture: Fixture) = runBlocking {
    val engine = fixture.engine()
    val reportNamesApi = ReportNamesApi(baseUrl = "http://mock", httpClientEngine = engine)
    val dictApi = InspectionDictionaryApi(baseUrl = "http://mock", httpClientEngine = engine)
    loadReceiptFormSources(reportNamesApi, dictApi)
  }

  @Test
  fun `parameters 请求 query 钉 pageSize=1000 且 page=1——三源分页常量全量钉`() {
    val fixture = Fixture()
    val sources = load(fixture)
    assertFalse(
        sources.failed,
        "三源全 200 不得标失败（sizes=${sources.reportNames.size}/${sources.standards.size}/${sources.parameters.size}）",
    )
    assertEquals(listOf("RN-1"), sources.reportNames.map { it.code })
    assertEquals(listOf("GB-1"), sources.standards.map { it.code })
    assertEquals(listOf("P-1"), sources.parameters.map { it.code })
    assertEquals(
        "1000",
        fixture.queryOf(PATH_PARAMETERS)["pageSize"],
        "parameters pageSize<1000 会截断高位编码参数（IP-0548.. 实付坑）",
    )
    assertEquals("1", fixture.queryOf(PATH_PARAMETERS)["page"])
    assertEquals("200", fixture.queryOf(PATH_REPORT_NAMES)["pageSize"])
    assertEquals("1", fixture.queryOf(PATH_REPORT_NAMES)["page"])
    assertEquals("200", fixture.queryOf(PATH_STANDARDS)["pageSize"])
    assertEquals("1", fixture.queryOf(PATH_STANDARDS)["page"])
  }

  @Test
  fun `standards 500——failed=true 且其余两源照常返回`() {
    val fixture = Fixture(standardsStatus = HttpStatusCode.InternalServerError)
    val sources = load(fixture)
    assertTrue(sources.failed, "任一源失败必须 failed=true（错误条 + 表单仍可用）")
    assertTrue(sources.standards.isEmpty(), "失败源空列表")
    assertEquals(listOf("RN-1"), sources.reportNames.map { it.code }, "其余源照常装载")
    assertEquals(listOf("P-1"), sources.parameters.map { it.code })
  }

  @Test
  fun `reportNames 500——failed=true 且其余两源照常返回`() {
    val fixture = Fixture(reportNamesStatus = HttpStatusCode.InternalServerError)
    val sources = load(fixture)
    assertTrue(sources.failed)
    assertTrue(sources.reportNames.isEmpty())
    assertEquals(listOf("GB-1"), sources.standards.map { it.code })
    assertEquals(listOf("P-1"), sources.parameters.map { it.code })
  }

  @Test
  fun `standards 网络异常——failed=true 其余两源不受牵连`() {
    val fixture = Fixture(standardsThrow = true)
    val sources = load(fixture)
    assertTrue(sources.failed, "异常路径同样归 failed（catch→空列表）")
    assertTrue(sources.standards.isEmpty())
    assertEquals(listOf("RN-1"), sources.reportNames.map { it.code })
    assertEquals(listOf("P-1"), sources.parameters.map { it.code })
  }

  @Test
  fun `三源并行装载——三请求在途重叠（web Promise 汇合对齐）`() {
    // 2026-12-13 扫尾批 T2①：web 三源走 Promise.all（全数在途），android 顺序装载串行——
    // 本测 latch(3) 钉三请求在途重叠：串行实现首请求永远等不齐三路 → 5s 超时红；并行落地即绿。
    val allInFlight = CountDownLatch(3)
    val timedOut = AtomicBoolean(false)
    val engine: HttpClientEngine = MockEngine { request ->
      allInFlight.countDown()
      if (!allInFlight.await(5, TimeUnit.SECONDS)) timedOut.set(true)
      val body =
          when (request.url.encodedPath) {
            PATH_REPORT_NAMES -> REPORT_NAMES_OK
            PATH_STANDARDS -> STANDARDS_OK
            else -> PARAMETERS_OK
          }
      respond(
          content = body,
          status = HttpStatusCode.OK,
          headers = headersOf(HttpHeaders.ContentType, "application/json"),
      )
    }
    val reportNamesApi = ReportNamesApi(baseUrl = "http://mock", httpClientEngine = engine)
    val dictApi = InspectionDictionaryApi(baseUrl = "http://mock", httpClientEngine = engine)
    val sources = runBlocking { loadReceiptFormSources(reportNamesApi, dictApi) }
    assertFalse(sources.failed, "三源全 200 不得标失败")
    assertFalse(
        timedOut.get(),
        "三源须并行在途（web Promise.all 同构）；串行=首请求等待超时被钉为红",
    )
    assertEquals(listOf("RN-1"), sources.reportNames.map { it.code })
    assertEquals(listOf("GB-1"), sources.standards.map { it.code })
    assertEquals(listOf("P-1"), sources.parameters.map { it.code })
  }
}
