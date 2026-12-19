package dev.vmikk.eventtracker.ui.stats

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.stats.PeriodKind
import dev.vmikk.eventtracker.domain.stats.StatsPeriod
import dev.vmikk.eventtracker.ui.components.PlaceholderContent
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import java.time.LocalDate

/** User actions of the stats overview. */
class StatsActions(
    val onPeriodKindChange: (PeriodKind) -> Unit,
    val onPreviousPeriod: () -> Unit,
    val onNextPeriod: () -> Unit,
    val onCustomRange: (LocalDate, LocalDate) -> Unit,
    val onToday: () -> Unit,
    val onOpenType: (typeId: String, period: StatsPeriod) -> Unit,
) {
    companion object {
        val None = StatsActions({}, {}, {}, { _, _ -> }, {}, { _, _ -> })
    }
}

/** Stats overview. [onOpenType] opens the detail of a type for the period shown. */
@Composable
fun StatsScreen(
    onOpenType: (typeId: String, period: StatsPeriod) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: StatsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val actions = remember(viewModel, onOpenType) {
        StatsActions(
            onPeriodKindChange = viewModel::onPeriodKindChange,
            onPreviousPeriod = viewModel::onPreviousPeriod,
            onNextPeriod = viewModel::onNextPeriod,
            onCustomRange = viewModel::onCustomRange,
            onToday = viewModel::onToday,
            onOpenType = onOpenType,
        )
    }
    StatsContent(state, actions, modifier)
}

/** Stateless stats overview. */
@Composable
fun StatsContent(state: StatsUiState, actions: StatsActions, modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_stats)) }) },
    ) { padding ->
        val period = state.period
        val today = state.today
        if (state.isLoading || period == null || today == null) {
            LoadingContent(Modifier.padding(padding))
        } else {
            LoadedContent(state, period, today, actions, Modifier.padding(padding))
        }
    }
}

@Composable
private fun LoadingContent(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.stats_loading)
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.semantics { contentDescription = description })
    }
}

@Composable
private fun LoadedContent(
    state: StatsUiState,
    period: StatsPeriod,
    today: LocalDate,
    actions: StatsActions,
    modifier: Modifier = Modifier,
) {
    var showPicker by rememberSaveable { mutableStateOf(false) }
    val currentActions by rememberUpdatedState(actions)
    val canGoNext by rememberUpdatedState(state.canGoNext)
    Column(
        modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                var total = 0f
                detectHorizontalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        when (swipeAction(total)) {
                            SwipeAction.NEXT -> if (canGoNext) currentActions.onNextPeriod()
                            SwipeAction.PREVIOUS -> currentActions.onPreviousPeriod()
                            null -> Unit
                        }
                    },
                    onHorizontalDrag = { _, dragAmount -> total += dragAmount },
                )
            },
    ) {
        PeriodKindSelector(
            selected = period.kind,
            onKindClick = { kind ->
                if (kind == PeriodKind.CUSTOM) showPicker = true else actions.onPeriodKindChange(kind)
            },
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        PeriodStepper(period, state.canGoNext, actions.onPreviousPeriod, actions.onNextPeriod)
        if (today !in period) {
            TextButton(onClick = actions.onToday, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(stringResource(R.string.stats_today))
            }
        }
        if (state.cards.isEmpty()) {
            PlaceholderContent(stringResource(R.string.stats_empty), icon = Icons.Outlined.Insights)
        } else {
            StatsList(state, period, actions)
        }
    }
    if (showPicker) {
        DateRangeDialog(
            period = period,
            today = today,
            onDismiss = { showPicker = false },
            onConfirm = { start, end ->
                showPicker = false
                actions.onCustomRange(start, end)
            },
        )
    }
}

@Composable
private fun StatsList(state: StatsUiState, period: StatsPeriod, actions: StatsActions) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(state.cards, key = { it.type.id }) { card ->
            StatsCard(card, onClick = { actions.onOpenType(card.type.id, period) })
        }
        if (state.customFrequencies.isNotEmpty()) {
            item(key = "other-header") {
                Text(
                    text = stringResource(R.string.stats_other_events),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            items(visibleCustomFrequencies(state.customFrequencies, showAll), key = { "custom-${it.textNorm}" }) {
                ListItem(
                    trailingContent = { Text(pluralStringResource(R.plurals.stats_custom_days, it.days, it.days)) },
                ) {
                    Text(it.text)
                }
            }
            if (state.customFrequencies.size > COLLAPSED_CUSTOM_COUNT) {
                item(key = "other-toggle") {
                    TextButton(onClick = { showAll = !showAll }) {
                        Text(
                            if (showAll) {
                                stringResource(R.string.stats_custom_show_less)
                            } else {
                                stringResource(R.string.stats_custom_show_all, state.customFrequencies.size)
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateRangeDialog(
    period: StatsPeriod,
    today: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate, LocalDate) -> Unit,
) {
    val selectable = remember(today) { UpToDate(today) }
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = period.start.toPickerMillis(),
        initialSelectedEndDateMillis = period.end.coerceAtMost(today).toPickerMillis(),
        initialDisplayedMonthMillis = period.end.coerceAtMost(today).toPickerMillis(),
        selectableDates = selectable,
    )
    val picked = pickedRange(state.selectedStartDateMillis, state.selectedEndDateMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(enabled = picked != null, onClick = { picked?.let { onConfirm(it.first, it.second) } }) {
                Text(stringResource(R.string.stats_range_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.stats_range_cancel)) }
        },
    ) {
        DateRangePicker(
            state = state,
            title = { Text(stringResource(R.string.stats_range_title), Modifier.padding(start = 24.dp, top = 16.dp)) },
        )
    }
}

private fun LocalDate.coerceAtMost(max: LocalDate): LocalDate = if (isAfter(max)) max else this

@PreviewLightDark
@Composable
private fun StatsLoadedPreview() {
    TrackerTheme(dynamicColor = false) { Surface { StatsContent(StatsPreviewData.loaded, StatsActions.None) } }
}

@PreviewLightDark
@Composable
private fun StatsCustomPeriodPreview() {
    TrackerTheme(dynamicColor = false) { Surface { StatsContent(StatsPreviewData.custom, StatsActions.None) } }
}

@PreviewLightDark
@Composable
private fun StatsEmptyPreview() {
    TrackerTheme(dynamicColor = false) { Surface { StatsContent(StatsPreviewData.empty, StatsActions.None) } }
}

@PreviewLightDark
@Composable
private fun StatsLoadingPreview() {
    TrackerTheme(dynamicColor = false) { Surface { StatsContent(StatsUiState(), StatsActions.None) } }
}
