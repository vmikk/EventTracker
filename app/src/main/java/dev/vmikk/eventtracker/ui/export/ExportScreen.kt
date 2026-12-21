package dev.vmikk.eventtracker.ui.export

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.export.ExportFormat
import dev.vmikk.eventtracker.ui.stats.UpToDate
import dev.vmikk.eventtracker.ui.stats.pickedRange
import dev.vmikk.eventtracker.ui.stats.toPickerMillis
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** User actions of the export screen. The file picker is launched by the screen; it only reports the URI. */
class ExportActions(
    val onBack: () -> Unit,
    val onFormatSelected: (ExportFormat) -> Unit,
    val onAllTime: () -> Unit,
    val onCustomRange: (LocalDate, LocalDate) -> Unit,
    val onExport: () -> Unit,
    val onMessageShown: () -> Unit,
) {
    companion object {
        val None = ExportActions({}, {}, {}, { _, _ -> }, {}, {})
    }
}

/** Export screen that connects [ExportViewModel] state and actions to [ExportContent]. */
@Composable
fun ExportScreen(onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: ExportViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val onResult = { uri: android.net.Uri? -> uri?.let { viewModel.onExportTo(it.toString()) } ?: Unit }
    val jsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ExportFormat.JSON.mimeType),
        onResult,
    )
    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ExportFormat.CSV_WIDE.mimeType),
        onResult,
    )
    val tsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ExportFormat.TSV_WIDE.mimeType),
        onResult,
    )
    val actions = ExportActions(
        onBack = onBack,
        onFormatSelected = viewModel::onFormatSelected,
        onAllTime = viewModel::onAllTime,
        onCustomRange = viewModel::onCustomRange,
        onExport = {
            val name = viewModel.suggestedFileName()
            when (state.format) {
                ExportFormat.JSON -> jsonLauncher.launch(name)
                ExportFormat.CSV_WIDE, ExportFormat.CSV_LONG -> csvLauncher.launch(name)
                ExportFormat.TSV_WIDE -> tsvLauncher.launch(name)
            }
        },
        onMessageShown = viewModel::onMessageShown,
    )
    ExportContent(state = state, actions = actions, modifier = modifier)
}

/** Stateless content of the export screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportContent(state: ExportUiState, actions: ExportActions, modifier: Modifier = Modifier) {
    val snackbarHostState = remember { SnackbarHostState() }
    val messageText = state.message?.let {
        stringResource(
            if (it ==
                ExportMessage.EXPORTED
            ) {
                R.string.export_message_done
            } else {
                R.string.export_message_failed
            },
        )
    }
    LaunchedEffect(state.message) {
        if (messageText != null) {
            snackbarHostState.showSnackbar(messageText)
            actions.onMessageShown()
        }
    }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.export_title)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(4.dp)) {
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SectionHeader(stringResource(R.string.export_section_format))
                Column(Modifier.selectableGroup()) {
                    ExportFormat.entries.forEach { format ->
                        ChoiceRow(
                            selected = format == state.format,
                            title = stringResource(format.titleRes()),
                            detail = stringResource(format.detailRes()),
                            enabled = !state.busy,
                            onSelect = { actions.onFormatSelected(format) },
                        )
                    }
                }
                SectionHeader(stringResource(R.string.export_section_range))
                Column(Modifier.selectableGroup()) {
                    ChoiceRow(
                        selected = state.range == null,
                        title = stringResource(R.string.export_range_all),
                        detail = null,
                        enabled = !state.busy,
                        onSelect = actions.onAllTime,
                    )
                    ChoiceRow(
                        selected = state.range != null,
                        title = stringResource(R.string.export_range_custom),
                        detail = state.range?.let {
                            stringResource(
                                R.string.export_range_selected,
                                formatDate(it.start),
                                formatDate(it.endInclusive),
                            )
                        },
                        enabled = !state.busy,
                        onSelect = { showPicker = true },
                    )
                }
                if (state.range != null) {
                    TextButton(onClick = { showPicker = true }, enabled = !state.busy) {
                        Text(stringResource(R.string.export_range_change))
                    }
                }
            }
            Button(
                onClick = actions.onExport,
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            ) {
                Text(stringResource(R.string.export_action))
            }
        }
    }
    if (showPicker) {
        DateRangeDialog(
            initial = state.range,
            today = state.today,
            onDismiss = { showPicker = false },
            onConfirm = { start, end ->
                showPicker = false
                actions.onCustomRange(start, end)
            },
        )
    }
}

private fun ExportFormat.titleRes(): Int = when (this) {
    ExportFormat.JSON -> R.string.export_format_json
    ExportFormat.CSV_WIDE -> R.string.export_format_csv_wide
    ExportFormat.TSV_WIDE -> R.string.export_format_tsv_wide
    ExportFormat.CSV_LONG -> R.string.export_format_csv_long
}

private fun ExportFormat.detailRes(): Int = when (this) {
    ExportFormat.JSON -> R.string.export_format_json_detail
    ExportFormat.CSV_WIDE -> R.string.export_format_csv_wide_detail
    ExportFormat.TSV_WIDE -> R.string.export_format_tsv_wide_detail
    ExportFormat.CSV_LONG -> R.string.export_format_csv_long_detail
}

private fun formatDate(date: LocalDate): String = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(date)

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 20.dp, bottom = 4.dp).semantics { heading() },
    )
}

@Composable
private fun ChoiceRow(selected: Boolean, title: String, detail: String?, enabled: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Column(Modifier.padding(start = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (detail != null) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateRangeDialog(
    initial: ClosedRange<LocalDate>?,
    today: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate, LocalDate) -> Unit,
) {
    val selectable = remember(today) { UpToDate(today) }
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initial?.start?.toPickerMillis(),
        initialSelectedEndDateMillis = initial?.endInclusive?.toPickerMillis(),
        initialDisplayedMonthMillis = (initial?.endInclusive ?: today).toPickerMillis(),
        selectableDates = selectable,
    )
    val picked = pickedRange(state.selectedStartDateMillis, state.selectedEndDateMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(enabled = picked != null, onClick = { picked?.let { onConfirm(it.first, it.second) } }) {
                Text(stringResource(R.string.export_range_confirm))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.export_range_cancel)) } },
    ) {
        DateRangePicker(
            state = state,
            title = { Text(stringResource(R.string.export_range_title), Modifier.padding(start = 24.dp, top = 16.dp)) },
        )
    }
}

@PreviewLightDark
@Composable
private fun ExportContentPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface {
            ExportContent(
                ExportUiState(
                    format = ExportFormat.CSV_LONG,
                    range = LocalDate.of(2026, 1, 1)..LocalDate.of(2026, 6, 30),
                    today = LocalDate.of(2026, 12, 19),
                ),
                ExportActions.None,
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun ExportBusyPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface { ExportContent(ExportUiState(busy = true, today = LocalDate.of(2026, 12, 19)), ExportActions.None) }
    }
}
