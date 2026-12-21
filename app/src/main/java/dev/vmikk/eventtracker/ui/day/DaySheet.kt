package dev.vmikk.eventtracker.ui.day

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.PropertyValue
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Callbacks of the day sheet content; implemented by [DaySheetViewModel]. */
class DaySheetActions(
    val onPreviousDay: () -> Unit = {},
    val onNextDay: () -> Unit = {},
    val onManageTypes: () -> Unit = {},
    val onChipClick: (String) -> Unit = {},
    val onChipLongClick: (String) -> Unit = {},
    val onValuesSubmit: (typeId: String, values: Map<String, PropertyValue>) -> Unit = { _, _ -> },
    val onValuePromptDismiss: () -> Unit = {},
    val onDetailSave: (
        typeId: String,
        EntryState?,
        count: Int,
        values: Map<String, PropertyValue>,
        note: String?,
    ) -> Unit =
        { _, _, _, _, _ -> },
    val onDetailDismiss: () -> Unit = {},
    val onCustomInputChange: (String) -> Unit = {},
    val onAddCustom: () -> Unit = {},
    val onSuggestionClick: (String) -> Unit = {},
    val onDeleteCustom: (String) -> Unit = {},
    val onConvertCustom: (String) -> Unit = {},
    val onUndoDelete: () -> Unit = {},
    val onMessageShown: () -> Unit = {},
)

/**
 * Modal bottom sheet for one day. The caller owns [date] (prev/next arrows call [onDateChange]); all edits persist
 * immediately via [DaySheetViewModel].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DaySheet(
    date: LocalDate,
    onDateChange: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    onManageEventTypes: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DaySheetViewModel = hiltViewModel(),
) {
    LaunchedEffect(date) { viewModel.setDate(date) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val actions = rememberDaySheetActions(viewModel, date, onDateChange) {
        onDismiss()
        onManageEventTypes()
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
        modifier = modifier,
    ) {
        DaySheetContent(state = state.copy(date = state.date ?: date), actions = actions)
    }
}

/** Wires [DaySheetActions] to [viewModel]; shared by [DaySheet] and [DayPane]. */
@Composable
internal fun rememberDaySheetActions(
    viewModel: DaySheetViewModel,
    date: LocalDate,
    onDateChange: (LocalDate) -> Unit,
    onManageTypes: () -> Unit,
): DaySheetActions = remember(viewModel, date, onDateChange, onManageTypes) {
    DaySheetActions(
        onPreviousDay = { onDateChange(date.minusDays(1)) },
        onNextDay = { onDateChange(date.plusDays(1)) },
        onManageTypes = onManageTypes,
        onChipClick = viewModel::onChipClick,
        onChipLongClick = viewModel::onChipLongClick,
        onValuesSubmit = viewModel::onValuesSubmit,
        onValuePromptDismiss = viewModel::onValuePromptDismiss,
        onDetailSave = viewModel::onDetailSave,
        onDetailDismiss = viewModel::onDetailDismiss,
        onCustomInputChange = viewModel::onCustomInputChange,
        onAddCustom = viewModel::onAddCustom,
        onSuggestionClick = viewModel::onSuggestionClick,
        onDeleteCustom = viewModel::onDeleteCustom,
        onConvertCustom = viewModel::onConvertCustom,
        onUndoDelete = viewModel::onUndoDelete,
        onMessageShown = viewModel::onMessageShown,
    )
}

/** Stateless sheet body: header, chips, value prompt, custom entries; owns the sheet's own snackbar host. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DaySheetContent(state: DaySheetUiState, actions: DaySheetActions, modifier: Modifier = Modifier) {
    val snackbarHostState = remember { SnackbarHostState() }
    val messageText = state.message?.let { messageText(it) }
    val undoLabel = stringResource(R.string.day_message_undo)
    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        val text = messageText ?: return@LaunchedEffect
        if (message is DaySheetMessage.Deleted) {
            val result = snackbarHostState.showSnackbar(
                message = text,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) actions.onUndoDelete()
        } else {
            snackbarHostState.showSnackbar(text)
        }
        actions.onMessageShown()
    }

    Box(modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            DayHeader(state, actions)
            when {
                state.isLoading -> Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) {
                    CircularProgressIndicator()
                }

                state.chips.isEmpty() -> EmptyTypesHint(actions.onManageTypes)

                else -> FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.chips.forEach { chip ->
                        DayChip(
                            chip = chip,
                            onClick = { actions.onChipClick(chip.type.id) },
                            onLongClick = { actions.onChipLongClick(chip.type.id) },
                        )
                    }
                }
            }
            state.valuePrompt?.let { prompt ->
                ValuePromptCard(
                    prompt,
                    onSubmit = { values -> actions.onValuesSubmit(prompt.type.id, values) },
                    onSkip = actions.onValuePromptDismiss,
                )
            }
            if (!state.isLoading) {
                Text(stringResource(R.string.day_custom_title), style = MaterialTheme.typography.titleMedium)
                CustomEntryInput(
                    input = state.customInput,
                    suggestions = state.suggestions,
                    onInputChange = actions.onCustomInputChange,
                    onAdd = actions.onAddCustom,
                    onSuggestionClick = actions.onSuggestionClick,
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.customEntries.forEach { entry ->
                        key(entry.id) {
                            CustomEntryRow(
                                entry = entry,
                                onDelete = { actions.onDeleteCustom(entry.id) },
                                onConvert = { actions.onConvertCustom(entry.id) },
                            )
                        }
                    }
                }
            }
        }
        SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
    }

    state.detailEditor?.let { editor ->
        EntryDetailDialog(
            editor = editor,
            onSave = { newState, count, values, note ->
                actions.onDetailSave(editor.type.id, newState, count, values, note)
            },
            onDismiss = actions.onDetailDismiss,
        )
    }
}

@Composable
private fun DayHeader(state: DaySheetUiState, actions: DaySheetActions) {
    val locale = LocalConfiguration.current.locales[0]
    val dateText = state.date?.let { remember(it, locale) { formatDayHeader(it, locale) } }.orEmpty()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = actions.onPreviousDay) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.day_previous))
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                dateText,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            if (state.isToday) {
                Text(
                    stringResource(R.string.day_today),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        IconButton(onClick = actions.onNextDay) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.day_next))
        }
        IconButton(onClick = actions.onManageTypes) {
            Icon(Icons.Filled.Tune, stringResource(R.string.day_manage_types))
        }
    }
}

@Composable
private fun EmptyTypesHint(onManage: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.day_no_types_title), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.day_no_types_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = onManage, modifier = Modifier.padding(top = 8.dp)) {
            Text(stringResource(R.string.day_no_types_action))
        }
    }
}

@Composable
private fun messageText(message: DaySheetMessage): String = when (message) {
    is DaySheetMessage.Duplicate -> stringResource(R.string.day_message_duplicate, message.text)

    is DaySheetMessage.Deleted -> stringResource(R.string.day_message_deleted, message.entry.text)

    is DaySheetMessage.Converted ->
        pluralStringResource(R.plurals.day_message_converted, message.count, message.typeName, message.count)
}

/** Localized "Tue, 17 Dec 2026". */
internal fun formatDayHeader(date: LocalDate, locale: Locale): String {
    val pattern = DateFormat.getBestDateTimePattern(locale, "EEEdMMMyyyy")
    return DateTimeFormatter.ofPattern(pattern, locale).format(date)
}

@PreviewLightDark
@Composable
private fun DaySheetContentLoadingPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface { DaySheetContent(DaySheetUiState(date = DayPreviewData.date), DaySheetActions()) }
    }
}

@PreviewLightDark
@Composable
private fun DaySheetContentEmptyPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface {
            DaySheetContent(
                DaySheetUiState(date = DayPreviewData.date, isLoading = false),
                DaySheetActions(),
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun DaySheetContentPopulatedPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface { DaySheetContent(DayPreviewData.populated, DaySheetActions()) }
    }
}

@PreviewLightDark
@Composable
private fun DaySheetContentValuePromptPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface {
            DaySheetContent(
                DayPreviewData.populated.copy(valuePrompt = ValuePromptUi(DayPreviewData.run, emptyMap())),
                DaySheetActions(),
            )
        }
    }
}
