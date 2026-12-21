package dev.vmikk.eventtracker.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo

/**
 * Window-size-driven layout decisions, shared by the app shell and screens (single source of the breakpoints).
 *
 * Breakpoints follow the Material window size classes: compact < 600 dp ≤ medium < 840 dp ≤ expanded.
 * - [useNavigationRail]: medium or wider → navigation rail on the start edge instead of the bottom bar.
 * - [twoPane]: expanded width, or medium width in landscape (phone landscape, small tablet landscape) → list/detail
 *   layouts show both panes side by side. Medium portrait (unfolded foldable, small tablet) stays single-pane: half
 *   of ~700 dp is too narrow for a month grid next to the day chips.
 */
data class WindowLayout(val widthDp: Int, val heightDp: Int) {
    val useNavigationRail: Boolean get() = widthDp >= MEDIUM_MIN_DP
    val twoPane: Boolean get() = widthDp >= EXPANDED_MIN_DP || (widthDp >= MEDIUM_MIN_DP && widthDp > heightDp)

    companion object {
        const val MEDIUM_MIN_DP = 600
        const val EXPANDED_MIN_DP = 840

        /** A phone in portrait; used by previews and as the default. */
        val Compact = WindowLayout(widthDp = 411, heightDp = 891)
    }
}

/** The current window's [WindowLayout]; recomputed on resize, rotation and fold changes. */
@Composable
fun rememberWindowLayout(): WindowLayout {
    val size = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    return remember(size, density) {
        with(density) { WindowLayout(size.width.toDp().value.toInt(), size.height.toDp().value.toInt()) }
    }
}
