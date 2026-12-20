package dev.vmikk.eventtracker.data.backup

import dev.vmikk.eventtracker.domain.backup.BackupCustomEntry
import dev.vmikk.eventtracker.domain.backup.BackupDayEntry
import dev.vmikk.eventtracker.domain.backup.BackupDocument
import dev.vmikk.eventtracker.domain.backup.BackupEventType
import dev.vmikk.eventtracker.domain.backup.BackupException
import dev.vmikk.eventtracker.domain.backup.BackupJson
import dev.vmikk.eventtracker.domain.backup.BackupProblem
import dev.vmikk.eventtracker.domain.backup.BackupProperty
import dev.vmikk.eventtracker.domain.backup.BackupRepository
import dev.vmikk.eventtracker.domain.backup.BackupSettings
import dev.vmikk.eventtracker.domain.backup.BackupValue
import dev.vmikk.eventtracker.domain.backup.RestoreMode
import dev.vmikk.eventtracker.domain.backup.RestoreSummary
import dev.vmikk.eventtracker.domain.model.AppSettings
import dev.vmikk.eventtracker.domain.model.ThemeMode
import dev.vmikk.eventtracker.testing.FakeSettingsRepository
import dev.vmikk.eventtracker.testing.fixedClock
import java.io.ByteArrayOutputStream
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

private class FakeBackupRepository(var document: BackupDocument) : BackupRepository {
    val restored = mutableListOf<Pair<BackupDocument, RestoreMode>>()

    override suspend fun snapshot(exportedAt: Instant): BackupDocument =
        document.copy(exportedAt = exportedAt.toString())

    override suspend fun restore(document: BackupDocument, mode: RestoreMode): RestoreSummary {
        restored += document to mode
        return RestoreSummary(document.eventTypes.size, document.dayEntries.size, document.customEntries.size)
    }
}

class DefaultBackupServiceTest {
    private val sample = BackupDocument(
        exportedAt = "2026-01-01T00:00:00Z",
        eventTypes = listOf(
            BackupEventType(
                id = "run",
                name = "Run",
                color = 1,
                createdAt = 1,
                updatedAt = 1,
                properties = listOf(BackupProperty(id = "km", name = "Distance", kind = "NUMBER", unit = "km")),
            ),
        ),
        dayEntries = listOf(
            BackupDayEntry(
                date = "2026-12-01",
                eventTypeId = "run",
                state = "HAPPENED",
                updatedAt = 1,
                values = listOf(BackupValue(propertyId = "km", number = 5.5)),
            ),
            BackupDayEntry(date = "2026-12-10", eventTypeId = "run", state = "NOT_HAPPENED", updatedAt = 1),
        ),
        customEntries = listOf(BackupCustomEntry(id = "c", date = "2026-11-20", text = "Dentist", createdAt = 1)),
    )

    private val settings = FakeSettingsRepository(
        AppSettings(themeMode = ThemeMode.DARK, weekStart = DayOfWeek.MONDAY, reminderTime = LocalTime.of(21, 30)),
    )
    private val repository = FakeBackupRepository(sample)

    private fun kotlinx.coroutines.test.TestScope.service() =
        DefaultBackupService(repository, settings, fixedClock(), UnconfinedTestDispatcher(testScheduler))

    @Test
    fun `backup round-trips through open, with settings and app info`() = runTest {
        val bytes = service().createBackup(passphrase = null)
        val opened = service().open(bytes, passphrase = null)
        assertEquals("2026-12-17T12:00:00Z", opened.document.exportedAt)
        assertEquals(sample.eventTypes, opened.document.eventTypes)
        assertEquals(sample.dayEntries, opened.document.dayEntries)
        assertEquals(
            BackupSettings("DARK", true, 1, AppSettings.DEFAULT_MAX_MARKERS, "21:30"),
            opened.document.settings,
        )
        assertEquals(2, opened.document.app?.dbVersion)
        assertFalse(opened.preview.encrypted)
        assertEquals(LocalDate.of(2026, 11, 20), opened.preview.firstDate)
        assertEquals(LocalDate.of(2026, 12, 10), opened.preview.lastDate)
        assertEquals(1, opened.preview.properties)
        assertEquals(Instant.parse("2026-12-17T12:00:00Z"), opened.preview.exportedAt)
    }

    @Test
    fun `encrypted backup needs the passphrase`() = runTest {
        val bytes = service().createBackup("correct horse".toCharArray())
        assertProblem(BackupProblem.PASSPHRASE_REQUIRED) { service().open(bytes, null) }
        assertProblem(BackupProblem.WRONG_PASSPHRASE) { service().open(bytes, "wrong horse".toCharArray()) }
        val opened = service().open(bytes, "correct horse".toCharArray())
        assertTrue(opened.preview.encrypted)
        assertEquals(sample.dayEntries, opened.document.dayEntries)
    }

    @Test
    fun `export json is readable, pretty and range-limited`() = runTest {
        val text = service().exportJson(LocalDate.of(2026, 12, 1)..LocalDate.of(2026, 12, 5)).decodeToString()
        assertTrue(text.contains("\n    \"format\": \"eventtracker-backup\""))
        val document = BackupJson.compact.decodeFromString(BackupDocument.serializer(), text)
        assertEquals(listOf("2026-12-01"), document.dayEntries.map { it.date })
        assertTrue(document.customEntries.isEmpty())
        assertEquals(1, document.eventTypes.size)
    }

    @Test
    fun `plain and gzip json exports can be opened`() = runTest {
        val json = service().exportJson().decodeToString()
        assertEquals(2, service().open(("\uFEFF  " + json).encodeToByteArray(), null).preview.dayEntries)
        val gz = ByteArrayOutputStream().also { out ->
            GZIPOutputStream(out).use { it.write(json.encodeToByteArray()) }
        }
        assertEquals(2, service().open(gz.toByteArray(), null).preview.dayEntries)
    }

    @Test
    fun `foreign, newer and broken documents are reported`() = runTest {
        assertProblem(BackupProblem.NOT_A_BACKUP) { service().open("hello".encodeToByteArray(), null) }
        assertProblem(BackupProblem.NOT_A_BACKUP) { service().open("""{"a":1}""".encodeToByteArray(), null) }
        assertProblem(BackupProblem.NOT_A_BACKUP) { service().open("""{"format":"x"""".encodeToByteArray(), null) }
        val newer = """{"format":"eventtracker-backup","schemaVersion":2,"whatever":[1]}"""
        assertProblem(BackupProblem.NEWER_FORMAT) { service().open(newer.encodeToByteArray(), null) }
        val missingField = """{"format":"eventtracker-backup","schemaVersion":1}"""
        assertProblem(BackupProblem.INVALID_CONTENT) { service().open(missingField.encodeToByteArray(), null) }
        val badKind = sample.copy(
            eventTypes = sample.eventTypes.map { t ->
                t.copy(properties = t.properties.map { it.copy(kind = "COLOR") })
            },
        )
        val bytes = BackupJson.compact.encodeToString(BackupDocument.serializer(), badKind).encodeToByteArray()
        assertProblem(BackupProblem.INVALID_CONTENT) { service().open(bytes, null) }
    }

    @Test
    fun `unknown keys are ignored`() = runTest {
        val json = service().exportJson().decodeToString().replaceFirst("{", """{"futureField":{"x":1},""")
        assertEquals(1, service().open(json.encodeToByteArray(), null).preview.eventTypes)
    }

    @Test
    fun `replace applies portable settings, merge does not`() = runTest {
        val source = sample.copy(settings = BackupSettings(themeMode = "LIGHT", weekStart = null, reminderTime = null))
        val bytes = BackupJson.compact.encodeToString(BackupDocument.serializer(), source).encodeToByteArray()
        val opened = service().open(bytes, null)

        service().restore(opened, RestoreMode.MERGE)
        assertEquals(ThemeMode.DARK, settings.settings.first().themeMode)

        service().restore(opened, RestoreMode.REPLACE)
        val after = settings.settings.first()
        assertEquals(ThemeMode.LIGHT, after.themeMode)
        assertNull(after.weekStart)
        assertNull(after.reminderTime)
        assertEquals(listOf(RestoreMode.MERGE, RestoreMode.REPLACE), repository.restored.map { it.second })
    }

    private suspend fun assertProblem(expected: BackupProblem, block: suspend () -> Unit) {
        try {
            block()
            fail("expected $expected")
        } catch (e: BackupException) {
            assertEquals(expected, e.problem)
        }
    }
}
