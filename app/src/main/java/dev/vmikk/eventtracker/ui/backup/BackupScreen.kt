package dev.vmikk.eventtracker.ui.backup

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.backup.BACKUP_FILE_MIME
import dev.vmikk.eventtracker.domain.backup.BackupFile
import dev.vmikk.eventtracker.domain.backup.BackupPreview
import dev.vmikk.eventtracker.domain.backup.BackupTarget
import dev.vmikk.eventtracker.domain.backup.DestinationProblem
import dev.vmikk.eventtracker.domain.backup.RestoreMode
import dev.vmikk.eventtracker.domain.model.BackupFrequency
import dev.vmikk.eventtracker.ui.settings.SwitchItem
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** User actions of the backup screen. Pickers are launched by the screen and only report URI strings. */
class BackupActions(
    val onBack: () -> Unit,
    val onChooseFolder: () -> Unit,
    val onBackUpNow: () -> Unit,
    val onSaveAsFile: () -> Unit,
    val onEncryptionSwitch: (Boolean) -> Unit,
    val onChangePassphrase: () -> Unit,
    val onEncryptionDialogDismiss: () -> Unit,
    val onSetPassphrase: (CharArray) -> Unit,
    val onConfirmDisableEncryption: () -> Unit,
    val onRestoreFile: (BackupSource, String) -> Unit,
    val onRestoreFromFile: () -> Unit,
    val onRestorePassphrase: (CharArray) -> Unit,
    val onRestoreModeChange: (RestoreMode) -> Unit,
    val onRestoreConfirm: () -> Unit,
    val onRestoreCancel: () -> Unit,
    val onMessageShown: () -> Unit,
    val onConnectDrive: () -> Unit,
    val onDisconnectDrive: () -> Unit,
    val onDismissDisconnect: () -> Unit,
    val onConfirmDisconnect: () -> Unit,
    val onAutoBackupChange: (Boolean) -> Unit,
    val onBackupFrequencyChange: (BackupFrequency) -> Unit,
) {
    companion object {
        val None = BackupActions(
            {}, {}, {}, {}, {}, {}, {}, {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {},
        )
    }
}

/** Backup screen that connects [BackupViewModel] state and actions to [BackupContent]. */
@Composable
fun BackupScreen(onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: BackupViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { viewModel.onFolderPicked(it.toString()) }
    }
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BACKUP_FILE_MIME)) {
        it?.let { uri -> viewModel.onSaveBackupTo(uri.toString()) }
    }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.onRestoreUri(it.toString()) }
    }
    val consentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        viewModel.onConsentResult(if (it.resultCode == Activity.RESULT_OK) it.data else null)
    }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val context = LocalContext.current
    LaunchedEffect(state.consentRequest) {
        state.consentRequest?.let { request ->
            consentLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
            viewModel.onConsentLaunched()
        }
    }
    val actions = BackupActions(
        onBack = onBack,
        onChooseFolder = { folderLauncher.launch(null) },
        onBackUpNow = viewModel::onBackUpNow,
        onSaveAsFile = { saveLauncher.launch(viewModel.suggestedFileName()) },
        onEncryptionSwitch = viewModel::onEncryptionSwitch,
        onChangePassphrase = viewModel::onChangePassphrase,
        onEncryptionDialogDismiss = viewModel::onEncryptionDialogDismiss,
        onSetPassphrase = viewModel::onSetPassphrase,
        onConfirmDisableEncryption = viewModel::onConfirmDisableEncryption,
        onRestoreFile = viewModel::onRestoreFile,
        onRestoreFromFile = { openLauncher.launch(arrayOf("*/*")) },
        onRestorePassphrase = viewModel::onRestorePassphrase,
        onRestoreModeChange = viewModel::onRestoreModeChange,
        onRestoreConfirm = viewModel::onRestoreConfirm,
        onRestoreCancel = viewModel::onRestoreCancel,
        onMessageShown = viewModel::onMessageShown,
        onConnectDrive = viewModel::onConnectDrive,
        onDisconnectDrive = viewModel::onDisconnectDrive,
        onDismissDisconnect = viewModel::onDismissDisconnect,
        onConfirmDisconnect = viewModel::onConfirmDisconnect,
        onAutoBackupChange = { enabled ->
            viewModel.onAutoBackupChange(enabled)
            // The switch turns on regardless of the answer; without the permission only the "action needed"
            // notification is lost.
            if (enabled &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        },
        onBackupFrequencyChange = viewModel::onBackupFrequencyChange,
    )
    BackupContent(state = state, actions = actions, modifier = modifier)
}

/** Stateless content of the backup screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupContent(state: BackupUiState, actions: BackupActions, modifier: Modifier = Modifier) {
    val snackbarHostState = remember { SnackbarHostState() }
    val messageText = state.message?.let { backupMessageText(it) }
    LaunchedEffect(state.message) {
        if (messageText != null) {
            snackbarHostState.showSnackbar(messageText)
            actions.onMessageShown()
        }
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.backup_title)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(4.dp)) {
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            LazyColumn(Modifier.fillMaxSize()) {
                actionNeededItem(state, actions)
                backUpNowItem(state, actions)
                driveSection(state, actions)
                autoBackupSection(state, actions)
                folderSection(state, actions)
                encryptionSection(state, actions)
                restoreSection(state, actions)
            }
        }
    }
    BackupDialogs(state, actions)
}

private fun LazyListScope.folderSection(state: BackupUiState, actions: BackupActions) {
    item { SectionHeader(stringResource(R.string.backup_section_folder)) }
    item {
        ListItem(
            supportingContent = {
                if (!state.hasFolder) Text(stringResource(R.string.backup_no_folder_hint))
            },
            leadingContent = { Icon(Icons.Outlined.Folder, contentDescription = null) },
            trailingContent = {
                TextButton(onClick = actions.onChooseFolder, enabled = !state.busy) {
                    Text(
                        stringResource(
                            if (state.hasFolder) R.string.backup_change_folder else R.string.backup_choose_folder,
                        ),
                    )
                }
            },
        ) {
            Text(
                when {
                    !state.hasFolder -> stringResource(R.string.backup_no_folder)
                    else -> state.folderName ?: stringResource(R.string.backup_folder_unnamed)
                },
            )
        }
    }
    if (state.hasFolder) {
        item {
            Text(
                text = state.lastBackupAt?.let {
                    stringResource(R.string.backup_folder_last, formatDateTime(it, state.zone))
                } ?: stringResource(R.string.backup_folder_never),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
    }
}

/** Top-of-screen actions: back up to every configured target now, or save one backup as a file. */
private fun LazyListScope.backUpNowItem(state: BackupUiState, actions: BackupActions) {
    item {
        FlowRow(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(onClick = actions.onBackUpNow, enabled = state.canBackUp) {
                Text(stringResource(R.string.backup_now))
            }
            OutlinedButton(onClick = actions.onSaveAsFile, enabled = !state.busy) {
                Text(stringResource(R.string.backup_save_as))
            }
        }
    }
    if (!state.hasFolder && !state.drive.connected) {
        item {
            Text(
                text = stringResource(R.string.backup_no_target_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
    }
}

private fun LazyListScope.encryptionSection(state: BackupUiState, actions: BackupActions) {
    item { SectionHeader(stringResource(R.string.backup_section_encryption)) }
    item {
        SwitchItem(
            icon = Icons.Outlined.Lock,
            title = stringResource(R.string.backup_encrypt),
            summary = stringResource(
                if (state.encrypted) R.string.backup_encrypt_summary_on else R.string.backup_encrypt_summary_off,
            ),
            checked = state.encrypted,
            onCheckedChange = actions.onEncryptionSwitch,
            enabled = !state.busy,
        )
    }
    if (state.encrypted) {
        item {
            ListItem(onClick = actions.onChangePassphrase, enabled = !state.busy) {
                Text(stringResource(R.string.backup_change_passphrase))
            }
        }
    }
}

private fun LazyListScope.restoreSection(state: BackupUiState, actions: BackupActions) {
    item { SectionHeader(stringResource(R.string.backup_section_restore)) }
    if (state.drive.connected) {
        when {
            state.drive.backupsLoading -> item(key = "drive-loading") {
                Text(
                    stringResource(R.string.backup_drive_loading),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            state.drive.backupsError == DestinationProblem.AUTH_REQUIRED -> item(key = "drive-auth") {
                ListItem(
                    trailingContent = {
                        TextButton(onClick = actions.onConnectDrive) {
                            Text(stringResource(R.string.backup_drive_reconnect))
                        }
                    },
                ) { Text(stringResource(R.string.backup_drive_list_error)) }
            }

            state.drive.backupsError != null -> item(key = "drive-error") {
                Text(
                    stringResource(R.string.backup_drive_list_error),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            else -> restoreItems(state.drive.backups, state, actions)
        }
    }
    if (state.hasFolder) {
        if (state.backupsError) {
            item(key = "folder-error") {
                Text(
                    stringResource(R.string.backup_restore_folder_error),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        } else {
            restoreItems(state.backups, state, actions)
        }
    }
    val noItems = state.drive.backups.isEmpty() && state.backups.isEmpty()
    val settled = !state.drive.backupsLoading && state.drive.backupsError == null && !state.backupsError
    if ((state.hasFolder || state.drive.connected) && noItems && settled) {
        item(key = "restore-empty") {
            Text(
                stringResource(R.string.backup_restore_empty),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
    item {
        ListItem(
            onClick = actions.onRestoreFromFile,
            enabled = !state.busy,
            supportingContent = { Text(stringResource(R.string.backup_restore_from_file_summary)) },
            leadingContent = { Icon(Icons.Outlined.FileOpen, contentDescription = null) },
        ) {
            Text(stringResource(R.string.backup_restore_from_file))
        }
    }
}

private fun LazyListScope.restoreItems(items: List<BackupItem>, state: BackupUiState, actions: BackupActions) {
    items(items, key = { "${it.source}:${it.file.id}" }) { item ->
        val context = LocalContext.current
        val details = listOfNotNull(
            item.file.sizeBytes?.let { Formatter.formatShortFileSize(context, it) },
            item.file.deviceName,
        )
        val source = stringResource(
            if (item.source == BackupSource.DRIVE) R.string.backup_source_drive else R.string.backup_source_folder,
        )
        val separator = stringResource(R.string.backup_list_separator)
        ListItem(
            onClick = { actions.onRestoreFile(item.source, item.file.id) },
            enabled = !state.busy,
            supportingContent = { Text((listOf(source) + details).joinToString(separator)) },
            leadingContent = {
                Icon(
                    if (item.source == BackupSource.DRIVE) Icons.Outlined.Cloud else Icons.Outlined.Restore,
                    contentDescription = null,
                )
            },
        ) {
            Text(
                item.at?.let {
                    formatDateTime(it, state.zone)
                } ?: stringResource(R.string.backup_restore_unknown_date),
            )
        }
    }
}

/** Section title used on the backup screen. */
@Composable
internal fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp).semantics { heading() },
    )
}

@Composable
private fun backupMessageText(message: BackupMessage): String = when (message) {
    BackupMessage.BackupSaved -> stringResource(R.string.backup_message_saved)

    BackupMessage.FileSaved -> stringResource(R.string.backup_message_file_saved)

    BackupMessage.PassphraseSaved -> stringResource(R.string.backup_message_passphrase_saved)

    BackupMessage.EncryptionDisabled -> stringResource(R.string.backup_message_encryption_disabled)

    BackupMessage.Failed -> stringResource(R.string.backup_message_failed)

    is BackupMessage.DriveConnected -> stringResource(R.string.backup_message_drive_connected, message.account)

    BackupMessage.DriveDisconnected -> stringResource(R.string.backup_message_drive_disconnected)

    is BackupMessage.BackupRun -> {
        val written = message.written.map { stringResource(targetName(it)) }
        val failed = message.failed.map { stringResource(targetName(it)) }
        when {
            written.isEmpty() -> stringResource(R.string.backup_message_failed)

            failed.isEmpty() -> stringResource(R.string.backup_message_saved)

            else -> stringResource(
                R.string.backup_message_run_partial,
                written.joinToString(),
                failed.joinToString(),
            )
        }
    }

    is BackupMessage.Restored -> {
        val s = message.summary
        val base = stringResource(
            R.string.backup_message_restored,
            pluralStringResource(R.plurals.backup_count_event_types, s.eventTypes, s.eventTypes),
            pluralStringResource(R.plurals.backup_count_day_entries, s.dayEntries, s.dayEntries),
            pluralStringResource(R.plurals.backup_count_custom_entries, s.customEntries, s.customEntries),
        )
        if (s.droppedValues > 0) {
            stringResource(
                R.string.backup_message_restored_dropped,
                base,
                pluralStringResource(R.plurals.backup_message_dropped_values, s.droppedValues, s.droppedValues),
            )
        } else {
            base
        }
    }
}

private fun targetName(target: BackupTarget): Int = when (target) {
    BackupTarget.DRIVE -> R.string.backup_target_drive
    BackupTarget.FOLDER -> R.string.backup_target_folder
}

/** Formats an instant as a localized medium date and short time in [zone]. */
internal fun formatDateTime(at: Instant, zone: ZoneId): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withZone(zone).format(at)

/** Formats a date with the localized medium date style. */
internal fun formatDate(date: LocalDate): String = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(date)

/** Fixed time zone used by the backup preview states. */
internal val previewZone = ZoneId.of("UTC")

/** Fixed instant used by the backup preview states. */
internal val previewTime = Instant.parse("2026-12-19T21:00:00Z")

/** Sample [BackupUiState] for previews. */
internal fun previewState(folder: Boolean = true, encrypted: Boolean = false, busy: Boolean = false) = BackupUiState(
    isLoading = false,
    folderUri = if (folder) "content://tree" else null,
    folderName = if (folder) "EventTracker backups" else null,
    lastBackupAt = if (folder) previewTime else null,
    zone = previewZone,
    encrypted = encrypted,
    busy = busy,
    backups = if (folder) {
        listOf(
            BackupItem(BackupFile("1", "eventtracker-2026-12-19-210000.etbk", 24_576, previewTime), previewTime),
            BackupItem(BackupFile("2", "eventtracker-2026-12-18-210000.etbk", 23_000, null), null),
        )
    } else {
        emptyList()
    },
)

@PreviewLightDark
@Composable
private fun BackupContentPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface { BackupContent(previewState(encrypted = true), BackupActions.None) }
    }
}

@PreviewLightDark
@Composable
private fun BackupNoFolderPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface { BackupContent(previewState(folder = false), BackupActions.None) }
    }
}

@PreviewLightDark
@Composable
private fun BackupRestorePreviewDialogPreview() {
    val preview = BackupPreview(
        exportedAt = previewTime,
        appVersion = "1.0",
        encrypted = true,
        eventTypes = 6,
        properties = 3,
        dayEntries = 412,
        customEntries = 1,
        firstDate = LocalDate.of(2026, 1, 3),
        lastDate = LocalDate.of(2026, 12, 19),
    )
    TrackerTheme(dynamicColor = false) {
        Surface {
            BackupContent(
                previewState().copy(busy = true, restoreStep = RestoreStep.Preview(preview, RestoreMode.REPLACE)),
                BackupActions.None,
            )
        }
    }
}
