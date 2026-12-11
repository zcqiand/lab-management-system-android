package io.xr.harness.core

import io.xr.harness.Fn
import io.xr.lab.shared.models.FlowStatus
import io.xr.lab.shared.models.Sample
import io.xr.lab.shared.models.SampleReceipt
import io.xr.lab.shared.models.TestRecord
import java.io.File
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/**
 * reportTemplateData 装配/投影移植测试（报告 PDF 预览 T3，react canonical
 * src/features/data-entry/reportTemplateData.ts 位级同构）：期望值全部为 2026-12-11 正典实跑 dump 钉数（react
 * _work/report-template-fixtures.test.ts + mv.test.ts 同数据）。
 */
class ReportTemplateTest {
  // 测试 JVM 工作目录钉 rootDir（build.gradle.kts workingDir=rootDir），路径带 app/ 前缀
  private val manifestDir = File("app/src/main/assets/templates")

  private val receipt =
      SampleReceipt(
          id = "r-1",
          tenantId = "t-1",
          contractId = "c-1",
          commissionCode = "WT-2026-001",
          commissionDate = "2026-12-01",
          categoryCode = "RN-105-1",
          receivedBy = "alice",
          sampleSource = "施工现场",
          testCategory = "常规检测",
          flowStatus = FlowStatus.review,
          flowHistory = emptyList(),
          createdAt = "2026-12-01T00:00:00Z",
          updatedAt = "2026-12-01T00:00:00Z",
          clientUnit = "建设单位A",
          projectName = "某工程",
          reportCode = "BG-2026-001",
      )

  private val sample =
      Sample(
          id = "s-1",
          tenantId = "t-1",
          receiptId = "r-1",
          sampleCode = "YP-001",
          ext = emptyMap(),
          createdAt = "",
          updatedAt = "",
          sampleName = "混凝土试块",
          model = "C30",
      )

  private val record =
      TestRecord(
          id = "tr-1",
          tenantId = "t-1",
          sampleId = "s-1",
          parameterCode = "IP-0055",
          requirement = "",
          result = """{"loads":[100,120,110],"strengths":[35.2,36.8,34.1],"representative":35.2}""",
          ext = emptyMap(),
          createdAt = "",
          updatedAt = "",
      )

  @BeforeEach
  fun setUp() {
    ReportTemplateSeed.init(
        parameters =
            listOf(
                TemplateParameter("IP-0055", "混凝土抗压强度"),
                TemplateParameter("IP-0001", "细度"),
                TemplateParameter("IP-0002", "抗压强度"),
            ),
        techReqs =
            listOf(
                TechReq("IP-0002", "number", minValue = 32.5, maxValue = 50.0, comparison = "≥"),
                TechReq("IP-0001", "number", maxValue = 10.0, comparison = "≤"),
                TechReq(
                    "IP-0055",
                    "number",
                    grade = "1区",
                    sieve = "4.75mm",
                    minValue = 0.0,
                    maxValue = 10.0,
                ),
            ),
    )
    ReportTemplate.init(
        reportNames =
            listOf(
                ReportNameRow(
                    "RN-105-1",
                    "混凝土抗压强度检测报告",
                    "105_混凝土抗压强度检测报告.docx",
                ),
                ReportNameRow("RN-101", "水泥检测报告", "101_水泥检测报告.docx"),
            ),
        links =
            listOf(
                RnParamLink("RN-101", "IP-0001"),
                RnParamLink("RN-101", "IP-0002"),
            ),
    )
  }

  @Test
  @Fn(["M03.F09.I03"])
  fun `concrete specimen row pins`() {
    val d =
        ReportTemplate.assembleConcreteReport(
            TemplateAssembleInput(receipt, listOf(sample), listOf(record))
        )
    // 正典钉串逐字：值 + 14 个全角空格 + 1 半角空格（= "建设单位A　　　　　　　　　　　　　　 "）
    assertEquals("建设单位A" + "　".repeat(14) + " ", d.common.wtdw)
    assertEquals("YP-001", d.rows[0].ybbh)
    assertEquals("C30", d.rows[0].sjdj)
    assertEquals("35.2", d.rows[0].kyqd0)
    assertEquals("36.8", d.rows[0].kyqd1)
    assertEquals("34.1", d.rows[0].kyqd2)
    assertEquals("35.2\n36.8\n34.1", d.rows[0].kyqd)
    assertEquals("35.2", d.rows[0].dbz)
    assertEquals(15, d.rows.size)
  }

  @Test
  @Fn(["M03.F09.I03"])
  fun `non-json result falls back to raw string`() {
    val rawRecord = record.copy(result = "原始文本结果")
    val d =
        ReportTemplate.assembleConcreteReport(
            TemplateAssembleInput(receipt, listOf(sample), listOf(rawRecord))
        )
    assertEquals("原始文本结果", d.rows[0].kyqd0)
    assertEquals("原始文本结果", d.rows[0].dbz)
  }

  @Test
  @Fn(["M03.F09.I03"])
  fun `resolveTemplateCode pins`() {
    assertEquals(
        "105",
        ReportTemplate.resolveTemplateCode(
            "105_混凝土抗压强度检测报告.docx",
            listOf(PrintTemplateItem("105", "105_混凝土抗压强度检测报告.pdf")),
        ),
    )
    assertEquals(
        null,
        ReportTemplate.resolveTemplateCode(
            "999_无此模板.docx",
            listOf(PrintTemplateItem("105", "105_混凝土抗压强度检测报告.pdf")),
        ),
    )
  }

  @Test
  @Fn(["M03.F09.I03"])
  fun `flatten pins strip and dash and multi-sample`() {
    // 手构 mini manifest（react _work/mv.test.ts 同数据）：mock:/ext:/sample:N: 三源
    val mini =
        GridManifest(
            mode = "grid",
            cells =
                listOf(
                    GridManifestCell(0, 0, 0, "t_mock", "mock:k1"),
                    GridManifestCell(0, 0, 1, "t_ext", "ext:nope"),
                    GridManifestCell(0, 0, 2, "t_s2", "sample:1:sampleCode"),
                ),
        )
    val samples =
        listOf(
            sample.copy(id = "s0", sampleCode = "YP-0"),
            sample.copy(id = "s1", sampleCode = "YP-1"),
        )
    val structured =
        ReportTemplate.assembleReport(
            TemplateAssembleInput(receipt.copy(categoryCode = "RN-101"), samples, emptyList())
        )
    val flat =
        ReportTemplate.flattenForDocx(
            "RN-101",
            "101_水泥检测报告",
            structured,
            samples,
            emptyList(),
            mapOf("101_水泥检测报告" to mini),
        )
    assertEquals("43.6", flat["t_mock"])
    assertEquals("—", flat["t_ext"])
    assertEquals("YP-1", flat["t_s2"])

    // 101 真 manifest 全量投影：common 尾部 padLine 填充被 strip、样品摘要三键钉值
    val m101 = GridManifestStore.parse(File(manifestDir, "101_水泥检测报告.inject.json").readText())
    val flat101 =
        ReportTemplate.flattenForDocx(
            "RN-101",
            "101_水泥检测报告",
            ReportTemplate.assembleReport(
                TemplateAssembleInput(
                    receipt.copy(categoryCode = "RN-101"),
                    listOf(sample),
                    emptyList(),
                )
            ),
            listOf(sample),
            emptyList(),
            mapOf("101_水泥检测报告" to m101),
        )
    assertEquals("建设单位A", flat101["wtdw"])
    assertEquals("YP-001", flat101["ypbh"])
    assertEquals("混凝土试块", flat101["ypmc"])
  }

  @Test
  @Fn(["M03.F09.I03"])
  fun `parameter axis pins`() {
    val rec2 =
        record.copy(
            id = "tr-2",
            parameterCode = "IP-0002",
            result = """{"mean": 42.5}""",
        )
    val a =
        ReportTemplate.assembleReport(
            TemplateAssembleInput(
                receipt.copy(categoryCode = "RN-101"),
                listOf(sample),
                listOf(rec2),
            )
        )
    assertEquals(2, a.items.size)
    assertEquals("42.5", a.items[1].jcz) // pickResultDisplay 取 mean
    assertEquals("MPa", a.items[1].dw) // mockResult.dw
    assertEquals("细度", a.items[0].mc) // PARAM_NAME 反查
  }

  @Test
  @Fn(["M03.F09.I03"])
  fun `record path array renders js array join`() {
    // JS String([1,[2,null,3]]) === "1,2,,3"（元素 "," 连接，null→空段，嵌套数组递归）；对象→"[object Object]"
    val rec =
        record.copy(
            id = "tr-3",
            parameterCode = "IP-0555",
            result = """{"strengths":[35.2,36.8],"nested":{"arr":[1,[2,null,3]]}}""",
        )
    val manifest =
        GridManifest(
            mode = "grid",
            cells =
                listOf(
                    GridManifestCell(0, 0, 0, "t_arr", "record:IP-0555:strengths"),
                    GridManifestCell(0, 0, 1, "t_nested_arr", "record:IP-0555:nested.arr"),
                    GridManifestCell(0, 0, 2, "t_obj", "record:IP-0555:nested"),
                ),
        )
    val flat =
        ReportTemplate.flattenForDocx(
            "RN-105-1",
            "105_混凝土抗压强度检测报告",
            ReportTemplate.assembleReport(
                TemplateAssembleInput(receipt, listOf(sample), listOf(rec))
            ),
            listOf(sample),
            listOf(rec),
            mapOf("105_混凝土抗压强度检测报告" to manifest),
        )
    assertEquals("35.2,36.8", flat["t_arr"])
    assertEquals("1,2,,3", flat["t_nested_arr"])
    assertEquals("[object Object]", flat["t_obj"])
  }
}
