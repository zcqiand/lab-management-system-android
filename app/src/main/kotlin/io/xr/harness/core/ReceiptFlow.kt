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
