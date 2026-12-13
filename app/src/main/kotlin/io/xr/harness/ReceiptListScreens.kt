package io.xr.harness

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.xr.harness.app.receiptsActSeam
import io.xr.harness.app.receiptsListSeam
import io.xr.harness.core.RECEIPTING_FILTER_LABELS
import io.xr.harness.core.ReceiptFilter
import io.xr.harness.core.ReceiptFilterLabels
import io.xr.harness.core.SessionStore
import io.xr.harness.core.TokenHolder
import io.xr.harness.core.dateOnly
import io.xr.harness.core.flowStageLabel
import io.xr.harness.core.isReceivingStage
import io.xr.harness.core.receiptFilterLabel
import io.xr.harness.ui.ReceiptsViewModel
import io.xr.harness.ui.ReceivingFlowViewModel
import io.xr.lab.shared.models.FlowAction
import io.xr.lab.shared.models.SampleReceipt
import kotlinx.coroutines.launch

/**
 * 接样单列表屏全家（swift ReceiptListView 同构，M03.F01.I01/I04）：三态过滤 + 关键字 + 分页 + 行进详情 + 新建 + 多选提交。 act 提交走
 * ReceivingFlowViewModel（选区/身份守卫，M03.F01.I08），逐单结果 apply 回填阶段，业务失败按单红字呈现。
 */
@Composable
internal fun ReceiptsListScreen(
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onCreate: () -> Unit,
    store: SessionStore,
    tokens: TokenHolder,
) {
  val scope = rememberCoroutineScope()
  val vm = remember {
    ReceiptsViewModel(ReceiptsViewModel.Seams(list = receiptsListSeam(store, tokens)))
  }
  // operator = 真会话身份（REQ-2026-004 同源）；缺席为空串，act 时被 VM 守卫拦下
  val flowVm = remember {
    ReceivingFlowViewModel(
        operatorName = store.username.orEmpty(),
        act = receiptsActSeam(store, tokens, store.username.orEmpty()),
    )
  }
  val items by vm.items.collectAsState()
  val isLoading by vm.isLoading.collectAsState()
  val error by vm.error.collectAsState()
  val hasMore by vm.hasMore.collectAsState()
  var keyword by remember { mutableStateOf("") }
  var filter by remember { mutableStateOf(ReceiptFilter.All) }
  val selected = remember { mutableStateListOf<String>() }

  LaunchedEffect(Unit) { vm.load(filter, keyword) }

  Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
    ReceiptsListHeader(onBack, onCreate, isLoading)
    ReceiptsFilterRow(
        selected = filter,
        isLoading = isLoading,
        labels = RECEIPTING_FILTER_LABELS,
        onSelect = { f ->
          filter = f
          scope.launch { vm.load(f, keyword) }
        },
    )
    ReceiptsSearchRow(
        keyword = keyword,
        isLoading = isLoading,
        onKeywordChange = { keyword = it },
        onSearch = { scope.launch { vm.load(filter, keyword) } },
    )
    error?.let {
      Spacer(modifier = Modifier.height(8.dp))
      Text(text = it, color = MaterialTheme.colorScheme.error)
    }
    Spacer(modifier = Modifier.height(8.dp))
    // 队列批量动作批 T2：按钮组参数化；接样保持原行为，仅「提交所选」→「提交」改名（busy「提交中…」不动）
    ReceiptsActSection(
        flowVm = flowVm,
        listVm = vm,
        selected = selected,
        actions =
            listOf(BatchAction(action = FlowAction.submit, label = "提交", needsReason = false)),
    )
    ReceiptsItemsList(items = items, selected = selected, onOpen = onOpen)
    ReceiptsLoadMoreButton(
        hasMore = hasMore,
        isLoading = isLoading,
        onLoadMore = { scope.launch { vm.loadNextPage() } },
    )
  }
}

/**
 * act 批量段（多选态在父级，回填走 listVm.apply；队列批量动作批 T2 按钮组参数化）：逐动作按钮渲染，needsReason 先弹原因 dialog 再 perform 一次全量
 * id，逐单业务失败拼接红字，不 throw 不吞。分配队列复用（M03.F02.I05 换 act 缝即用）。 按钮描述与原因弹窗=BatchAction.kt 同批分件。
 */
@Composable
internal fun ReceiptsActSection(
    flowVm: ReceivingFlowViewModel,
    listVm: ReceiptsViewModel,
    selected: SnapshotStateList<String>,
    actions: List<BatchAction>,
) {
  val scope = rememberCoroutineScope()
  var busy by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf<String?>(null) }
  // needsReason 按钮挂起的动作；dialog 确认/关闭即清（spec 风险注记）
  var reasonAction by remember { mutableStateOf<BatchAction?>(null) }

  val runAct: (FlowAction, String?, () -> Unit) -> Unit = { action, reason, onDone ->
    scope.launch {
      busy = true
      val result = runCatching { flowVm.perform(action, selected.toList(), reason) }
      busy = false
      onDone()
      result
          .onSuccess { results ->
            listVm.apply(results)
            selected.clear()
            error =
                results
                    .filterNot { it.ok }
                    .joinToString("；") { "${it.id}：${it.message ?: "操作失败"}" }
                    .ifEmpty { null }
          }
          .onFailure { f -> error = f.message ?: "操作失败" }
    }
  }

  ReceiptsActBar(
      error = error,
      selectedCount = selected.size,
      busy = busy,
      actions = actions,
      onAct = { act ->
        if (act.needsReason) {
          reasonAction = act
        } else {
          runAct(act.action, null) {}
        }
      },
  )
  reasonAction?.let { act ->
    BatchActReasonDialog(
        act = act,
        selectedCount = selected.size,
        busy = busy,
        onConfirm = { reason -> runAct(act.action, reason) { reasonAction = null } },
        onDismiss = { reasonAction = null },
    )
  }
}

/** act 操作行（队列批量动作批 T2 参数化）：错误红字，逐动作按钮，空选/忙时禁点。 */
@Composable
private fun ReceiptsActBar(
    error: String?,
    selectedCount: Int,
    busy: Boolean,
    actions: List<BatchAction>,
    onAct: (BatchAction) -> Unit,
) {
  error?.let {
    Text(text = it, color = MaterialTheme.colorScheme.error)
    Spacer(modifier = Modifier.height(4.dp))
  }
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
        text = "已选 $selectedCount 单",
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.weight(1f),
    )
    actions.forEach { act ->
      Button(onClick = { onAct(act) }, enabled = !busy && selectedCount > 0) {
        Text(text = if (busy) "${act.label}中…" else act.label)
      }
    }
  }
}

/** 列表体（ColumnScope 扩展取 weight）：行勾选 + 行进详情。 */
@Composable
private fun ColumnScope.ReceiptsItemsList(
    items: List<SampleReceipt>,
    selected: SnapshotStateList<String>,
    onOpen: (String) -> Unit,
) {
  LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
    items(items, key = { it.id }) { r ->
      ReceiptsRow(
          r = r,
          checked = r.id in selected,
          onToggle = {
            if (r.id in selected) {
              selected.remove(r.id)
            } else {
              selected.add(r.id)
            }
          },
          onOpen = onOpen,
      )
    }
  }
}

/** 列表头行：返回 / 标题 / 弹簧 / 新建（右对齐；bf0d603 退役入口 2026-12-13 用户令回归；web 正典新建语义，M03.F01.I03 入口面）。 */
@Composable
private fun ReceiptsListHeader(onBack: () -> Unit, onCreate: () -> Unit, isLoading: Boolean) {
  val entry = receiptCreateEntrySpec()
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Button(onClick = onBack, enabled = !isLoading) { Text(text = "返回") }
    Text(text = "接样单", style = MaterialTheme.typography.headlineMedium)
    Spacer(modifier = Modifier.weight(1f))
    if (entry.filled) {
      Button(onClick = onCreate, enabled = !isLoading) { Text(text = entry.label) }
    } else {
      TextButton(onClick = onCreate, enabled = !isLoading) { Text(text = entry.label) }
    }
  }
}

/** 加载更多行（整页才有更多；忙时禁点防连击）。 */
@Composable
internal fun ReceiptsLoadMoreButton(hasMore: Boolean, isLoading: Boolean, onLoadMore: () -> Unit) {
  if (hasMore) {
    TextButton(
        onClick = onLoadMore,
        enabled = !isLoading,
        modifier = Modifier.fillMaxWidth(),
    ) {
      Text(text = if (isLoading) "加载中…" else "加载更多")
    }
  }
}

/** 关键字搜索行。 */
@Composable
private fun ReceiptsSearchRow(
    keyword: String,
    isLoading: Boolean,
    onKeywordChange: (String) -> Unit,
    onSearch: () -> Unit,
) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    OutlinedTextField(
        value = keyword,
        onValueChange = onKeywordChange,
        label = { Text(text = "委托编号关键字") },
        modifier = Modifier.weight(1f),
        singleLine = true,
    )
    Button(onClick = onSearch, enabled = !isLoading) { Text(text = "搜索") }
  }
}

/**
 * 三态过滤行（swift 同款 + ✓ 当前项；队列批量动作批 T4 阶段标签参数化）：文案由 labels 决定， 接样传 RECEIPTING_FILTER_LABELS 保持正典逐字，
 * 审核/批准/分配各传阶段映射组。
 */
@Composable
internal fun ReceiptsFilterRow(
    selected: ReceiptFilter,
    isLoading: Boolean,
    labels: ReceiptFilterLabels,
    onSelect: (ReceiptFilter) -> Unit,
) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    ReceiptFilter.entries.forEach { f ->
      TextButton(onClick = { onSelect(f) }, enabled = !isLoading) {
        Text(
            text = receiptFilterLabel(filter = f, labels = labels) + if (selected == f) " ✓" else ""
        )
      }
    }
  }
}

/** 行次行元信息（三队列共用，队列批量动作批 T1）：工程 · 委托单位 · 送样人，缺席字段以 — 兜底呈现。 */
@Composable
internal fun ReceiptRowMetaLine(r: SampleReceipt) {
  Text(
      text = "工程 ${r.projectName ?: "—"} · ${r.clientUnit ?: "—"} · 送样 ${r.inspector ?: "—"}",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

/**
 * 列表行：勾选 + 委托编号 + 阶段 · 时间（勾选区切多选，其余整行点击进详情）。 仅 receiving 行 checkbox 可选，其余环节置灰禁选 （enabled=false
 * 灰态，2026-12-11 用户裁）；阶段显中文。
 */
@Composable
private fun ReceiptsRow(
    r: SampleReceipt,
    checked: Boolean,
    onToggle: () -> Unit,
    onOpen: (String) -> Unit,
) {
  val selectable = isReceivingStage(status = r.flowStatus)
  Row(
      modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable { onOpen(r.id) },
      verticalAlignment = Alignment.CenterVertically,
  ) {
    // 非 receiving 环节：checkbox 置灰禁选（enabled=false 自带 disabled 灰态，2026-12-11 用户裁）
    Checkbox(
        checked = checked,
        onCheckedChange = { if (selectable) onToggle() },
        enabled = selectable,
    )
    Column {
      Text(text = r.commissionCode, style = MaterialTheme.typography.bodyLarge)
      Text(
          text = "${flowStageLabel(status = r.flowStatus)} · ${dateOnly(iso = r.createdAt)}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      ReceiptRowMetaLine(r = r)
    }
  }
}
