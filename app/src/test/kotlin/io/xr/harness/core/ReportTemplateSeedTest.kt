package io.xr.harness.core

import io.xr.harness.Fn
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/**
 * ReportTemplateSeed 单测（react canonical src/features/data-entry/reportTemplateSeed.ts 同构移植， 报告 PDF
 * 预览 T2）：期望值全部为 2026-12-11 正典实跑 dump 钉数——同一份数据在 web 与 android 必须产出位级一致的 mock 结果/技术要求文案（哈希 UInt 环绕 +
 * JS number→string 插值同形）。
 */
class ReportTemplateSeedTest {

  @BeforeEach
  fun setUp() {
    ReportTemplateSeed.init(
        parameters =
            listOf(
                TemplateParameter("IP-0055", "混凝土抗压强度"),
                TemplateParameter("IP-0002", "抗压强度"),
                TemplateParameter("IP-0001", "细度"),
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
  }

  @Test
  @Fn(["M03.F09.I03"])
  fun `unit rules pin`() {
    assertEquals("MPa", ReportTemplateSeed.inferUnit("混凝土抗压强度"))
    assertEquals("", ReportTemplateSeed.inferUnit("细度"))
    assertEquals("%", ReportTemplateSeed.inferUnit("含泥量"))
  }

  @Test
  @Fn(["M03.F09.I03"])
  fun `mockResult pins dump values`() {
    assertEquals(MockResult("39.8", "MPa", "合格"), ReportTemplateSeed.mockResult("IP-0055"))
    assertEquals(MockResult("40.1", "MPa", "合格"), ReportTemplateSeed.mockResult("IP-0002"))
    assertEquals(MockResult("7.85", "", "合格"), ReportTemplateSeed.mockResult("IP-0001"))
    assertEquals(MockResult("—", "", "合格"), ReportTemplateSeed.mockResult("IP-NOPE"))
  }

  @Test
  @Fn(["M03.F09.I03"])
  fun `requirement pins`() {
    assertEquals("≥ 32.5", ReportTemplateSeed.requirementFor("IP-0002").jz)
    assertEquals("符合相应标准要求", ReportTemplateSeed.requirementFor("IP-XXXX").jz)
    assertEquals(listOf("", "", ""), ReportTemplateSeed.requirementsByGrade("IP-0002"))
    assertEquals("0~10", ReportTemplateSeed.requirementByZoneAndSieve("IP-0055", "1区", "4.75mm"))
    assertEquals(null, ReportTemplateSeed.requirementByZoneAndSieve("IP-0055", "2区", "4.75mm"))
  }
}
