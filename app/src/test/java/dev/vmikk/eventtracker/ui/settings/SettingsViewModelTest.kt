package dev.vmikk.eventtracker.ui.settings

import app.cash.turbine.test
import dev.vmikk.eventtracker.domain.model.AppSettings
import dev.vmikk.eventtracker.domain.model.ThemeMode
import dev.vmikk.eventtracker.testing.FakeSettingsRepository
import dev.vmikk.eventtracker.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class SettingsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `emits stored settings`() = runTest {
        val repo = FakeSettingsRepository(AppSettings(themeMode = ThemeMode.DARK, dynamicColor = false))
        val vm = SettingsViewModel(repo)

        vm.uiState.test {
            assertEquals(
                SettingsUiState(isLoading = false, themeMode = ThemeMode.DARK, dynamicColor = false),
                awaitItem(),
            )
        }
    }

    @Test
    fun `selecting theme and dynamic color updates state`() = runTest {
        val vm = SettingsViewModel(FakeSettingsRepository())

        vm.uiState.test {
            assertEquals(ThemeMode.SYSTEM, awaitItem().themeMode)

            vm.onThemeModeSelected(ThemeMode.LIGHT)
            assertEquals(ThemeMode.LIGHT, awaitItem().themeMode)

            vm.onDynamicColorChanged(false)
            assertFalse(awaitItem().dynamicColor)
        }
    }
}
