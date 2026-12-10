package io.xr.harness

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.xr.harness.app.EncryptedTokenStore
import io.xr.harness.app.KeystoreTokenCipher
import io.xr.harness.app.ReceiptDetailScreen
import io.xr.harness.app.ReceiptFormScreen
import io.xr.harness.app.SharedPreferencesStore
import io.xr.harness.app.fieldsFrom
import io.xr.harness.app.listTenantsSeam
import io.xr.harness.app.loginSeam
import io.xr.harness.app.logoutSeam
import io.xr.harness.app.switchTenantSeam
import io.xr.harness.app.whoamiSeam
import io.xr.harness.core.BackendSelector
import io.xr.harness.core.SessionState
import io.xr.harness.core.SessionStore
import io.xr.harness.core.TenantItem
import io.xr.harness.core.TokenHolder
import io.xr.harness.core.WhoamiUser
import io.xr.harness.ui.AuthPhase
import io.xr.harness.ui.AuthViewModel
import io.xr.harness.ui.ReceiptFormFields
import kotlinx.coroutines.launch

/** 三态路由（swift App 层同构）：needsSetup → 配置表单 / needsLogin → 登录表单 / ready → 账户。 */
class MainActivity : ComponentActivity() {

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setContent { MaterialTheme { AppRoot() } }
  }
}

/** 会话存储组合（token 加密持久化，swift KeychainTokenStore 对位）：密文落独立 prefs，启动预载进内存持有（bearer 插件读）。 */
@Composable
private fun rememberSessionStores(
    context: Context,
): Triple<SharedPreferencesStore, EncryptedTokenStore, TokenHolder> {
  val prefsStore = remember { SharedPreferencesStore(context) }
  val tokenStore = remember {
    EncryptedTokenStore(SharedPreferencesStore(context, "session.tokens"), KeystoreTokenCipher())
  }
  val tokens = remember {
    TokenHolder().also {
      it.accessToken = tokenStore.loadAccess()
      it.refreshToken = tokenStore.loadRefresh()
    }
  }
  return Triple(prefsStore, tokenStore, tokens)
}

/** 认证 VM 组合（五 seam 注入）：AppRoot 瘦身（detekt LongMethod 收口，ADR-0059 批）。 */
@Composable
private fun rememberAuthViewModel(store: SessionStore, tokens: TokenHolder): AuthViewModel {
  return remember {
    AuthViewModel(
        store,
        AuthViewModel.Seams(
            login = loginSeam(store, tokens),
            whoami = whoamiSeam(store, tokens),
            logout = logoutSeam(store, tokens),
            switchTenant = switchTenantSeam(store, tokens),
            listTenants = listTenantsSeam(store, tokens),
        ),
    )
  }
}

/** 后端选择器组合（Task 7）：prod 判定读 BUILD_TYPE（release 落家族域名表，禁 localhost）。 */
@Composable
private fun rememberBackendSelector(
    prefsStore: SharedPreferencesStore,
    store: SessionStore,
    tokens: TokenHolder,
): BackendSelector {
  val isProd = BuildConfig.BUILD_TYPE == "release"
  return remember { BackendSelector(prefsStore, store, tokens, isProdBuild = isProd) }
}

@Composable
fun AppRoot() {
  val context = LocalContext.current
  val (prefsStore, tokenStore, tokens) = rememberSessionStores(context)
  val store = remember { SessionStore(prefsStore, tokenStore) }
  val scope = rememberCoroutineScope()
  val vm = rememberAuthViewModel(store, tokens)
  val selector = rememberBackendSelector(prefsStore, store, tokens)
  val session by vm.session.collectAsState()
  val user by vm.user.collectAsState()
  // 就绪后子屏路由（null=账户页）：receipts=接样列表 / assign=任务分配 / review=报告审核 / approval=报告批准
  var screen by remember { mutableStateOf<String?>(null) }
  // 登录页后端选择展示态（复核 Important-1）：selectedKey 是普通 getter 非 Compose state，
  // 切换后须经此状态前进触发重组； NeedsLogin→NeedsLogin 等值 StateFlow 被 dedupe 不发
  // （refreshSession 只对齐会话流，不驱动展示态）。
  var loginBackendKey by remember { mutableStateOf(selector.selectedKey) }

  // 启动自愈：持久化会话 whoami 校验，失败即清密回登录
  LaunchedEffect(Unit) { vm.restore() }

  when (val s = session) {
    is SessionState.NeedsSetup ->
        ConfigScreen(
            selectedKey = selector.selectedKey,
            isProd = selector.isProd,
            onConfirm = { key ->
              selector.select(key)
              loginBackendKey = key
              vm.refreshSession()
            },
        )
    is SessionState.NeedsLogin ->
        LoginScreen(
            vm = vm,
            onReconfigure = { vm.reconfigure() },
            backendKey = loginBackendKey,
            isProd = selector.isProd,
            onSwitchBackend = { key ->
              selector.select(key)
              loginBackendKey = selector.selectedKey
              vm.refreshSession()
            },
        )
    is SessionState.Ready ->
        ReadyRouter(
            nav =
                ReadyNav(
                    screen = screen,
                    ready = s,
                    vm = vm,
                    user = user,
                    store = store,
                    tokens = tokens,
                ),
            onOpen = { screen = it },
            onLogout = { scope.launch { vm.logout() } },
        )
  }
}

/**
 * 配置页（lab 无 clientId，登录代理化 REQ-2026-023）：Task 7 裸「API 地址」文本框退役， 换注册表后端选择器（七栈，当前高亮）——保存即选定（选定落
 * baseURL，真切换清会话）。
 */
@Composable
fun ConfigScreen(selectedKey: String, isProd: Boolean, onConfirm: (String) -> Unit) {
  var picked by remember { mutableStateOf(selectedKey) }

  Column(
      modifier = Modifier.fillMaxSize().padding(24.dp),
      verticalArrangement = Arrangement.Center,
  ) {
    Text(text = "配置", style = MaterialTheme.typography.headlineMedium)
    Spacer(modifier = Modifier.height(16.dp))
    BackendPickerSection(selectedKey = picked, isProd = isProd, onPick = { picked = it })
    Spacer(modifier = Modifier.height(16.dp))
    Button(onClick = { onConfirm(picked) }, modifier = Modifier.fillMaxWidth()) {
      Text(text = "保存")
    }
  }
}

/** 登录页（Task 7 加「切换后端」下拉挂载）：用户名/密码 + 登录 + 后端切换 + 重新配置。 */
@Composable
fun LoginScreen(
    vm: AuthViewModel,
    onReconfigure: () -> Unit,
    backendKey: String,
    isProd: Boolean,
    onSwitchBackend: (String) -> Unit,
) {
  val scope = rememberCoroutineScope()
  val phase by vm.phase.collectAsState()
  var username by remember { mutableStateOf("") }
  var password by remember { mutableStateOf("") }
  val busy = phase is AuthPhase.Busy

  Column(
      modifier = Modifier.fillMaxSize().padding(24.dp),
      verticalArrangement = Arrangement.Center,
  ) {
    Text(text = "登录", style = MaterialTheme.typography.headlineMedium)
    Spacer(modifier = Modifier.height(16.dp))
    OutlinedTextField(
        value = username,
        onValueChange = { username = it },
        label = { Text(text = "用户名") },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
    )
    Spacer(modifier = Modifier.height(8.dp))
    OutlinedTextField(
        value = password,
        onValueChange = { password = it },
        label = { Text(text = "密码") },
        enabled = !busy,
        visualTransformation = PasswordVisualTransformation(),
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
    )
    (phase as? AuthPhase.Failed)?.let { failed ->
      Spacer(modifier = Modifier.height(8.dp))
      Text(text = failed.message, color = MaterialTheme.colorScheme.error)
    }
    Spacer(modifier = Modifier.height(16.dp))
    Button(
        onClick = { scope.launch { vm.login(username, password) } },
        enabled = !busy && username.isNotBlank() && password.isNotBlank(),
        modifier = Modifier.fillMaxWidth(),
    ) {
      Text(text = if (busy) "登录中…" else "登录")
    }
    Spacer(modifier = Modifier.height(8.dp))
    BackendSwitcherSection(
        backendKey = backendKey,
        isProd = isProd,
        onSwitch = onSwitchBackend,
        busy = busy,
    )
    TextButton(onClick = onReconfigure, enabled = !busy) { Text(text = "重新配置") }
  }
}

/** 账户页（swift AccountView 同构）：当前用户 + 租户成员段（点选切换，当前带 ✓，busy 禁点防连击）。 */
@Composable
fun AccountScreen(
    vm: AuthViewModel,
    ready: SessionState.Ready,
    user: WhoamiUser?,
    onOpen: (String) -> Unit,
    onLogout: () -> Unit,
) {
  val scope = rememberCoroutineScope()
  val phase by vm.phase.collectAsState()
  val tenants by vm.tenants.collectAsState()
  val busy = phase is AuthPhase.Busy

  // 进页拉租户成员真值（swift .task listTenants 同位）；切租户成功后重拉跟随新 ✓
  LaunchedEffect(ready.tenantId) { vm.loadTenants() }

  Column(
      modifier = Modifier.fillMaxSize().padding(24.dp),
      verticalArrangement = Arrangement.Center,
  ) {
    Text(text = "已登录", style = MaterialTheme.typography.headlineMedium)
    Spacer(modifier = Modifier.height(16.dp))
    user?.displayName?.let { Text(text = "昵称：$it") }
    Text(text = "用户：${ready.username}")
    ready.tenantId?.let { Text(text = "租户：$it") }
    Spacer(modifier = Modifier.height(16.dp))
    Button(onClick = { onOpen("receipts") }, modifier = Modifier.fillMaxWidth()) {
      Text(text = "接样列表")
    }
    Spacer(modifier = Modifier.height(8.dp))
    Button(onClick = { onOpen("assign") }, modifier = Modifier.fillMaxWidth()) {
      Text(text = "任务分配")
    }
    Spacer(modifier = Modifier.height(8.dp))
    Button(onClick = { onOpen("review") }, modifier = Modifier.fillMaxWidth()) {
      Text(text = "报告审核")
    }
    Spacer(modifier = Modifier.height(8.dp))
    Button(onClick = { onOpen("approval") }, modifier = Modifier.fillMaxWidth()) {
      Text(text = "报告批准")
    }
    Spacer(modifier = Modifier.height(16.dp))
    TenantMemberSection(vm = vm, ready = ready, tenants = tenants, busy = busy)
    (phase as? AuthPhase.Failed)?.let { failed ->
      Spacer(modifier = Modifier.height(8.dp))
      Text(text = failed.message, color = MaterialTheme.colorScheme.error)
    }
    Spacer(modifier = Modifier.height(16.dp))
    Button(onClick = onLogout, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
      Text(text = "退出登录")
    }
  }
}

/** 租户成员段（点选切换，当前带 ✓，busy 禁点防连击）。 */
@Composable
private fun TenantMemberSection(
    vm: AuthViewModel,
    ready: SessionState.Ready,
    tenants: List<TenantItem>,
    busy: Boolean,
) {
  val scope = rememberCoroutineScope()
  Text(text = "租户成员", style = MaterialTheme.typography.titleMedium)
  if (tenants.isEmpty()) {
    Text(text = "无成员关系", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
      )
    }
  }
}

/** 表单导航目标：id=null 新建，非 null 编辑（fields=预填基准，也是 PATCH diff 的 original）。 */
internal class ReceiptFormTarget(val id: String?, val fields: ReceiptFormFields)

/** 接样单三态路由（swift ReceiptListView 同构）：列表 → 详情 → 表单（新建/编辑）。 */
@Composable
fun ReceiptsScreen(onBack: () -> Unit, store: SessionStore, tokens: TokenHolder) {
  var detailId by remember { mutableStateOf<String?>(null) }
  var form by remember { mutableStateOf<ReceiptFormTarget?>(null) }

  val target = form
  if (target != null) {
    ReceiptFormScreen(
        target = target,
        onSaved = { form = null },
        onCancel = { form = null },
        store = store,
        tokens = tokens,
    )
  } else {
    val id = detailId
    if (id != null) {
      ReceiptDetailScreen(
          id = id,
          onBack = { detailId = null },
          onEdit = { r -> form = ReceiptFormTarget(id, fieldsFrom(r)) },
          store = store,
          tokens = tokens,
      )
    } else {
      ReceiptsListScreen(
          onBack = onBack,
          onOpen = { detailId = it },
          onCreate = { form = ReceiptFormTarget(null, ReceiptFormFields()) },
          store = store,
          tokens = tokens,
      )
    }
  }
}
