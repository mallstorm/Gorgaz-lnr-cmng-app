package app.gaslk.core.designsystem

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleStartEffect

/**
 * Invokes [onVisible] every time the destination becomes visible: first composition, a tab
 * re-selection restored from the back stack and the app returning from background. ViewModels
 * decide whether their data is stale enough to reload from the server.
 */
@Composable
fun OnScreenVisible(onVisible: () -> Unit) {
    val callback by rememberUpdatedState(onVisible)
    LifecycleStartEffect(Unit) {
        callback()
        onStopOrDispose { }
    }
}

/** Material pull-to-refresh used by every data screen for an explicit live reload. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GasPullToRefresh(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        content = content,
    )
}
