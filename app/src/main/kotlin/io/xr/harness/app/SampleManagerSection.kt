package io.xr.harness.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.xr.harness.ui.SampleManagerViewModel
import io.xr.lab.shared.models.Sample
import kotlin.coroutines.cancellation.CancellationException

/** 报告类别副行解析用报告名称页大小（家族 200 同值，SampleExtWire 同款）。 */
private const val CATEGORY_LABEL_PAGE_SIZE = 200

/**
 * 样品管理分区（spec 2026-12-12「样品管理分区」，逐件镜像 nextjs SampleManagerModal 正典）： 标题「样品管理 — {commissionCode}」+
 * 报告类别副行 + 「新建样品」钮 + 样品卡片列表（空态「暂无样品，请新建」） + 卡片级删除确认。 编辑器弹窗（14 字段+扩展属性）在 SampleEditorSheet.kt（同
 * package 拆文件——detekt 文件级计数各算各）。 save/delete 失败（onResult=false）→ 分区级红条可视，禁静默 （2026-12-13 控制器裁定，T5
 * onDone→onResult(Boolean) 加宽随本件落地）。
 */
// @entry M03.F03.I01 — 样品管理分区：新建样品入口+样品卡片（编辑态挂接样单表单）
@Composable
fun SampleManagerSection(viewModel: SampleManagerViewModel) {
  val samples by viewModel.samples.collectAsState()
  LaunchedEffect(viewModel) { viewModel.reload() }
  var editorOpen by remember { mutableStateOf(false) }
  var editing by remember { mutableStateOf<Sample?>(null) }
  var actionError by remember { mutableStateOf<String?>(null) }

  actionError?.let {
    Text(
        text = it,
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall,
    )
  }
  SampleSectionList(
      viewModel = viewModel,
      samples = samples,
      onNew = {
        actionError = null
        editing = null
        editorOpen = true
      },
      onEdit = {
        actionError = null
        editing = it
        editorOpen = true
      },
      onDelete = { sample ->
        viewModel.delete(sample.id) { ok -> actionError = if (ok) null else "样品删除失败，请重试" }
      },
  )

  if (editorOpen) {
    SampleEditorSheet(
        viewModel = viewModel,
        editing = editing,
        onClose = { editorOpen = false },
        onFail = { actionError = "样品保存失败，请检查网络后重试" },
    )
  }
}

/** 分区列表段：标题「样品管理 — {commissionCode}」+ 报告类别副行 + 「新建样品」钮 + 卡片/空态。 */
@Composable
private fun SampleSectionList(
    viewModel: SampleManagerViewModel,
    samples: List<Sample>,
    onNew: () -> Unit,
    onEdit: (Sample) -> Unit,
    onDelete: (Sample) -> Unit,
) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Text(
        text = "样品管理 — ${viewModel.receipt.commissionCode}",
        style = MaterialTheme.typography.titleMedium,
    )
    Text(
        text = "报告类别：${rememberCategoryLabel(viewModel)}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Button(onClick = onNew, modifier = Modifier.padding(vertical = 8.dp)) { Text(text = "新建样品") }
    if (samples.isEmpty()) {
      Text(
          text = "暂无样品，请新建",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    samples.forEach { sample ->
      SampleCardRow(sample = sample, onEdit = { onEdit(sample) }, onDelete = { onDelete(sample) })
    }
  }
}

/**
 * 报告类别副行显示值（终审 Minor-3）：初值显 receipt.categoryCode（不闪空），后台按 code 解析报告名称 name （web 正典 `category?.name
 * ?? receipt.categoryCode` 同构）；拉取失败/解析不到保持 code 回退。
 */
@Composable
private fun rememberCategoryLabel(viewModel: SampleManagerViewModel): String {
  var label by remember { mutableStateOf(viewModel.receipt.categoryCode) }
  LaunchedEffect(viewModel) {
    runCatching {
          val resp =
              viewModel.apis.reportNames.reportNamesListReportNames(
                  page = 1,
                  pageSize = CATEGORY_LABEL_PAGE_SIZE,
                  keyword = null,
              )
          if (resp.success) {
            resp.body().items.firstOrNull { it.code == viewModel.receipt.categoryCode }?.name
          } else {
            null
          }
        }
        .fold(
            onSuccess = { name -> if (!name.isNullOrEmpty()) label = name },
            onFailure = { e ->
              if (e is CancellationException) throw e
              // 容错：解析失败保持显 code（web ?? 回退同构，禁静默不适用于纯展示回退）
            },
        )
  }
  return label
}

/**
 * 样品卡片行：sampleCode 主行 + sampleName/型号规格等级摘要副行（web 行摘要 join " / " 同构，缺失「—」）；
 * 点卡片开编辑弹窗，尾「删除」钮挂卡片级确认弹窗（删除确认文案 web ConfirmModal 同文）。
 */
@Composable
private fun SampleCardRow(sample: Sample, onEdit: () -> Unit, onDelete: () -> Unit) {
  var confirmDelete by remember { mutableStateOf(false) }
  Row(
      modifier = Modifier.fillMaxWidth().clickable(onClick = onEdit).padding(vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    val summary =
        listOf(sample.sampleName, sample.model, sample.specification, sample.grade, sample.brand)
            .filter { !it.isNullOrEmpty() }
            .joinToString(separator = " / ")
            .ifEmpty { "—" }
    Column(modifier = Modifier.weight(1f)) {
      Text(
          text = sample.sampleCode,
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = FontWeight.SemiBold,
      )
      Text(
          text = summary,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Spacer(modifier = Modifier.width(8.dp))
    TextButton(onClick = { confirmDelete = true }) {
      Text(text = "删除", color = MaterialTheme.colorScheme.error)
    }
  }
  if (confirmDelete) {
    AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(text = "删除确认") },
        text = { Text(text = "确定删除样品「${sample.sampleCode}」？其下检测记录将一并删除。") },
        confirmButton = {
          TextButton(
              onClick = {
                confirmDelete = false
                onDelete()
              },
          ) {
            Text(text = "确认")
          }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(text = "取消") } },
    )
  }
}
