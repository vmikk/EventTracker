package dev.vmikk.eventtracker.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowLayoutTest {
    @Test
    fun phonePortrait_isSingleWithBottomBar() {
        val layout = WindowLayout(411, 891)
        assertFalse(layout.useNavigationRail)
        assertFalse(layout.twoPane)
    }

    @Test
    fun phoneLandscape_isTwoPaneWithRail() {
        val layout = WindowLayout(891, 411)
        assertTrue(layout.useNavigationRail)
        assertTrue(layout.twoPane)
    }

    @Test
    fun unfoldedPortrait_hasRailButSinglePane() {
        val layout = WindowLayout(673, 841)
        assertTrue(layout.useNavigationRail)
        assertFalse(layout.twoPane)
    }

    @Test
    fun tabletPortrait_isTwoPane() {
        assertTrue(WindowLayout(840, 1280).twoPane)
    }

    @Test
    fun smallLandscapeBelowMedium_isSinglePane() {
        assertFalse(WindowLayout(560, 400).twoPane)
    }
}
