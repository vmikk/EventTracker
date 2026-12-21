package dev.vmikk.eventtracker.ui.types

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.OptionDraft
import dev.vmikk.eventtracker.domain.model.PropertyDraft
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import sh.calvin.reorderable.ReorderableColumn

/** Callbacks of the properties section and its dialogs, bundled to keep the editor signatures short. */
data class PropertyActions(
    val onAdd: () -> Unit = {},
    val onEdit: (String) -> Unit = {},
    val onRemove: (String) -> Unit = {},
    val onMove: (Int, Int) -> Unit = { _, _ -> },
    val onSubmit: (PropertyDraft) -> Unit = {},
    val onDismissEditor: () -> Unit = {},
    val onConfirmRemoval: () -> Unit = {},
    val onDismissRemoval: () -> Unit = {},
)

/** String resource id for the display name of a [PropertyKind]. */
internal fun propertyKindLabel(kind: PropertyKind): Int = when (kind) {
    PropertyKind.NUMBER -> R.string.types_kind_number
    PropertyKind.DURATION -> R.string.types_kind_duration
    PropertyKind.BOOLEAN -> R.string.types_kind_boolean
    PropertyKind.SINGLE_CHOICE -> R.string.types_kind_single_choice
    PropertyKind.MULTI_CHOICE -> R.string.types_kind_multi_choice
    PropertyKind.TEXT -> R.string.types_kind_text
}

/** "Number · km", "Single choice · Morning, Evening", with "Hidden" appended for archived properties. */
@Composable
private fun propertySummary(draft: PropertyDraft): String {
    val parts = buildList {
        add(stringResource(propertyKindLabel(draft.kind)))
        if (draft.kind == PropertyKind.NUMBER && !draft.unit.isNullOrBlank()) add(draft.unit)
        if (draft.kind.isChoice) {
            val labels = draft.options.filterNot { it.archived }.map { it.label }
            if (labels.isNotEmpty()) add(labels.joinToString(stringResource(R.string.types_property_options_separator)))
        }
        if (draft.archived) add(stringResource(R.string.types_property_hidden))
    }
    return parts.joinToString(stringResource(R.string.types_property_list_separator))
}

/** The "Properties" part of the editor form: reorderable rows, helper line when empty and the add button. */
@Composable
fun PropertyListSection(rows: List<PropertyRowUi>, actions: PropertyActions, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.types_properties_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        if (rows.isEmpty()) {
            Text(
                stringResource(R.string.types_properties_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            ReorderableColumn(
                list = rows,
                onSettle = { from, to -> actions.onMove(from, to) },
                modifier = Modifier.fillMaxWidth(),
            ) { index, row, _ ->
                key(row.key) {
                    ReorderableItem {
                        PropertyRow(
                            row = row,
                            onClick = { actions.onEdit(row.key) },
                            onRemove = { actions.onRemove(row.key) },
                            dragHandle = {
                                DragHandleIcon(typeName = row.draft.name, modifier = Modifier.draggableHandle())
                            },
                            onMoveUp = if (index > 0) ({ actions.onMove(index, index - 1) }) else null,
                            onMoveDown = if (index < rows.lastIndex) ({ actions.onMove(index, index + 1) }) else null,
                        )
                    }
                }
            }
        }
        OutlinedButton(onClick = actions.onAdd, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Text(stringResource(R.string.types_property_add), modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun PropertyRow(
    row: PropertyRowUi,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    dragHandle: @Composable () -> Unit,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val moveUpLabel = stringResource(R.string.types_move_up)
    val moveDownLabel = stringResource(R.string.types_move_down)
    val name = row.draft.name
    ListItem(
        onClick = onClick,
        modifier = modifier.semantics {
            customActions = listOfNotNull(
                onMoveUp?.let { action ->
                    CustomAccessibilityAction(moveUpLabel) {
                        action()
                        true
                    }
                },
                onMoveDown?.let { action ->
                    CustomAccessibilityAction(moveDownLabel) {
                        action()
                        true
                    }
                },
            )
        },
        supportingContent = {
            Text(propertySummary(row.draft), maxLines = 2, overflow = TextOverflow.Ellipsis)
        },
        trailingContent = {
            Row {
                IconButton(onClick = onRemove) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = stringResource(R.string.types_property_remove, name),
                    )
                }
                dragHandle()
            }
        },
    ) {
        Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Sample property rows for previews. */
internal val previewProperties = listOf(
    PropertyRowUi("p1", PropertyDraft("p1", "Distance", PropertyKind.NUMBER, unit = "km"), valueCount = 12),
    PropertyRowUi(
        "p2",
        PropertyDraft(
            "p2",
            "Time of day",
            PropertyKind.SINGLE_CHOICE,
            options = listOf(OptionDraft("o1", "Morning"), OptionDraft("o2", "Evening")),
        ),
    ),
    PropertyRowUi("p3", PropertyDraft("p3", "With friends", PropertyKind.BOOLEAN, archived = true)),
)

@PreviewLightDark
@Composable
private fun PropertyListPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface {
            PropertyListSection(
                rows = previewProperties,
                actions = PropertyActions(),
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun PropertyListEmptyPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface {
            PropertyListSection(rows = emptyList(), actions = PropertyActions(), modifier = Modifier.padding(16.dp))
        }
    }
}
