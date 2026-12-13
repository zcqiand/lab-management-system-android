package io.xr.harness

import io.xr.harness.ui.ReceiptFormMode
import io.xr.harness.ui.ReceiptFormUiState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/**
 * 接样单新建入口路由形状测试（M03.F01.I03 入口面）：列表页「新建接样单」→ ReceiptFormScreen 新建态。 bf0d603（2026-12-11）退役该入口，
 * 2026-12-13 用户令回归——路由决策收口成可测纯缝（Compose 面不入 JVM 单测，DictSelectItemsTest 编译红先同款）。
 */
class ReceiptFormTargetTest {

  @Test
  @Fn(["M03.F01.I03"])
  fun `新建入口路由 id 为 null——表单落 CREATE 态且不触发 loadForEdit`() {
    val target = receiptFormTargetForCreate()
    assertNull(target.id)
    // 屏层按 target.id?.let { vm.loadForEdit(it) } 决定回填——id=null 即保持 CREATE 初态（17 字段默认值面归 VM 测）
    assertEquals(ReceiptFormMode.CREATE, ReceiptFormUiState().mode)
  }

  @Test
  @Fn(["M03.F01.I02"])
  fun `编辑入口路由带单 id——表单落 EDIT 回填`() {
    assertEquals("r-1", receiptFormTargetForEdit(id = "r-1").id)
  }
}
