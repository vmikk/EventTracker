package dev.vmikk.eventtracker.screenshots

import androidx.compose.ui.test.junit4.v2.createComposeRule
import dev.vmikk.eventtracker.ui.lock.LockScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screenshots of the app lock screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class LockScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun lock_screen() = shoot("lock_screen") { LockScreen(appName = "EventTracker", onUnlock = {}) }
}
