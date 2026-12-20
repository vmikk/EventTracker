package dev.vmikk.eventtracker.ui.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.backup.BackupPreview
import dev.vmikk.eventtracker.domain.backup.BackupProblem
import dev.vmikk.eventtracker.domain.backup.MIN_PASSPHRASE_LENGTH
import dev.vmikk.eventtracker.domain.backup.RestoreMode
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import java.time.LocalDate
import java.time.ZoneId

/** Renders whichever encryption / restore dialog the state asks for. */
@Composable
fun BackupDialogs(state: BackupUiState, actions: BackupActions) {
    when (val dialog = state.encryptionDialog) {
        is EncryptionDialog.SetPassphrase -> SetPassphraseDialog(
            change = dialog.change,
            onDismiss = actions.onEncryptionDialogDismiss,
            onSave = actions.onSetPassphrase,
        )

        EncryptionDialog.ConfirmDisable -> AlertDialog(
            onDismissRequest = actions.onEncryptionDialogDismiss,
            title = { Text(stringResource(R.string.backup_disable_title)) },
            text = { Text(stringResource(R.string.backup_disable_message)) },
            confirmButton = {
                TextButton(onClick = actions.onConfirmDisableEncryption) {
                    Text(stringResource(R.string.backup_disable_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = actions.onEncryptionDialogDismiss) {
                    Text(stringResource(R.string.backup_action_cancel))
                }
            },
        )

        null -> Unit
    }
    if (state.confirmDisconnect) {
        AlertDialog(
            onDismissRequest = actions.onDismissDisconnect,
            title = { Text(stringResource(R.string.backup_drive_disconnect_title)) },
            text = { Text(stringResource(R.string.backup_drive_disconnect_message)) },
            confirmButton = {
                TextButton(onClick = actions.onConfirmDisconnect) {
                    Text(stringResource(R.string.backup_drive_disconnect))
                }
            },
            dismissButton = {
                TextButton(onClick = actions.onDismissDisconnect) {
                    Text(stringResource(R.string.backup_action_cancel))
                }
            },
        )
    }
    when (val step = state.restoreStep) {
        is RestoreStep.AskPassphrase -> AskPassphraseDialog(
            wrong = step.wrong,
            busy = state.busy,
            onDismiss = actions.onRestoreCancel,
            onConfirm = actions.onRestorePassphrase,
        )

        is RestoreStep.Preview -> PreviewDialog(
            preview = step.preview,
            mode = step.mode,
            zone = state.zone,
            busy = state.busy,
            onModeChange = actions.onRestoreModeChange,
            onConfirm = actions.onRestoreConfirm,
            onDismiss = actions.onRestoreCancel,
        )

        is RestoreStep.Problem -> MessageDialog(problemText(step.problem), actions.onRestoreCancel)

        RestoreStep.SafetyBackupFailed ->
            MessageDialog(stringResource(R.string.backup_problem_safety_backup), actions.onRestoreCancel)

        null -> Unit
    }
}

@Composable
private fun problemText(problem: BackupProblem): String = stringResource(
    when (problem) {
        BackupProblem.NOT_A_BACKUP -> R.string.backup_problem_not_a_backup

        BackupProblem.NEWER_FORMAT -> R.string.backup_problem_newer_format

        BackupProblem.CORRUPT -> R.string.backup_problem_corrupt

        BackupProblem.INVALID_CONTENT -> R.string.backup_problem_invalid_content

        // Handled by the passphrase dialog; only reached if a service reports them at an unexpected point.
        BackupProblem.PASSPHRASE_REQUIRED, BackupProblem.WRONG_PASSPHRASE -> R.string.backup_ask_wrong
    },
)

@Composable
private fun MessageDialog(text: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_problem_title)) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.backup_action_close)) } },
    )
}

@Composable
private fun PassphraseField(
    state: TextFieldState,
    label: String,
    visible: Boolean,
    onToggleVisible: (() -> Unit)?,
    errorText: String?,
    modifier: Modifier = Modifier,
) {
    OutlinedSecureTextField(
        state = state,
        label = { Text(label) },
        isError = errorText != null,
        supportingText = errorText?.let { { Text(it) } },
        textObfuscationMode = if (visible) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
        trailingIcon = onToggleVisible?.let {
            {
                IconButton(onClick = it) {
                    Icon(
                        if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = stringResource(
                            if (visible) R.string.backup_passphrase_hide else R.string.backup_passphrase_show,
                        ),
                    )
                }
            }
        },
        modifier = modifier.fillMaxWidth(),
    )
}

private fun TextFieldState.toCharArray(): CharArray = CharArray(text.length) { text[it] }

/** Passphrase + confirmation. The typed text lives only here (UI input state) and is handed over as a CharArray. */
@Composable
private fun SetPassphraseDialog(change: Boolean, onDismiss: () -> Unit, onSave: (CharArray) -> Unit) {
    val passphrase = rememberTextFieldState()
    val confirmation = rememberTextFieldState()
    var visible by remember { mutableStateOf(false) }
    var attempted by remember { mutableStateOf(false) }
    val error = validatePassphrase(passphrase.text, confirmation.text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (change) R.string.backup_passphrase_title_change else R.string.backup_passphrase_title,
                ),
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.backup_passphrase_warning),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                PassphraseField(
                    state = passphrase,
                    label = stringResource(R.string.backup_passphrase_label),
                    visible = visible,
                    onToggleVisible = { visible = !visible },
                    errorText = if (attempted && error == PassphraseError.TOO_SHORT) {
                        pluralStringResource(
                            R.plurals.backup_passphrase_too_short,
                            MIN_PASSPHRASE_LENGTH,
                            MIN_PASSPHRASE_LENGTH,
                        )
                    } else {
                        null
                    },
                )
                PassphraseField(
                    state = confirmation,
                    label = stringResource(R.string.backup_passphrase_confirm_label),
                    visible = visible,
                    onToggleVisible = null,
                    errorText = if (error == PassphraseError.MISMATCH &&
                        (attempted || confirmation.text.isNotEmpty())
                    ) {
                        stringResource(R.string.backup_passphrase_mismatch)
                    } else {
                        null
                    },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    attempted = true
                    if (error == null) onSave(passphrase.toCharArray())
                },
            ) {
                Text(stringResource(R.string.backup_passphrase_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.backup_action_cancel)) }
        },
    )
}

@Composable
private fun AskPassphraseDialog(wrong: Boolean, busy: Boolean, onDismiss: () -> Unit, onConfirm: (CharArray) -> Unit) {
    val passphrase = rememberTextFieldState()
    var visible by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_ask_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.backup_ask_message))
                PassphraseField(
                    state = passphrase,
                    label = stringResource(R.string.backup_passphrase_label),
                    visible = visible,
                    onToggleVisible = { visible = !visible },
                    errorText = if (wrong) stringResource(R.string.backup_ask_wrong) else null,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = passphrase.text.isNotEmpty() && !busy, onClick = {
                onConfirm(passphrase.toCharArray())
            }) {
                Text(stringResource(R.string.backup_ask_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.backup_action_cancel)) }
        },
    )
}

@Composable
private fun PreviewDialog(
    preview: BackupPreview,
    mode: RestoreMode,
    zone: ZoneId,
    busy: Boolean,
    onModeChange: (RestoreMode) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_preview_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PreviewDetails(preview, zone)
                Column(Modifier.selectableGroup()) {
                    ModeOption(
                        selected = mode == RestoreMode.REPLACE,
                        title = R.string.backup_preview_mode_replace,
                        detail = R.string.backup_preview_mode_replace_detail,
                        enabled = !busy,
                        onSelect = { onModeChange(RestoreMode.REPLACE) },
                    )
                    ModeOption(
                        selected = mode == RestoreMode.MERGE,
                        title = R.string.backup_preview_mode_merge,
                        detail = R.string.backup_preview_mode_merge_detail,
                        enabled = !busy,
                        onSelect = { onModeChange(RestoreMode.MERGE) },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = onConfirm) {
                Text(
                    stringResource(
                        if (mode == RestoreMode.REPLACE) {
                            R.string.backup_preview_confirm_replace
                        } else {
                            R.string.backup_preview_confirm_merge
                        },
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.backup_action_cancel)) }
        },
    )
}

@Composable
private fun PreviewDetails(preview: BackupPreview, zone: ZoneId) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        preview.exportedAt?.let { Text(stringResource(R.string.backup_preview_exported, formatDateTime(it, zone))) }
        preview.appVersion?.let { Text(stringResource(R.string.backup_preview_app_version, it)) }
        if (preview.encrypted) Text(stringResource(R.string.backup_preview_encrypted))
        Text(pluralStringResource(R.plurals.backup_count_event_types, preview.eventTypes, preview.eventTypes))
        Text(pluralStringResource(R.plurals.backup_count_properties, preview.properties, preview.properties))
        Text(pluralStringResource(R.plurals.backup_count_day_entries, preview.dayEntries, preview.dayEntries))
        Text(pluralStringResource(R.plurals.backup_count_custom_entries, preview.customEntries, preview.customEntries))
        val first = preview.firstDate
        val last = preview.lastDate
        Text(
            if (first != null && last != null) {
                stringResource(R.string.backup_preview_range, formatDate(first), formatDate(last))
            } else {
                stringResource(R.string.backup_preview_no_entries)
            },
        )
    }
}

@Composable
private fun ModeOption(selected: Boolean, title: Int, detail: Int, enabled: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled, modifier = Modifier.padding(top = 2.dp))
        Column(Modifier.padding(start = 12.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(detail),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private val previewData = BackupPreview(
    exportedAt = java.time.Instant.parse("2026-12-19T21:00:00Z"),
    appVersion = "1.0",
    encrypted = true,
    eventTypes = 6,
    properties = 3,
    dayEntries = 412,
    customEntries = 1,
    firstDate = LocalDate.of(2026, 1, 3),
    lastDate = LocalDate.of(2026, 12, 19),
)

@PreviewLightDark
@Composable
private fun PreviewDialogPreview() {
    TrackerTheme(dynamicColor = false) {
        PreviewDialog(previewData, RestoreMode.REPLACE, ZoneId.of("UTC"), busy = false, {}, {}, {})
    }
}

@PreviewLightDark
@Composable
private fun SetPassphraseDialogPreview() {
    TrackerTheme(dynamicColor = false) { SetPassphraseDialog(change = false, onDismiss = {}, onSave = {}) }
}

@PreviewLightDark
@Composable
private fun AskPassphraseDialogPreview() {
    TrackerTheme(dynamicColor = false) {
        AskPassphraseDialog(wrong = true, busy = false, onDismiss = {}, onConfirm = {})
    }
}
