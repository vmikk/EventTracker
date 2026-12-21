package dev.vmikk.eventtracker.ui.lock

import androidx.activity.compose.LocalActivity
import androidx.biometric.AuthenticationRequest
import androidx.biometric.AuthenticationRequest.Biometric.Fallback.DeviceCredential
import androidx.biometric.AuthenticationRequest.Biometric.Strength.Class2
import androidx.biometric.AuthenticationResultCallback
import androidx.biometric.compose.rememberAuthenticationLauncher
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.ThemeMode
import dev.vmikk.eventtracker.ui.theme.TrackerTheme

/**
 * Wraps the whole UI (MainActivity). While the app is locked an opaque lock screen (app name + "Unlock" button) is
 * drawn OVER [content], which stays composed underneath (hidden from accessibility, input blocked by the overlay) so
 * pending activity results registered by screens (folder picker, Google consent) are not lost. The system prompt
 * (biometric 1.4 `rememberAuthenticationLauncher`, class 2 with `DeviceCredential` fallback) is launched
 * automatically once per lock; success → `AppLock.onUnlocked()`, error/cancel → the lock screen stays.
 * While app lock is enabled, recents screenshots are disabled so the content does not leak into the app switcher.
 * The lock screen is a full-screen dialog window so it also covers sheets/dialogs that were open when the app
 * re-locked. Back on the lock screen finishes the activity (a fresh activity is created and prompts again when reopened).
 * Nothing is drawn until settings are read. T5.4.
 */
@Composable
fun AppLockGate(viewModel: AppLockViewModel = hiltViewModel(), content: @Composable () -> Unit) {
    val activity = LocalActivity.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lockEnabled by viewModel.appLockEnabled.collectAsStateWithLifecycle()

    DisposableEffect(activity, lockEnabled) {
        if (lockEnabled) activity?.setRecentsScreenshotEnabled(false)
        onDispose { activity?.setRecentsScreenshotEnabled(true) }
    }

    if (state == AppLockUiState.Unknown) return

    val locked = state == AppLockUiState.Locked
    val appName = stringResource(R.string.app_name)
    val promptTitle = stringResource(R.string.lock_prompt_title, appName)
    val promptSubtitle = stringResource(R.string.lock_prompt_subtitle)
    val launcher = rememberAuthenticationLauncher(
        AuthenticationResultCallback { result -> if (result.isSuccess()) viewModel.onAuthenticated() },
    )
    val authenticate = remember(launcher, promptTitle, promptSubtitle) {
        {
            launcher.launch(
                AuthenticationRequest.biometricRequest(promptTitle, DeviceCredential) {
                    setMinStrength(Class2)
                    setSubtitle(promptSubtitle)
                },
            )
        }
    }
    LaunchedEffect(locked) {
        if (locked && viewModel.consumeAutoPrompt()) authenticate()
    }

    Box(Modifier.fillMaxSize()) {
        Box(if (locked) Modifier.clearAndSetSemantics {} else Modifier) { content() }
        if (locked) {
            // A full-screen dialog WINDOW, not just an overlay: sheets and dialogs that were open when the app
            // re-locked are windows of their own and would otherwise stay visible above the lock screen. A window
            // added later sits above them. Back (dismiss request) closes the app.
            Dialog(
                onDismissRequest = { activity?.finish() },
                properties = DialogProperties(
                    dismissOnClickOutside = false,
                    usePlatformDefaultWidth = false,
                    decorFitsSystemWindows = false,
                ),
            ) {
                LockScreen(appName = appName, onUnlock = authenticate)
            }
        }
    }
}

/** Stateless lock screen: title (heading), explanation and the unlock button. Scrolls at large font scales. */
@Composable
internal fun LockScreen(appName: String, onUnlock: () -> Unit) {
    Surface(
        // Opaque, and consumes every pointer event so nothing reaches the content underneath.
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
            },
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.lock_title, appName),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.lock_text),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(32.dp))
            Button(onClick = onUnlock) { Text(stringResource(R.string.lock_unlock)) }
        }
    }
}

@Preview(name = "Lock light")
@Composable
private fun LockScreenLightPreview() {
    TrackerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
        LockScreen(appName = "EventTracker", onUnlock = {})
    }
}

@Preview(name = "Lock dark")
@Composable
private fun LockScreenDarkPreview() {
    TrackerTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
        LockScreen(appName = "EventTracker", onUnlock = {})
    }
}
