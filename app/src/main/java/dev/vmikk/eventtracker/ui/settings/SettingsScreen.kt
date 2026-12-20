package dev.vmikk.eventtracker.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vmikk.eventtracker.BuildConfig
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.ThemeMode
import dev.vmikk.eventtracker.ui.theme.TrackerTheme

@Composable
fun SettingsScreen(
    onManageEventTypes: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenExport: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsContent(
        state = state,
        onThemeModeSelected = viewModel::onThemeModeSelected,
        onDynamicColorChanged = viewModel::onDynamicColorChanged,
        onManageEventTypes = onManageEventTypes,
        onOpenBackup = onOpenBackup,
        onOpenExport = onOpenExport,
        modifier = modifier,
    )
}

@Composable
fun SettingsContent(
    state: SettingsUiState,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onDynamicColorChanged: (Boolean) -> Unit,
    onManageEventTypes: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenExport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_settings)) }) },
    ) { padding ->
        LazyColumn(contentPadding = padding) {
            item { SectionHeader(stringResource(R.string.settings_section_appearance)) }
            item {
                ThemeModeItem(selected = state.themeMode, onSelected = onThemeModeSelected)
            }
            item {
                ListItem(
                    checked = state.dynamicColor,
                    onCheckedChange = onDynamicColorChanged,
                    supportingContent = { Text(stringResource(R.string.settings_dynamic_color_summary)) },
                    leadingContent = { Icon(Icons.Outlined.Palette, contentDescription = null) },
                    trailingContent = { Switch(checked = state.dynamicColor, onCheckedChange = null) },
                ) {
                    Text(stringResource(R.string.settings_dynamic_color))
                }
            }
            item { SectionHeader(stringResource(R.string.settings_section_tracking)) }
            item {
                ListItem(
                    onClick = onManageEventTypes,
                    leadingContent = { Icon(Icons.Outlined.Category, contentDescription = null) },
                    trailingContent = {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                    },
                ) {
                    Text(stringResource(R.string.settings_manage_event_types))
                }
            }
            item { SectionHeader(stringResource(R.string.settings_section_data)) }
            item {
                NavigationItem(
                    Icons.Outlined.Backup,
                    R.string.settings_backup,
                    R.string.settings_backup_summary,
                    onOpenBackup,
                )
            }
            item {
                NavigationItem(
                    Icons.Outlined.FileDownload,
                    R.string.settings_export,
                    R.string.settings_export_summary,
                    onOpenExport,
                )
            }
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
    }
}

@Composable
private fun NavigationItem(icon: ImageVector, title: Int, summary: Int, onClick: () -> Unit) {
    ListItem(
        onClick = onClick,
        supportingContent = { Text(stringResource(summary)) },
        leadingContent = { Icon(icon, contentDescription = null) },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
    ) {
        Text(stringResource(title))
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

@PreviewLightDark
@Composable
private fun SettingsContentPreview() {
    TrackerTheme(dynamicColor = false) {
        SettingsContent(
            state = SettingsUiState(isLoading = false, themeMode = ThemeMode.DARK, dynamicColor = false),
            onThemeModeSelected = {},
            onDynamicColorChanged = {},
            onManageEventTypes = {},
            onOpenBackup = {},
            onOpenExport = {},
        )
    }
}
