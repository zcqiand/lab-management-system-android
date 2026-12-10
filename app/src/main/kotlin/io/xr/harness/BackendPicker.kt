package io.xr.harness

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.xr.harness.core.KnownBackends

/** 后端选择段（登录页/配置页共用，正典 BackendSwitcher 下拉七项 + 当前高亮 ✓；同值禁点）。 */
@Composable
internal fun BackendPickerSection(
    selectedKey: String,
    isProd: Boolean,
    onPick: (String) -> Unit,
) {
  Text(text = "切换后端", style = MaterialTheme.typography.titleMedium)
  KnownBackends.ALL.forEach { b ->
    val isCurrent = b.key == selectedKey
    TextButton(onClick = { onPick(b.key) }, enabled = !isCurrent) {
      Text(
          text =
              buildString {
                append(b.label)
                append(" · ")
                append(b.baseUrl(isProd))
                if (isCurrent) {
                  append(" ✓")
                }
              },
      )
    }
  }
}

/** 登录页「切换后端」下拉（正典 BackendSwitcher 登录页挂载，plain 变体同位）：点开七项列表。 */
@Composable
internal fun BackendSwitcherSection(
    backendKey: String,
    isProd: Boolean,
    onSwitch: (String) -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  val active = KnownBackends.entryFor(backendKey)
  TextButton(onClick = { expanded = !expanded }) {
    Text(text = "切换后端：${active?.label ?: backendKey} ▾")
  }
  if (expanded) {
    BackendPickerSection(
        selectedKey = backendKey,
        isProd = isProd,
        onPick = {
          expanded = false
          onSwitch(it)
        },
    )
  }
}
