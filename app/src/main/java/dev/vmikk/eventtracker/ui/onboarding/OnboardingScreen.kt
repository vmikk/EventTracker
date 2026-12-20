package dev.vmikk.eventtracker.ui.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.vmikk.eventtracker.R

/**
 * First-launch onboarding (brief §6.7, T5.1): 3–4 skippable pages. Finishing or skipping sets
 * `onboardingDone` (in its ViewModel) and then calls [onDone]; `openBackup = true` when the user chose to set up
 * backup on the last page (the caller then opens the Backup screen above the calendar).
 */
@Composable
fun OnboardingScreen(onDone: (openBackup: Boolean) -> Unit, modifier: Modifier = Modifier) {
    // T5.1 placeholder: lets a fresh install through until the real pager exists (does not set onboardingDone).
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Button(onClick = { onDone(false) }) { Text(stringResource(R.string.onboarding_get_started)) }
    }
}
