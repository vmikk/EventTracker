package dev.vmikk.eventtracker.ui.day

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.ui.theme.TrackerTheme

/**
 * One input row per property of [form], labelled with the property name. Stateless: every edit is reported through
 * [onFormChange] as a new form. [onDone] is called when the keyboard's Done action is used on the last text field.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PropertyInputs(
    form: PropertyForm,
    onFormChange: (PropertyForm) -> Unit,
    modifier: Modifier = Modifier,
    onDone: () -> Unit = {},
) {
    val summaryText = rememberSummaryText()
    val lastTextId = form.fields.lastOrNull { it.property.kind.usesText }?.property?.id
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        form.fields.forEach { field ->
            val property = field.property
            val id = property.id
            when (property.kind) {
                PropertyKind.NUMBER, PropertyKind.DURATION, PropertyKind.TEXT -> {
                    val isLast = id == lastTextId
                    val supporting = when (field.error) {
                        FieldError.INVALID_NUMBER -> stringResource(R.string.day_property_error_number)
                        FieldError.INVALID_DURATION -> stringResource(R.string.day_property_error_duration)
                        null -> field.parsedMinutes?.let { formatDuration(it, summaryText) }
                    }
                    OutlinedTextField(
                        value = field.text,
                        onValueChange = { onFormChange(form.withText(id, it)) },
                        label = { Text(property.name) },
                        placeholder = if (property.kind == PropertyKind.DURATION) {
                            { Text(stringResource(R.string.day_property_duration_hint)) }
                        } else {
                            null
                        },
                        suffix = property.unit?.takeIf { property.kind == PropertyKind.NUMBER && it.isNotBlank() }
                            ?.let { unit -> { Text(unit) } },
                        supportingText = supporting?.let { message -> { Text(message) } },
                        isError = field.error != null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (property.kind == PropertyKind.NUMBER) {
                                KeyboardType.Decimal
                            } else {
                                KeyboardType.Text
                            },
                            imeAction = if (isLast) ImeAction.Done else ImeAction.Next,
                        ),
                        keyboardActions = KeyboardActions(onDone = { if (form.isValid) onDone() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                PropertyKind.BOOLEAN -> LabeledChips(property.name) {
                    FilterChip(
                        selected = field.flag == true,
                        onClick = { onFormChange(form.toggleFlag(id, true)) },
                        label = { Text(stringResource(R.string.day_property_yes)) },
                    )
                    FilterChip(
                        selected = field.flag == false,
                        onClick = { onFormChange(form.toggleFlag(id, false)) },
                        label = { Text(stringResource(R.string.day_property_no)) },
                    )
                }

                PropertyKind.SINGLE_CHOICE, PropertyKind.MULTI_CHOICE -> LabeledChips(property.name) {
                    field.visibleOptions.forEach { option ->
                        FilterChip(
                            selected = option.id in field.selected,
                            onClick = { onFormChange(form.toggleOption(id, option.id)) },
                            label = { Text(option.label) },
                        )
                    }
                }
            }
        }
    }
}

private val PropertyKind.usesText: Boolean
    get() = this == PropertyKind.NUMBER || this == PropertyKind.DURATION || this == PropertyKind.TEXT

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabeledChips(label: String, chips: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { chips() }
    }
}

@PreviewLightDark
@Composable
private fun PropertyInputsPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface {
            PropertyInputs(
                form = PropertyForm.create(DayPreviewData.runFull.activeProperties, DayPreviewData.runValues),
                onFormChange = {},
            )
        }
    }
}
