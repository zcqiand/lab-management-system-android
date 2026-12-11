package io.xr.harness.core

/**
 * print 仓 GET /api/print/templates 清单行（前端只消费 fileName/code；契约 PrintTemplateManifestItem 四字段由 Wire
 * DTO 收编）。
 */
data class PrintManifestItem(val code: String, val fileName: String)

/** print 三步链 client 面（报告 PDF 预览 T4，T5 ViewModel 消费；实现见 app/PrintWire.kt，ktor 面不进 JVM 单测）。 */
interface PrintApi {
  suspend fun templates(): List<PrintManifestItem>

  suspend fun schema(templateCode: String): List<String>

  suspend fun render(templateCode: String, fields: Map<String, String>): ByteArray
}

/** print 语义错误（4xx 错误体 {code,message} 的 message 原样上浮，react assertPrintOk 同构）。 */
class PrintError(message: String) : Exception(message)

/** print 不可达（5xx / 错误体不可解析 / 传输层异常；文案=react PRINT_SERVICE_UNREACHABLE 逐字）。 */
class PrintServiceUnreachable(cause: Throwable? = null) : Exception("打印服务不可达", cause)

/** print 基址（设计 D6.2 固定映射，无 prefs 面；print 不入 KnownBackends——独立渲染器，基址独立解析）。 */
fun printBaseUrl(isProdBuild: Boolean): String =
    if (isProdBuild) "https://lab-print.xiangru.uk" else "http://10.0.2.2:5215"

/**
 * render 载荷三步链（react ReportPreviewModal.renderPdfViaPrintService 位级同构，报告 PDF 预览 T4）： ① manifest 反查
 * templateCode（`$basename.docx` 全 stem basename 全等反查，miss → PrintError("模板未登记")，
 * 禁数字前缀推导兜底——ADR-0019）；② schema 取 fieldKeys；③ fields = schema 键全集覆盖 （flat 缺键落空串——flattenForDocx
 * 的「—」兜底只在 flat 有键时生效）→ render 成品 PDF 字节。
 */
suspend fun renderReportPdf(
    printApi: PrintApi,
    basename: String,
    flat: Map<String, String>,
): ByteArray = renderReportPdfWithCode(printApi, basename, flat).second

/** 同 renderReportPdf，另返反查所得 templateCode（报告 PDF 预览 T5 Ready(templateCode) 消费位）。 */
suspend fun renderReportPdfWithCode(
    printApi: PrintApi,
    basename: String,
    flat: Map<String, String>,
): Pair<String, ByteArray> {
  val manifest = printApi.templates()
  val templateCode =
      ReportTemplate.resolveTemplateCode(
          "$basename.docx",
          manifest.map { PrintTemplateItem(code = it.code, fileName = it.fileName) },
      ) ?: throw PrintError("模板未登记")
  val fieldKeys = printApi.schema(templateCode)
  val fields = fieldKeys.associateWith { flat[it] ?: "" }
  return templateCode to printApi.render(templateCode, fields)
}
