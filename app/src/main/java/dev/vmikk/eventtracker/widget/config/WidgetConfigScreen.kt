package dev.vmikk.eventtracker.widget.config

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.ui.components.EventTypeIcon
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import dev.vmikk.eventtracker.widget.MAX_TYPES

/**
 * The widget's type choice — "Automatic" (first types in your order) or a checklist of active types; Save persists via
 * the ViewModel and then calls [onSaved]; close/Back → [onCancel].
 */
@Composable
fun WidgetConfigScreen(
    onSaved: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: WidgetConfigViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnSaved by rememberUpdatedState(onSaved)
    LaunchedEffect(viewModel) { viewModel.saved.collect { currentOnSaved() } }
    BackHandler(onBack = onCancel)
    WidgetConfigContent(
        state = state,
        onAutomatic = viewModel::onAutomaticSelected,
        onChoose = viewModel::onChooseSelected,
        onToggle = viewModel::onTypeToggled,
        onSave = viewModel::onSave,
        onCancel = onCancel,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WidgetConfigContent(
    state: WidgetConfigUiState,
    onAutomatic: () -> Unit,
    onChoose: () -> Unit,
    onToggle: (String) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.widget_config_title)) },
                actions = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.widget_config_close))
                    }
                },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Button(
                    onClick = onSave,
                    enabled = state.canSave,
                    modifier = Modifier.navigationBarsPadding().fillMaxWidth().padding(16.dp).heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.widget_config_save)) }
            }
        },
    ) { padding ->
        if (state.loading) {
            Box(Modifier.padding(padding).fillMaxSize())
        } else {
            Column(
                Modifier.padding(padding).verticalScroll(rememberScrollState()).selectableGroup(),
            ) {
                if (!state.hasTypes) {
                    Text(
                        stringResource(R.string.widget_config_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(16.dp),
                    )
                } else {
                    ModeRow(selected = !state.chooseMode, onClick = onAutomatic, enabled = !state.saving) {
                        Text(
                            stringResource(R.string.widget_config_automatic),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            stringResource(R.string.widget_config_automatic_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ModeRow(selected = state.chooseMode, onClick = onChoose, enabled = !state.saving) {
                        Text(stringResource(R.string.widget_config_choose), style = MaterialTheme.typography.bodyLarge)
                    }
                    if (state.chooseMode) {
                        state.types.orEmpty().forEach { type ->
                            TypeRow(
                                type = type,
                                checked = type.id in state.checkedIds,
                                enabled = state.isEnabled(type.id),
                                onToggle = { onToggle(type.id) },
                            )
                        }
                        Text(
                            pluralStringResource(R.plurals.widget_config_limit_hint, MAX_TYPES, MAX_TYPES),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeRow(selected: Boolean, onClick: () -> Unit, enabled: Boolean, content: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .selectable(selected = selected, enabled = enabled, onClick = onClick, role = Role.RadioButton)
            .padding(PaddingValues(horizontal = 16.dp, vertical = 8.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Spacer(Modifier.width(16.dp))
        Column(verticalArrangement = Arrangement.Center) { content() }
    }
}

@Composable
private fun TypeRow(type: EventType, checked: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(start = 32.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        Spacer(Modifier.width(12.dp))
        EventTypeIcon(emoji = type.emoji, color = type.color)
        Spacer(Modifier.width(12.dp))
        Text(type.name, style = MaterialTheme.typography.bodyLarge)
    }
}

private fun previewType(index: Int, name: String, emoji: String?) = EventType(
    id = "t$index",
    name = name,
    emoji = emoji,
    color = 0xFF43A047.toInt() + index * 0x00101010,
    categoryId = null,
    sortOrder = index,
    archived = false,
    createdAt = 0,
    updatedAt = 0,
)

private val previewTypes = listOf(
    previewType(0, "Workout", "🏋️"),
    previewType(1, "Reading", "📚"),
    previewType(2, "Meditation", null),
    previewType(3, "Walk", "🚶"),
)

@PreviewLightDark
@Composable
private fun AutomaticPreview() = PreviewHost(WidgetConfigUiState(types = previewTypes))

@PreviewLightDark
@Composable
private fun ChoosePreview() =
    PreviewHost(WidgetConfigUiState(types = previewTypes, chooseMode = true, checkedIds = setOf("t0", "t2")))

@PreviewLightDark
@Composable
private fun NoTypesPreview() = PreviewHost(WidgetConfigUiState(types = emptyList()))

@Composable
private fun PreviewHost(state: WidgetConfigUiState) {
    TrackerTheme(dynamicColor = false) {
        WidgetConfigContent(state, onAutomatic = {}, onChoose = {}, onToggle = {}, onSave = {}, onCancel = {})
    }
}
