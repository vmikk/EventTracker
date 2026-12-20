package dev.vmikk.eventtracker.ui.backup

import dev.vmikk.eventtracker.domain.backup.BackupException
import dev.vmikk.eventtracker.domain.backup.BackupProblem
import dev.vmikk.eventtracker.domain.backup.RestoreMode
import dev.vmikk.eventtracker.domain.backup.RestoreSummary
import dev.vmikk.eventtracker.domain.backup.parseBackupFileTime
import dev.vmikk.eventtracker.domain.model.AppSettings
import dev.vmikk.eventtracker.testing.CallLog
import dev.vmikk.eventtracker.testing.FakeBackupDestination
import dev.vmikk.eventtracker.testing.FakeBackupService
import dev.vmikk.eventtracker.testing.FakeDocumentStore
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

    private fun viewModel(
        settings: FakeSettingsRepository = this.settings,
        passphrases: FakePassphraseStore = this.passphrases,
    ): BackupViewModel {
        return BackupViewModel(service, passphrases, documents, factory, settings, clock)
    }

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
            assertTrue(service.createdWith.isEmpty())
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
    fun `back up now writes named file with stored passphrase and updates last backup`() = runTest {
        val pass = FakePassphraseStore("secret-pass")
        val vm = viewModel(passphrases = pass)
        vm.collected {
            onBackUpNow()
            assertEquals(listOf("secret-pass"), service.createdWith)
            assertEquals(listOf("write:$expectedName"), log.entries)
            assertEquals("backup:secret-pass", destination.contents["doc:$expectedName"]!!.decodeToString())
            assertEquals(clock.millis(), settings.settings.first().lastBackupSuccessAt)
            assertEquals(BackupMessage.BackupSaved, state().message)
            assertEquals(1, state().backups.size) // list reloaded
            assertFalse(state().busy)
            onMessageShown()
            assertNull(state().message)
        }
    }

    @Test
    fun `back up now without passphrase is unencrypted`() = runTest {
        val vm = viewModel()
        vm.collected {
            onBackUpNow()
            assertEquals(listOf<String?>(null), service.createdWith)
        }
    }

    @Test
    fun `back up failure shows error and keeps last backup`() = runTest {
        destination.failWrites = true
        val vm = viewModel()
        vm.collected {
            onBackUpNow()
            assertEquals(BackupMessage.Failed, state().message)
            assertNull(settings.settings.first().lastBackupSuccessAt)
            assertFalse(state().busy)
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
    fun `restore replace writes safety backup first then restores`() = runTest {
        putFile("ok")
        val vm = viewModel()
        vm.collected {
            onRestoreFile("doc:eventtracker-2026-12-01-100000.etbk")
            val step = state().restoreStep as RestoreStep.Preview
            assertEquals(RestoreMode.REPLACE, step.mode)
            assertEquals(emptyPreview(), step.preview)
            onRestoreConfirm()
            assertEquals(listOf("write:$expectedName", "restore:REPLACE"), log.entries)
            assertNull(state().restoreStep)
            assertEquals(BackupMessage.Restored(service.summary), state().message)
            assertFalse(state().busy)
            assertEquals(2, state().backups.size) // safety backup is listed now
        }
    }

    @Test
    fun `restore merge does not write a safety backup`() = runTest {
        putFile("ok")
        val vm = viewModel()
        vm.collected {
            onRestoreFile("doc:eventtracker-2026-12-01-100000.etbk")
            onRestoreModeChange(RestoreMode.MERGE)
            assertEquals(RestoreMode.MERGE, (state().restoreStep as RestoreStep.Preview).mode)
            onRestoreConfirm()
            assertEquals(listOf("restore:MERGE"), log.entries)
            assertEquals(1, destination.files.size)
        }
    }

    @Test
    fun `replace without a folder restores without safety backup`() = runTest {
        documents.documents["content://picked"] = "ok".toByteArray()
        val vm = viewModel(FakeSettingsRepository())
        vm.collected {
            onRestoreUri("content://picked")
            onRestoreConfirm()
            assertEquals(listOf("restore:REPLACE"), log.entries)
        }
    }

    @Test
    fun `safety backup failure aborts the replace`() = runTest {
        putFile("ok")
        val vm = viewModel()
        vm.collected {
            onRestoreFile("doc:eventtracker-2026-12-01-100000.etbk")
            destination.failWrites = true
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
            onRestoreFile("doc:eventtracker-2026-12-01-100000.etbk")
            val step = state().restoreStep as RestoreStep.Preview
            assertTrue(step.preview.encrypted)
        }
    }

    @Test
    fun `encrypted backup without stored passphrase asks, wrong=false, then retry works`() = runTest {
        putFile("enc:other-pass")
        val vm = viewModel()
        vm.collected {
            onRestoreFile("doc:eventtracker-2026-12-01-100000.etbk")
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
            onRestoreFile("doc:eventtracker-2026-12-01-100000.etbk")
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
            onRestoreFile("doc:eventtracker-2026-12-01-100000.etbk")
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

    private companion object {
        const val FOLDER = "content://folder"
    }
}
