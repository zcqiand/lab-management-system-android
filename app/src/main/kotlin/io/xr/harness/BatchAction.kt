package io.xr.harness

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.xr.lab.shared.models.FlowAction

/** 批量动作按钮描述（队列批量动作批 T2）：needsReason=true 的按钮点先弹一次原因 dialog，确认理由一次套用全量选区。 */
internal data class BatchAction(val action: FlowAction, val label: String, val needsReason: Boolean)

/**
 * 批量原因弹窗（ActConfirmDialog 形状复用，队列批量动作批 T2）：动作/单数展示 + 理由输入，确认后一次 perform 全量选区 （dialog
 * 收口即清挂起态），执行中忙态防重入。
 */
@Composable
internal fun BatchActReasonDialog(
    act: BatchAction,
    selectedCount: Int,
    busy: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
  var reason by remember { mutableStateOf("") }
  AlertDialog(
      onDismissRequest = { if (!busy) onDismiss() },
      title = { Text(text = "确认${act.label}") },
      text = {
        Column {
          Text(text = "动作：${act.label}")
          Text(text = "单数：$selectedCount")
          OutlinedTextField(
              value = reason,
              onValueChange = { reason = it },
              label = { Text(text = "退回理由") },
              enabled = !busy,
              modifier = Modifier.fillMaxWidth(),
          )
          if (busy) {
            Text(text = "执行中…", style = MaterialTheme.typography.bodySmall)
          }
        }
      },
      confirmButton = {
        Button(onClick = { onConfirm(reason.trim()) }, enabled = !busy) { Text(text = "确认") }
      },
      dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(text = "取消") } },
  )
}
