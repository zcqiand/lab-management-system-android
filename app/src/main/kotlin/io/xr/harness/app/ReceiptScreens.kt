package io.xr.harness.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.xr.harness.ReceiptFormTarget
import io.xr.harness.ReportPreviewScreen
import io.xr.harness.core.SessionStore
import io.xr.harness.core.TokenHolder
import io.xr.harness.core.flowStageLabel
import io.xr.harness.ui.ReceiptDeleteViewModel
import io.xr.harness.ui.ReceiptDetailViewModel
import io.xr.lab.shared.models.FlowHistoryEntry
import io.xr.lab.shared.models.ReceiptResult
import io.xr.lab.shared.models.SampleReceipt
import kotlinx.coroutines.launch

/**
 * 接样单详情/表单屏（swift ReceiptDetailView 同构，M03.F01.I02/I06）。 旧 5 字段表单件（fieldsFrom/formLabels/
 * ReceiptFormFields 依赖面）已随 ReceiptFormViewModel 重写退役；全字段单屏分区表单本体归 Task 4 重写。
 */

/**
 * 表单屏占位（Task 3 只保编译）：签名与路由面不动（ReceiptsScreen 照常路由），屏本体由 Task 4 全字段单屏分区重写替换。
 * UnusedParameter=占位期临时豁免（onSaved/store/tokens 由 Task 4 屏本体消费），随占位件一并退役。
 */
@Composable
@Suppress("UnusedParameter")
internal fun ReceiptFormScreen(
    target: ReceiptFormTarget,
    onSaved: () -> Unit,
    onCancel: () -> Unit,
    store: SessionStore,
    tokens: TokenHolder,
) {
  Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
    Text(
        text = if (target.id == null) "新建接样单" else "编辑接样单",
        style = MaterialTheme.typography.headlineMedium,
    )
    Spacer(modifier = Modifier.height(8.dp))
    Button(onClick = onCancel) { Text(text = "取消") }
  }
}

/** 详情（swift ReceiptDetailView 同构）：字段段 + 流程历史（at 倒序）+ 编辑/删除。 */
// @entry M03.F09.I01 — 接样单详情页（接样信息全字段）
@Composable
internal fun ReceiptDetailScreen(
    id: String,
    onBack: () -> Unit,
    onEdit: (SampleReceipt) -> Unit,
    store: SessionStore,
    tokens: TokenHolder,
) {
  val scope = rememberCoroutineScope()
  val vm = remember { ReceiptDetailViewModel(fetch = receiptsDetailSeam(store, tokens)) }
  val delVm = remember { ReceiptDeleteViewModel(deleteSeam = receiptsDeleteSeam(store, tokens)) }
  val receipt by vm.receipt.collectAsState()
  val history by vm.history.collectAsState()
  val error by vm.error.collectAsState()
  val delBusy by delVm.isDeleting.collectAsState()
  val delError by delVm.error.collectAsState()
  var showPreview by remember { mutableStateOf(false) }

  LaunchedEffect(id) { vm.load(id) }

  // REQ-2026-007 I03：数据面报告预览（swift sheet 同位，全屏路由家族形态）。
  if (showPreview) {
    ReportPreviewScreen(
        receiptId = id,
        categoryCode = receipt?.categoryCode.orEmpty(),
        onClose = { showPreview = false },
        store = store,
        tokens = tokens,
    )
    return
  }

  Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Button(onClick = onBack, enabled = !delBusy) { Text(text = "返回") }
      Text(text = "接样单详情", style = MaterialTheme.typography.headlineMedium)
    }
    Spacer(modifier = Modifier.height(8.dp))
    error?.let {
      Text(text = it, color = MaterialTheme.colorScheme.error)
      Spacer(modifier = Modifier.height(8.dp))
    }
    receipt?.let { r -> ReceiptDetailFields(r) }
    Spacer(modifier = Modifier.height(8.dp))
    Button(onClick = { showPreview = true }, enabled = receipt != null) { Text(text = "报告预览") }
    Spacer(modifier = Modifier.height(8.dp))
    Text(text = "流程历史", style = MaterialTheme.typography.titleMedium)
    LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
      items(history, key = { "${it.at}-${it.operator}" }) { h -> HistoryRow(h) }
    }
    delError?.let {
      Text(text = it, color = MaterialTheme.colorScheme.error)
      Spacer(modifier = Modifier.height(8.dp))
    }
    DetailActionsRow(
        canEdit = receipt != null && !delBusy,
        deleting = delBusy,
        onEdit = { onEdit(receipt!!) },
        onDelete = {
          scope.launch {
            delVm.delete(id)
            if (delVm.error.value == null) {
              onBack()
            }
          }
        },
    )
  }
}

/** 详情底部动作行：编辑 + 删除（删除中禁点防连击）。 */
@Composable
private fun DetailActionsRow(
    canEdit: Boolean,
    deleting: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Button(onClick = onEdit, enabled = canEdit) { Text(text = "编辑") }
    Button(onClick = onDelete, enabled = !deleting) { Text(text = if (deleting) "删除中…" else "删除") }
  }
}

/** 字段段（swift ReceiptDetailView 接样信息全字段同构，REQ-2026-007 I01：缺席字段显示 —）。 */
@Composable
private fun ReceiptDetailFields(r: SampleReceipt) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Text(text = "接样信息", style = MaterialTheme.typography.titleMedium)
    Spacer(modifier = Modifier.height(4.dp))
    DetailRow("委托编号", r.commissionCode)
    DetailRow("委托日期", r.commissionDate)
    DetailRow("工程名称", r.projectName)
    DetailRow("委托单位", r.clientUnit)
    DetailRow("建设单位", r.buildingUnit)
    DetailRow("监理单位", r.supervisorUnit)
    DetailRow("施工单位", r.constructionUnit)
    DetailRow("见证单位", r.witnessUnit)
    DetailRow("见证人", r.witness)
    DetailRow("送检人", r.inspector)
    DetailRow("取样地点", r.samplingLocation)
    DetailRow("报告类别", r.categoryCode)
    DetailRow("样品来源", r.sampleSource)
    DetailRow("检测性质", r.testCategory)
    DetailRow("合同 ID", r.contractId)
    DetailRow("当前环节", flowStageLabel(status = r.flowStatus))
    DetailRow("检测结果", resultLabel(r.result))
    DetailRow("检测负责人", r.assigneeName)
    DetailRow("计划检测日期", r.plannedTestDate)
    DetailRow("报告编号", r.reportCode)
    DetailRow("报告日期", r.reportDate)
  }
}

/** 检测结果标签（swift ReceiptResult.label 同构；缺席不兜业务值显示 —）。 */
private fun resultLabel(result: ReceiptResult?): String =
    when (result) {
      ReceiptResult.pass -> "合格"
      ReceiptResult.fail -> "不合格"
      ReceiptResult.`_`,
      null -> "—"
    }

/** 详情行（左标题右值，可空值缺席显示 —，REQ-2026-007 AC-2）。 */
@Composable
private fun DetailRow(title: String, value: String?) {
  Row(modifier = Modifier.fillMaxWidth()) {
    Text(
        text = title,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.weight(1f),
    )
    Text(text = value ?: "—", style = MaterialTheme.typography.bodySmall)
  }
}

@Composable
private fun HistoryRow(h: FlowHistoryEntry) {
  Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
    Text(text = "${h.at} · ${h.operator}", style = MaterialTheme.typography.bodySmall)
    Text(
        text = "${h.from.value} → ${h.to.value}" + (h.reason?.let { "（$it）" } ?: ""),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
