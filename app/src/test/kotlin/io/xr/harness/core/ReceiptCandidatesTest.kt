package io.xr.harness.core

import io.xr.lab.shared.models.InspectionParameter
import io.xr.lab.shared.models.InspectionParameterSourceType
import io.xr.lab.shared.models.InspectionStandard
import io.xr.lab.shared.models.InspectionStandardStatus
import io.xr.lab.shared.models.StandardParameterLink
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * 检测参数候选三态优先级纯函数测试（spec 2026-12-12「检测参数」行：选中标准并集 > 报告名称关联参数 > 全部）。 Review Focus 钉面：优先级错置（并集非空必须压过
 * reportLinked）。
 */
class ReceiptCandidatesTest {

  private fun std(code: String) =
      InspectionStandard(
          code = code,
          name = "标准$code",
          status = InspectionStandardStatus.active,
          sortOrder = 1,
          createdAt = "2026-12-12T00:00:00Z",
          updatedAt = "2026-12-12T00:00:00Z",
      )

  private fun param(code: String) =
      InspectionParameter(
          code = code,
          name = "参数$code",
          sourceType = InspectionParameterSourceType.official,
          sortOrder = 1,
          createdAt = "2026-12-12T00:00:00Z",
          updatedAt = "2026-12-12T00:00:00Z",
      )

  private fun link(stdCode: String, paramCode: String) =
      StandardParameterLink(inspectionStandardCode = stdCode, inspectionParameterCode = paramCode)

  private val all = listOf(std("GB-1"), std("GB-2"), std("GB-3"))
  private val params = listOf(param("P-1"), param("P-2"), param("P-3"))

  @Test
  fun `并集非空压过 reportLinked——只按选中标准并集过滤`() {
    val got =
        parameterCandidates(
            params,
            selectedUnion = setOf("P-1", "P-3"),
            reportLinked = setOf("P-2"),
        )
    assertEquals(listOf("P-1", "P-3"), got.map { it.code }, "selectedUnion 非空时 reportLinked 不得生效")
  }

  @Test
  fun `并集空走 reportLinked 过滤`() {
    val got = parameterCandidates(params, selectedUnion = emptySet(), reportLinked = setOf("P-2"))
    assertEquals(listOf("P-2"), got.map { it.code })
  }

  @Test
  fun `两者皆空返全部参数`() {
    val got = parameterCandidates(params, selectedUnion = emptySet(), reportLinked = emptySet())
    assertEquals(listOf("P-1", "P-2", "P-3"), got.map { it.code })
  }

  @Test
  fun `candidatesForRole 按 linked 集纯过滤——空集返空候选`() {
    assertEquals(
        listOf("GB-2"),
        candidatesForRole(all, linkedCodes = setOf("GB-2")).map { it.code },
    )
    // 空 link 集三路同形（未选报告名称 / success-but-empty / 拉取失败）→ 空候选 + 屏层提示
    // 「（该报告名称未关联标准）」（2026-12-12 裁定：退化全量仅属样品四码表，依据面=web 纯过滤）
    assertEquals(
        emptyList<String>(),
        candidatesForRole(all, linkedCodes = emptySet()).map { it.code },
    )
    // linked 集含字典外 code → 只出交集（纯函数只管过滤，来源面归屏层）
    assertEquals(
        listOf("GB-1"),
        candidatesForRole(all, linkedCodes = setOf("GB-1", "GB-X")).map { it.code },
    )
  }

  @Test
  fun `unionParamCodes 跨组去重并集`() {
    val groups =
        listOf(
            listOf(link("S-1", "P-1"), link("S-1", "P-2")),
            listOf(link("S-2", "P-2"), link("S-2", "P-3")),
            emptyList(),
        )
    assertEquals(setOf("P-1", "P-2", "P-3"), unionParamCodes(groups), "跨组同参数 code 去重")
  }
}
