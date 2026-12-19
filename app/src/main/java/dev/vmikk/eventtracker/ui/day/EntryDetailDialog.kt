package dev.vmikk.eventtracker.ui.day

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.ValueKind
import dev.vmikk.eventtracker.ui.components.EventTypeIcon
import dev.vmikk.eventtracker.ui.theme.TrackerTheme

/** Long-press editor for one day entry: state, count, value (typed types only) and note. */
@Composable
fun EntryDetailDialog(
    editor: EntryDetailUi,
    onSave: (state: EntryState?, count: Int, value: Double?, note: String?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var state by remember(editor) { mutableStateOf(editor.state) }
    var count by remember(editor) { mutableIntStateOf(editor.count) }
    var valueText by remember(editor) { mutableStateOf(formatForInput(editor.value)) }
    var note by remember(editor) { mutableStateOf(editor.note.orEmpty()) }

    val hasValue = editor.type.valueKind != ValueKind.NONE
    val valid = isValidDecimalInput(valueText)
    val options = listOf(
        null to R.string.day_detail_state_unset,
        EntryState.HAPPENED to R.string.day_detail_state_happened,
        EntryState.NOT_HAPPENED to R.string.day_detail_state_not_happened,
    )

    AlertDialog(
        modifier = modifier,
        onDismissRequest = onDismiss,
        icon = { EventTypeIcon(editor.type.emoji, editor.type.color, size = 36.dp) },
        title = { Text(editor.type.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    options.forEachIndexed { index, (option, label) ->
                        SegmentedButton(
                            selected = state == option,
                            onClick = { state = option },
                            shape = SegmentedButtonDefaults.itemShape(index, options.size),
                        ) { Text(stringResource(label), maxLines = 2) }
                    }
                }
                if (state == EntryState.HAPPENED) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.day_detail_count),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { count = (count - 1).coerceAtLeast(1) }, enabled = count > 1) {
                            Icon(Icons.Filled.Remove, stringResource(R.string.day_detail_count_decrease))
                        }
                        Text(count.toString(), style = MaterialTheme.typography.titleMedium)
                        IconButton(onClick = { count += 1 }) {
                            Icon(Icons.Filled.Add, stringResource(R.string.day_detail_count_increase))
                        }
                    }
                    if (hasValue) {
                        OutlinedTextField(
                            value = valueText,
                            onValueChange = { valueText = it },
                            label = { Text(stringResource(R.string.day_value_label)) },
                            suffix = unitLabel(editor.type)?.let { { Text(it) } },
                            isError = !valid,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(stringResource(R.string.day_detail_note)) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(state, count, parseDecimal(valueText), note) }, enabled = valid) {
                Text(stringResource(R.string.day_action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.day_action_cancel)) }
        },
    )
}

@PreviewLightDark
@Composable
private fun EntryDetailDialogPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface {
            EntryDetailDialog(
                editor = EntryDetailUi(DayPreviewData.run, EntryState.HAPPENED, 2, 5.5, "Morning loop"),
                onSave = { _, _, _, _ -> },
                onDismiss = {},
            )
        }
    }
}
