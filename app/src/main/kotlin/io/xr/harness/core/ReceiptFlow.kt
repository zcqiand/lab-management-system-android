package io.xr.harness.core

import io.xr.lab.shared.models.FlowStatus

/**
 * 接样单列表查询（swift ReceiptListQuery 同构）：分页 1-based，家族约定 page=1/pageSize=20。 filter 为三态粗过滤， flowStatus
 * 为精确阶段——后端语义随 swift 侧同款。
 */
data class ReceiptListQuery(
    val page: Int = ReceiptsPaging.DEFAULT_PAGE,
    val pageSize: Int = ReceiptsPaging.DEFAULT_PAGE_SIZE,
    val keyword: String? = null,
    val flowStatus: FlowStatus? = null,
    val filter: ReceiptFilter = ReceiptFilter.All,
)

/** 三态过滤（swift ReceiptFilter 同构）：all → 不传 filter。 */
enum class ReceiptFilter(val queryValue: String?) {
  All(null),
  NotYet("not_yet"),
  Submitted("submitted"),
}

/**
 * 三态过滤阶段标签组（队列批量动作批 T4 派单裁定）：queryValue 是唯一查询契约，文案按阶段映射—— 审核 全部/未审核/已审核、批准 全部/未批准 /已批准、分配
 * 全部/未分配/已分配；接样正典 全部/未提交/已提交 byte-identical 不随阶段漂移。
 */
data class ReceiptFilterLabels(val all: String, val notYet: String, val submitted: String)

/** 接样三态标签（swift ReceiptsFilterRow 正典，逐字保持）。 */
val RECEIPTING_FILTER_LABELS = ReceiptFilterLabels(all = "全部", notYet = "未提交", submitted = "已提交")

/** 审核队列三态标签（阶段语义，QueueFilterTest 钉死）。 */
val REVIEW_FILTER_LABELS = ReceiptFilterLabels(all = "全部", notYet = "未审核", submitted = "已审核")

/** 批准队列三态标签（阶段语义，QueueFilterTest 钉死）。 */
val APPROVAL_FILTER_LABELS = ReceiptFilterLabels(all = "全部", notYet = "未批准", submitted = "已批准")

/** 分配队列三态标签（阶段语义，QueueFilterTest 钉死）。 */
val ASSIGNMENT_FILTER_LABELS = ReceiptFilterLabels(all = "全部", notYet = "未分配", submitted = "已分配")

/** 三态过滤显示文案（✓ 选中标记由 UI 层拼接）。 */
fun receiptFilterLabel(filter: ReceiptFilter, labels: ReceiptFilterLabels): String =
    when (filter) {
      ReceiptFilter.All -> labels.all
      ReceiptFilter.NotYet -> labels.notYet
      ReceiptFilter.Submitted -> labels.submitted
    }

/** 分页钉值（家族约定，detekt MagicNumber 收口）。 */
object ReceiptsPaging {
  const val DEFAULT_PAGE = 1
  const val DEFAULT_PAGE_SIZE = 20
}

/** 流程阶段中文名（UI 展示字面，react src/lib/flow-labels.ts 正典镜像）：契约不携带展示标签， 值 → 中文文案纯映射（非平行类型，不重复定义结构）。 */
fun flowStageLabel(status: FlowStatus): String =
    when (status) {
      FlowStatus.receiving -> "接样中"
      FlowStatus.task_assignment -> "分配中"
      FlowStatus.data_entry -> "录入中"
      FlowStatus.review -> "审核中"
      FlowStatus.approval -> "批准中"
      FlowStatus.issuance -> "发放中"
      FlowStatus.archived -> "归档中"
      FlowStatus.completed -> "已归档"
    }

/** 接样环节判定（react ReceiptsList rowActions 正典同位）：仅 receiving 行可提交/编辑/勾选。 */
fun isReceivingStage(status: FlowStatus): Boolean = status == FlowStatus.receiving
