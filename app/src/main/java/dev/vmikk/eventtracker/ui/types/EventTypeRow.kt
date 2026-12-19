package dev.vmikk.eventtracker.ui.types

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.ValueKind
import dev.vmikk.eventtracker.ui.components.EventTypeIcon
import dev.vmikk.eventtracker.ui.theme.TrackerTheme

/**
 * One event type in the management list.
 *
 * @param dragHandle slot for the drag handle (null for archived rows).
 * @param onMoveUp / [onMoveDown] accessibility alternatives to dragging; null when not applicable.
 */
@Composable
fun EventTypeRow(
    row: EventTypeRowUi,
    onClick: () -> Unit,
    onArchiveToggle: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    dragHandle: (@Composable () -> Unit)? = null,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
) {
    val moveUpLabel = stringResource(R.string.types_move_up)
    val moveDownLabel = stringResource(R.string.types_move_down)
    val type = row.type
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
        leadingContent = { EventTypeIcon(emoji = type.emoji, color = type.color, size = 40.dp) },
        supportingContent = supportingText(row)?.let { text -> { Text(text) } },
        trailingContent = {
            Row {
                dragHandle?.invoke()
                RowMenu(
                    typeName = type.name,
                    archived = type.archived,
                    onArchiveToggle = onArchiveToggle,
                    onDelete = onDelete,
                )
            }
        },
    ) {
        Text(type.name, maxLines = 1)
    }
}

@Composable
private fun supportingText(row: EventTypeRowUi): String? {
    val hint = when (row.type.valueKind) {
        ValueKind.NONE -> null

        ValueKind.NUMBER -> row.type.valueUnit?.let { stringResource(R.string.types_hint_number_unit, it) }
            ?: stringResource(R.string.types_hint_number)

        ValueKind.DURATION -> stringResource(R.string.types_hint_duration)
    }
    val category = row.categoryName
    return when {
        category != null && hint != null -> stringResource(R.string.types_hint_separator, category, hint)
        else -> category ?: hint
    }
}

@Composable
private fun RowMenu(typeName: String, archived: Boolean, onArchiveToggle: () -> Unit, onDelete: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    IconButton(onClick = { expanded = true }) {
        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.types_more_actions, typeName))
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        DropdownMenuItem(
            text = { Text(stringResource(if (archived) R.string.types_unarchive else R.string.types_archive)) },
            onClick = {
                expanded = false
                onArchiveToggle()
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.types_delete), color = MaterialTheme.colorScheme.error) },
            onClick = {
                expanded = false
                onDelete()
            },
        )
    }
}

/** 48dp drag-handle glyph with the type name in its description (the caller adds the drag modifier). */
@Composable
fun DragHandleIcon(typeName: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.DragHandle, contentDescription = stringResource(R.string.types_drag_handle, typeName))
    }
}

internal fun previewType(
    id: String,
    name: String,
    emoji: String? = null,
    kind: ValueKind = ValueKind.NONE,
    unit: String? = null,
    archived: Boolean = false,
) = EventType(
    id = id,
    name = name,
    emoji = emoji,
    color = 0xFF1E88E5.toInt(),
    categoryId = null,
    valueKind = kind,
    valueUnit = unit,
    sortOrder = 0,
    archived = archived,
    createdAt = 0,
    updatedAt = 0,
)

@PreviewLightDark
@Composable
private fun EventTypeRowPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface {
            EventTypeRow(
                row = EventTypeRowUi(previewType("1", "Running", "🏃", ValueKind.NUMBER, "km"), "Fitness"),
                onClick = {},
                onArchiveToggle = {},
                onDelete = {},
                dragHandle = { DragHandleIcon("Running") },
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun EventTypeRowArchivedPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface {
            EventTypeRow(
                row = EventTypeRowUi(previewType("2", "Reading", null, ValueKind.DURATION, archived = true), null),
                onClick = {},
                onArchiveToggle = {},
                onDelete = {},
            )
        }
    }
}
