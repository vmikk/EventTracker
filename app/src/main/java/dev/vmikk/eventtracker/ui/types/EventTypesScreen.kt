package dev.vmikk.eventtracker.ui.types

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.ui.components.PlaceholderContent

/** CONTRACT (T1.1) — implementation is T1.5. */
@Composable
fun EventTypesScreen(
    onBack: () -> Unit,
    onAddType: () -> Unit,
    onEditType: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EventTypesViewModel = hiltViewModel(),
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.event_types_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        PlaceholderContent(
            message = stringResource(R.string.placeholder_event_types),
            modifier = Modifier.padding(padding),
        )
    }
}
