package dev.vmikk.eventtracker.ui.day

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate

/**
 * Inline (two-pane) variant of [DaySheet]: the same [DaySheetContent] and [DaySheetViewModel], shown in a pane next
 * to the calendar instead of a modal sheet. [date] is the calendar's selected date; prev/next arrows call
 * [onDateChange]; the "Manage types" action calls [onManageEventTypes] (nothing to dismiss).
 */
@Composable
fun DayPane(
    date: LocalDate,
    onDateChange: (LocalDate) -> Unit,
    onManageEventTypes: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DaySheetViewModel = hiltViewModel(),
) {
    LaunchedEffect(date) { viewModel.setDate(date) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val actions = rememberDaySheetActions(viewModel, date, onDateChange, onManageEventTypes)
    DaySheetContent(state = state.copy(date = state.date ?: date), actions = actions, modifier = modifier)
}
