package dev.vmikk.eventtracker.testing

import dev.vmikk.eventtracker.domain.backup.BackupDestination
import dev.vmikk.eventtracker.domain.backup.BackupDocument
import dev.vmikk.eventtracker.domain.backup.BackupException
import dev.vmikk.eventtracker.domain.backup.BackupFile
import dev.vmikk.eventtracker.domain.backup.BackupIssue
import dev.vmikk.eventtracker.domain.backup.BackupNotifier
import dev.vmikk.eventtracker.domain.backup.BackupPreview
import dev.vmikk.eventtracker.domain.backup.BackupProblem
import dev.vmikk.eventtracker.domain.backup.BackupRunResult
import dev.vmikk.eventtracker.domain.backup.BackupRunner
import dev.vmikk.eventtracker.domain.backup.BackupService
import dev.vmikk.eventtracker.domain.backup.BackupTrigger
import dev.vmikk.eventtracker.domain.backup.DocumentStore
import dev.vmikk.eventtracker.domain.backup.DriveConnectResult
import dev.vmikk.eventtracker.domain.backup.DriveConnector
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

/**
 * In-memory [BackupDestination]. [writeFailure]/[listFailure]/[deleteFailure] (e.g. a [DestinationException]) take
 * precedence over the boolean switches. Deletions are recorded in [deleted]. [label] prefixes log entries
 * ("write:<name>" by default, "<label>-write:<name>" when set) so tests with two destinations can tell them apart.
 */
class FakeBackupDestination(private val log: CallLog = CallLog(), private val label: String? = null) :
    BackupDestination {
    val files = mutableListOf<BackupFile>()
    val contents = mutableMapOf<String, ByteArray>()
    val deleted = mutableListOf<BackupFile>()
    var failWrites = false
    var failList = false
    var writeFailure: Exception? = null
    var listFailure: Exception? = null
    var deleteFailure: Exception? = null

    fun add(name: String, content: String, modifiedAt: Instant? = null, deviceName: String? = null) {
        val file = BackupFile("doc:$name", name, content.length.toLong(), modifiedAt, deviceName)
        files += file
        contents[file.id] = content.toByteArray()
    }

    override suspend fun list(): List<BackupFile> {
        listFailure?.let { throw it }
        if (failList) throw IOException("list failed")
        return files.toList()
    }

    override suspend fun write(name: String, bytes: ByteArray): BackupFile {
        writeFailure?.let { throw it }
        if (failWrites) throw IOException("write failed")
        log.add(if (label == null) "write:$name" else "$label-write:$name")
        val file = BackupFile("doc:$name", name, bytes.size.toLong(), null)
        files.add(0, file)
        contents[file.id] = bytes
        return file
    }

    override suspend fun read(file: BackupFile): ByteArray = contents[file.id] ?: throw IOException("missing")

    override suspend fun delete(file: BackupFile) {
        deleteFailure?.let { throw it }
        files.remove(file)
        deleted += file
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

/**
 * Scriptable [DriveConnector]. [connectResult] is returned by [connect]; [finishResult] by [finishConnect]. A
 * [DriveConnectResult.Connected] result also stores the account in [settings] (like the real connector);
 * [disconnect] clears it. [destination] is what [destination] returns.
 */
class FakeDriveConnector(
    private val settings: FakeSettingsRepository,
    val destination: FakeBackupDestination = FakeBackupDestination(label = "drive"),
) : DriveConnector {
    var connectResult: DriveConnectResult = DriveConnectResult.Connected("me@example.com")
    var finishResult: DriveConnectResult = DriveConnectResult.Connected("me@example.com")
    val consentResults = mutableListOf<Any?>()
    var disconnects = 0

    override suspend fun connect(): DriveConnectResult = store(connectResult)

    override suspend fun finishConnect(consentResult: Any?): DriveConnectResult {
        consentResults += consentResult
        return store(finishResult)
    }

    override suspend fun disconnect() {
        disconnects++
        settings.setDriveAccount(null)
        settings.setLastDriveBackupAt(null)
    }

    override fun destination(): BackupDestination = destination

    private suspend fun store(result: DriveConnectResult): DriveConnectResult {
        if (result is DriveConnectResult.Connected) settings.setDriveAccount(result.account)
        return result
    }
}

/** [BackupRunner] returning [result] (default: nothing configured) and recording triggers in [triggers] and [log]. */
class FakeBackupRunner(private val log: CallLog = CallLog()) : BackupRunner {
    var result: BackupRunResult = BackupRunResult(at = Instant.parse("2026-12-20T10:00:00Z"), outcomes = emptyMap())
    val triggers = mutableListOf<BackupTrigger>()

    override suspend fun run(trigger: BackupTrigger): BackupRunResult {
        triggers += trigger
        log.add("run:$trigger")
        return result
    }
}

class FakeBackupNotifier : BackupNotifier {
    val shown = mutableListOf<BackupIssue>()
    var clears = 0

    override fun showActionNeeded(issue: BackupIssue) {
        shown += issue
    }

    override fun clear() {
        clears++
    }
}
