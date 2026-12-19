package dev.vmikk.eventtracker.ui.day

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.PropertyValue
import dev.vmikk.eventtracker.ui.theme.TrackerTheme

/** Inline prompt shown after an event type with properties was set to "happened". */
@Composable
fun ValuePromptCard(
    prompt: ValuePromptUi,
    onSubmit: (Map<String, PropertyValue>) -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var form by remember(prompt) {
        mutableStateOf(PropertyForm.create(prompt.type.activeProperties, prompt.initialValues))
    }

    Card(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(R.string.day_value_prompt_title, prompt.type.name),
                style = MaterialTheme.typography.titleSmall,
            )
            PropertyInputs(
                form = form,
                onFormChange = { form = it },
                onDone = { onSubmit(form.toValues()) },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                TextButton(onClick = onSkip) { Text(stringResource(R.string.day_action_skip)) }
                TextButton(onClick = { onSubmit(form.toValues()) }, enabled = form.isValid) {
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
        Surface {
            ValuePromptCard(ValuePromptUi(DayPreviewData.reading, emptyMap()), onSubmit = {}, onSkip = {})
        }
    }
}

@PreviewLightDark
@Composable
private fun ValuePromptCardSeveralPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface {
            ValuePromptCard(
                ValuePromptUi(DayPreviewData.runFull, DayPreviewData.runValues),
                onSubmit = {},
                onSkip = {},
            )
        }
    }
}
