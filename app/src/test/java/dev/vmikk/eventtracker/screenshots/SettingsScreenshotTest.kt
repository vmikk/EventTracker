package dev.vmikk.eventtracker.screenshots

import androidx.compose.ui.test.junit4.v2.createComposeRule
import dev.vmikk.eventtracker.domain.model.ThemeMode
import dev.vmikk.eventtracker.ui.settings.SettingsActions
import dev.vmikk.eventtracker.ui.settings.SettingsContent
import dev.vmikk.eventtracker.ui.settings.SettingsUiState
import dev.vmikk.eventtracker.ui.settings.TileTypeUi
import java.time.DayOfWeek
import java.time.LocalTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screenshots of the settings list (tall window so the whole list is composed in one image). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h1700dp-xxhdpi")
class SettingsScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val tile = TileTypeUi("a", "Workout", "🏋️", 0xFF43A047.toInt())

    private val state = SettingsUiState(
        isLoading = false,
        themeMode = ThemeMode.SYSTEM,
        dynamicColor = true,
        weekStart = DayOfWeek.MONDAY,
        maxMarkersPerCell = 3,
        reminderTime = LocalTime.of(20, 0),
        tileType = tile,
        activeTypes = listOf(tile),
        appLockEnabled = true,
        appLockAvailable = true,
    )

    @Test
    fun settings_content() = shoot("settings_content") {
        SettingsContent(state = state, notificationsGranted = true, actions = SettingsActions())
    }

    @Test
    fun settings_content_off() = shoot("settings_content_off") {
        SettingsContent(
            state = SettingsUiState(isLoading = false, dynamicColor = false, appLockAvailable = false),
            notificationsGranted = false,
            actions = SettingsActions(),
        )
    }
}
