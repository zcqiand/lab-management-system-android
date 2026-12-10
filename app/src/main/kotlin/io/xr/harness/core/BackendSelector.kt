package io.xr.harness.core

/**
 * 登录态后端选择器（Task 7，语义对齐正典 react backend-config.ts + BackendSwitcher）：
 * - 选中 key 持久化在 PreferencesStore（`backend.selected`），读取走 KnownBackends.resolveKey 归一（无覆盖/遗留脏值 → 真默认
 *   nextjs，1.C-4）；
 * - 生效 baseUrl 落 SessionStore 的 session.baseURL——seam 层每请求动态读 store.baseUrl （正典 getApiBaseUrl
 *   每调解析同构），未配置时保持 NeedsSetup/ClientNotConfigured fail-fast 语义（env 无值兜底禁令，suite-hard-rules §1）；
 * - 真切换（key 变化）清持久会话 + 内存 token（跨后端 token 不通用、换验签方，正典 clearPersistedSession 语义）；同值重选且已配置时不清（正典
 *   onPick 同值 return 同构）。
 */
class BackendSelector(
    private val prefs: PreferencesStore,
    private val store: SessionStore,
    private val tokens: TokenHolder,
    private val isProdBuild: Boolean = false,
) {

  /** 当前选中后端 key（持久值经注册表归一，永不返回注册表外 key）。 */
  val selectedKey: String
    get() = KnownBackends.resolveKey(prefs.getString(KEY_SELECTED))

  val activeBackend: KnownBackend
    get() = KnownBackends.entryFor(selectedKey)!!

  /** 当前生效 baseUrl（prod 构建落家族域名，dev 落 10.0.2.2 表）。 */
  fun baseUrl(): String = KnownBackends.baseUrlFor(selectedKey, isProdBuild)

  /** prod 构建档（UI 展示域名表用）。 */
  val isProd: Boolean
    get() = isProdBuild

  /**
   * 选定后端：key 变化 → 落覆盖 + 换 baseURL + 清会话（token/refresh/身份）；同值且已配置 → no-op 不清；未配置态（首次配置/重配，无 token
   * 可清）→ 落覆盖 + 写 baseURL。 注册表外 key 直接抛（正典 setBackendOverride throw 同构）。
   */
  fun select(key: String) {
    val entry = KnownBackends.entryFor(key)
    require(entry != null) { "unknown backend mode: $key" }
    val changed = key != selectedKey
    if (!changed && store.isConfigured) {
      return
    }
    prefs.putString(KEY_SELECTED, key)
    store.saveConfig(entry!!.baseUrl(isProdBuild))
    if (changed) {
      // 真切换收尾：内存 token 一并清（持久 token 已由 saveConfig→clearSession 清）
      tokens.accessToken = null
      tokens.refreshToken = null
    }
  }

  companion object {
    const val KEY_SELECTED = "backend.selected"
  }
}
