package dev.vmikk.eventtracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import dev.vmikk.eventtracker.ui.TrackerApp
import dev.vmikk.eventtracker.ui.lock.AppLockGate
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import dev.vmikk.eventtracker.ui.theme.isDark

/** Single activity that hosts the Compose UI. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            // Draw nothing until settings are read (a few ms) to avoid a flash of the wrong theme.
            val ready = state as? MainUiState.Ready ?: return@setContent
            SystemBarsStyle(darkTheme = ready.themeMode.isDark())
            // Read once: finishing onboarding flips the setting, but the nav graph's start must stay put.
            val startWithOnboarding = rememberSaveable { !ready.onboardingDone }
            TrackerTheme(themeMode = ready.themeMode, dynamicColor = ready.dynamicColor) {
                AppLockGate {
                    TrackerApp(startWithOnboarding = startWithOnboarding)
                }
            }
        }
    }

    /** Keeps status/navigation bar icon contrast in sync with an in-app theme override. */
    @Composable
    private fun SystemBarsStyle(darkTheme: Boolean) {
        LaunchedEffect(darkTheme) {
            val style = if (darkTheme) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
            }
            enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        }
    }
}
