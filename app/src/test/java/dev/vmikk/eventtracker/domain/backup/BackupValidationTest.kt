package dev.vmikk.eventtracker.domain.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupValidationTest {
    private val validDoc = BackupDocument(
        exportedAt = "2026-12-19T21:00:00Z",
        categories = listOf(BackupCategory("c1", "Sport")),
        eventTypes = listOf(
            BackupEventType(
                id = "t1",
                name = "Run",
                color = 1,
                categoryId = "c1",
                createdAt = 1,
                updatedAt = 2,
                properties = listOf(
                    BackupProperty("p1", "Distance", "NUMBER", unit = "km"),
                    BackupProperty(
                        "p2",
                        "Time of day",
                        "SINGLE_CHOICE",
                        options = listOf(BackupOption("o1", "Morning"), BackupOption("o2", "Evening")),
                    ),
                ),
            ),
            BackupEventType(id = "t2", name = "Read", color = 2, createdAt = 1, updatedAt = 1),
        ),
        dayEntries = listOf(
            BackupDayEntry(
                date = "2026-12-17",
                eventTypeId = "t1",
                state = "HAPPENED",
                updatedAt = 5,
                values = listOf(
                    BackupValue("p1", number = 5.5),
                    BackupValue("p2", optionIds = listOf("o1")),
                ),
            ),
            BackupDayEntry(date = "2026-12-17", eventTypeId = "t2", state = "NOT_HAPPENED", updatedAt = 5),
        ),
        customEntries = listOf(BackupCustomEntry("e1", "2026-12-17", "Dentist", createdAt = 1)),
        settings = BackupSettings(themeMode = "DARK", weekStart = 1, reminderTime = "08:30"),
    )

    private fun BackupDocument.withType(index: Int = 0, change: (BackupEventType) -> BackupEventType) =
        copy(eventTypes = eventTypes.mapIndexed { i, t -> if (i == index) change(t) else t })

    private fun BackupDocument.withProperty(index: Int, change: (BackupProperty) -> BackupProperty) =
        withType { t -> t.copy(properties = t.properties.mapIndexed { i, p -> if (i == index) change(p) else p }) }

    private fun BackupDocument.withEntry(index: Int = 0, change: (BackupDayEntry) -> BackupDayEntry) =
        copy(dayEntries = dayEntries.mapIndexed { i, e -> if (i == index) change(e) else e })

    private fun assertInvalid(doc: BackupDocument, problem: BackupProblem, contains: String) {
        val result = validateBackup(doc)
        assertEquals(problem, result?.first)
        assertTrue("'${result?.second}' should contain '$contains'", result?.second?.contains(contains) == true)
    }

    private fun assertInvalid(doc: BackupDocument, contains: String) =
        assertInvalid(doc, BackupProblem.INVALID_CONTENT, contains)

    @Test fun `valid document passes`() {
        assertNull(validateBackup(validDoc))
        assertNull(validateBackup(BackupDocument(exportedAt = "x")))
    }

    @Test fun `wrong format is not a backup`() =
        assertInvalid(validDoc.copy(format = "other"), BackupProblem.NOT_A_BACKUP, "format")

    @Test fun `schemaVersion 0 is invalid and 2 is newer`() {
        assertInvalid(validDoc.copy(schemaVersion = 0), "schemaVersion")
        assertInvalid(validDoc.copy(schemaVersion = 2), BackupProblem.NEWER_FORMAT, "schemaVersion")
    }

    @Test fun `duplicate ids are rejected per collection`() {
        assertInvalid(validDoc.copy(categories = validDoc.categories * 2), "categories[1]: duplicate id c1")
        assertInvalid(validDoc.withType(1) { it.copy(id = "t1") }, "eventTypes[1]: duplicate id t1")
        assertInvalid(
            validDoc.withProperty(1) { it.copy(id = "p1") },
            "eventTypes[0].properties[1]: duplicate id p1",
        )
        assertInvalid(
            validDoc.withProperty(1) { it.copy(options = it.options + BackupOption("o1", "Noon")) },
            "options[2]: duplicate id o1",
        )
        assertInvalid(
            validDoc.copy(customEntries = validDoc.customEntries * 2),
            "customEntries[1]: duplicate id e1",
        )
    }

    @Test fun `property id duplicated across types is rejected`() {
        val doc = validDoc.withType(1) { it.copy(properties = listOf(BackupProperty("p1", "X", "TEXT"))) }
        assertInvalid(doc, "eventTypes[1].properties[0]: duplicate id p1")
    }

    @Test fun `blank names and labels are rejected`() {
        assertInvalid(validDoc.withType { it.copy(name = "  ") }, "eventTypes[0]: blank name")
        assertInvalid(validDoc.withProperty(0) { it.copy(name = "") }, "properties[0]: blank name")
        assertInvalid(
            validDoc.withProperty(1) { it.copy(options = listOf(BackupOption("o1", " "))) },
            "options[0]: blank label",
        )
    }

    @Test fun `unknown kind state and themeMode are rejected`() {
        assertInvalid(validDoc.withProperty(0) { it.copy(kind = "FLOAT") }, "unknown kind FLOAT")
        assertInvalid(validDoc.withEntry { it.copy(state = "MAYBE") }, "dayEntries[0]: unknown state MAYBE")
        assertInvalid(
            validDoc.copy(settings = BackupSettings(themeMode = "PINK")),
            "settings: unknown themeMode PINK",
        )
    }

    @Test fun `bad dates are rejected`() {
        assertInvalid(validDoc.withEntry { it.copy(date = "2026-13-01") }, "dayEntries[0]: invalid date")
        assertInvalid(validDoc.withEntry { it.copy(date = "17.12.2026") }, "dayEntries[0]: invalid date")
        assertInvalid(
            validDoc.copy(customEntries = listOf(BackupCustomEntry("e", "nope", "x", createdAt = 1))),
            "customEntries[0]: invalid date",
        )
    }

    @Test fun `count below one is rejected`() =
        assertInvalid(validDoc.withEntry { it.copy(count = 0) }, "dayEntries[0]: count 0")

    @Test fun `dangling references are rejected`() {
        assertInvalid(validDoc.withEntry { it.copy(eventTypeId = "zzz") }, "dayEntries[0]: unknown eventTypeId zzz")
        assertInvalid(validDoc.withType { it.copy(categoryId = "zzz") }, "eventTypes[0]: unknown categoryId zzz")
        assertInvalid(
            validDoc.withEntry { it.copy(values = listOf(BackupValue("zzz", number = 1.0))) },
            "values[0]: unknown propertyId zzz",
        )
        assertInvalid(
            validDoc.withEntry { it.copy(values = listOf(BackupValue("p2", optionIds = listOf("zzz")))) },
            "values[0]: option zzz",
        )
    }

    @Test fun `property of another type is rejected`() {
        val doc = validDoc.withEntry(1) {
            it.copy(state = "HAPPENED", values = listOf(BackupValue("p1", number = 1.0)))
        }
        assertInvalid(doc, "dayEntries[1].values[0]: unknown propertyId p1")
    }

    @Test fun `duplicate date and type is rejected`() {
        val doc = validDoc.copy(dayEntries = validDoc.dayEntries + validDoc.dayEntries[0])
        assertInvalid(doc, "dayEntries[2]: duplicate entry")
    }

    @Test fun `values on a NOT_HAPPENED entry are rejected`() {
        val doc = validDoc.withEntry { it.copy(state = "NOT_HAPPENED") }
        assertInvalid(doc, "dayEntries[0]: values on a NOT_HAPPENED entry")
    }

    @Test fun `option of another property is rejected`() {
        val doc = validDoc.withProperty(0) { it.copy(kind = "MULTI_CHOICE") }
            .withEntry { it.copy(values = listOf(BackupValue("p1", optionIds = listOf("o1")))) }
        assertInvalid(doc, "values[0]: option o1 does not belong to p1")
    }

    @Test fun `invalid settings are rejected`() {
        assertInvalid(validDoc.copy(settings = BackupSettings(weekStart = 0)), "weekStart 0")
        assertInvalid(validDoc.copy(settings = BackupSettings(weekStart = 8)), "weekStart 8")
        assertInvalid(validDoc.copy(settings = BackupSettings(reminderTime = "25:00")), "reminderTime 25:00")
        assertInvalid(validDoc.copy(settings = BackupSettings(reminderTime = "8am")), "reminderTime")
    }

    @Test fun `payload not matching the kind is not a validation error`() {
        val doc = validDoc.withEntry { it.copy(values = listOf(BackupValue("p1", bool = true))) }
        assertNull(validateBackup(doc))
    }

    private operator fun <T> List<T>.times(n: Int): List<T> = List(n) { this }.flatten()
}
