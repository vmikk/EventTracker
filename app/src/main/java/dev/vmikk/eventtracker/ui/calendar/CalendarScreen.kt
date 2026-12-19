package dev.vmikk.eventtracker.ui.calendar

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.ui.components.PlaceholderContent

/**
 * CONTRACT (T1.1) — implementation is T1.3. Hosts the month pager and the [dev.vmikk.eventtracker.ui.day.DaySheet]
 * when `uiState.sheetDate != null`.
 */
@Composable
fun CalendarScreen(
    onManageEventTypes: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CalendarViewModel = hiltViewModel(),
) {
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_calendar)) }) },
    ) { padding ->
        PlaceholderContent(
            message = stringResource(R.string.placeholder_calendar),
            modifier = Modifier.padding(padding),
        )
    }
}
