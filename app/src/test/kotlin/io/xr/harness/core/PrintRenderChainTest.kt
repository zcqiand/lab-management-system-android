package io.xr.harness.core

import io.xr.harness.Fn
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

/**
 * print 三步链编排测试（报告 PDF 预览 T4，react canonical ReportPreviewModal.renderPdfViaPrintService 位级同构）：fake
 * PrintApi 注入，钉 templates→schema→render 调用顺序、schema 键全集覆盖投影与 错误映射语义（PrintError 语义 message 上浮 /
 * PrintServiceUnreachable 同型穿透）。
 */
class PrintRenderChainTest {

  /** 录制 fake：三步逐段记账（calls 序即编排顺序证据）；templatesError 注入错误面。 */
  private class FakePrintApi(
      private val manifest: List<PrintManifestItem> = emptyList(),
      private val fieldKeys: List<String> = emptyList(),
  ) : PrintApi {
    val calls = mutableListOf<String>()
    var renderedCode: String? = null
    var renderedFields: Map<String, String>? = null
    var templatesError: Exception? = null

    override suspend fun templates(): List<PrintManifestItem> {
      calls.add("templates")
      templatesError?.let { throw it }
      return manifest
    }

    override suspend fun schema(templateCode: String): List<String> {
      calls.add("schema")
      return fieldKeys
    }

    override suspend fun render(templateCode: String, fields: Map<String, String>): ByteArray {
      calls.add("render")
      renderedCode = templateCode
      renderedFields = fields
      return byteArrayOf(0x25, 0x50, 0x44, 0x46) // "%PDF"
    }
  }

  @Test
  @Fn(["M03.F09.I03"])
  fun `chain resolves template code and covers schema keys`() = runBlocking {
    val api =
        FakePrintApi(
            manifest =
                listOf(
                    PrintManifestItem(code = "105", fileName = "105_混凝土抗压强度检测报告.pdf"),
                ),
            fieldKeys = listOf("a", "b"),
        )

    val pdf = renderReportPdf(api, "105_混凝土抗压强度检测报告", flat = mapOf("a" to "1"))

    assertEquals(listOf("templates", "schema", "render"), api.calls)
    assertEquals("105", api.renderedCode)
    assertEquals(mapOf("a" to "1", "b" to ""), api.renderedFields)
    assertEquals(4, pdf.size)
  }

  @Test
  @Fn(["M03.F09.I03"])
  fun `unregistered basename errors`() {
    val api =
        FakePrintApi(manifest = listOf(PrintManifestItem(code = "999", fileName = "别的模板.pdf")))

    val e =
        assertThrows(PrintError::class.java) {
          runBlocking { renderReportPdf(api, "105_混凝土抗压强度检测报告", flat = emptyMap()) }
        }
    assertEquals("模板未登记", e.message)
    assertEquals(listOf("templates"), api.calls)
  }

  @Test
  @Fn(["M03.F09.I03"])
  fun `print semantic error surfaces message`() {
    val api = FakePrintApi()
    api.templatesError = PrintError("TEMPLATE_NOT_FOUND：未知模板码 999")

    val e =
        assertThrows(PrintError::class.java) {
          runBlocking { renderReportPdf(api, "105_混凝土抗压强度检测报告", flat = emptyMap()) }
        }
    assertEquals("TEMPLATE_NOT_FOUND：未知模板码 999", e.message)
  }

  @Test
  @Fn(["M03.F09.I03"])
  fun `unreachable wraps`() {
    val api = FakePrintApi()
    api.templatesError = PrintServiceUnreachable()

    val e =
        assertThrows(PrintServiceUnreachable::class.java) {
          runBlocking { renderReportPdf(api, "105_混凝土抗压强度检测报告", flat = emptyMap()) }
        }
    assertEquals("打印服务不可达", e.message)
  }
}
