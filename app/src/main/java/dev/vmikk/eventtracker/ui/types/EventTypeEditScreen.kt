package dev.vmikk.eventtracker.ui.types

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel

/** CONTRACT (T1.1) — implementation is T1.5. Calls [onDone] after a successful save or on back. */
@Composable
fun EventTypeEditScreen(
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EventTypeEditViewModel = hiltViewModel(),
) {
    Scaffold(modifier = modifier) { padding -> Box(Modifier.padding(padding)) }
}
