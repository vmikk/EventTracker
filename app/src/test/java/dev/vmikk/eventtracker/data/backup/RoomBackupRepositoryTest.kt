package dev.vmikk.eventtracker.data.backup

import app.cash.turbine.test
import dev.vmikk.eventtracker.data.repo.TestDb
import dev.vmikk.eventtracker.domain.backup.BackupCategory
import dev.vmikk.eventtracker.domain.backup.BackupDayEntry
import dev.vmikk.eventtracker.domain.backup.BackupDocument
import dev.vmikk.eventtracker.domain.backup.BackupEventType
import dev.vmikk.eventtracker.domain.backup.BackupException
import dev.vmikk.eventtracker.domain.backup.BackupProblem
import dev.vmikk.eventtracker.domain.backup.BackupValue
import dev.vmikk.eventtracker.domain.backup.RestoreMode
import dev.vmikk.eventtracker.domain.backup.RestoreSummary
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.EventTypeDraft
import dev.vmikk.eventtracker.domain.model.OptionDraft
import dev.vmikk.eventtracker.domain.model.PropertyDraft
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.domain.model.PropertyValue
import dev.vmikk.eventtracker.domain.model.SaveEventTypeResult
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoomBackupRepositoryTest {
    private lateinit var src: TestDb
    private lateinit var dst: TestDb
    private lateinit var srcRepo: RoomBackupRepository
    private lateinit var dstRepo: RoomBackupRepository
    private val at: Instant = Instant.parse("2026-12-19T21:00:00Z")

    @Before fun setUp() {
        src = TestDb()
        dst = TestDb()
        srcRepo = RoomBackupRepository(src.db)
        dstRepo = RoomBackupRepository(dst.db)
    }

    @After fun tearDown() {
        src.close()
        dst.close()
    }

    private fun day(n: Long) = LocalDate.of(2026, 12, 1).plusDays(n)

    private suspend fun TestDb.create(draft: EventTypeDraft): EventType =
        (eventTypes.create(draft) as SaveEventTypeResult.Success).eventType

    private val runDraft = EventTypeDraft(
        name = "Run",
        emoji = "🏃",
        color = 11,
        properties = listOf(
            PropertyDraft(name = "Distance", kind = PropertyKind.NUMBER, unit = "km"),
            PropertyDraft(
                name = "Time of day",
                kind = PropertyKind.SINGLE_CHOICE,
                options = listOf(OptionDraft(label = "Morning"), OptionDraft(label = "Evening")),
            ),
            PropertyDraft(name = "With friends", kind = PropertyKind.BOOLEAN),
            PropertyDraft(
                name = "Surface",
                kind = PropertyKind.MULTI_CHOICE,
                options = listOf(
                    OptionDraft(label = "Road"),
                    OptionDraft(label = "Trail"),
                    OptionDraft(label = "Track", archived = true),
                ),
            ),
            PropertyDraft(name = "Time", kind = PropertyKind.DURATION),
            PropertyDraft(name = "Route", kind = PropertyKind.TEXT),
            PropertyDraft(name = "Old", kind = PropertyKind.NUMBER, archived = true),
        ),
    )

    /** Realistic data: category, two types (one archived), all property kinds, entries, notes, counts, custom. */
    private suspend fun populate(t: TestDb): EventType {
        val sport = t.eventTypes.createCategory("Sport")
        t.eventTypes.createCategory("Unused")
        val run = t.create(runDraft.copy(categoryId = sport.id))
        val read = t.create(EventTypeDraft(name = "Read", emoji = null, color = 22))
        val old = t.create(EventTypeDraft(name = "Old habit", emoji = null, color = 33))
        t.eventTypes.setArchived(old.id, true)
        val p = run.properties
        t.dayEntries.upsertDetails(
            day(2).toEpochDay(),
            run.id,
            count = 2,
            note = "fast",
            values = mapOf(
                p[0].id to PropertyValue.Number(5.5),
                p[1].id to PropertyValue.Choice(setOf(p[1].options[1].id)),
                p[2].id to PropertyValue.Bool(true),
                p[3].id to PropertyValue.Choice(setOf(p[3].options[1].id, p[3].options[0].id)),
                p[4].id to PropertyValue.Duration(42),
                p[5].id to PropertyValue.Text("with Anna"),
            ),
        )
        t.dayEntries.upsertDetails(day(1).toEpochDay(), run.id, values = mapOf(p[2].id to PropertyValue.Bool(false)))
        t.dayEntries.setState(day(1).toEpochDay(), read.id, EntryState.NOT_HAPPENED)
        t.dayEntries.setState(day(1).toEpochDay(), old.id, EntryState.HAPPENED)
        t.customEntries.add(day(3).toEpochDay(), "Dentist", note = "10:00")
        t.customEntries.add(day(3).toEpochDay(), "Haircut")
        t.customEntries.add(day(0).toEpochDay(), "Zoo")
        return run
    }

    private suspend fun snap(r: RoomBackupRepository) = r.snapshot(at)

    @Test fun `snapshot has the specified shape and deterministic order`() = runTest {
        val run = populate(src)
        val doc = snap(srcRepo)
        assertEquals(doc, snap(srcRepo))
        assertEquals("2026-12-19T21:00:00Z", doc.exportedAt)
        assertNull(doc.settings)
        assertNull(doc.app)
        assertEquals(listOf("Sport", "Unused"), doc.categories.map { it.name })
        assertEquals(listOf("Run", "Read", "Old habit"), doc.eventTypes.map { it.name })
        assertTrue(doc.eventTypes[2].archived)
        val props = doc.eventTypes[0].properties
        assertEquals(
            listOf("Distance", "Time of day", "With friends", "Surface", "Time", "Route", "Old"),
            props.map { it.name },
        )
        assertTrue(props[6].archived)
        assertEquals("km", props[0].unit)
        assertEquals(listOf("Road", "Trail", "Track"), props[3].options.map { it.label })
        assertTrue(props[3].options[2].archived)
        // same createdAt (fixed clock) on one day: order falls back to id, so compare that day as a set
        assertEquals("2026-12-01" to "Zoo", doc.customEntries.first().let { it.date to it.text })
        assertEquals(setOf("Dentist", "Haircut"), doc.customEntries.drop(1).map { it.text }.toSet())
        assertEquals(listOf("2026-12-04", "2026-12-04"), doc.customEntries.drop(1).map { it.date })
        assertEquals(
            listOf(run.id, doc.eventTypes[1].id, doc.eventTypes[2].id),
            doc.dayEntries.filter { it.date == "2026-12-02" }.map { it.eventTypeId },
        )
        val full = doc.dayEntries.single { it.date == "2026-12-03" }
        assertEquals(2, full.count)
        assertEquals("fast", full.note)
        assertEquals(
            listOf(
                BackupValue(props[0].id, number = 5.5),
                BackupValue(props[1].id, optionIds = listOf(props[1].options[1].id)),
                BackupValue(props[2].id, bool = true),
                BackupValue(props[3].id, optionIds = listOf(props[3].options[0].id, props[3].options[1].id)),
                BackupValue(props[4].id, minutes = 42),
                BackupValue(props[5].id, text = "with Anna"),
            ),
            full.values,
        )
    }

    @Test fun `snapshot then REPLACE into an empty database gives an equal snapshot`() = runTest {
        populate(src)
        val doc = snap(srcRepo)
        val summary = dstRepo.restore(doc, RestoreMode.REPLACE)
        assertEquals(RestoreSummary(eventTypes = 3, dayEntries = 4, customEntries = 3, droppedValues = 0), summary)
        assertEquals(doc, snap(dstRepo))
    }

    @Test fun `REPLACE removes existing data that is not in the backup`() = runTest {
        populate(src)
        val keep = dst.create(EventTypeDraft(name = "Local only", emoji = null, color = 5))
        dst.eventTypes.createCategory("Local cat")
        dst.dayEntries.setState(1, keep.id, EntryState.HAPPENED)
        dst.customEntries.add(1, "local")
        dstRepo.restore(snap(srcRepo), RestoreMode.REPLACE)
        assertEquals(snap(srcRepo), snap(dstRepo))
        assertNull(dst.eventTypes.getEventType(keep.id))
        assertEquals(emptyList<Any>(), dst.customEntries.observeRange(0, 1).first())
    }

    @Test fun `REPLACE keeps referential integrity of ids`() = runTest {
        val run = populate(src)
        dstRepo.restore(snap(srcRepo), RestoreMode.REPLACE)
        val restored = dst.eventTypes.getEventType(run.id)
        assertEquals(run, restored)
        val entry = dst.dayEntries.observeDay(day(2).toEpochDay()).first().single { it.eventTypeId == run.id }
        assertEquals(6, entry.values.size)
    }

    // ------------------------------------------------------------- MERGE

    @Test fun `MERGE by id updates fields only when the backup is newer`() = runTest {
        populate(src)
        dstRepo.restore(snap(srcRepo), RestoreMode.REPLACE)
        val doc = snap(srcRepo)
        val run = doc.eventTypes[0]

        val older = doc.withType(0) { it.copy(name = "Older name", updatedAt = run.updatedAt - 1) }
        dstRepo.restore(older, RestoreMode.MERGE)
        assertEquals("Run", dst.eventTypes.getEventType(run.id)?.name)

        val newer = doc.withType(0) { it.copy(name = "Jogging", color = 99, updatedAt = run.updatedAt + 1) }
        val summary = dstRepo.restore(newer, RestoreMode.MERGE)
        val updated = dst.eventTypes.getEventType(run.id)
        assertEquals("Jogging", updated?.name)
        assertEquals(99, updated?.color)
        assertEquals(run.updatedAt + 1, updated?.updatedAt)
        assertEquals(1, summary.eventTypes)
        assertEquals(3, dst.eventTypes.observeEventTypes(true).first().size)
    }

    @Test fun `MERGE matches a type by name onto different ids and maps properties options and values`() = runTest {
        val run = populate(src)
        val local = dst.create(
            EventTypeDraft(
                name = "run",
                emoji = null,
                color = 7,
                properties = listOf(
                    PropertyDraft(name = "distance", kind = PropertyKind.NUMBER),
                    PropertyDraft(
                        name = "Time of day",
                        kind = PropertyKind.SINGLE_CHOICE,
                        options = listOf(OptionDraft(label = "evening")),
                    ),
                    // same name, other kind: not matched, the backup's Surface (MULTI_CHOICE) is added
                    PropertyDraft(name = "Surface", kind = PropertyKind.TEXT),
                ),
            ),
        )
        val localDistance = local.properties[0]
        val localTimeOfDay = local.properties[1]
        val doc = snap(srcRepo)

        val summary = dstRepo.restore(doc, RestoreMode.MERGE)

        val merged = dst.eventTypes.observeEventTypes(true).first()
        assertEquals(setOf("run", "Read", "Old habit"), merged.map { it.name }.toSet())
        val type = merged.single { it.id == local.id }
        assertEquals("run", type.name) // local is not older than the backup's: unchanged
        assertEquals(7, type.color)
        assertEquals(
            listOf("distance", "Time of day", "Surface", "With friends", "Surface (2)", "Time", "Route", "Old"),
            type.properties.sortedBy { it.sortOrder }.map { it.name },
        )
        assertEquals(localDistance.id, type.properties.single { it.name == "distance" }.id)
        val tod = type.properties.single { it.id == localTimeOfDay.id }
        assertEquals(listOf("evening", "Morning"), tod.options.map { it.label })
        assertEquals(listOf(0, 1), tod.options.map { it.sortOrder })
        val surfaceCopies = type.properties.filter { it.name.startsWith("Surface") }
        assertEquals(2, surfaceCopies.size)
        assertEquals(setOf(PropertyKind.TEXT, PropertyKind.MULTI_CHOICE), surfaceCopies.map { it.kind }.toSet())
        assertEquals(2, summary.eventTypes) // Read + Old habit inserted; "run" matched but not newer
        assertEquals(0, summary.droppedValues)
        assertNull(dst.eventTypes.getEventType(run.id))

        val entry = dst.dayEntries.observeDay(day(2).toEpochDay()).first().single { it.eventTypeId == local.id }
        assertEquals(PropertyValue.Number(5.5), entry.values[localDistance.id])
        val evening = tod.options.single { it.label == "evening" }.id
        assertEquals(PropertyValue.Choice(setOf(evening)), entry.values[localTimeOfDay.id])
        assertEquals(2, entry.count)
        assertEquals("fast", entry.note)
        assertEquals(6, entry.values.size)
    }

    @Test fun `MERGE inserts unmatched types with ids preserved and appends sort order`() = runTest {
        val run = populate(src)
        val other = dst.create(EventTypeDraft(name = "Other", emoji = null, color = 1))
        dstRepo.restore(snap(srcRepo), RestoreMode.MERGE)
        val types = dst.eventTypes.observeEventTypes(true).first()
        assertEquals(listOf("Other", "Run", "Read", "Old habit"), types.map { it.name })
        assertEquals(other.id, types[0].id)
        assertEquals(run, dst.eventTypes.getEventType(run.id)!!.copy(sortOrder = run.sortOrder))
        assertEquals(listOf("Sport", "Unused"), dst.eventTypes.observeCategories().first().map { it.name })
        assertEquals(dst.eventTypes.observeCategories().first()[0].id, types[1].categoryId)
    }

    @Test fun `MERGE matches categories by name case-insensitively`() = runTest {
        populate(src)
        val local = dst.eventTypes.createCategory("sport")
        dstRepo.restore(snap(srcRepo), RestoreMode.MERGE)
        val categories = dst.eventTypes.observeCategories().first()
        assertEquals(listOf("sport", "Unused"), categories.map { it.name })
        assertEquals(local.id, dst.eventTypes.observeEventTypes(true).first().single { it.name == "Run" }.categoryId)
    }

    @Test fun `MERGE day entry - newer backup wins including values, older loses`() = runTest {
        val run = populate(src)
        dstRepo.restore(snap(srcRepo), RestoreMode.REPLACE)
        val p = run.properties
        val epochDay = day(2).toEpochDay()
        val doc = snap(srcRepo)
        val base = doc.dayEntries.single { it.date == "2026-12-03" }
        val changed = base.copy(
            count = 5,
            note = "changed",
            values = listOf(BackupValue(p[4].id, minutes = 99)),
            updatedAt = base.updatedAt + 1,
        )

        val older = doc.withEntry("2026-12-03") { it.copy(count = 9, updatedAt = base.updatedAt - 1) }
        assertEquals(0, dstRepo.restore(older, RestoreMode.MERGE).dayEntries)
        assertEquals(2, dayOf(dst, epochDay, run.id).count)

        assertEquals(1, dstRepo.restore(doc.withEntry("2026-12-03") { changed }, RestoreMode.MERGE).dayEntries)
        val entry = dayOf(dst, epochDay, run.id)
        assertEquals(5, entry.count)
        assertEquals("changed", entry.note)
        assertEquals(mapOf(p[4].id to PropertyValue.Duration(99)), entry.values)

        // older than the (now updated) local entry: skipped
        dstRepo.restore(doc, RestoreMode.MERGE)
        assertEquals(5, dayOf(dst, epochDay, run.id).count)

        // a newer NOT_HAPPENED backup removes the values
        val notHappened = base.copy(
            state = "NOT_HAPPENED",
            values = emptyList(),
            count = 1,
            updatedAt =
                base.updatedAt + 2,
        )
        dstRepo.restore(doc.withEntry("2026-12-03") { notHappened }, RestoreMode.MERGE)
        val after = dayOf(dst, epochDay, run.id)
        assertEquals(EntryState.NOT_HAPPENED, after.state)
        assertTrue(after.values.isEmpty())
    }

    @Test fun `MERGE day entry absent locally is inserted`() = runTest {
        val run = populate(src)
        dstRepo.restore(snap(srcRepo), RestoreMode.REPLACE)
        dst.dayEntries.setState(day(2).toEpochDay(), run.id, null)
        dstRepo.restore(snap(srcRepo), RestoreMode.MERGE)
        assertEquals(6, dayOf(dst, day(2).toEpochDay(), run.id).values.size)
    }

    @Test fun `MERGE custom entries are skipped by id and by date plus normalized text`() = runTest {
        populate(src)
        val docs = snap(srcRepo)
        val existing = dst.customEntries.add(day(3).toEpochDay(), "  DENTIST ") // same date + norm as "Dentist"
        assertNotNull(existing)
        dstRepo.restore(docs, RestoreMode.MERGE)
        val first = dst.customEntries.observeRange(0, 100_000).first()
        assertEquals(listOf("Zoo", "DENTIST", "Haircut").sorted(), first.map { it.text.trim() }.sorted())
        // second merge: all skipped by id
        val summary = dstRepo.restore(docs, RestoreMode.MERGE)
        assertEquals(0, summary.customEntries)
        assertEquals(3, dst.customEntries.observeRange(0, 100_000).first().size)
        // same date and text, different id
        val renamed = docs.copy(
            customEntries = docs.customEntries.filter { it.text == "Zoo" }.map { it.copy(id = "other", text = "zoo ") },
        )
        assertEquals(0, dstRepo.restore(renamed, RestoreMode.MERGE).customEntries)
    }

    @Test fun `MERGE counts dropped values`() = runTest {
        val run = populate(src)
        dstRepo.restore(snap(srcRepo), RestoreMode.REPLACE)
        val doc = snap(srcRepo)
        val p = run.properties
        val base = doc.dayEntries.single { it.date == "2026-12-03" }
        val bad = base.copy(
            updatedAt = base.updatedAt + 1,
            values = listOf(
                BackupValue(p[0].id, bool = true), // payload does not match NUMBER
                BackupValue(p[1].id, optionIds = listOf(p[1].options[0].id, p[1].options[1].id)), // 2 for SINGLE
                BackupValue(p[5].id, text = "   "), // blank text
                BackupValue(p[4].id, minutes = 10),
            ),
        )
        val summary = dstRepo.restore(doc.withEntry("2026-12-03") { bad }, RestoreMode.MERGE)
        assertEquals(3, summary.droppedValues)
        assertEquals(mapOf(p[4].id to PropertyValue.Duration(10)), dayOf(dst, day(2).toEpochDay(), run.id).values)
    }

    @Test fun `REPLACE also counts dropped values`() = runTest {
        val run = populate(src)
        val doc = snap(srcRepo)
        val p = run.properties
        val base = doc.dayEntries.single { it.date == "2026-12-03" }
        val bad = base.copy(values = listOf(BackupValue(p[0].id, text = "x"), BackupValue(p[2].id, bool = true)))
        val summary = dstRepo.restore(doc.withEntry("2026-12-03") { bad }, RestoreMode.REPLACE)
        assertEquals(1, summary.droppedValues)
    }

    @Test fun `MERGE kind conflict by id is INVALID_CONTENT and nothing is written`() = runTest {
        populate(src)
        dstRepo.restore(snap(srcRepo), RestoreMode.REPLACE)
        val before = snap(dstRepo)
        val doc = before.copy(
            categories = before.categories + BackupCategory("newcat", "New"),
            eventTypes = before.eventTypes.mapIndexed { i, t ->
                if (i == 0) {
                    t.copy(
                        updatedAt = t.updatedAt + 10,
                        properties = t.properties.mapIndexed { pi, p -> if (pi == 0) p.copy(kind = "TEXT") else p },
                    )
                } else {
                    t
                }
            } + BackupEventType("brandnew", "Brand new", color = 1, createdAt = 1, updatedAt = 1),
        )
        try {
            dstRepo.restore(doc, RestoreMode.MERGE)
            fail("expected BackupException")
        } catch (e: BackupException) {
            assertEquals(BackupProblem.INVALID_CONTENT, e.problem)
        }
        assertEquals(before, snap(dstRepo))
    }

    @Test fun `invalid document throws and leaves the database unchanged`() = runTest {
        populate(dst)
        val before = snap(dstRepo)
        val bad = BackupDocument(
            exportedAt = "x",
            eventTypes = listOf(BackupEventType("t", "T", color = 1, createdAt = 1, updatedAt = 1)),
            dayEntries = listOf(BackupDayEntry("2026-01-01", "missing", "HAPPENED", updatedAt = 1)),
        )
        for (mode in RestoreMode.entries) {
            try {
                dstRepo.restore(bad, mode)
                fail("expected BackupException")
            } catch (e: BackupException) {
                assertEquals(BackupProblem.INVALID_CONTENT, e.problem)
                assertTrue(e.message!!.contains("dayEntries[0]: unknown eventTypeId missing"))
            }
            assertEquals(before, snap(dstRepo))
        }
        try {
            dstRepo.restore(bad.copy(format = "nope"), RestoreMode.REPLACE)
            fail("expected BackupException")
        } catch (e: BackupException) {
            assertEquals(BackupProblem.NOT_A_BACKUP, e.problem)
        }
        assertEquals(before, snap(dstRepo))
    }

    @Test fun `config with unknown keys round-trips`() = runTest {
        val run = populate(src)
        val config = buildJsonObject {
            put("decimals", 1)
            put("future", buildJsonObject { put("x", JsonPrimitive("y")) })
        }
        val property = src.db.propertyDao().getForType(run.id).first()
        src.db.propertyDao().updateProperty(property.copy(config = config.toString()))
        src.db.propertyDao().getForType(run.id)[1].let {
            src.db.propertyDao().updateProperty(it.copy(config = "not json"))
        }
        val doc = snap(srcRepo)
        val props = doc.eventTypes[0].properties
        assertEquals(config, props[0].config)
        assertNull(props[1].config)
        assertNull(props[2].config)
        dstRepo.restore(doc, RestoreMode.REPLACE)
        assertEquals(config, snap(dstRepo).eventTypes[0].properties[0].config)
    }

    @Test fun `observers update live after restore`() = runTest {
        populate(src)
        val doc = snap(srcRepo)
        dst.eventTypes.observeEventTypes(true).test {
            assertTrue(awaitItem().isEmpty())
            dstRepo.restore(doc, RestoreMode.REPLACE)
            assertEquals(listOf("Run", "Read", "Old habit"), awaitItem().map { it.name })
            dstRepo.restore(doc.withType(0) { it.copy(name = "Jog", updatedAt = it.updatedAt + 1) }, RestoreMode.MERGE)
            assertEquals("Jog", awaitItem().first().name)
        }
    }

    @Test fun `snapshot of an empty database is an empty document`() = runTest {
        val doc = snap(srcRepo)
        assertEquals(BackupDocument(exportedAt = "2026-12-19T21:00:00Z"), doc)
        dstRepo.restore(doc, RestoreMode.REPLACE)
        assertEquals(doc, snap(dstRepo))
    }

    // ---------------------------------------------------------------- utils

    private suspend fun dayOf(t: TestDb, epochDay: Long, typeId: String) =
        t.dayEntries.observeDay(epochDay).first().single { it.eventTypeId == typeId }

    private fun BackupDocument.withType(index: Int, change: (BackupEventType) -> BackupEventType) =
        copy(eventTypes = eventTypes.mapIndexed { i, t -> if (i == index) change(t) else t })

    private fun BackupDocument.withEntry(date: String, change: (BackupDayEntry) -> BackupDayEntry) = copy(
        dayEntries = dayEntries.map {
            if (it.date == date &&
                it.eventTypeId == eventTypes[0].id
            ) {
                change(it)
            } else {
                it
            }
        },
    )
}
