package dev.vmikk.eventtracker.ui.types

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.EventTypePalette
import dev.vmikk.eventtracker.ui.theme.TrackerTheme

/** Swatch grid of the curated palette plus a "custom" swatch that opens [onCustomClick]. */
@Composable
fun ColorPicker(selected: Int, onSelected: (Int) -> Unit, onCustomClick: () -> Unit, modifier: Modifier = Modifier) {
    val isCustom = selected !in EventTypePalette.colors
    val names = stringArrayResource(R.array.types_color_names)
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        EventTypePalette.colors.forEachIndexed { index, color ->
            ColorSwatch(
                color = color,
                selected = color == selected,
                description = names.getOrNull(index) ?: stringResource(R.string.types_color_option, index + 1),
                onClick = { onSelected(color) },
            )
        }
        ColorSwatch(
            color = if (isCustom) selected else null,
            selected = isCustom,
            description = stringResource(R.string.types_color_custom),
            onClick = onCustomClick,
        )
    }
}

/** 48dp touch target containing a 36dp round swatch; a null [color] renders the "custom" palette icon. */
@Composable
private fun ColorSwatch(color: Int?, selected: Boolean, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.size(36.dp),
            shape = CircleShape,
            color = if (color != null) Color(color) else MaterialTheme.colorScheme.surfaceContainerHighest,
            border = if (selected) {
                BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface)
            } else {
                null
            },
        ) {
            Box(contentAlignment = Alignment.Center) {
                when {
                    selected && color != null ->
                        Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White)

                    color == null -> Icon(Icons.Outlined.Palette, contentDescription = null)

                    else -> Unit
                }
            }
        }
    }
}

/** HSV slider dialog for a custom color. */
@Composable
fun CustomColorDialog(initial: Int, onConfirm: (Int) -> Unit, onDismiss: () -> Unit) {
    val start = remember(initial) { HsvColor.fromArgb(initial) }
    val hue = rememberSliderState(value = start.hue, trackRange = 0f..HUE_MAX)
    val saturation = rememberSliderState(value = start.saturation, trackRange = 0f..1f)
    val brightness = rememberSliderState(value = start.value)
    val current = HsvColor(hue.value, saturation.value, brightness.value).toArgb()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.types_color_custom_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .size(56.dp)
                        .clip(MaterialTheme.shapes.large)
                        .background(Color(current)),
                )
                LabeledSlider(stringResource(R.string.types_color_hue), hue)
                LabeledSlider(stringResource(R.string.types_color_saturation), saturation)
                LabeledSlider(stringResource(R.string.types_color_brightness), brightness)
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(current) }) { Text(stringResource(R.string.types_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.types_cancel)) }
        },
    )
}

@Composable
private fun LabeledSlider(label: String, state: SliderState) {
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Slider(state = state, onValueChange = { state.value = it })
    }
}

private const val HUE_MAX = 360f

@PreviewLightDark
@Composable
private fun ColorPickerPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface {
            ColorPicker(selected = EventTypePalette.colors[2], onSelected = {}, onCustomClick = {})
        }
    }
}

@PreviewLightDark
@Composable
private fun ColorPickerCustomPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface {
            ColorPicker(selected = 0xFF123456.toInt(), onSelected = {}, onCustomClick = {})
        }
    }
}

@PreviewLightDark
@Composable
private fun CustomColorDialogPreview() {
    TrackerTheme(dynamicColor = false) {
        CustomColorDialog(initial = 0xFF1E88E5.toInt(), onConfirm = {}, onDismiss = {})
    }
}
