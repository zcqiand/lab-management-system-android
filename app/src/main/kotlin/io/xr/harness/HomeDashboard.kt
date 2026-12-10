package io.xr.harness

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.xr.harness.core.SessionState
import io.xr.harness.core.TenantItem
import io.xr.harness.core.WhoamiUser
import io.xr.harness.ui.AuthPhase
import io.xr.harness.ui.AuthViewModel
import kotlinx.coroutines.launch

/** 工作台入口卡描述（2×2 网格数据面：IA 四入口路由键不变；icon=入口字字符图标）。 */
private data class HomeEntry(
    val routeKey: String,
    val title: String,
    val subtitle: String,
    val glyph: String,
)

/**
 * 首页·账户页（2026-12-11 仪表盘化 UI 批，swift AccountView 同构升级）： 顶栏（标题+后端只读徽标+退出）+ 用户资料卡（圆形头像/租户 chip/成员弱化区）+
 * 2×2 功能入口卡。 IA 四入口与租户切换功能不变。
 */
@Composable
internal fun AccountScreen(
    nav: ReadyNav,
    backendLabel: String,
    onOpen: (String) -> Unit,
    onLogout: () -> Unit,
) {
  val phase by nav.vm.phase.collectAsState()
  val tenants by nav.vm.tenants.collectAsState()
  val busy = phase is AuthPhase.Busy

  // 进页拉租户成员真值（swift .task listTenants 同位）；切租户成功后重拉跟随新 ✓
  LaunchedEffect(nav.ready.tenantId) { nav.vm.loadTenants() }

  Column(
      modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
  ) {
    HomeTopBar(backendLabel = backendLabel, busy = busy, onLogout = onLogout)
    Spacer(modifier = Modifier.height(16.dp))
    ProfileCard(vm = nav.vm, ready = nav.ready, user = nav.user, tenants = tenants, busy = busy)
    Spacer(modifier = Modifier.height(16.dp))
    Text(
        text = "工作台",
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = 4.dp),
    )
    Spacer(modifier = Modifier.height(8.dp))
    HomeEntryGrid(onOpen = onOpen)
    (phase as? AuthPhase.Failed)?.let { failed ->
      Spacer(modifier = Modifier.height(8.dp))
      Text(text = failed.message, color = MaterialTheme.colorScheme.error)
    }
  }
}

/** 首页顶栏：标题 + 当前后端只读徽标（KnownBackends 标签表）+ 右上退出登录。 */
@Composable
private fun HomeTopBar(backendLabel: String, busy: Boolean, onLogout: () -> Unit) {
  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.weight(1f)) {
      Text(text = "实验室管理", style = MaterialTheme.typography.headlineSmall)
      Spacer(modifier = Modifier.height(4.dp))
      Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(
            text = backendLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
        )
      }
    }
    TextButton(onClick = onLogout, enabled = !busy) {
      Text(text = "退出登录", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}

/** 用户资料卡：圆形头像（昵称/用户名首字符）+ 用户名 + 租户 chip + 租户成员弱化区。 */
@Composable
private fun ProfileCard(
    vm: AuthViewModel,
    ready: SessionState.Ready,
    user: WhoamiUser?,
    tenants: List<TenantItem>,
    busy: Boolean,
) {
  Card(modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        HomeAvatar(initial = avatarInitial(user = user, ready = ready))
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          // 主名一行（昵称优先、退回用户名）；小字副行仅在昵称与用户名不同时才显示（2026-12-11 验收反馈）
          val displayName = user?.displayName?.takeIf { it.isNotBlank() }
          Text(
              text = displayName ?: ready.username,
              style = MaterialTheme.typography.titleLarge,
          )
          if (displayName != null && displayName != ready.username) {
            Text(
                text = ready.username,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          ready.tenantId?.let { tenantId ->
            Spacer(modifier = Modifier.height(6.dp))
            TenantChip(name = currentTenantName(tenants = tenants, tenantId = tenantId))
          }
        }
      }
      Spacer(modifier = Modifier.height(12.dp))
      TenantMemberArea(vm = vm, ready = ready, tenants = tenants, busy = busy)
    }
  }
}

/** 圆形头像（首字母/首字符，primary 底 + onPrimary 字）。 */
@Composable
private fun HomeAvatar(initial: String) {
  Box(
      modifier =
          Modifier.size(48.dp)
              .clip(CircleShape)
              .background(color = MaterialTheme.colorScheme.primary),
      contentAlignment = Alignment.Center,
  ) {
    Text(
        text = initial,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onPrimary,
    )
  }
}

/** 租户 chip（资料卡内，secondaryContainer 弱化面）。 */
@Composable
private fun TenantChip(name: String) {
  Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
    Text(
        text = name,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
    )
  }
}

/** 工作台 2×2 入口卡网格（IA 四入口：receipts/assign/review/approval 路由键不变）。 */
@Composable
private fun HomeEntryGrid(onOpen: (String) -> Unit) {
  val entries =
      listOf(
          HomeEntry("receipts", "接样列表", "样品接收登记与查询", "接"),
          HomeEntry("assign", "任务分配", "检测任务派发与跟踪", "派"),
          HomeEntry("review", "报告审核", "审核队列处理", "审"),
          HomeEntry("approval", "报告批准", "批准队列处理", "批"),
      )
  entries.chunked(2).forEach { row ->
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
      row.forEach { entry ->
        HomeEntryCard(
            entry = entry,
            onClick = { onOpen(entry.routeKey) },
            modifier = Modifier.weight(1f),
        )
      }
    }
    Spacer(modifier = Modifier.height(12.dp))
  }
}

/** 单张入口卡（字符图标+标题+一句话副标，Material3 tonal 卡面）。 */
@Composable
private fun HomeEntryCard(entry: HomeEntry, onClick: () -> Unit, modifier: Modifier = Modifier) {
  Card(onClick = onClick, modifier = modifier) {
    Column(modifier = Modifier.padding(16.dp)) {
      Box(
          modifier =
              Modifier.size(36.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .background(color = MaterialTheme.colorScheme.primaryContainer),
          contentAlignment = Alignment.Center,
      ) {
        Text(
            text = entry.glyph,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
      }
      Spacer(modifier = Modifier.height(12.dp))
      Text(text = entry.title, style = MaterialTheme.typography.titleMedium)
      Spacer(modifier = Modifier.height(4.dp))
      Text(
          text = entry.subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/** 租户成员弱化区（资料卡内重排，功能不变：点选切换，当前带 ✓，busy 禁点防连击）。 */
@Composable
private fun TenantMemberArea(
    vm: AuthViewModel,
    ready: SessionState.Ready,
    tenants: List<TenantItem>,
    busy: Boolean,
) {
  val scope = rememberCoroutineScope()
  Text(
      text = "租户成员（${tenants.size}）",
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
  if (tenants.isEmpty()) {
    Text(
        text = "无成员关系",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
  tenants.forEach { t ->
    val isCurrent = t.tenantId == ready.tenantId
    TextButton(
        onClick = { scope.launch { vm.switchTenant(t.tenantId) } },
        enabled = !busy && !isCurrent,
    ) {
      Text(
          text =
              buildString {
                append(t.name ?: t.tenantId)
                if (isCurrent) {
                  append(" ✓")
                }
                t.detail?.let { append("（$it）") }
              },
          style = MaterialTheme.typography.bodySmall,
      )
    }
  }
}

/** 头像首字符：昵称优先（空串不回退陷阱——takeIf 防 displayName="" 时头像空「·」）、退回用户名，空值兜底「·」。 */
private fun avatarInitial(user: WhoamiUser?, ready: SessionState.Ready): String =
    (user?.displayName?.takeIf { it.isNotBlank() } ?: ready.username)
        .trim()
        .firstOrNull()
        ?.uppercase() ?: "·"

/** 当前租户显示名：成员表真值优先，退回租户 ID。 */
private fun currentTenantName(tenants: List<TenantItem>, tenantId: String): String =
    tenants.firstOrNull { it.tenantId == tenantId }?.name ?: tenantId
