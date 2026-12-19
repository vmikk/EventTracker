package dev.vmikk.eventtracker.ui.types

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.OptionDraft
import dev.vmikk.eventtracker.domain.model.PropertyDraft
import dev.vmikk.eventtracker.domain.model.PropertyError
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.ui.theme.TrackerTheme

/**
 * Add/edit dialog of one property. In-progress edits live in local state keyed on [editor]'s key and initial draft;
 * the ViewModel validates the submitted [PropertyDraft] and reports problems back through [PropertyEditorUi.error].
 */
@Composable
fun PropertyEditorDialog(editor: PropertyEditorUi, onSubmit: (PropertyDraft) -> Unit, onDismiss: () -> Unit) {
    var name by remember(editor.key, editor.initial) { mutableStateOf(editor.initial.name) }
    var kind by remember(editor.key, editor.initial) { mutableStateOf(editor.initial.kind) }
    var unit by remember(editor.key, editor.initial) { mutableStateOf(editor.initial.unit.orEmpty()) }
    var archived by remember(editor.key, editor.initial) { mutableStateOf(editor.initial.archived) }
    val options =
        remember(editor.key, editor.initial) {
            mutableStateListOf<OptionDraft>().apply { addAll(editor.initial.options) }
        }
    var pendingOptionRemoval by remember(editor.key, editor.initial) { mutableStateOf<Int?>(null) }
    val error = editor.error

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (editor.key ==
                        null
                    ) {
                        R.string.types_property_dialog_new
                    } else {
                        R.string.types_property_dialog_edit
                    },
                ),
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val nameError = error?.takeIf { it in NAME_ERRORS }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.types_property_name_label)) },
                    isError = nameError != null,
                    supportingText = nameError?.let { { Text(stringResource(propertyErrorText(it))) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    shape = MaterialTheme.shapes.large,
                )
                KindSelector(
                    kind = kind,
                    enabled = !editor.kindLocked,
                    error = error.takeIf { it == PropertyError.KIND_CHANGED },
                    onKindChange = { kind = it },
                )
                if (kind == PropertyKind.NUMBER) {
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.types_unit_label)) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.large,
                    )
                }
                if (kind == PropertyKind.DURATION) {
                    Text(
                        stringResource(R.string.types_kind_duration_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (kind.isChoice) {
                    OptionsEditor(
                        options = options,
                        optionUses = editor.optionUses,
                        error = error?.takeIf { it in OPTION_ERRORS },
                        onRemoveRequest = { index ->
                            val uses = options[index].id?.let { editor.optionUses[it] } ?: 0
                            if (uses > 0) pendingOptionRemoval = index else options.removeAt(index)
                        },
                    )
                }
                if (editor.initial.id != null) {
                    ToggleRow(
                        label = stringResource(R.string.types_property_hide_label),
                        supporting = stringResource(R.string.types_property_hide_supporting),
                        checked = archived,
                        onCheckedChange = { archived = it },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSubmit(
                        PropertyDraft(
                            id = editor.initial.id,
                            name = name,
                            kind = kind,
                            unit = unit.takeIf { kind == PropertyKind.NUMBER },
                            options = if (kind.isChoice) options.toList() else emptyList(),
                            archived = archived,
                        ),
                    )
                },
            ) { Text(stringResource(R.string.types_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.types_cancel)) }
        },
    )

    pendingOptionRemoval?.let { index ->
        val option = options.getOrNull(index)
        if (option == null) {
            pendingOptionRemoval = null
        } else {
            val uses = option.id?.let { editor.optionUses[it] } ?: 0
            OptionRemovalDialog(
                label = option.label,
                uses = uses,
                onRemove = {
                    options.removeAt(index)
                    pendingOptionRemoval = null
                },
                onHide = {
                    options[index] = option.copy(archived = true)
                    pendingOptionRemoval = null
                },
                onDismiss = { pendingOptionRemoval = null },
            )
        }
    }
}

private val NAME_ERRORS = setOf(PropertyError.BLANK_NAME, PropertyError.DUPLICATE_NAME)
private val OPTION_ERRORS = setOf(PropertyError.NO_OPTIONS, PropertyError.BLANK_OPTION, PropertyError.DUPLICATE_OPTION)

private fun propertyErrorText(error: PropertyError): Int = when (error) {
    PropertyError.BLANK_NAME -> R.string.types_property_error_blank_name
    PropertyError.DUPLICATE_NAME -> R.string.types_property_error_duplicate_name
    PropertyError.NO_OPTIONS -> R.string.types_property_error_no_options
    PropertyError.BLANK_OPTION -> R.string.types_property_error_blank_option
    PropertyError.DUPLICATE_OPTION -> R.string.types_property_error_duplicate_option
    PropertyError.KIND_CHANGED -> R.string.types_property_error_kind_changed
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KindSelector(
    kind: PropertyKind,
    enabled: Boolean,
    error: PropertyError?,
    onKindChange: (PropertyKind) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded && enabled, onExpandedChange = { expanded = it && enabled }) {
        OutlinedTextField(
            value = stringResource(propertyKindLabel(kind)),
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled),
            label = { Text(stringResource(R.string.types_property_kind_label)) },
            trailingIcon = { if (enabled) ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            isError = error != null,
            supportingText = when {
                error != null -> ({ Text(stringResource(propertyErrorText(error))) })
                !enabled -> ({ Text(stringResource(R.string.types_property_kind_locked)) })
                else -> null
            },
            shape = MaterialTheme.shapes.large,
        )
        ExposedDropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }) {
            PropertyKind.entries.forEach { entry ->
                DropdownMenuItem(
                    text = { Text(stringResource(propertyKindLabel(entry))) },
                    onClick = {
                        expanded = false
                        onKindChange(entry)
                    },
                )
            }
        }
    }
}

@Composable
private fun OptionsEditor(
    options: MutableList<OptionDraft>,
    optionUses: Map<String, Int>,
    error: PropertyError?,
    onRemoveRequest: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider()
        Text(
            stringResource(R.string.types_options_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        options.forEachIndexed { index, option ->
            OptionRow(
                index = index,
                option = option,
                canMoveUp = index > 0,
                canMoveDown = index < options.lastIndex,
                onChange = { options[index] = it },
                onMove = { delta ->
                    val moved = options.removeAt(index)
                    options.add(index + delta, moved)
                },
                onRemove = { onRemoveRequest(index) },
            )
        }
        if (error != null) {
            Text(
                stringResource(propertyErrorText(error)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        OutlinedButton(
            onClick = { options.add(OptionDraft(label = "")) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Text(stringResource(R.string.types_option_add), modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun OptionRow(
    index: Int,
    option: OptionDraft,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onChange: (OptionDraft) -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = option.label,
                onValueChange = { onChange(option.copy(label = it)) },
                modifier = Modifier.weight(1f),
                label = { Text(stringResource(R.string.types_option_label, index + 1)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                shape = MaterialTheme.shapes.large,
            )
            IconButton(onClick = onRemove) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = stringResource(
                        R.string.types_option_remove,
                        option.label.ifBlank {
                            (index + 1).toString()
                        },
                    ),
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onMove(-1) }, enabled = canMoveUp) {
                Icon(
                    Icons.Filled.ArrowUpward,
                    contentDescription = stringResource(
                        R.string.types_option_move_up,
                        index + 1,
                    ),
                )
            }
            IconButton(onClick = { onMove(1) }, enabled = canMoveDown) {
                Icon(
                    Icons.Filled.ArrowDownward,
                    contentDescription = stringResource(
                        R.string.types_option_move_down,
                        index + 1,
                    ),
                )
            }
            ToggleRow(
                label = stringResource(R.string.types_option_hidden),
                supporting = null,
                checked = option.archived,
                onCheckedChange = { onChange(option.copy(archived = it)) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Label + switch as one ≥48dp toggleable row (the switch itself is not separately focusable). */
@Composable
private fun ToggleRow(
    label: String,
    supporting: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (supporting != null) {
                Text(
                    supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun OptionRemovalDialog(
    label: String,
    uses: Int,
    onRemove: () -> Unit,
    onHide: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.types_option_remove_title)) },
        text = { Text(pluralStringResource(R.plurals.types_option_remove_message, uses, label, uses)) },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = onHide) { Text(stringResource(R.string.types_option_hide_instead)) }
                TextButton(onClick = onRemove) {
                    Text(stringResource(R.string.types_option_remove_anyway), color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.types_cancel)) }
            }
        },
    )
}

/** Confirmation for removing a property that has recorded values. */
@Composable
fun PropertyRemovalDialog(pending: PendingPropertyRemovalUi, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.types_property_remove_title)) },
        text = {
            Text(
                pluralStringResource(
                    R.plurals.types_property_remove_message,
                    pending.valueCount,
                    pending.name,
                    pending.valueCount,
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.types_property_remove_confirm), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.types_cancel)) }
        },
    )
}

@Composable
private fun DialogPreview(editor: PropertyEditorUi) {
    TrackerTheme(dynamicColor = false) {
        Surface {
            PropertyEditorDialog(editor = editor, onSubmit = {}, onDismiss = {})
        }
    }
}

@PreviewLightDark
@Composable
private fun NumberDialogPreview() = DialogPreview(
    PropertyEditorUi(
        key = null,
        initial = PropertyDraft(name = "Distance", kind = PropertyKind.NUMBER, unit = "km"),
        kindLocked = false,
    ),
)

@PreviewLightDark
@Composable
private fun ChoiceDialogPreview() = DialogPreview(
    PropertyEditorUi(
        key = "new-1",
        initial = PropertyDraft(
            name = "Time of day",
            kind = PropertyKind.SINGLE_CHOICE,
            options = listOf(OptionDraft(label = "Morning"), OptionDraft(label = "Evening", archived = true)),
        ),
        kindLocked = false,
    ),
)

@PreviewLightDark
@Composable
private fun LockedErrorDialogPreview() = DialogPreview(
    PropertyEditorUi(
        key = "p2",
        initial = PropertyDraft(
            id = "p2",
            name = "Time of day",
            kind = PropertyKind.MULTI_CHOICE,
            options = listOf(OptionDraft("o1", "Morning"), OptionDraft("o2", "Morning")),
        ),
        kindLocked = true,
        error = PropertyError.DUPLICATE_OPTION,
        optionUses = mapOf("o1" to 3),
    ),
)

@PreviewLightDark
@Composable
private fun RemovalDialogPreview() = TrackerTheme(dynamicColor = false) {
    PropertyRemovalDialog(PendingPropertyRemovalUi("p1", "Distance", 12), onConfirm = {}, onDismiss = {})
}
