package io.xr.harness.app

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * 四码表纯下拉选项构造测试（2026-12-13 用户终裁「web 正典纯下拉为准」——可输自由值形态退役， spec 2026-12-12「可输自由值兜底」条款随之翻转）：
 * - 首项恒为「——」清值哨兵（web DictSelect `<option value="">——</option>` 同语义，选中写空串）；
 * - 既有值不在选项集→追加显示不静默丢值（web `!known && value!==""` 同款，历史数据不丢显）；
 * - 既有值在选项集→不重复追加。
 */
class DictSelectItemsTest {

  @Test
  fun `空值——首项清值哨兵加全量选项`() {
    assertEquals(
        listOf("——", "P·O 42.5", "P·C 42.5"),
        dictSelectItems("", listOf("P·O 42.5", "P·C 42.5")),
    )
  }

  @Test
  fun `值在选项集——无追加不重复`() {
    assertEquals(
        listOf("——", "P·O 42.5", "P·C 42.5"),
        dictSelectItems("P·O 42.5", listOf("P·O 42.5", "P·C 42.5")),
    )
  }

  @Test
  fun `值不在选项集——追加显示历史值不静默丢值`() {
    assertEquals(
        listOf("——", "历史自由值-42.5", "P·O 42.5"),
        dictSelectItems("历史自由值-42.5", listOf("P·O 42.5")),
    )
  }

  @Test
  fun `选项空集且值非空——仍追加显示`() {
    assertEquals(listOf("——", "历史自由值-42.5"), dictSelectItems("历史自由值-42.5", emptyList()))
  }
}
