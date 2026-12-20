package dev.vmikk.eventtracker.ui.settings

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ViewModule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.BuildConfig
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.AppSettings
import dev.vmikk.eventtracker.domain.model.ThemeMode
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** Everything the settings screen can ask for; wired by [SettingsScreen] to the ViewModel and the system. */
data class SettingsActions(
    val onThemeModeSelected: (ThemeMode) -> Unit = {},
    val onDynamicColorChanged: (Boolean) -> Unit = {},
    val onWeekStartSelected: (DayOfWeek?) -> Unit = {},
    val onMaxMarkersChanged: (Int) -> Unit = {},
    val onManageEventTypes: () -> Unit = {},
    val onTileTypeSelected: (String?) -> Unit = {},
    val onAddTile: () -> Unit = {},
    val onReminderToggled: (Boolean) -> Unit = {},
    val onReminderTimeChanged: (LocalTime) -> Unit = {},
    val onOpenNotificationSettings: () -> Unit = {},
    val onAppLockToggled: (Boolean) -> Unit = {},
    val onOpenBackup: () -> Unit = {},
    val onOpenExport: () -> Unit = {},
)

/** Dialogs opened from the settings list. */
internal enum class SettingsDialog { WEEK_START, TILE_TYPE, ADD_TILE, REMINDER_TIME }

internal fun LazyListScope.appearanceSection(state: SettingsUiState, actions: SettingsActions) {
    item { SectionHeader(stringResource(R.string.settings_section_appearance)) }
    item { ThemeModeItem(selected = state.themeMode, onSelected = actions.onThemeModeSelected) }
    item {
        ListItem(
            checked = state.dynamicColor,
            onCheckedChange = actions.onDynamicColorChanged,
            supportingContent = { Text(stringResource(R.string.settings_dynamic_color_summary)) },
            leadingContent = { Icon(Icons.Outlined.Palette, contentDescription = null) },
            trailingContent = { Switch(checked = state.dynamicColor, onCheckedChange = null) },
        ) {
            Text(stringResource(R.string.settings_dynamic_color))
        }
    }
}

internal fun LazyListScope.calendarSection(
    state: SettingsUiState,
    locale: Locale,
    actions: SettingsActions,
    onShowDialog: (SettingsDialog) -> Unit,
) {
    item { SectionHeader(stringResource(R.string.settings_section_calendar)) }
    item {
        val summary = state.weekStart?.localizedName(locale)
            ?: stringResource(
                R.string.settings_week_start_device_default,
                weekDaysInLocaleOrder(locale).first().localizedName(locale),
            )
        ClickableItem(
            icon = Icons.Outlined.CalendarMonth,
            title = stringResource(R.string.settings_week_start),
            summary = summary,
            onClick = { onShowDialog(SettingsDialog.WEEK_START) },
        )
    }
    item { MarkersItem(value = state.maxMarkersPerCell, onValueChangeFinished = actions.onMaxMarkersChanged) }
}

internal fun LazyListScope.trackingSection(
    state: SettingsUiState,
    actions: SettingsActions,
    onShowDialog: (SettingsDialog) -> Unit,
) {
    item { SectionHeader(stringResource(R.string.settings_section_tracking)) }
    item {
        ClickableItem(
            icon = Icons.Outlined.Category,
            title = stringResource(R.string.settings_manage_event_types),
            summary = null,
            onClick = actions.onManageEventTypes,
        )
    }
    item {
        val tile = state.tileType
        val summary = when {
            tile == null -> stringResource(R.string.settings_tile_not_set)
            tile.emoji.isNullOrBlank() -> stringResource(R.string.settings_tile_summary_no_emoji, tile.name)
            else -> stringResource(R.string.settings_tile_summary, tile.emoji, tile.name)
        }
        ClickableItem(
            icon = Icons.Outlined.ViewModule,
            title = stringResource(R.string.settings_tile),
            summary = summary,
            onClick = { onShowDialog(SettingsDialog.TILE_TYPE) },
        )
    }
}

internal fun LazyListScope.remindersSection(
    state: SettingsUiState,
    notificationsGranted: Boolean,
    actions: SettingsActions,
    onShowDialog: (SettingsDialog) -> Unit,
) {
    item { SectionHeader(stringResource(R.string.settings_section_reminders)) }
    item {
        ListItem(
            checked = state.remindersEnabled,
            onCheckedChange = actions.onReminderToggled,
            supportingContent = { Text(stringResource(R.string.settings_reminder_off_summary)) },
            leadingContent = { Icon(Icons.Outlined.Notifications, contentDescription = null) },
            trailingContent = { Switch(checked = state.remindersEnabled, onCheckedChange = null) },
        ) {
            Text(stringResource(R.string.settings_reminder))
        }
    }
    val time = state.reminderTime
    if (time != null) {
        item {
            ClickableItem(
                icon = Icons.Outlined.Schedule,
                title = stringResource(R.string.settings_reminder_time),
                summary = stringResource(R.string.settings_reminder_time_summary, formatReminderTime(time)),
                onClick = { onShowDialog(SettingsDialog.REMINDER_TIME) },
            )
        }
    }
    val showWarning = state.reminderPermissionNeeded || (time != null && !notificationsGranted)
    if (showWarning) {
        item { NotificationWarning(onOpenSettings = actions.onOpenNotificationSettings) }
    }
}

internal fun LazyListScope.securitySection(state: SettingsUiState, actions: SettingsActions) {
    item { SectionHeader(stringResource(R.string.settings_section_security)) }
    item {
        val enabled = state.appLockAvailable || state.appLockEnabled
        ListItem(
            checked = state.appLockEnabled,
            onCheckedChange = actions.onAppLockToggled,
            enabled = enabled,
            supportingContent = {
                Text(
                    stringResource(
                        if (state.appLockAvailable) {
                            R.string.settings_app_lock_summary
                        } else {
                            R.string.settings_app_lock_unavailable
                        },
                    ),
                )
            },
            leadingContent = { Icon(Icons.Outlined.Fingerprint, contentDescription = null) },
            trailingContent = { Switch(checked = state.appLockEnabled, onCheckedChange = null, enabled = enabled) },
        ) {
            Text(stringResource(R.string.settings_app_lock))
        }
    }
}

internal fun LazyListScope.dataSection(actions: SettingsActions) {
    item { SectionHeader(stringResource(R.string.settings_section_data)) }
    item {
        ClickableItem(
            icon = Icons.Outlined.Backup,
            title = stringResource(R.string.settings_backup),
            summary = stringResource(R.string.settings_backup_summary),
            onClick = actions.onOpenBackup,
        )
    }
    item {
        ClickableItem(
            icon = Icons.Outlined.FileDownload,
            title = stringResource(R.string.settings_export),
            summary = stringResource(R.string.settings_export_summary),
            onClick = actions.onOpenExport,
        )
    }
}

internal fun LazyListScope.aboutSection() {
    item { SectionHeader(stringResource(R.string.settings_section_about)) }
    item {
        ListItem(
            supportingContent = { Text(BuildConfig.VERSION_NAME) },
            leadingContent = { Icon(Icons.Outlined.Info, contentDescription = null) },
        ) {
            Text(stringResource(R.string.settings_version))
        }
    }
}

/** Reminder time in the device's 12h/24h style and locale. */
@Composable
internal fun formatReminderTime(time: LocalTime): String {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val skeleton = if (DateFormat.is24HourFormat(context)) "Hm" else "hm"
    return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(time)
}

@Composable
private fun ClickableItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    summary: String?,
    onClick: () -> Unit,
) {
    ListItem(
        onClick = onClick,
        supportingContent = summary?.let { { Text(it) } },
        leadingContent = { Icon(icon, contentDescription = null) },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
    ) {
        Text(title)
    }
}

@Composable
private fun MarkersItem(value: Int, onValueChangeFinished: (Int) -> Unit) {
    val range = AppSettings.MAX_MARKERS_RANGE
    var dragging by remember(value) { mutableFloatStateOf(value.toFloat()) }
    val description = stringResource(R.string.settings_markers_slider_description)
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Tune, contentDescription = null)
                Text(
                    text = stringResource(R.string.settings_markers),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 16.dp),
                )
            }
            Text(
                text = stringResource(R.string.settings_markers_summary, dragging.roundToInt()),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        Slider(
            value = dragging,
            onValueChange = { dragging = it },
            onValueChangeFinished = { onValueChangeFinished(dragging.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = range.last - range.first - 1,
            modifier = Modifier.semantics { contentDescription = description },
        )
    }
}

@Composable
private fun NotificationWarning(onOpenSettings: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Text(
            text = stringResource(R.string.settings_reminder_permission_title),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
        )
        Text(
            text = stringResource(R.string.settings_reminder_permission_text),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        TextButton(onClick = onOpenSettings, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp)) {
            Text(stringResource(R.string.settings_reminder_open_settings))
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun ThemeModeItem(selected: ThemeMode, onSelected: (ThemeMode) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            text = stringResource(R.string.settings_theme),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        val modes = ThemeMode.entries
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            modes.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = mode == selected,
                    onClick = { onSelected(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                ) {
                    Text(stringResource(mode.labelRes()))
                }
            }
        }
    }
}

private fun ThemeMode.labelRes(): Int = when (this) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}
