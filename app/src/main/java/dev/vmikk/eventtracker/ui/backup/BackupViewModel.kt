package dev.vmikk.eventtracker.ui.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vmikk.eventtracker.domain.backup.BackupDestination
import dev.vmikk.eventtracker.domain.backup.BackupException
import dev.vmikk.eventtracker.domain.backup.BackupIssue
import dev.vmikk.eventtracker.domain.backup.BackupNotifier
import dev.vmikk.eventtracker.domain.backup.BackupProblem
import dev.vmikk.eventtracker.domain.backup.BackupRunResult
import dev.vmikk.eventtracker.domain.backup.BackupRunner
import dev.vmikk.eventtracker.domain.backup.BackupService
import dev.vmikk.eventtracker.domain.backup.BackupTrigger
import dev.vmikk.eventtracker.domain.backup.ConsentRequest
import dev.vmikk.eventtracker.domain.backup.DestinationException
import dev.vmikk.eventtracker.domain.backup.DestinationProblem
import dev.vmikk.eventtracker.domain.backup.DocumentStore
import dev.vmikk.eventtracker.domain.backup.DriveConnectResult
import dev.vmikk.eventtracker.domain.backup.DriveConnector
import dev.vmikk.eventtracker.domain.backup.FolderDestinationFactory
import dev.vmikk.eventtracker.domain.backup.MIN_PASSPHRASE_LENGTH
import dev.vmikk.eventtracker.domain.backup.OpenedBackup
import dev.vmikk.eventtracker.domain.backup.PassphraseStore
import dev.vmikk.eventtracker.domain.backup.RestoreMode
import dev.vmikk.eventtracker.domain.backup.TargetOutcome
import dev.vmikk.eventtracker.domain.backup.backupFileName
import dev.vmikk.eventtracker.domain.backup.madeAt
import dev.vmikk.eventtracker.domain.model.BackupFrequency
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
 * [RestoreStep.Preview] → confirm. REPLACE first runs a safety backup (`BEFORE_RESTORE`, to every configured target; none
 * configured = skipped) and aborts with [RestoreStep.SafetyBackupFailed] if that fails.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class BackupViewModel @Inject constructor(
    private val backupService: BackupService,
    private val passphraseStore: PassphraseStore,
    private val documentStore: DocumentStore,
    private val folderDestinationFactory: FolderDestinationFactory,
    private val settingsRepository: SettingsRepository,
    private val driveConnector: DriveConnector,
    private val backupRunner: BackupRunner,
    private val notifier: BackupNotifier,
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
        val connecting: Boolean = false,
        val connectError: DestinationProblem? = null,
        val consentRequest: ConsentRequest? = null,
        val confirmDisconnect: Boolean = false,
        val driveBackups: List<BackupItem> = emptyList(),
        val driveLoading: Boolean = false,
        val driveError: DestinationProblem? = null,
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
            drive = DriveState(
                account = settings.driveAccount,
                connecting = local.connecting,
                connectError = local.connectError,
                lastBackupAt = settings.lastDriveBackupAt?.let(Instant::ofEpochMilli),
                backups = if (settings.driveAccount != null) local.driveBackups else emptyList(),
                backupsLoading = local.driveLoading,
                backupsError = local.driveError,
            ),
            autoBackup = AutoBackupState(
                enabled = settings.backupEnabled,
                frequency = settings.backupFrequency,
                available = settings.driveAccount != null || settings.backupFolderUri != null,
                issue = settings.backupIssue,
            ),
            consentRequest = local.consentRequest,
            confirmDisconnect = local.confirmDisconnect,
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
        viewModelScope.launch {
            settingsRepository.settings.map { it.driveAccount }.distinctUntilChanged().collectLatest { account ->
                local.update { it.copy(driveBackups = emptyList(), driveError = null, driveLoading = false) }
                if (account != null) reloadDriveBackups()
            }
        }
    }

    /** `eventtracker-<time>.etbk` for "save as file" pickers. */
    fun suggestedFileName(): String = backupFileName(Instant.now(clock), clock.zone)

    // ---- folder & backing up ----

    /**
     * Persists access to the new folder, releases the old one, remembers the new one and lists its backups.
     * A pending FOLDER_UNAVAILABLE issue is cleared: picking a folder is exactly what it asks for.
     */
    fun onFolderPicked(uri: String) = launchBusy {
        val current = settingsRepository.settings.first()
        val old = current.backupFolderUri
        val result = attempt {
            documentStore.persistFolderAccess(uri)
            if (old != null && old != uri) documentStore.releaseFolderAccess(old)
            settingsRepository.setBackupFolderUri(uri)
            if (current.backupIssue == BackupIssue.FOLDER_UNAVAILABLE) settingsRepository.setBackupIssue(null)
        }
        if (result.isFailure) {
            showMessage(BackupMessage.Failed)
        } else if (old == uri) {
            reloadBackups()
        }
    }

    /** Runs the shared backup pipeline for every configured target (folder and/or Drive). */
    fun onBackUpNow() = launchBusy {
        val result = attempt { backupRunner.run(BackupTrigger.MANUAL) }.getOrNull()
        val message = result?.let(::runMessage) ?: BackupMessage.Failed
        // A fully successful manual run resolves any "action needed" notification that is still showing.
        if (message is BackupMessage.BackupRun && message.failed.isEmpty()) notifier.clear()
        showMessage(message)
        reloadAllBackups()
    }

    private fun runMessage(result: BackupRunResult): BackupMessage {
        if (result.issue != null || result.outcomes.isEmpty()) return BackupMessage.Failed
        val written = result.outcomes.filterValues { it is TargetOutcome.Written }.keys
        return BackupMessage.BackupRun(written, result.outcomes.keys - written)
    }

    // ---- Google Drive ----

    fun onConnectDrive() {
        if (local.value.connecting) return
        local.update { it.copy(connecting = true, connectError = null) }
        viewModelScope.launch {
            val result = attempt { driveConnector.connect() }.getOrElse {
                DriveConnectResult.Failed(DestinationProblem.FAILED)
            }
            handleConnect(result, fromConsent = false)
        }
    }

    /** The screen has started the consent UI; the request is one-shot. Connecting stays on until the result. */
    fun onConsentLaunched() = local.update { it.copy(consentRequest = null) }

    /** Result of the consent UI: the result `Intent`, or null when it was cancelled / returned nothing. */
    fun onConsentResult(data: Any?) {
        viewModelScope.launch {
            val result = attempt { driveConnector.finishConnect(data) }.getOrElse {
                DriveConnectResult.Failed(DestinationProblem.FAILED)
            }
            handleConnect(result, fromConsent = true)
        }
    }

    private suspend fun handleConnect(result: DriveConnectResult, fromConsent: Boolean) {
        when (result) {
            is DriveConnectResult.Connected -> {
                // Connecting Drive is the user's way to say "back up automatically".
                if (!settingsRepository.settings.first().backupEnabled) {
                    attempt { settingsRepository.setBackupEnabled(true) }
                }
                showMessage(BackupMessage.DriveConnected(result.account))
            }

            is DriveConnectResult.NeedsConsent -> if (fromConsent) {
                local.update { it.copy(connectError = DestinationProblem.FAILED) }
            } else {
                local.update { it.copy(consentRequest = result.request) }
                return // still connecting: the screen launches the consent UI
            }

            DriveConnectResult.Cancelled -> Unit

            is DriveConnectResult.Failed -> local.update { it.copy(connectError = result.problem) }
        }
        local.update { it.copy(connecting = false) }
    }

    fun onDisconnectDrive() = local.update { it.copy(confirmDisconnect = true) }

    fun onDismissDisconnect() = local.update { it.copy(confirmDisconnect = false) }

    fun onConfirmDisconnect() {
        local.update { it.copy(confirmDisconnect = false) }
        viewModelScope.launch {
            val result = attempt {
                driveConnector.disconnect()
                val issue = settingsRepository.settings.first().backupIssue
                if (issue != null && issue.isDriveIssue()) settingsRepository.setBackupIssue(null)
            }
            showMessage(if (result.isSuccess) BackupMessage.DriveDisconnected else BackupMessage.Failed)
        }
    }

    private fun BackupIssue.isDriveIssue() = this in DRIVE_ISSUES

    // ---- automatic backup ----

    fun onAutoBackupChange(enabled: Boolean) {
        viewModelScope.launch { attempt { settingsRepository.setBackupEnabled(enabled) } }
    }

    fun onBackupFrequencyChange(frequency: BackupFrequency) {
        viewModelScope.launch { attempt { settingsRepository.setBackupFrequency(frequency) } }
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

    /** Starts a restore from a listed backup ([fileId] = `BackupFile.id` within [source]). */
    fun onRestoreFile(source: BackupSource, fileId: String) = launchBusy {
        val state = local.value
        val items = if (source == BackupSource.DRIVE) state.driveBackups else state.backups
        val file = items.firstOrNull { it.file.id == fileId }?.file ?: return@launchBusy
        val destination = when (source) {
            BackupSource.DRIVE -> driveConnector.destination()

            BackupSource.FOLDER -> {
                val folder = settingsRepository.settings.first().backupFolderUri ?: return@launchBusy
                folderDestinationFactory.forFolder(folder)
            }
        }
        startRestore { destination.read(file) }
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
            val safety = attempt { backupRunner.run(BackupTrigger.BEFORE_RESTORE) }.getOrNull()
            if (safety == null || !(safety.noTargets || safety.anyWritten)) {
                dropRestore(RestoreStep.SafetyBackupFailed)
                reloadAllBackups()
                return@launchBusy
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
        reloadAllBackups()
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

    private suspend fun reloadAllBackups() {
        reloadBackups()
        if (settingsRepository.settings.first().driveAccount != null) reloadDriveBackups()
    }

    private suspend fun reloadBackups() {
        val folder = settingsRepository.settings.first().backupFolderUri
        if (folder == null) {
            local.update { it.copy(backups = emptyList(), backupsError = false) }
            return
        }
        val items = attempt { listBackups(folderDestinationFactory.forFolder(folder), BackupSource.FOLDER) }.getOrNull()
        local.update { it.copy(backups = items.orEmpty(), backupsError = items == null) }
    }

    private suspend fun reloadDriveBackups() {
        local.update { it.copy(driveLoading = true, driveError = null) }
        val result = attempt { listBackups(driveConnector.destination(), BackupSource.DRIVE) }
        val failure = result.exceptionOrNull()
        local.update {
            it.copy(
                driveLoading = false,
                driveBackups = result.getOrDefault(emptyList()),
                driveError = when (failure) {
                    null -> null
                    is DestinationException -> failure.problem
                    else -> DestinationProblem.FAILED
                },
            )
        }
    }

    private suspend fun listBackups(destination: BackupDestination, source: BackupSource): List<BackupItem> {
        val zone = clock.zone
        return destination.list().map { BackupItem(it, it.madeAt(zone), source) }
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
        val DRIVE_ISSUES = setOf(
            BackupIssue.DRIVE_AUTH_REQUIRED,
            BackupIssue.DRIVE_NOT_CONFIGURED,
            BackupIssue.DRIVE_NO_SPACE,
        )
        const val WIPE = '\u0000'
    }
}
