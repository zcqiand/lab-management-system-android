package io.xr.harness.ui

import io.xr.harness.Fn
import io.xr.harness.core.GridManifest
import io.xr.harness.core.PrintApi
import io.xr.harness.core.PrintError
import io.xr.harness.core.PrintManifestItem
import io.xr.harness.core.PrintServiceUnreachable
import io.xr.harness.core.ReportNameRow
import io.xr.harness.core.ReportTemplate
import io.xr.harness.core.ReportTemplateSeed
import io.xr.harness.core.RnParamLink
import io.xr.harness.core.TemplateParameter
import io.xr.lab.shared.models.ExtFieldDef
import io.xr.lab.shared.models.ExtFieldDefType
import io.xr.lab.shared.models.FlowStatus
import io.xr.lab.shared.models.Sample
import io.xr.lab.shared.models.SampleReceipt
import io.xr.lab.shared.models.TestRecord
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/**
 * ReportPdfPreviewViewModel 单测（报告 PDF 预览 T5，M03.F09.I03）： fake 缝 + fake PrintApi 钉 load 编排 （并发四取 →
 * init → samples → 逐样品 records → 模板门 → manifest 门 → assemble → flatten → print 三步链） 与 fail-fast
 * 三态（任何缝抛错 → Error(message)，print 链不被调）。 单例缓存（Seed/Template）按批次测试隔离裁定 @BeforeEach 复位。
 */
class ReportPdfPreviewViewModelTest {

  private fun sample(
      id: String,
      model: String? = null,
      grade: String? = null,
      brand: String? = null,
      ext: Map<String, String> = emptyMap(),
  ): Sample =
      Sample(
          id = id,
          tenantId = "t-1",
          receiptId = "r-9",
          sampleCode = "YP-$id",
          ext = ext,
          createdAt = "2026-12-11T09:00:00Z",
          updatedAt = "2026-12-11T09:00:00Z",
          model = model,
          grade = grade,
          brand = brand,
      )

  private fun receipt(categoryCode: String): SampleReceipt =
      SampleReceipt(
          id = "r-9",
          tenantId = "t-1",
          contractId = "c-1",
          commissionCode = "WT-2026-001",
          commissionDate = "2026-12-11",
          categoryCode = categoryCode,
          receivedBy = "alice",
          sampleSource = "见证取样",
          testCategory = "委托检测",
          flowStatus = FlowStatus.approval,
          flowHistory = emptyList(),
          createdAt = "2026-12-11T08:00:00Z",
          updatedAt = "2026-12-11T08:00:00Z",
      )

  /** fake print 三步链 client：记录调用序与 render 载荷，错误按用例注入。 */
  private class FakePrintApi(
      var manifest: List<PrintManifestItem> =
          listOf(PrintManifestItem(code = "RNTEST", fileName = "101_水泥检测报告.pdf")),
      var schemaKeys: List<String> = listOf("ypbh", "c_ypmc", "schema_only_key"),
      var templatesError: Exception? = null,
      var renderError: Exception? = null,
  ) : PrintApi {
    val calls = mutableListOf<String>()
    var renderedFields: Map<String, String>? = null

    override suspend fun templates(): List<PrintManifestItem> {
      calls += "templates"
      templatesError?.let { throw it }
      return manifest
    }

    override suspend fun schema(templateCode: String): List<String> {
      calls += "schema"
      return schemaKeys
    }

    override suspend fun render(templateCode: String, fields: Map<String, String>): ByteArray {
      calls += "render"
      renderedFields = fields
      renderError?.let { throw it }
      return byteArrayOf(0x25, 0x50, 0x44, 0x46)
    }
  }

  private val baseNames = listOf(ReportNameRow("RN-101", "水泥检测报告", "101_水泥检测报告.docx"))

  private val baseManifests = mapOf("101_水泥检测报告" to GridManifest(mode = "grid"))

  /** 组 VM：receipt 固定 RN-101；各缝 fake，print 用注入的 FakePrintApi。 */
  private fun buildVm(
      print: FakePrintApi,
      names: List<ReportNameRow> = baseNames,
      links: List<RnParamLink> = emptyList(),
      manifests: Map<String, GridManifest> = baseManifests,
      samples: List<Sample> = listOf(sample("s-1")),
      recordsLoad: suspend (String) -> List<TestRecord> = { _ -> emptyList() },
  ): ReportPdfPreviewViewModel =
      ReportPdfPreviewViewModel(
          receiptLoad = { _ -> receipt("RN-101") },
          samplesLoad = { _ -> samples },
          recordsLoad = recordsLoad,
          reportNamesLoad = { names },
          linksLoad = { links },
          seedLoad = { Pair(emptyList(), emptyList()) },
          printApi = { print },
          manifestsLoad = { manifests },
      )

  @BeforeEach
  fun resetSingletonCaches() {
    // 批次测试隔离裁定：Seed/Template 是单例缓存，逐测复位（未 init = 空 = 显式空态）
    ReportTemplateSeed.init(emptyList(), emptyList())
    ReportTemplate.init(emptyList(), emptyList())
  }

  @Test
  @Fn(["M03.F09.I03"])
  fun `happy path renders with resolved code`() {
    val print = FakePrintApi()
    val vm =
        buildVm(
            print,
            links = listOf(RnParamLink("RN-101", "IP-1")),
            samples = listOf(sample("s-1", model = "P.O 42.5", grade = "Ⅱ类", brand = "金隅")),
        )
    ReportTemplateSeed.init(listOf(TemplateParameter("IP-1", "细度")), emptyList())

    runBlocking { vm.load("r-9") }

    val ready = vm.state.value as ReportPdfPreviewViewModel.PdfState.Ready
    assertEquals("RNTEST", ready.templateCode, "templateCode 由 print manifest stem 全等反查")
    assertEquals(listOf("templates", "schema", "render"), print.calls, "三步链顺序钉死")
    val fields = print.renderedFields!!
    assertEquals(
        print.schemaKeys.toSet(),
        fields.keys,
        "render 载荷 = schema 键全集覆盖（不多不少）",
    )
    assertEquals("YP-s-1", fields["ypbh"], "flat 投影进 render 载荷")
    assertEquals("", fields["schema_only_key"], "flat 缺键落空串")
    assertEquals(1, vm.samples.value.size, "samples StateFlow 供 T6 ext 补录门")
  }

  @Test
  @Fn(["M03.F09.I03"])
  fun `fetch failure fails fast`() {
    val print = FakePrintApi()
    val vm =
        ReportPdfPreviewViewModel(
            receiptLoad = { _ -> receipt("RN-101") },
            samplesLoad = { _ -> throw RuntimeException("网络断了") },
            recordsLoad = { _ -> emptyList() },
            reportNamesLoad = { baseNames },
            linksLoad = { emptyList() },
            seedLoad = { Pair(emptyList(), emptyList()) },
            printApi = { print },
            manifestsLoad = { baseManifests },
        )

    runBlocking { vm.load("r-9") }

    val err = vm.state.value as ReportPdfPreviewViewModel.PdfState.Error
    assertEquals("网络断了", err.message, "缝异常 message 原样上浮")
    assertTrue(print.calls.isEmpty(), "fail-fast：数据缝挂了 print 链一步都不许走")
    assertTrue(vm.samples.value.isEmpty(), "失败清样品态，不留半写")
  }

  @Test
  @Fn(["M03.F09.I03"])
  fun `no template path errors`() {
    val print = FakePrintApi()
    val vm = buildVm(print, names = emptyList())

    runBlocking { vm.load("r-9") }

    val err = vm.state.value as ReportPdfPreviewViewModel.PdfState.Error
    assertEquals("当前报告类别（RN-101）暂无报告模板", err.message)
    assertTrue(print.calls.isEmpty())
  }

  @Test
  @Fn(["M03.F09.I03"])
  fun `blank template path falls into no template branch`() {
    val print = FakePrintApi()
    // T3 deferred minor：templatePathFor 对过滤晚到的行可能返回空串 → 同「暂无报告模板」分支
    val vm = buildVm(print, names = listOf(ReportNameRow("RN-101", "水泥检测报告", "")))

    runBlocking { vm.load("r-9") }

    val err = vm.state.value as ReportPdfPreviewViewModel.PdfState.Error
    assertEquals("当前报告类别（RN-101）暂无报告模板", err.message)
    assertTrue(print.calls.isEmpty())
  }

  @Test
  @Fn(["M03.F09.I03"])
  fun `manifest miss errors`() {
    val print = FakePrintApi()
    val vm = buildVm(print, names = listOf(ReportNameRow("RN-101", "水泥检测报告", "999_未登记模板.docx")))

    runBlocking { vm.load("r-9") }

    val err = vm.state.value as ReportPdfPreviewViewModel.PdfState.Error
    assertEquals("模板未登记", err.message)
    assertTrue(print.calls.isEmpty())
  }

  @Test
  @Fn(["M03.F09.I03"])
  fun `print unreachable surfaces`() {
    val print = FakePrintApi(templatesError = PrintServiceUnreachable())
    val vm = buildVm(print)

    runBlocking { vm.load("r-9") }

    val err = vm.state.value as ReportPdfPreviewViewModel.PdfState.Error
    assertEquals("打印服务不可达", err.message, "PrintServiceUnreachable message 原样上浮")
  }

  @Test
  @Fn(["M03.F09.I03"])
  fun `print semantic error surfaces`() {
    val print = FakePrintApi(renderError = PrintError("字段对账失败"))
    val vm = buildVm(print)

    runBlocking { vm.load("r-9") }

    val err = vm.state.value as ReportPdfPreviewViewModel.PdfState.Error
    assertEquals("字段对账失败", err.message, "PrintError message 原样上浮")
  }

  @Test
  @Fn(["M03.F09.I03"])
  fun `composed sample name prefers ext then built-in fields`() {
    // ext 补录值优先（历史数据迁移期），再回退内建 model/grade/brand；空段滤除后 " " 连接
    val samplesInput =
        listOf(
            sample(
                "s-1",
                model = "P.O 42.5",
                grade = "",
                brand = "金隅",
                ext = mapOf("sampleGrade" to "Ⅱ类"),
            ),
            sample("s-2", model = "M1", grade = "G1", brand = "B1"),
        )
    val composed = applyComposedSampleName(samplesInput)
    assertEquals("P.O 42.5 Ⅱ类 金隅", composed[0].sampleName, "ext.sampleGrade 优先于内建 grade")
    assertNull(composed[1].sampleName, "首样品外不动（合成只作用首样品）")
    assertSame(samplesInput[1], composed[1], "尾样品元素原样透传")
  }

  @Test
  @Fn(["M03.F09.I03"])
  fun `composed sample name keeps original when nothing to compose`() {
    val original = listOf(sample("s-1"))
    val out = applyComposedSampleName(original)
    assertEquals(original, out, "三段全空 → 原列表原样返回（不落空串覆盖 sampleName）")
  }

  @Test
  @Fn(["M03.F09.I03"])
  fun `extFieldsFor returns defs for category only`() {
    val defs = listOf(ExtFieldDef(key = "age", label = "龄期", type = ExtFieldDefType.text))
    ReportTemplate.init(
        listOf(
            ReportNameRow("RN-101", null, null, defs),
            ReportNameRow("RN-999", null, null),
        ),
        emptyList(),
    )
    assertEquals(defs, ReportTemplate.extFieldsFor("RN-101"))
    assertTrue(ReportTemplate.extFieldsFor("RN-999").isEmpty(), "无 extFields → 空数组")
    assertTrue(ReportTemplate.extFieldsFor("RN-404").isEmpty(), "未知类别 → 空数组")
  }
}
