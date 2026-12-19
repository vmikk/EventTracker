package dev.vmikk.eventtracker.ui.day

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.ValueKind
import dev.vmikk.eventtracker.ui.theme.TrackerTheme

/** Unit suffix for the value field of [type] (minutes for durations). */
@Composable
internal fun unitLabel(type: EventType): String? = when {
    type.valueKind == ValueKind.DURATION -> stringResource(R.string.day_unit_minutes)
    else -> type.valueUnit?.takeIf { it.isNotBlank() }
}

/** Inline prompt shown after an event type with a value was set to "happened". */
@Composable
fun ValuePromptCard(prompt: ValuePromptUi, onSubmit: (Double?) -> Unit, modifier: Modifier = Modifier) {
    var text by remember(prompt) { mutableStateOf(formatForInput(prompt.initialValue)) }
    val parsed = parseDecimal(text)
    val unit = unitLabel(prompt.type)

    Card(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.day_value_prompt_title, prompt.type.name),
                style = MaterialTheme.typography.titleSmall,
            )
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(R.string.day_value_label)) },
                suffix = unit?.let { { Text(it) } },
                isError = text.isNotBlank() && parsed == null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (parsed != null) onSubmit(parsed) }),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                TextButton(onClick = { onSubmit(null) }) { Text(stringResource(R.string.day_action_skip)) }
                TextButton(onClick = { onSubmit(parsed) }, enabled = parsed != null) {
                    Text(stringResource(R.string.day_action_save))
                }
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun ValuePromptCardPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface { ValuePromptCard(ValuePromptUi(DayPreviewData.run, 5.5), onSubmit = {}) }
    }
}
