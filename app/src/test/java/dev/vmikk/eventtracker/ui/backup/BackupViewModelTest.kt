package dev.vmikk.eventtracker.ui.backup

import dev.vmikk.eventtracker.domain.backup.BackupException
import dev.vmikk.eventtracker.domain.backup.BackupFile
import dev.vmikk.eventtracker.domain.backup.BackupIssue
import dev.vmikk.eventtracker.domain.backup.BackupProblem
import dev.vmikk.eventtracker.domain.backup.BackupRunResult
import dev.vmikk.eventtracker.domain.backup.BackupTarget
import dev.vmikk.eventtracker.domain.backup.BackupTrigger
import dev.vmikk.eventtracker.domain.backup.ConsentRequest
import dev.vmikk.eventtracker.domain.backup.DestinationException
import dev.vmikk.eventtracker.domain.backup.DestinationProblem
import dev.vmikk.eventtracker.domain.backup.DriveConnectResult
import dev.vmikk.eventtracker.domain.backup.RestoreMode
import dev.vmikk.eventtracker.domain.backup.RestoreSummary
import dev.vmikk.eventtracker.domain.backup.TargetOutcome
import dev.vmikk.eventtracker.domain.backup.parseBackupFileTime
import dev.vmikk.eventtracker.domain.model.AppSettings
import dev.vmikk.eventtracker.domain.model.BackupFrequency
import dev.vmikk.eventtracker.testing.CallLog
import dev.vmikk.eventtracker.testing.FakeBackupDestination
import dev.vmikk.eventtracker.testing.FakeBackupNotifier
import dev.vmikk.eventtracker.testing.FakeBackupRunner
import dev.vmikk.eventtracker.testing.FakeBackupService
import dev.vmikk.eventtracker.testing.FakeDocumentStore
import dev.vmikk.eventtracker.testing.FakeDriveConnector
import dev.vmikk.eventtracker.testing.FakeFolderDestinationFactory
import dev.vmikk.eventtracker.testing.FakePassphraseStore
import dev.vmikk.eventtracker.testing.FakeSettingsRepository
import dev.vmikk.eventtracker.testing.MainDispatcherRule
import dev.vmikk.eventtracker.testing.emptyPreview
import dev.vmikk.eventtracker.testing.fixedClock
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class BackupViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val log = CallLog()
    private val clock = fixedClock(LocalDate.of(2026, 12, 19)) // 2026-12-19T12:00:00Z
    private val expectedName = "eventtracker-2026-12-19-120000.etbk"
    private val service = FakeBackupService(log)
    private val passphrases = FakePassphraseStore()
    private val documents = FakeDocumentStore(log)
    private val factory = FakeFolderDestinationFactory(FakeBackupDestination(log))
    private val destination = factory.destination
    private val settings = FakeSettingsRepository(AppSettings(backupFolderUri = FOLDER))
    private val connector = FakeDriveConnector(settings, FakeBackupDestination(log, "drive"))
    private val runner = FakeBackupRunner(log)
    private val notifier = FakeBackupNotifier()
    private val driveDestination = connector.destination

    private fun viewModel(
        settings: FakeSettingsRepository = this.settings,
        passphrases: FakePassphraseStore = this.passphrases,
        connector: FakeDriveConnector = this.connector,
    ): BackupViewModel {
        return BackupViewModel(service, passphrases, documents, factory, settings, connector, runner, notifier, clock)
    }

    private fun written(vararg targets: BackupTarget) = BackupRunResult(
        at = Instant.parse("2026-12-19T12:00:00Z"),
        outcomes = targets.associateWith { TargetOutcome.Written(BackupFile("x", "x", 1, null), 0) },
    )

    private fun failedRun(target: BackupTarget) = BackupRunResult(
        at = Instant.parse("2026-12-19T12:00:00Z"),
        outcomes = mapOf(target to TargetOutcome.Failed(DestinationProblem.TRANSIENT)),
    )

    private fun BackupViewModel.state() = uiState.value

    /** Keeps the WhileSubscribed state flow active for the duration of the block. */
    private suspend fun BackupViewModel.collected(block: suspend BackupViewModel.() -> Unit) = coroutineScope {
        val job = launch(mainRule.dispatcher) { uiState.collect { } }
        try {
            block()
        } finally {
            job.cancel()
        }
    }

    @Test
    fun `loads folder name and backups`() = runTest {
        documents.names[FOLDER] = "My backups"
        destination.add("eventtracker-2026-12-18-090000.etbk", "x")
        destination.add("eventtracker-2026-12-17-090000.etbk", "y", Instant.parse("2026-12-17T10:00:00Z"))
        val vm = viewModel()
        vm.collected {
            val state = state()
            assertEquals(FOLDER, state.folderUri)
            assertEquals("My backups", state.folderName)
            assertEquals(2, state.backups.size)
            // No modification time → parsed from the file name (clock zone is UTC).
            assertEquals(Instant.parse("2026-12-18T09:00:00Z"), state.backups[0].at)
            assertEquals(Instant.parse("2026-12-17T10:00:00Z"), state.backups[1].at)
            assertTrue(state.canBackUp)
        }
    }

    @Test
    fun `no folder disables back up now`() = runTest {
        val vm = viewModel(FakeSettingsRepository())
        vm.collected {
            assertFalse(state().hasFolder)
            assertFalse(state().canBackUp)
            onBackUpNow()
            assertTrue(destination.files.isEmpty())
            assertEquals(BackupMessage.Failed, state().message) // no target configured
        }
    }

    @Test
    fun `folder pick persists new, releases old and saves setting`() = runTest {
        val vm = viewModel()
        vm.collected {
            onFolderPicked("content://new")
            assertEquals(listOf("content://new"), documents.persisted)
            assertEquals(listOf(FOLDER), documents.released)
            assertEquals("content://new", settings.settings.first().backupFolderUri)
            assertEquals("content://new", state().folderUri)
            assertTrue("content://new" in factory.requestedFolders)
        }
    }

    @Test
    fun `picking the same folder does not release it`() = runTest {
        val vm = viewModel()
        vm.collected {
            onFolderPicked(FOLDER)
            assertTrue(documents.released.isEmpty())
            assertEquals(FOLDER, settings.settings.first().backupFolderUri)
        }
    }

    @Test
    fun `picking a folder clears a folder-unavailable issue but not a drive issue`() = runTest {
        val lost =
            FakeSettingsRepository(AppSettings(backupFolderUri = FOLDER, backupIssue = BackupIssue.FOLDER_UNAVAILABLE))
        viewModel(lost).collected {
            onFolderPicked(FOLDER)
            assertNull(lost.settings.first().backupIssue)
        }
        val drive =
            FakeSettingsRepository(AppSettings(backupFolderUri = FOLDER, backupIssue = BackupIssue.DRIVE_NO_SPACE))
        viewModel(drive).collected {
            onFolderPicked("content://new")
            assertEquals(BackupIssue.DRIVE_NO_SPACE, drive.settings.first().backupIssue)
        }
    }

    @Test
    fun `back up now runs the runner with MANUAL and reports all written`() = runTest {
        runner.result = written(BackupTarget.FOLDER)
        val vm = viewModel()
        vm.collected {
            onBackUpNow()
            assertEquals(listOf(BackupTrigger.MANUAL), runner.triggers)
            assertEquals(BackupMessage.BackupRun(setOf(BackupTarget.FOLDER), emptySet()), state().message)
            assertFalse(state().busy)
            onMessageShown()
            assertNull(state().message)
        }
    }

    @Test
    fun `successful manual back up clears the action needed notification`() = runTest {
        runner.result = written(BackupTarget.FOLDER)
        val vm = viewModel()
        vm.collected {
            onBackUpNow()
            assertEquals(1, notifier.clears)
        }
    }

    @Test
    fun `failed or partial manual back up keeps the notification`() = runTest {
        settings.setDriveAccount("me@example.com")
        runner.result = failedRun(BackupTarget.FOLDER)
        val vm = viewModel()
        vm.collected {
            onBackUpNow()
            runner.result = written(BackupTarget.FOLDER).let {
                it.copy(
                    outcomes =
                        it.outcomes + (BackupTarget.DRIVE to TargetOutcome.Failed(DestinationProblem.TRANSIENT)),
                )
            }
            onBackUpNow()
            assertEquals(0, notifier.clears)
        }
    }

    @Test
    fun `back up now reports partial success`() = runTest {
        settings.setDriveAccount("me@example.com")
        runner.result = written(BackupTarget.FOLDER).let {
            it.copy(outcomes = it.outcomes + (BackupTarget.DRIVE to TargetOutcome.Failed(DestinationProblem.TRANSIENT)))
        }
        val vm = viewModel()
        vm.collected {
            onBackUpNow()
            assertEquals(
                BackupMessage.BackupRun(setOf(BackupTarget.FOLDER), setOf(BackupTarget.DRIVE)),
                state().message,
            )
        }
    }

    @Test
    fun `back up now with run level issue shows failure`() = runTest {
        runner.result = BackupRunResult(Instant.EPOCH, emptyMap(), BackupIssue.PASSPHRASE_UNAVAILABLE)
        val vm = viewModel()
        vm.collected {
            onBackUpNow()
            assertEquals(BackupMessage.Failed, state().message)
        }
    }

    @Test
    fun `back up now reloads the folder and drive lists`() = runTest {
        settings.setDriveAccount("me@example.com")
        val vm = viewModel()
        vm.collected {
            destination.add("eventtracker-2026-12-18-090000.etbk", "x")
            driveDestination.add("eventtracker-2026-12-18-090000.etbk", "y")
            runner.result = written(BackupTarget.FOLDER, BackupTarget.DRIVE)
            onBackUpNow()
            assertEquals(1, state().backups.size)
            assertEquals(1, state().drive.backups.size)
        }
    }

    @Test
    fun `save as file writes to the picked document`() = runTest {
        val vm = viewModel()
        vm.collected {
            assertEquals(expectedName, suggestedFileName())
            onSaveBackupTo("content://doc/1")
            assertEquals("backup:-", documents.documents["content://doc/1"]!!.decodeToString())
            assertEquals(BackupMessage.FileSaved, state().message)
        }
    }

    @Test
    fun `turning encryption on opens dialog and saving stores the passphrase`() = runTest {
        val vm = viewModel()
        vm.collected {
            assertFalse(state().encrypted)
            onEncryptionSwitch(true)
            assertEquals(EncryptionDialog.SetPassphrase(change = false), state().encryptionDialog)
            onSetPassphrase("correct horse".toCharArray())
            assertEquals("correct horse", passphrases.stored)
            assertTrue(state().encrypted)
            assertNull(state().encryptionDialog)
            assertEquals(BackupMessage.PassphraseSaved, state().message)
        }
    }

    @Test
    fun `too short passphrase is ignored`() = runTest {
        val vm = viewModel()
        vm.collected {
            onEncryptionSwitch(true)
            onSetPassphrase("short".toCharArray())
            assertNull(passphrases.stored)
            assertEquals(EncryptionDialog.SetPassphrase(change = false), state().encryptionDialog)
        }
    }

    @Test
    fun `cancelling the dialog leaves encryption off`() = runTest {
        val vm = viewModel()
        vm.collected {
            onEncryptionSwitch(true)
            onEncryptionDialogDismiss()
            assertNull(state().encryptionDialog)
            assertFalse(state().encrypted)
        }
    }

    @Test
    fun `turning encryption off asks first and then clears`() = runTest {
        val pass = FakePassphraseStore("old-passphrase")
        val vm = viewModel(passphrases = pass)
        vm.collected {
            assertTrue(state().encrypted)
            onEncryptionSwitch(false)
            assertEquals(EncryptionDialog.ConfirmDisable, state().encryptionDialog)
            assertEquals("old-passphrase", pass.stored)
            onConfirmDisableEncryption()
            assertNull(pass.stored)
            assertFalse(state().encrypted)
            assertEquals(BackupMessage.EncryptionDisabled, state().message)
        }
    }

    @Test
    fun `change passphrase replaces the stored one`() = runTest {
        val pass = FakePassphraseStore("old-passphrase")
        val vm = viewModel(passphrases = pass)
        vm.collected {
            onChangePassphrase()
            assertEquals(EncryptionDialog.SetPassphrase(change = true), state().encryptionDialog)
            onSetPassphrase("brand-new-pass".toCharArray())
            assertEquals("brand-new-pass", pass.stored)
        }
    }

    @Test
    fun `passphrase validation`() {
        assertEquals(PassphraseError.TOO_SHORT, validatePassphrase("short", "short"))
        assertEquals(PassphraseError.MISMATCH, validatePassphrase("long-enough", "long-enougH"))
        assertNull(validatePassphrase("long-enough", "long-enough"))
    }

    @Test
    fun `file name time parsing`() {
        val zone = clock.zone
        assertEquals(
            Instant.parse("2026-12-19T21:05:12Z"),
            parseBackupFileTime("eventtracker-2026-12-19-210512.etbk", zone),
        )
        assertNull(parseBackupFileTime("eventtracker-garbage.etbk", zone))
    }

    // ---- restore ----

    private fun putFile(content: String, name: String = "eventtracker-2026-12-01-100000.etbk") =
        destination.add(name, content)

    @Test
    fun `restore replace runs safety backup first then restores`() = runTest {
        putFile("ok")
        runner.result = written(BackupTarget.FOLDER)
        val vm = viewModel()
        vm.collected {
            onRestoreFile(BackupSource.FOLDER, "doc:eventtracker-2026-12-01-100000.etbk")
            val step = state().restoreStep as RestoreStep.Preview
            assertEquals(RestoreMode.REPLACE, step.mode)
            assertEquals(emptyPreview(), step.preview)
            onRestoreConfirm()
            assertEquals(listOf("run:BEFORE_RESTORE", "restore:REPLACE"), log.entries)
            assertNull(state().restoreStep)
            assertEquals(BackupMessage.Restored(service.summary), state().message)
            assertFalse(state().busy)
        }
    }

    @Test
    fun `restore merge does not write a safety backup`() = runTest {
        putFile("ok")
        val vm = viewModel()
        vm.collected {
            onRestoreFile(BackupSource.FOLDER, "doc:eventtracker-2026-12-01-100000.etbk")
            onRestoreModeChange(RestoreMode.MERGE)
            assertEquals(RestoreMode.MERGE, (state().restoreStep as RestoreStep.Preview).mode)
            onRestoreConfirm()
            assertEquals(listOf("restore:MERGE"), log.entries)
            assertEquals(1, destination.files.size)
        }
    }

    @Test
    fun `replace with no targets restores without safety backup`() = runTest {
        documents.documents["content://picked"] = "ok".toByteArray()
        val vm = viewModel(FakeSettingsRepository())
        vm.collected {
            onRestoreUri("content://picked")
            onRestoreConfirm()
            assertEquals(listOf("run:BEFORE_RESTORE", "restore:REPLACE"), log.entries)
            assertEquals(1, service.restored.size)
        }
    }

    @Test
    fun `safety backup failure aborts the replace`() = runTest {
        putFile("ok")
        val vm = viewModel()
        vm.collected {
            onRestoreFile(BackupSource.FOLDER, "doc:eventtracker-2026-12-01-100000.etbk")
            runner.result = failedRun(BackupTarget.FOLDER)
            onRestoreConfirm()
            assertEquals(RestoreStep.SafetyBackupFailed, state().restoreStep)
            assertTrue(service.restored.isEmpty())
            assertTrue("restore:REPLACE" !in log.entries)
            onRestoreCancel()
            assertNull(state().restoreStep)
        }
    }

    @Test
    fun `encrypted backup opens directly with the stored passphrase`() = runTest {
        putFile("enc:stored-pass")
        val vm = viewModel(passphrases = FakePassphraseStore("stored-pass"))
        vm.collected {
            onRestoreFile(BackupSource.FOLDER, "doc:eventtracker-2026-12-01-100000.etbk")
            val step = state().restoreStep as RestoreStep.Preview
            assertTrue(step.preview.encrypted)
        }
    }

    @Test
    fun `encrypted backup without stored passphrase asks, wrong=false, then retry works`() = runTest {
        putFile("enc:other-pass")
        val vm = viewModel()
        vm.collected {
            onRestoreFile(BackupSource.FOLDER, "doc:eventtracker-2026-12-01-100000.etbk")
            assertEquals(RestoreStep.AskPassphrase(wrong = false), state().restoreStep)
            onRestorePassphrase("not-it-at-all".toCharArray())
            assertEquals(RestoreStep.AskPassphrase(wrong = true), state().restoreStep)
            onRestorePassphrase("other-pass".toCharArray())
            assertTrue(state().restoreStep is RestoreStep.Preview)
            assertFalse(state().busy)
        }
    }

    @Test
    fun `wrong stored passphrase asks with wrong=true`() = runTest {
        putFile("enc:other-pass")
        val vm = viewModel(passphrases = FakePassphraseStore("stored-pass"))
        vm.collected {
            onRestoreFile(BackupSource.FOLDER, "doc:eventtracker-2026-12-01-100000.etbk")
            assertEquals(RestoreStep.AskPassphrase(wrong = true), state().restoreStep)
            onRestorePassphrase("other-pass".toCharArray())
            assertTrue(state().restoreStep is RestoreStep.Preview)
        }
    }

    @Test
    fun `newer format shows problem`() = runTest {
        documents.documents["content://picked"] = "ok".toByteArray()
        service.openProblem = BackupProblem.NEWER_FORMAT
        val vm = viewModel()
        vm.collected {
            onRestoreUri("content://picked")
            assertEquals(RestoreStep.Problem(BackupProblem.NEWER_FORMAT), state().restoreStep)
            onRestoreCancel()
            assertNull(state().restoreStep)
        }
    }

    @Test
    fun `not a backup file shows problem`() = runTest {
        documents.documents["content://picked"] = "garbage".toByteArray()
        val vm = viewModel()
        vm.collected {
            onRestoreUri("content://picked")
            assertEquals(RestoreStep.Problem(BackupProblem.NOT_A_BACKUP), state().restoreStep)
        }
    }

    @Test
    fun `unreadable file gives a generic error and no flow`() = runTest {
        val vm = viewModel()
        vm.collected {
            onRestoreUri("content://missing")
            assertNull(state().restoreStep)
            assertEquals(BackupMessage.Failed, state().message)
            assertFalse(state().busy)
        }
    }

    @Test
    fun `restore problem during write is shown as dialog`() = runTest {
        documents.documents["content://picked"] = "ok".toByteArray()
        val vm = viewModel(FakeSettingsRepository())
        vm.collected {
            onRestoreUri("content://picked")
            service.restoreFailure = BackupException(BackupProblem.INVALID_CONTENT)
            onRestoreConfirm()
            assertEquals(RestoreStep.Problem(BackupProblem.INVALID_CONTENT), state().restoreStep)
        }
    }

    @Test
    fun `unexpected restore error gives generic message`() = runTest {
        documents.documents["content://picked"] = "ok".toByteArray()
        val vm = viewModel(FakeSettingsRepository())
        vm.collected {
            onRestoreUri("content://picked")
            service.restoreFailure = IllegalStateException("boom")
            onRestoreConfirm()
            assertNull(state().restoreStep)
            assertEquals(BackupMessage.Failed, state().message)
        }
    }

    @Test
    fun `cancel clears the flow and confirm is then a no-op`() = runTest {
        putFile("ok")
        val vm = viewModel()
        vm.collected {
            onRestoreFile(BackupSource.FOLDER, "doc:eventtracker-2026-12-01-100000.etbk")
            onRestoreCancel()
            assertNull(state().restoreStep)
            onRestoreConfirm()
            assertTrue(log.entries.isEmpty())
        }
    }

    @Test
    fun `restore summary message carries counts`() {
        val summary = RestoreSummary(1, 2, 3, droppedValues = 4)
        assertEquals(BackupMessage.Restored(summary), BackupMessage.Restored(RestoreSummary(1, 2, 3, 4)))
    }

    @Test
    fun `list failure sets the folder error`() = runTest {
        destination.failList = true
        val vm = viewModel()
        vm.collected {
            assertTrue(state().backupsError)
            assertTrue(state().backups.isEmpty())
        }
    }

    // ---- Google Drive ----

    private fun driveVm(initial: AppSettings = AppSettings()) = FakeSettingsRepository(initial).let {
        it to viewModel(it, connector = FakeDriveConnector(it, driveDestination))
    }

    @Test
    fun `connect stores account, shows message and turns auto backup on`() = runTest {
        val (repo, vm) = driveVm()
        vm.collected {
            onConnectDrive()
            assertEquals("me@example.com", state().drive.account)
            assertEquals(BackupMessage.DriveConnected("me@example.com"), state().message)
            assertTrue(repo.settings.first().backupEnabled)
            assertFalse(state().drive.connecting)
            assertTrue(state().autoBackup.available)
        }
    }

    @Test
    fun `connect keeps auto backup enabled and frequency`() = runTest {
        val (repo, vm) = driveVm(AppSettings(backupEnabled = true, backupFrequency = BackupFrequency.WEEKLY))
        vm.collected {
            onConnectDrive()
            assertTrue(repo.settings.first().backupEnabled)
            assertEquals(BackupFrequency.WEEKLY, repo.settings.first().backupFrequency)
        }
    }

    @Test
    fun `consent flow launches once then finishes with the same result`() = runTest {
        val request = ConsentRequest(Any())
        val fake = FakeDriveConnector(settings, driveDestination)
        fake.connectResult = DriveConnectResult.NeedsConsent(request)
        val vm = viewModel(connector = fake)
        vm.collected {
            onConnectDrive()
            assertSame(request, state().consentRequest)
            assertTrue(state().drive.connecting)
            onConsentLaunched()
            assertNull(state().consentRequest)
            assertTrue(state().drive.connecting)
            val data = Any()
            onConsentResult(data)
            assertSame(data, fake.consentResults.single())
            assertEquals("me@example.com", state().drive.account)
            assertFalse(state().drive.connecting)
        }
    }

    @Test
    fun `consent result null cancels`() = runTest {
        val fake = FakeDriveConnector(settings, driveDestination)
        fake.connectResult = DriveConnectResult.NeedsConsent(ConsentRequest(Any()))
        fake.finishResult = DriveConnectResult.Cancelled
        val vm = viewModel(connector = fake)
        vm.collected {
            onConnectDrive()
            onConsentLaunched()
            onConsentResult(null)
            assertFalse(state().drive.connecting)
            assertNull(state().drive.account)
            assertNull(state().message)
        }
    }

    @Test
    fun `connect failure is shown as connect error and cleared on retry`() = runTest {
        val fake = FakeDriveConnector(settings, driveDestination)
        fake.connectResult = DriveConnectResult.Failed(DestinationProblem.NOT_CONFIGURED)
        val vm = viewModel(connector = fake)
        vm.collected {
            onConnectDrive()
            assertEquals(DestinationProblem.NOT_CONFIGURED, state().drive.connectError)
            assertFalse(state().drive.connecting)
            fake.connectResult = DriveConnectResult.Connected("me@example.com")
            onConnectDrive()
            assertNull(state().drive.connectError)
        }
    }

    @Test
    fun `drive backups load on connect with source and device`() = runTest {
        driveDestination.add("eventtracker-2026-12-18-090000.etbk", "y", deviceName = "Pixel 8")
        val (_, vm) = driveVm()
        vm.collected {
            assertTrue(state().drive.backups.isEmpty())
            onConnectDrive()
            val item = state().drive.backups.single()
            assertEquals(BackupSource.DRIVE, item.source)
            assertEquals("Pixel 8", item.file.deviceName)
            assertEquals(Instant.parse("2026-12-18T09:00:00Z"), item.at)
        }
    }

    @Test
    fun `drive list auth error is surfaced`() = runTest {
        driveDestination.listFailure = DestinationException(DestinationProblem.AUTH_REQUIRED)
        val (_, vm) = driveVm(AppSettings(driveAccount = "me@example.com"))
        vm.collected {
            assertEquals(DestinationProblem.AUTH_REQUIRED, state().drive.backupsError)
            assertTrue(state().drive.backups.isEmpty())
        }
    }

    @Test
    fun `drive list unexpected error is FAILED`() = runTest {
        driveDestination.listFailure = IllegalStateException("boom")
        val (_, vm) = driveVm(AppSettings(driveAccount = "me@example.com"))
        vm.collected { assertEquals(DestinationProblem.FAILED, state().drive.backupsError) }
    }

    @Test
    fun `disconnect needs confirmation, clears account and drive issue`() = runTest {
        val (repo, vm) = driveVm(AppSettings(driveAccount = "me@example.com", backupIssue = BackupIssue.DRIVE_NO_SPACE))
        vm.collected {
            onDisconnectDrive()
            assertTrue(state().confirmDisconnect)
            onDismissDisconnect()
            assertFalse(state().confirmDisconnect)
            assertEquals("me@example.com", state().drive.account)
            onDisconnectDrive()
            onConfirmDisconnect()
            assertFalse(state().confirmDisconnect)
            assertNull(state().drive.account)
            assertNull(repo.settings.first().backupIssue)
            assertEquals(BackupMessage.DriveDisconnected, state().message)
        }
    }

    @Test
    fun `disconnect keeps a folder issue`() = runTest {
        val (repo, vm) = driveVm(
            AppSettings(driveAccount = "me@example.com", backupIssue = BackupIssue.FOLDER_UNAVAILABLE),
        )
        vm.collected {
            onConfirmDisconnect()
            assertEquals(BackupIssue.FOLDER_UNAVAILABLE, repo.settings.first().backupIssue)
        }
    }

    @Test
    fun `auto backup switch and frequency write settings`() = runTest {
        val vm = viewModel()
        vm.collected {
            onAutoBackupChange(true)
            onBackupFrequencyChange(BackupFrequency.WEEKLY)
            assertTrue(state().autoBackup.enabled)
            assertEquals(BackupFrequency.WEEKLY, state().autoBackup.frequency)
            onAutoBackupChange(false)
            assertFalse(settings.settings.first().backupEnabled)
        }
    }

    @Test
    fun `auto backup availability and issue come from settings`() = runTest {
        val none = viewModel(FakeSettingsRepository())
        none.collected { assertFalse(state().autoBackup.available) }
        val withIssue = viewModel(FakeSettingsRepository(AppSettings(backupIssue = BackupIssue.FOLDER_UNAVAILABLE)))
        withIssue.collected { assertEquals(BackupIssue.FOLDER_UNAVAILABLE, state().autoBackup.issue) }
        viewModel().collected { assertTrue(state().autoBackup.available) }
    }

    @Test
    fun `restore from a drive item reads the drive destination`() = runTest {
        driveDestination.add("eventtracker-2026-12-01-100000.etbk", "ok")
        val (_, vm) = driveVm(AppSettings(driveAccount = "me@example.com"))
        vm.collected {
            onRestoreFile(BackupSource.DRIVE, "doc:eventtracker-2026-12-01-100000.etbk")
            assertTrue(state().restoreStep is RestoreStep.Preview)
        }
    }

    private companion object {
        const val FOLDER = "content://folder"
    }
}
