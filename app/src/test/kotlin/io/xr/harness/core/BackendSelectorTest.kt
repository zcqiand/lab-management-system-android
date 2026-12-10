package io.xr.harness.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * 登录态后端选择器 JVM 单测（Task 7，对齐 web 切换器正典 react backend-config.ts 1.C-1 / 1.B㉒）。 dev 面 infra
 * UI：功能树无切换器行，无 @fn 锚（控制器 2026-12-10 已裁）。内存 prefs + 内存 token 存，无 Android 依赖。
 */
class BackendSelectorTest {

  class MemPrefs : PreferencesStore {
    val map = mutableMapOf<String, String>()

    override fun getString(key: String): String? = map[key]

    override fun putString(key: String, value: String) {
      map[key] = value
    }

    override fun remove(key: String) {
      map.remove(key)
    }
  }

  class MemTokens : TokenStoring {
    var access: String? = null
    var refresh: String? = null

    override fun loadAccess(): String? = access

    override fun loadRefresh(): String? = refresh

    override fun save(accessToken: String?, refreshToken: String?) {
      access = accessToken
      refresh = refreshToken
    }
  }

  private val prefs = MemPrefs()
  private val tokens = MemTokens()
  private val store = SessionStore(prefs, tokens)
  private val holder = TokenHolder()

  private fun newSelector(isProd: Boolean = false): BackendSelector =
      BackendSelector(prefs = prefs, store = store, tokens = holder, isProdBuild = isProd)

  /** 正典一：七栈注册表（key/label/dev 端口/prod 域名逐字对齐 react KNOWN_BACKENDS）。 */
  @Test
  fun `registry mirrors web canon seven backends`() {
    assertEquals(
        listOf("nextjs", "aspnetcore", "springboot", "rails", "fastapi", "laravel", "go"),
        KnownBackends.ALL.map { it.key },
    )
    val devByKeys = KnownBackends.ALL.associate { it.key to it.devBaseUrl }
    // dev 表：Android 模拟器宿主回环 10.0.2.2（react 的 localhost 对应位），5200 段端口照抄
    assertEquals("http://10.0.2.2:5201", devByKeys["nextjs"])
    assertEquals("http://10.0.2.2:5204", devByKeys["aspnetcore"])
    assertEquals("http://10.0.2.2:5205", devByKeys["springboot"])
    assertEquals("http://10.0.2.2:5206", devByKeys["rails"])
    assertEquals("http://10.0.2.2:5207", devByKeys["fastapi"])
    assertEquals("http://10.0.2.2:5210", devByKeys["laravel"])
    assertEquals("http://10.0.2.2:5211", devByKeys["go"])
    // prod 表：家族域名 lab-<key>.xiangru.uk，禁 localhost（2026-12-04 人裁）
    KnownBackends.ALL.forEach { b ->
      assertEquals("https://lab-${b.key}.xiangru.uk", b.prodBaseUrl)
      assertTrue(!b.prodBaseUrl.contains("localhost"))
    }
    // label 正典（BACKEND_LABELS 逐字）
    assertEquals("Next.js API", KnownBackends.entryFor("nextjs")!!.label)
    assertEquals("ASP.NET Core", KnownBackends.entryFor("aspnetcore")!!.label)
    assertEquals("Spring Boot", KnownBackends.entryFor("springboot")!!.label)
    assertEquals("Rails API", KnownBackends.entryFor("rails")!!.label)
    assertEquals("FastAPI", KnownBackends.entryFor("fastapi")!!.label)
    assertEquals("Laravel", KnownBackends.entryFor("laravel")!!.label)
    assertEquals("Go API", KnownBackends.entryFor("go")!!.label)
  }

  /** 正典二：无效/遗留 key 归一真默认 nextjs（1.C-4）；未知 key fail-fast（setBackendOverride throw 同构）。 */
  @Test
  fun `missing or legacy key normalizes to default nextjs`() {
    assertEquals("nextjs", KnownBackends.resolveKey(null))
    assertEquals("nextjs", KnownBackends.resolveKey(""))
    assertEquals("nextjs", KnownBackends.resolveKey("msw")) // msw 仓 2026-09-17 已删，遗留脏值归一
    assertEquals("nextjs", KnownBackends.resolveKey("ktor")) // 契约缺面挂账不入列
    assertEquals("nextjs", KnownBackends.resolveKey("django")) // 骨架未进 deploy 链不入列
    assertEquals("rails", KnownBackends.resolveKey("rails")) // 合法 key 原样保留
    // 归一默认的 dev baseUrl = nextjs 5201（10.0.2.2 回环）
    assertEquals("http://10.0.2.2:5201", newSelector().baseUrl())
    // prod 档归一默认落家族域名，禁 localhost
    assertEquals("https://lab-nextjs.xiangru.uk", newSelector(isProd = true).baseUrl())
    // 注册表外 key select 直接抛（防脏值静默失效）
    assertThrows(IllegalArgumentException::class.java) { newSelector().select("msw") }
    assertNull(prefs.map[BackendSelector.KEY_SELECTED])
  }

  /** 正典三：真切换（key 变化）清 token + refresh + 身份（换验签方语义）；同值重选不清。 */
  @Test
  fun `real switch clears tokens same key reselect keeps them`() {
    val selector = newSelector()
    // 首次配置：未配置态同 key 也落 baseURL（配置页保存路径），无 token 可清
    selector.select("nextjs")
    assertEquals("http://10.0.2.2:5201", store.baseUrl)
    assertEquals(SessionState.NeedsLogin, store.state)
    // 模拟已登录会话
    store.adoptLogin("alice", "t-1", "tok-1", "ref-1")
    holder.accessToken = "tok-1"
    holder.refreshToken = "ref-1"
    // 同值重选：不清（正典 onPick 同值 return）
    selector.select("nextjs")
    assertEquals("tok-1", tokens.access)
    assertEquals("ref-1", tokens.refresh)
    assertEquals("tok-1", holder.accessToken)
    assertEquals("alice", prefs.map[SessionStore.KEY_USERNAME])
    // 真切换：持久 token + 内存 token + 身份全清，baseURL 换 rails
    selector.select("rails")
    assertEquals("http://10.0.2.2:5206", store.baseUrl)
    assertNull(tokens.access)
    assertNull(tokens.refresh)
    assertNull(holder.accessToken)
    assertNull(holder.refreshToken)
    assertNull(prefs.map[SessionStore.KEY_USERNAME])
    assertNull(prefs.map[SessionStore.KEY_TENANT_ID])
    assertEquals("rails", prefs.map[BackendSelector.KEY_SELECTED])
    assertEquals(SessionState.NeedsLogin, store.state)
  }
}
