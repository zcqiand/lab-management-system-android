package io.xr.harness

import io.xr.harness.core.APPROVAL_FILTER_LABELS
import io.xr.harness.core.ASSIGNMENT_FILTER_LABELS
import io.xr.harness.core.RECEIPTING_FILTER_LABELS
import io.xr.harness.core.REVIEW_FILTER_LABELS
import io.xr.harness.core.ReceiptFilter
import io.xr.harness.core.ReceiptFilterLabels
import io.xr.harness.core.receiptFilterLabel
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/**
 * 队列三态过滤标签单测（队列批量动作批 T4，swift ReceiptFilter 同构）： 派单裁定=标签按阶段映射（审核 全部/未审核/已审核、批准 全部/未批准/已 批准、分配
 * 全部/未分配/已分配）， 接样正典 全部/未提交/已提交 byte-identical 不随阶段漂移； queryValue 契约钉死禁改（后端 nextjs 路由语义
 * not_yet/submitted 相对本阶段 flowStatus）。
 */
class QueueFilterTest {

  @Test
  @Fn(["M03.F02.I04"])
  fun `assignment filter labels follow stage semantics`() {
    assertEquals("全部", ASSIGNMENT_FILTER_LABELS.all)
    assertEquals("未分配", ASSIGNMENT_FILTER_LABELS.notYet)
    assertEquals("已分配", ASSIGNMENT_FILTER_LABELS.submitted)
  }

  @Test
  @Fn(["M03.F05.I04"])
  fun `review filter labels follow stage semantics`() {
    assertEquals("全部", REVIEW_FILTER_LABELS.all)
    assertEquals("未审核", REVIEW_FILTER_LABELS.notYet)
    assertEquals("已审核", REVIEW_FILTER_LABELS.submitted)
  }

  @Test
  @Fn(["M03.F06.I04"])
  fun `approval filter labels follow stage semantics`() {
    assertEquals("全部", APPROVAL_FILTER_LABELS.all)
    assertEquals("未批准", APPROVAL_FILTER_LABELS.notYet)
    assertEquals("已批准", APPROVAL_FILTER_LABELS.submitted)
  }

  /** 接样正典标签逐字钉死（派单裁定：阶段通用文案不得回写接样屏）。 */
  @Test
  @Fn(["M03.F02.I04", "M03.F05.I04", "M03.F06.I04"])
  fun `receiving labels stay canonical byte-identical`() {
    assertEquals(
        ReceiptFilterLabels(all = "全部", notYet = "未提交", submitted = "已提交"),
        RECEIPTING_FILTER_LABELS,
    )
    assertEquals(
        "未提交",
        receiptFilterLabel(filter = ReceiptFilter.NotYet, labels = RECEIPTING_FILTER_LABELS),
    )
    assertEquals(
        "已提交",
        receiptFilterLabel(filter = ReceiptFilter.Submitted, labels = RECEIPTING_FILTER_LABELS),
    )
  }

  /** queryValue 契约不变（禁改）：All→null / NotYet→not_yet / Submitted→submitted。 */
  @Test
  @Fn(["M03.F02.I04", "M03.F05.I04", "M03.F06.I04"])
  fun `filter queryValue contract is invariant`() {
    assertNull(ReceiptFilter.All.queryValue)
    assertEquals("not_yet", ReceiptFilter.NotYet.queryValue)
    assertEquals("submitted", ReceiptFilter.Submitted.queryValue)
  }
}
