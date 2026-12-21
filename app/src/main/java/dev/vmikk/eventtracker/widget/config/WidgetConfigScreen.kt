package dev.vmikk.eventtracker.widget.config

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.ui.components.EventTypeIcon
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import dev.vmikk.eventtracker.ui.types.DragHandleIcon
import dev.vmikk.eventtracker.widget.MAX_TYPES
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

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
        onMove = viewModel::onMove,
        onShowTextChanged = viewModel::onShowTextChanged,
        onSave = viewModel::onSave,
        onCancel = onCancel,
        modifier = modifier,
    )
}

/** Stateless content of the widget configuration screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WidgetConfigContent(
    state: WidgetConfigUiState,
    onAutomatic: () -> Unit,
    onChoose: () -> Unit,
    onToggle: (String) -> Unit,
    onMove: (Int, Int) -> Unit,
    onShowTextChanged: (Boolean) -> Unit,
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
            ConfigList(state, padding, onAutomatic, onChoose, onToggle, onMove, onShowTextChanged)
        }
    }
}

@Composable
private fun ConfigList(
    state: WidgetConfigUiState,
    padding: PaddingValues,
    onAutomatic: () -> Unit,
    onChoose: () -> Unit,
    onToggle: (String) -> Unit,
    onMove: (Int, Int) -> Unit,
    onShowTextChanged: (Boolean) -> Unit,
) {
    val listState = rememberLazyListState()
    val chosen = state.chosenTypes
    // Only rows of the chosen list are reorderable; map their keys back to indices in `chosen`.
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val fromIndex = chosen.indexOfFirst { it.id == from.key }
        val toIndex = chosen.indexOfFirst { it.id == to.key }
        if (fromIndex >= 0 && toIndex >= 0) onMove(fromIndex, toIndex)
    }
    LazyColumn(state = listState, contentPadding = padding, modifier = Modifier.fillMaxSize()) {
        if (!state.hasTypes) {
            item(key = KEY_EMPTY) {
                Text(
                    stringResource(R.string.widget_config_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(16.dp),
                )
            }
            return@LazyColumn
        }
        item(key = KEY_SHOW_TEXT) {
            ShowTextRow(checked = state.showText, enabled = !state.saving, onChange = onShowTextChanged)
        }
        item(key = KEY_MODES) {
            Column(Modifier.selectableGroup()) {
                ModeRow(selected = !state.chooseMode, onClick = onAutomatic, enabled = !state.saving) {
                    Text(stringResource(R.string.widget_config_automatic), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.widget_config_automatic_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ModeRow(selected = state.chooseMode, onClick = onChoose, enabled = !state.saving) {
                    Text(stringResource(R.string.widget_config_choose), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        if (!state.chooseMode) return@LazyColumn
        if (chosen.isNotEmpty()) {
            item(key = KEY_CHOSEN_HEADER) { SectionHeader(stringResource(R.string.widget_config_on_widget)) }
            itemsIndexed(chosen, key = { _, type -> type.id }) { index, type ->
                ReorderableItem(reorderState, key = type.id) {
                    TypeRow(
                        type = type,
                        checked = true,
                        enabled = state.isEnabled(type.id),
                        onToggle = { onToggle(type.id) },
                        dragHandle = {
                            DragHandleIcon(typeName = type.name, modifier = Modifier.draggableHandle())
                        },
                        onMoveUp = if (index > 0) ({ onMove(index, index - 1) }) else null,
                        onMoveDown = if (index < chosen.lastIndex) ({ onMove(index, index + 1) }) else null,
                    )
                }
            }
        }
        val others = state.otherTypes
        if (others.isNotEmpty()) {
            item(key = KEY_OTHERS_HEADER) {
                SectionHeader(
                    stringResource(
                        if (chosen.isEmpty()) R.string.widget_config_pick_types else R.string.widget_config_other_types,
                    ),
                )
            }
            items(others, key = { it.id }) { type ->
                TypeRow(
                    type = type,
                    checked = false,
                    enabled = state.isEnabled(type.id),
                    onToggle = { onToggle(type.id) },
                )
            }
        }
        item(key = KEY_HINT) {
            Text(
                pluralStringResource(R.plurals.widget_config_limit_hint, MAX_TYPES, MAX_TYPES),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 32.dp, end = 16.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
    )
}

@Composable
private fun ShowTextRow(checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange)
            .padding(PaddingValues(horizontal = 16.dp, vertical = 8.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        Spacer(Modifier.width(16.dp))
        Column(verticalArrangement = Arrangement.Center) {
            Text(stringResource(R.string.widget_config_show_text), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(R.string.widget_config_show_text_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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

/**
 * One type with its checkbox (the whole row toggles). Chosen rows also get a drag handle and, for TalkBack, "Move
 * up" / "Move down" custom actions.
 */
@Composable
private fun TypeRow(
    type: EventType,
    checked: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
    dragHandle: (@Composable () -> Unit)? = null,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
) {
    val moveUpLabel = stringResource(R.string.types_move_up)
    val moveDownLabel = stringResource(R.string.types_move_down)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(MaterialTheme.colorScheme.surface)
            .padding(start = 32.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = { onToggle() })
                .semantics {
                    customActions = listOfNotNull(
                        onMoveUp?.let { action -> CustomAccessibilityAction(moveUpLabel) { action().let { true } } },
                        onMoveDown?.let { action ->
                            CustomAccessibilityAction(moveDownLabel) { action().let { true } }
                        },
                    )
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
            Spacer(Modifier.width(12.dp))
            EventTypeIcon(emoji = type.emoji, color = type.color)
            Spacer(Modifier.width(12.dp))
            Text(type.name, style = MaterialTheme.typography.bodyLarge)
        }
        dragHandle?.invoke()
    }
}

private const val KEY_EMPTY = "empty"
private const val KEY_SHOW_TEXT = "show-text"
private const val KEY_MODES = "modes"
private const val KEY_CHOSEN_HEADER = "chosen-header"
private const val KEY_OTHERS_HEADER = "others-header"
private const val KEY_HINT = "hint"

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
    PreviewHost(WidgetConfigUiState(types = previewTypes, chooseMode = true, chosenIds = listOf("t2", "t0")))

@PreviewLightDark
@Composable
private fun NoTypesPreview() = PreviewHost(WidgetConfigUiState(types = emptyList()))

@Composable
private fun PreviewHost(state: WidgetConfigUiState) {
    TrackerTheme(dynamicColor = false) {
        WidgetConfigContent(
            state,
            onAutomatic = {},
            onChoose = {},
            onToggle = {},
            onMove = { _, _ -> },
            onShowTextChanged = {},
            onSave = {},
            onCancel = {},
        )
    }
}
