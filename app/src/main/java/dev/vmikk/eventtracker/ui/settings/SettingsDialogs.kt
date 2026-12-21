package dev.vmikk.eventtracker.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.ui.components.EventTypeIcon
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/** The seven days in [locale] order, starting from the locale's first day of the week. */
internal fun weekDaysInLocaleOrder(locale: Locale): List<DayOfWeek> {
    val first = WeekFields.of(locale).firstDayOfWeek
    return List(DAYS_IN_WEEK) { first.plus(it.toLong()) }
}

/** Full name of this day of the week in [locale]. */
internal fun DayOfWeek.localizedName(locale: Locale): String = getDisplayName(TextStyle.FULL, locale)

private const val DAYS_IN_WEEK = 7

/** "Week starts on" picker: "Device default (<day>)" followed by the seven days in locale order. */
@Composable
internal fun WeekStartDialog(
    selected: DayOfWeek?,
    locale: Locale,
    onSelected: (DayOfWeek?) -> Unit,
    onDismiss: () -> Unit,
) {
    val localeFirst = WeekFields.of(locale).firstDayOfWeek
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_week_start)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                RadioRow(
                    selected = selected == null,
                    onClick = { onSelected(null) },
                ) {
                    Text(
                        stringResource(
                            R.string.settings_week_start_device_default,
                            localeFirst.localizedName(locale),
                        ),
                    )
                }
                weekDaysInLocaleOrder(locale).forEach { day ->
                    RadioRow(selected = selected == day, onClick = { onSelected(day) }) {
                        Text(day.localizedName(locale))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_action_cancel)) } },
    )
}

/** Quick Settings tile type picker: "None" plus the active types. */
@Composable
internal fun TileTypeDialog(
    selectedId: String?,
    types: List<TileTypeUi>,
    onSelected: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_tile_dialog_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                RadioRow(selected = selectedId == null, onClick = { onSelected(null) }) {
                    Text(stringResource(R.string.settings_tile_none))
                }
                types.forEach { type ->
                    RadioRow(selected = selectedId == type.id, onClick = { onSelected(type.id) }) {
                        EventTypeIcon(emoji = type.emoji, color = type.color)
                        Text(type.name, modifier = Modifier.padding(start = 12.dp))
                    }
                }
                if (types.isEmpty()) {
                    Text(
                        stringResource(R.string.settings_tile_no_types),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_action_cancel)) } },
    )
}

/** Offer to add the tile to Quick Settings after a type was chosen. */
@Composable
internal fun AddTileDialog(onAdd: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_tile_add_title)) },
        text = { Text(stringResource(R.string.settings_tile_add_text)) },
        confirmButton = { TextButton(onClick = onAdd) { Text(stringResource(R.string.settings_tile_add)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_tile_not_now)) } },
    )
}

/** Reminder time picker (Material 3 [TimePicker]); [is24Hour] picks the dial/clock style. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReminderTimeDialog(
    initial: LocalTime,
    is24Hour: Boolean,
    onConfirm: (LocalTime) -> Unit,
    onDismiss: () -> Unit,
) {
    val pickerState = rememberTimePickerState(
        initialHour = initial.hour,
        initialMinute = initial.minute,
        is24Hour = is24Hour,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_reminder_time_dialog_title)) },
        text = { TimePicker(state = pickerState) },
        confirmButton = {
            TextButton(onClick = { onConfirm(LocalTime.of(pickerState.hour, pickerState.minute)) }) {
                Text(stringResource(R.string.settings_action_ok))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_action_cancel)) } },
    )
}

@Composable
private fun RadioRow(selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(end = 12.dp))
        content()
    }
}

private val previewTypes = listOf(
    TileTypeUi("a", "Workout", "🏋️", 0xFF43A047.toInt()),
    TileTypeUi("b", "Reading", null, 0xFF1E88E5.toInt()),
)

@PreviewLightDark
@Composable
private fun WeekStartDialogPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface { WeekStartDialog(DayOfWeek.MONDAY, Locale.US, {}, {}) }
    }
}

@PreviewLightDark
@Composable
private fun TileTypeDialogPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface { TileTypeDialog("a", previewTypes, {}, {}) }
    }
}

@PreviewLightDark
@Composable
private fun AddTileDialogPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface { AddTileDialog({}, {}) }
    }
}

@PreviewLightDark
@Composable
private fun ReminderTimeDialogPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface { ReminderTimeDialog(LocalTime.of(20, 0), is24Hour = true, onConfirm = {}, onDismiss = {}) }
    }
}
