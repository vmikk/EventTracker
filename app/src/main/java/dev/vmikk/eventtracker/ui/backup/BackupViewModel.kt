package dev.vmikk.eventtracker.ui.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vmikk.eventtracker.domain.backup.BackupDestination
import dev.vmikk.eventtracker.domain.backup.BackupException
import dev.vmikk.eventtracker.domain.backup.BackupProblem
import dev.vmikk.eventtracker.domain.backup.BackupService
import dev.vmikk.eventtracker.domain.backup.DocumentStore
import dev.vmikk.eventtracker.domain.backup.FolderDestinationFactory
import dev.vmikk.eventtracker.domain.backup.MIN_PASSPHRASE_LENGTH
import dev.vmikk.eventtracker.domain.backup.OpenedBackup
import dev.vmikk.eventtracker.domain.backup.PassphraseStore
import dev.vmikk.eventtracker.domain.backup.RestoreMode
import dev.vmikk.eventtracker.domain.backup.backupFileName
import dev.vmikk.eventtracker.domain.backup.madeAt
import dev.vmikk.eventtracker.domain.repository.SettingsRepository
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Backup & restore screen. Passphrases are handled as [CharArray]s that are wiped after use and never enter the
 * UI state. The restored bytes / opened backup live only in this ViewModel while the restore flow runs and are
 * dropped on completion or cancel.
 *
 * Restore flow: read bytes → `open` with the stored passphrase (if any) → [RestoreStep.AskPassphrase] when the backup
 * is encrypted and no passphrase worked (`wrong` = a passphrase was already tried, stored or typed) →
 * [RestoreStep.Preview] → confirm. REPLACE first writes a safety backup of the current data to the folder (if one is
 * set) and aborts with [RestoreStep.SafetyBackupFailed] if that fails.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class BackupViewModel @Inject constructor(
    private val backupService: BackupService,
    private val passphraseStore: PassphraseStore,
    private val documentStore: DocumentStore,
    private val folderDestinationFactory: FolderDestinationFactory,
    private val settingsRepository: SettingsRepository,
    private val clock: Clock,
) : ViewModel() {
    private data class Local(
        val busy: Boolean = false,
        val folderName: String? = null,
        val backups: List<BackupItem> = emptyList(),
        val backupsError: Boolean = false,
        val encryptionDialog: EncryptionDialog? = null,
        val restoreStep: RestoreStep? = null,
        val message: BackupMessage? = null,
    )

    private val local = MutableStateFlow(Local())
    private var pendingBytes: ByteArray? = null
    private var openedBackup: OpenedBackup? = null

    val uiState: StateFlow<BackupUiState> = combine(
        settingsRepository.settings,
        passphraseStore.hasPassphrase,
        local,
    ) { settings, encrypted, local ->
        BackupUiState(
            isLoading = false,
            folderUri = settings.backupFolderUri,
            folderName = local.folderName,
            lastBackupAt = settings.lastBackupSuccessAt?.let(Instant::ofEpochMilli),
            zone = clock.zone,
            encrypted = encrypted,
            backups = local.backups,
            backupsError = local.backupsError,
            busy = local.busy,
            encryptionDialog = local.encryptionDialog,
            restoreStep = local.restoreStep,
            message = local.message,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), BackupUiState())

    init {
        viewModelScope.launch {
            settingsRepository.settings.map { it.backupFolderUri }.distinctUntilChanged().collectLatest { uri ->
                local.update { it.copy(folderName = null, backups = emptyList(), backupsError = false) }
                if (uri != null) {
                    val name = attempt { documentStore.displayName(uri) }.getOrNull()
                    local.update { it.copy(folderName = name) }
                    reloadBackups()
                }
            }
        }
    }

    /** `eventtracker-<time>.etbk` for "save as file" pickers. */
    fun suggestedFileName(): String = backupFileName(Instant.now(clock), clock.zone)

    // ---- folder & backing up ----

    /** Persists access to the new folder, releases the old one, remembers the new one and lists its backups. */
    fun onFolderPicked(uri: String) = launchBusy {
        val old = settingsRepository.settings.first().backupFolderUri
        val result = attempt {
            documentStore.persistFolderAccess(uri)
            if (old != null && old != uri) documentStore.releaseFolderAccess(old)
            settingsRepository.setBackupFolderUri(uri)
        }
        if (result.isFailure) {
            showMessage(BackupMessage.Failed)
        } else if (old == uri) {
            reloadBackups()
        }
    }

    fun onBackUpNow() = launchBusy {
        val folder = settingsRepository.settings.first().backupFolderUri ?: return@launchBusy
        val result = attempt {
            val bytes = createBackupBytes()
            val now = Instant.now(clock)
            folderDestinationFactory.forFolder(folder).write(backupFileName(now, clock.zone), bytes)
            settingsRepository.setLastBackupSuccessAt(now.toEpochMilli())
        }
        showMessage(if (result.isSuccess) BackupMessage.BackupSaved else BackupMessage.Failed)
        reloadBackups()
    }

    /** Writes a backup to a document picked with "save as". */
    fun onSaveBackupTo(uri: String) = launchBusy {
        val result = attempt { documentStore.write(uri, createBackupBytes()) }
        showMessage(if (result.isSuccess) BackupMessage.FileSaved else BackupMessage.Failed)
    }

    // ---- encryption ----

    fun onEncryptionSwitch(enabled: Boolean) {
        local.update {
            it.copy(
                encryptionDialog = if (enabled) {
                    EncryptionDialog.SetPassphrase(change = false)
                } else {
                    EncryptionDialog.ConfirmDisable
                },
            )
        }
    }

    fun onChangePassphrase() = local.update {
        it.copy(encryptionDialog = EncryptionDialog.SetPassphrase(change = true))
    }

    fun onEncryptionDialogDismiss() = local.update { it.copy(encryptionDialog = null) }

    /** Stores [passphrase] (wiped afterwards). Ignored when shorter than [MIN_PASSPHRASE_LENGTH]. */
    fun onSetPassphrase(passphrase: CharArray) {
        if (passphrase.size < MIN_PASSPHRASE_LENGTH) {
            passphrase.fill(WIPE)
            return
        }
        viewModelScope.launch {
            val result = attempt { passphraseStore.set(passphrase) }
            passphrase.fill(WIPE)
            local.update { it.copy(encryptionDialog = null) }
            showMessage(if (result.isSuccess) BackupMessage.PassphraseSaved else BackupMessage.Failed)
        }
    }

    fun onConfirmDisableEncryption() {
        viewModelScope.launch {
            val result = attempt { passphraseStore.clear() }
            local.update { it.copy(encryptionDialog = null) }
            showMessage(if (result.isSuccess) BackupMessage.EncryptionDisabled else BackupMessage.Failed)
        }
    }

    // ---- restore ----

    /** Starts a restore from a backup listed in the folder ([fileId] = `BackupFile.id`). */
    fun onRestoreFile(fileId: String) = launchBusy {
        val file = local.value.backups.firstOrNull { it.file.id == fileId }?.file ?: return@launchBusy
        val folder = settingsRepository.settings.first().backupFolderUri ?: return@launchBusy
        startRestore { folderDestinationFactory.forFolder(folder).read(file) }
    }

    /** Starts a restore from a picked document (also for importing plain JSON exports). */
    fun onRestoreUri(uri: String) = launchBusy { startRestore { documentStore.read(uri) } }

    /** Retry after [RestoreStep.AskPassphrase]; [passphrase] is wiped afterwards. */
    fun onRestorePassphrase(passphrase: CharArray) {
        if (local.value.restoreStep !is RestoreStep.AskPassphrase || local.value.busy) {
            passphrase.fill(WIPE)
            return
        }
        launchBusy { tryOpen(passphrase) }
    }

    fun onRestoreModeChange(mode: RestoreMode) {
        local.update {
            val step = it.restoreStep
            if (step is RestoreStep.Preview) it.copy(restoreStep = step.copy(mode = mode)) else it
        }
    }

    fun onRestoreConfirm() = launchBusy {
        val step = local.value.restoreStep as? RestoreStep.Preview ?: return@launchBusy
        val opened = openedBackup ?: return@launchBusy
        if (step.mode == RestoreMode.REPLACE) {
            val folder = settingsRepository.settings.first().backupFolderUri
            if (folder != null) {
                val safety = attempt {
                    val bytes = createBackupBytes()
                    folderDestinationFactory.forFolder(
                        folder,
                    ).write(backupFileName(Instant.now(clock), clock.zone), bytes)
                }
                if (safety.isFailure) {
                    dropRestore(RestoreStep.SafetyBackupFailed)
                    return@launchBusy
                }
            }
        }
        val result = attempt { backupService.restore(opened, step.mode) }
        val failure = result.exceptionOrNull()
        when {
            failure == null -> {
                dropRestore(null)
                showMessage(BackupMessage.Restored(result.getOrThrow()))
            }

            failure is BackupException -> dropRestore(RestoreStep.Problem(failure.problem))

            else -> {
                dropRestore(null)
                showMessage(BackupMessage.Failed)
            }
        }
        reloadBackups()
    }

    /** Cancels the restore flow anywhere and drops the bytes. */
    fun onRestoreCancel() = dropRestore(null)

    fun onMessageShown() = local.update { it.copy(message = null) }

    // ---- internals ----

    private suspend fun startRestore(read: suspend () -> ByteArray) {
        val bytes = attempt(read)
        if (bytes.isFailure) {
            showMessage(BackupMessage.Failed)
            return
        }
        pendingBytes = bytes.getOrThrow()
        tryOpen(passphraseStore.get())
    }

    /** Opens [pendingBytes] with [passphrase] (wiped afterwards) and moves the flow to the matching step. */
    private suspend fun tryOpen(passphrase: CharArray?) {
        val bytes = pendingBytes ?: return
        val result = attempt { backupService.open(bytes, passphrase) }
        passphrase?.fill(WIPE)
        val failure = result.exceptionOrNull()
        when {
            failure == null -> {
                val opened = result.getOrThrow()
                openedBackup = opened
                setStep(RestoreStep.Preview(opened.preview, RestoreMode.REPLACE))
            }

            failure is BackupException && (
                failure.problem == BackupProblem.PASSPHRASE_REQUIRED ||
                    failure.problem == BackupProblem.WRONG_PASSPHRASE
                ) -> setStep(RestoreStep.AskPassphrase(wrong = passphrase != null))

            failure is BackupException -> dropRestore(RestoreStep.Problem(failure.problem))

            else -> {
                dropRestore(null)
                showMessage(BackupMessage.Failed)
            }
        }
    }

    private fun setStep(step: RestoreStep?) = local.update { it.copy(restoreStep = step) }

    /** Forgets the bytes and the opened backup; [next] is the step to show (null = flow over). */
    private fun dropRestore(next: RestoreStep?) {
        pendingBytes = null
        openedBackup = null
        setStep(next)
    }

    private suspend fun createBackupBytes(): ByteArray {
        val passphrase = passphraseStore.get()
        try {
            return backupService.createBackup(passphrase)
        } finally {
            passphrase?.fill(WIPE)
        }
    }

    private suspend fun reloadBackups() {
        val folder = settingsRepository.settings.first().backupFolderUri
        if (folder == null) {
            local.update { it.copy(backups = emptyList(), backupsError = false) }
            return
        }
        val items = attempt { listBackups(folderDestinationFactory.forFolder(folder)) }.getOrNull()
        local.update { it.copy(backups = items.orEmpty(), backupsError = items == null) }
    }

    private suspend fun listBackups(destination: BackupDestination): List<BackupItem> {
        val zone = clock.zone
        return destination.list().map { BackupItem(it, it.madeAt(zone)) }
    }

    private fun showMessage(message: BackupMessage) = local.update { it.copy(message = message) }

    private fun launchBusy(block: suspend () -> Unit) {
        if (local.value.busy) return
        local.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                block()
            } finally {
                local.update { it.copy(busy = false) }
            }
        }
    }

    private suspend fun <T> attempt(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val WIPE = '\u0000'
    }
}
