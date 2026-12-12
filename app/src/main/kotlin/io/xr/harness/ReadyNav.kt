package io.xr.harness

import androidx.compose.runtime.Composable
import io.xr.harness.core.SessionState
import io.xr.harness.core.SessionStore
import io.xr.harness.core.TokenHolder
import io.xr.harness.core.WhoamiUser
import io.xr.harness.ui.AuthViewModel

/** 就绪态导航包（ReadyRouter 参数收口，detekt LongParameterList）：screen=null 即账户页。 */
internal class ReadyNav(
    val screen: String?,
    val ready: SessionState.Ready,
    val vm: AuthViewModel,
    val user: WhoamiUser?,
    val store: SessionStore,
    val tokens: TokenHolder,
    /** prod 判定（BuildConfig.BUILD_TYPE==release，MainActivity 先例）：报告 PDF 预览 print 基址消费。 */
    val isProdBuild: Boolean,
)

/** 就绪子屏路由（AppRoot 瘦身，ADR-0059 同款收口）：receipts/assign/review/approval，null=账户页。 */
@Composable
internal fun ReadyRouter(
    nav: ReadyNav,
    backendLabel: String,
    onOpen: (String?) -> Unit,
    onLogout: () -> Unit,
) {
  when (nav.screen) {
    "receipts" ->
        ReceiptsScreen(
            onBack = { onOpen(null) },
            user = nav.user,
            isProdBuild = nav.isProdBuild,
            store = nav.store,
            tokens = nav.tokens,
        )
    "assign" -> AssignQueueScreen(onBack = { onOpen(null) }, store = nav.store, tokens = nav.tokens)
    "review" ->
        ReportPhaseQueueScreen(
            phase = ReportPhase.Review,
            onBack = { onOpen(null) },
            isProdBuild = nav.isProdBuild,
            store = nav.store,
            tokens = nav.tokens,
        )
    "approval" ->
        ReportPhaseQueueScreen(
            phase = ReportPhase.Approval,
            onBack = { onOpen(null) },
            isProdBuild = nav.isProdBuild,
            store = nav.store,
            tokens = nav.tokens,
        )
    else ->
        AccountScreen(
            nav = nav,
            backendLabel = backendLabel,
            onOpen = { onOpen(it) },
            onLogout = onLogout,
        )
  }
}
