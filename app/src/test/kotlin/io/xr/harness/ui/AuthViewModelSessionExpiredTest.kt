package io.xr.harness.ui

import io.xr.harness.Fn
import io.xr.harness.core.PreferencesStore
import io.xr.harness.core.SessionState
import io.xr.harness.core.SessionStore
import io.xr.harness.core.TokenStoring
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow

/**
 * 会话失效清密回登录测试（401 语义区分批 T3，swift 同构）：refresh 链 definite-failure 经 ApiGlue.onUnauthorized 缝触发
 * vm.sessionExpired()——清持久 token + 迁 needsLogin，且幂等（已未登录再 fire 无害）。
 *
 * // fn: M01.F05.I06 —— 锚实挂于各 @Test @Fn 注解（trace_cmd 经 HarnessTraceListener 建映射）。
 *
 * fake 形状照 AuthViewModelTest 先例（MemPrefs + MemTokens 内存 fake，ADR-0048 姿态）。
 */
class AuthViewModelSessionExpiredTest {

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

  private fun loggedInStore(tokens: MemTokens): SessionStore =
      SessionStore(MemPrefs(), tokens).apply {
        saveConfig("http://10.0.2.2:5204")
        adoptLogin("alice", "t-1", "tok-1", "ref-1")
      }

  @Test
  @Fn(["M01.F05.I06"])
  fun `sessionExpired clears tokens and migrates to needsLogin`() {
    val tokens =
        MemTokens().apply {
          access = "tok-1"
          refresh = "ref-1"
        }
    val vm = AuthViewModel(loggedInStore(tokens), AuthViewModel.Seams())
    assertEquals(SessionState.Ready(username = "alice", tenantId = "t-1"), vm.session.value)

    vm.sessionExpired()

    assertEquals(SessionState.NeedsLogin, vm.session.value)
    assertNull(tokens.loadAccess())
    assertNull(tokens.loadRefresh())
    assertNull(vm.user.value)
    assertEquals(AuthPhase.Idle, vm.phase.value)
  }

  @Test
  @Fn(["M01.F05.I06"])
  fun `sessionExpired is idempotent when already logged out`() {
    val tokens =
        MemTokens().apply {
          access = "tok-1"
          refresh = "ref-1"
        }
    val vm = AuthViewModel(loggedInStore(tokens), AuthViewModel.Seams())

    vm.sessionExpired()
    assertDoesNotThrow { vm.sessionExpired() }

    assertEquals(SessionState.NeedsLogin, vm.session.value)
    assertNull(tokens.loadAccess())
  }

  @Test
  @Fn(["M01.F05.I06"])
  fun `sessionExpired does not invoke logout seam`() {
    // 会话已死：不再打服务端吊销（logoutSeam 需网络），本地清密照走——seam 保持默认（被调即抛即红）
    val tokens =
        MemTokens().apply {
          access = "tok-1"
          refresh = "ref-1"
        }
    val vm = AuthViewModel(loggedInStore(tokens), AuthViewModel.Seams())

    vm.sessionExpired()

    assertEquals(SessionState.NeedsLogin, vm.session.value)
  }
}
