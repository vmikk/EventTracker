package dev.vmikk.eventtracker.testing

import dev.vmikk.eventtracker.domain.backup.BackupDestination
import dev.vmikk.eventtracker.domain.backup.BackupDocument
import dev.vmikk.eventtracker.domain.backup.BackupException
import dev.vmikk.eventtracker.domain.backup.BackupFile
import dev.vmikk.eventtracker.domain.backup.BackupPreview
import dev.vmikk.eventtracker.domain.backup.BackupProblem
import dev.vmikk.eventtracker.domain.backup.BackupService
import dev.vmikk.eventtracker.domain.backup.DocumentStore
import dev.vmikk.eventtracker.domain.backup.FolderDestinationFactory
import dev.vmikk.eventtracker.domain.backup.OpenedBackup
import dev.vmikk.eventtracker.domain.backup.PassphraseStore
import dev.vmikk.eventtracker.domain.backup.RestoreMode
import dev.vmikk.eventtracker.domain.backup.RestoreSummary
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Shared, ordered log so tests can assert the order of calls across fakes ("write:<name>", "restore:REPLACE"). */
class CallLog {
    val entries = mutableListOf<String>()
    fun add(entry: String) {
        entries += entry
    }
}

fun emptyPreview(encrypted: Boolean = false) = BackupPreview(
    exportedAt = Instant.parse("2026-12-01T10:00:00Z"),
    appVersion = "1.0",
    encrypted = encrypted,
    eventTypes = 2,
    properties = 1,
    dayEntries = 10,
    customEntries = 3,
    firstDate = LocalDate.of(2026, 1, 1),
    lastDate = LocalDate.of(2026, 11, 30),
)

/**
 * Scriptable [BackupService]. Backups it creates are `"backup:<passphrase or ->"` bytes; [open] succeeds when the
 * bytes are `"ok"` (plain) or `"enc:<passphrase>"` with the matching passphrase, and fails with the problem in
 * [openProblem] / for unknown content otherwise.
 */
class FakeBackupService(private val log: CallLog = CallLog()) : BackupService {
    val createdWith = mutableListOf<String?>()
    val exportJsonRanges = mutableListOf<ClosedRange<LocalDate>?>()
    val restored = mutableListOf<RestoreMode>()
    var exportJsonResult = "{}".toByteArray()
    var createFailure: Exception? = null
    var restoreFailure: Exception? = null
    var openProblem: BackupProblem? = null
    var summary = RestoreSummary(eventTypes = 2, dayEntries = 10, customEntries = 3)

    override suspend fun createBackup(passphrase: CharArray?): ByteArray {
        createFailure?.let { throw it }
        val text = passphrase?.concatToString()
        createdWith += text
        return "backup:${text ?: "-"}".toByteArray()
    }

    override suspend fun exportJson(range: ClosedRange<LocalDate>?): ByteArray {
        exportJsonRanges += range
        return exportJsonResult
    }

    override suspend fun open(bytes: ByteArray, passphrase: CharArray?): OpenedBackup {
        openProblem?.let { throw BackupException(it) }
        val text = bytes.decodeToString()
        val tried = passphrase?.concatToString()
        return when {
            text == "ok" -> opened(encrypted = false)

            text.startsWith("enc:") -> when {
                tried == null -> throw BackupException(BackupProblem.PASSPHRASE_REQUIRED)
                tried != text.removePrefix("enc:") -> throw BackupException(BackupProblem.WRONG_PASSPHRASE)
                else -> opened(encrypted = true)
            }

            else -> throw BackupException(BackupProblem.NOT_A_BACKUP)
        }
    }

    private fun opened(encrypted: Boolean) =
        OpenedBackup(BackupDocument(exportedAt = "2026-12-01T10:00:00Z"), emptyPreview(encrypted))

    override suspend fun restore(backup: OpenedBackup, mode: RestoreMode): RestoreSummary {
        log.add("restore:$mode")
        restoreFailure?.let { throw it }
        restored += mode
        return summary
    }
}

class FakePassphraseStore(initial: String? = null) : PassphraseStore {
    private val state = MutableStateFlow(initial)
    private val has = MutableStateFlow(initial != null)
    override val hasPassphrase: StateFlow<Boolean> = has
    val stored: String? get() = state.value

    override suspend fun get(): CharArray? = state.value?.toCharArray()

    override suspend fun set(passphrase: CharArray) {
        state.value = passphrase.concatToString()
        has.value = true
    }

    override suspend fun clear() {
        state.value = null
        has.value = false
    }
}

class FakeDocumentStore(private val log: CallLog = CallLog()) : DocumentStore {
    val documents = mutableMapOf<String, ByteArray>()
    val names = mutableMapOf<String, String>()
    val persisted = mutableListOf<String>()
    val released = mutableListOf<String>()
    var failWrites = false

    override suspend fun read(uri: String): ByteArray = documents[uri] ?: throw IOException("missing $uri")

    override suspend fun write(uri: String, bytes: ByteArray) {
        if (failWrites) throw IOException("write failed")
        log.add("doc-write:$uri")
        documents[uri] = bytes
    }

    override suspend fun displayName(uri: String): String? = names[uri]

    override suspend fun persistFolderAccess(treeUri: String) {
        persisted += treeUri
    }

    override suspend fun releaseFolderAccess(treeUri: String) {
        released += treeUri
    }
}

class FakeBackupDestination(private val log: CallLog = CallLog()) : BackupDestination {
    val files = mutableListOf<BackupFile>()
    val contents = mutableMapOf<String, ByteArray>()
    var failWrites = false
    var failList = false

    fun add(name: String, content: String, modifiedAt: Instant? = null) {
        val file = BackupFile("doc:$name", name, content.length.toLong(), modifiedAt)
        files += file
        contents[file.id] = content.toByteArray()
    }

    override suspend fun list(): List<BackupFile> {
        if (failList) throw IOException("list failed")
        return files.toList()
    }

    override suspend fun write(name: String, bytes: ByteArray): BackupFile {
        if (failWrites) throw IOException("write failed")
        log.add("write:$name")
        val file = BackupFile("doc:$name", name, bytes.size.toLong(), null)
        files.add(0, file)
        contents[file.id] = bytes
        return file
    }

    override suspend fun read(file: BackupFile): ByteArray = contents[file.id] ?: throw IOException("missing")

    override suspend fun delete(file: BackupFile) {
        files.remove(file)
    }
}

class FakeFolderDestinationFactory(val destination: FakeBackupDestination = FakeBackupDestination()) :
    FolderDestinationFactory {
    val requestedFolders = mutableListOf<String>()

    override fun forFolder(treeUri: String): BackupDestination {
        requestedFolders += treeUri
        return destination
    }
}
