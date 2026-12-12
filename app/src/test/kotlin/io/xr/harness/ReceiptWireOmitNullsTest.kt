package io.xr.harness

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.xr.lab.shared.api.ReceiptsApi
import io.xr.lab.shared.models.UpdateSampleReceiptRequest
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * 生成 client 省键编码 wire 测试（M03.F01.I04；spec 2026-12-12「接样单可选文本空→省键」提交规则的钉面）。
 *
 * 穿生成 ReceiptsApi 的真 wire：MockEngine 注入 `httpClientEngine`，请求体经 ApiClient 默认
 * install 块的 ContentNegotiation（含 explicitNulls）真实序列化后捕获。省键语义钉死：
 * nullable 请求字段为 null 时键不得出现在 wire（后端语义=字段保持旧值，非清空）。
 * 响应按 SampleReceipt 必填字段最小 JSON 构造——更新端点返回实体的解码失败不碍事（runCatching），
 * 请求 body 已在引擎捕获。
 */
class ReceiptWireOmitNullsTest {

  /** SampleReceipt 必填字段最小 200 假体（本测不看响应，解码成败无关）。 */
  private val receiptBody =
      """{"id":"rid","tenantId":"t-1","contractId":"c-1","commissionCode":"WT-1",""" +
          """"commissionDate":"2026-12-12","categoryCode":"cat","receivedBy":"alice",""" +
          """"sampleSource":"src","testCategory":"test","flowStatus":"draft","flowHistory":[],""" +
          """"createdAt":"2026-12-12T00:00:00Z","updatedAt":"2026-12-12T00:00:00Z"}"""

  @Test
  @Fn(["M03.F01.I04"])
  fun `update receipt omits null optional keys`() =
      runBlocking {
        var captured = ""
        val engine: HttpClientEngine =
            MockEngine { req ->
              val body = req.body
              captured = (body as? TextContent)?.text ?: ""
              respond(
                  content = receiptBody,
                  status = HttpStatusCode.OK,
                  headers = headersOf(HttpHeaders.ContentType, "application/json"),
              )
            }
        val api = ReceiptsApi(baseUrl = "http://127.0.0.1:1", httpClientEngine = engine)
        val req = UpdateSampleReceiptRequest(commissionCode = "WT-1")
        runCatching { api.receiptsUpdateReceipt("rid", req) }
        assertTrue(
            !captured.contains("\"remark\""),
            "省键语义：null 可选键不得出现在 wire：$captured",
        )
        assertTrue(captured.contains("WT-1"), "非空可选键必须上 wire：$captured")
      }
}
