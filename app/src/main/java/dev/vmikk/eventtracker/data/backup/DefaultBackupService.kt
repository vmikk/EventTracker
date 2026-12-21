package dev.vmikk.eventtracker.data.backup

import dev.vmikk.eventtracker.BuildConfig
import dev.vmikk.eventtracker.data.db.AppDatabase
import dev.vmikk.eventtracker.di.DefaultDispatcher
import dev.vmikk.eventtracker.domain.backup.BACKUP_FORMAT
import dev.vmikk.eventtracker.domain.backup.BACKUP_SCHEMA_VERSION
import dev.vmikk.eventtracker.domain.backup.BackupAppInfo
import dev.vmikk.eventtracker.domain.backup.BackupDocument
import dev.vmikk.eventtracker.domain.backup.BackupException
import dev.vmikk.eventtracker.domain.backup.BackupJson
import dev.vmikk.eventtracker.domain.backup.BackupPreview
import dev.vmikk.eventtracker.domain.backup.BackupProblem
import dev.vmikk.eventtracker.domain.backup.BackupRepository
import dev.vmikk.eventtracker.domain.backup.BackupService
import dev.vmikk.eventtracker.domain.backup.BackupSettings
import dev.vmikk.eventtracker.domain.backup.OpenedBackup
import dev.vmikk.eventtracker.domain.backup.RestoreMode
import dev.vmikk.eventtracker.domain.backup.RestoreSummary
import dev.vmikk.eventtracker.domain.backup.validateBackup
import dev.vmikk.eventtracker.domain.model.AppSettings
import dev.vmikk.eventtracker.domain.model.ThemeMode
import dev.vmikk.eventtracker.domain.repository.SettingsRepository
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** Default [BackupService] that exports and restores backup documents. */
class DefaultBackupService @Inject constructor(
    private val repository: BackupRepository,
    private val settingsRepository: SettingsRepository,
    private val clock: Clock,
    @param:DefaultDispatcher private val dispatcher: CoroutineDispatcher,
) : BackupService {

    override suspend fun createBackup(passphrase: CharArray?): ByteArray {
        val document = fullDocument()
        return withContext(dispatcher) {
            val json = BackupJson.compact.encodeToString(BackupDocument.serializer(), document)
            BackupContainer.encode(json.encodeToByteArray(), passphrase)
        }
    }

    override suspend fun exportJson(range: ClosedRange<LocalDate>?): ByteArray {
        val document = fullDocument().let { if (range == null) it else it.limitedTo(range) }
        return withContext(dispatcher) {
            BackupJson.pretty.encodeToString(BackupDocument.serializer(), document).encodeToByteArray()
        }
    }

    override suspend fun open(bytes: ByteArray, passphrase: CharArray?): OpenedBackup = withContext(dispatcher) {
        val kind = BackupContainer.detect(bytes)
        if (kind == BackupContainer.Kind.UNKNOWN) throw BackupException(BackupProblem.NOT_A_BACKUP)
        val json = BackupContainer.decode(bytes, passphrase).decodeToString()
        val document = parseDocument(json, corruptIfUnparseable = kind != BackupContainer.Kind.PLAIN_JSON)
        validateBackup(document)?.let { (problem, detail) -> throw BackupException(problem, detail) }
        OpenedBackup(document, previewOf(document, encrypted = BackupContainer.isEncrypted(bytes)))
    }

    override suspend fun restore(backup: OpenedBackup, mode: RestoreMode): RestoreSummary {
        val summary = repository.restore(backup.document, mode)
        if (mode == RestoreMode.REPLACE) backup.document.settings?.let { applySettings(it) }
        return summary
    }

    private suspend fun fullDocument(): BackupDocument {
        val snapshot = repository.snapshot(Instant.now(clock))
        val settings = settingsRepository.settings.first()
        return snapshot.copy(
            app = BackupAppInfo(versionName = BuildConfig.VERSION_NAME, dbVersion = AppDatabase.VERSION),
            settings = settings.toBackupSettings(),
        )
    }

    private suspend fun applySettings(settings: BackupSettings) {
        settings.themeMode?.let { settingsRepository.setThemeMode(ThemeMode.valueOf(it)) }
        settings.dynamicColor?.let { settingsRepository.setDynamicColor(it) }
        settings.maxMarkersPerCell?.let { settingsRepository.setMaxMarkersPerCell(it) }
        settingsRepository.setWeekStart(settings.weekStart?.let(DayOfWeek::of))
        settingsRepository.setReminderTime(settings.reminderTime?.let { LocalTime.parse(it, timeFormat) })
    }
}

private val timeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** Portable subset of [AppSettings] that is stored in a backup. */
internal fun AppSettings.toBackupSettings() = BackupSettings(
    themeMode = themeMode.name,
    dynamicColor = dynamicColor,
    weekStart = weekStart?.value,
    maxMarkersPerCell = maxMarkersPerCell,
    reminderTime = reminderTime?.format(timeFormat),
)

/**
 * Parses [json] into a document. A wrong/missing `format` is NOT_A_BACKUP and a newer `schemaVersion` NEWER_FORMAT,
 * both decided before full decoding so that a future, differently shaped document is reported correctly.
 */
internal fun parseDocument(json: String, corruptIfUnparseable: Boolean): BackupDocument {
    val tree = try {
        BackupJson.compact.parseToJsonElement(json) as? JsonObject
    } catch (e: SerializationException) {
        throw BackupException(
            if (corruptIfUnparseable) BackupProblem.CORRUPT else BackupProblem.NOT_A_BACKUP,
            cause = e,
        )
    } ?: throw BackupException(BackupProblem.NOT_A_BACKUP)
    if ((tree["format"] as? JsonPrimitive)?.content != BACKUP_FORMAT) throw BackupException(BackupProblem.NOT_A_BACKUP)
    val version = (tree["schemaVersion"] as? JsonPrimitive)?.intOrNull
        ?: throw BackupException(BackupProblem.NOT_A_BACKUP, "schemaVersion missing")
    if (version > BACKUP_SCHEMA_VERSION) throw BackupException(BackupProblem.NEWER_FORMAT, "schemaVersion $version")
    return try {
        BackupJson.compact.decodeFromJsonElement(BackupDocument.serializer(), tree)
    } catch (e: SerializationException) {
        throw BackupException(BackupProblem.INVALID_CONTENT, e.message, e)
    } catch (e: IllegalArgumentException) {
        throw BackupException(BackupProblem.INVALID_CONTENT, e.message, e)
    }
}

/** Keeps only day/custom entries inside [range]; ISO dates compare correctly as strings for 4-digit years. */
internal fun BackupDocument.limitedTo(range: ClosedRange<LocalDate>): BackupDocument {
    val from = range.start.toString()
    val to = range.endInclusive.toString()
    return copy(
        dayEntries = dayEntries.filter { it.date in from..to },
        customEntries = customEntries.filter { it.date in from..to },
    )
}

/** Summary of a parsed backup document, shown before a restore. */
internal fun previewOf(document: BackupDocument, encrypted: Boolean): BackupPreview {
    val dates = (document.dayEntries.map { it.date } + document.customEntries.map { it.date })
        .mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
    val exportedAt = try {
        Instant.parse(document.exportedAt)
    } catch (_: DateTimeParseException) {
        null
    }
    return BackupPreview(
        exportedAt = exportedAt,
        appVersion = document.app?.versionName,
        encrypted = encrypted,
        eventTypes = document.eventTypes.size,
        properties = document.eventTypes.sumOf { it.properties.size },
        dayEntries = document.dayEntries.size,
        customEntries = document.customEntries.size,
        firstDate = dates.minOrNull(),
        lastDate = dates.maxOrNull(),
    )
}
