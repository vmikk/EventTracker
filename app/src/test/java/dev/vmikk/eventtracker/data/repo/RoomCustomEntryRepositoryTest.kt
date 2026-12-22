package dev.vmikk.eventtracker.data.repo

import app.cash.turbine.test
import dev.vmikk.eventtracker.domain.model.AddCustomEntryResult
import dev.vmikk.eventtracker.domain.model.ConvertCustomEntryResult
import dev.vmikk.eventtracker.domain.model.CustomEntry
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventTypeDraft
import dev.vmikk.eventtracker.domain.model.EventTypePalette
import dev.vmikk.eventtracker.domain.model.SaveEventTypeResult
import dev.vmikk.eventtracker.testing.MutableClock
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoomCustomEntryRepositoryTest {
    private lateinit var clock: MutableClock
    private lateinit var t: TestDb
    private val repo get() = t.customEntries

    @Before fun setUp() {
        clock = MutableClock(Instant.parse("2026-12-17T12:00:00Z"))
        t = TestDb(clock)
    }

    @After fun tearDown() = t.close()

    private suspend fun add(day: Long, text: String, note: String? = null): CustomEntry {
        clock.instant = clock.instant.plusSeconds(1)
        return (repo.add(day, text, note) as AddCustomEntryResult.Added).entry
    }

    @Test fun `add trims text and stores note`() = runTest {
        val e = add(5, "  Dentist ", "ouch")
        assertEquals("Dentist", e.text)
        assertEquals("ouch", e.note)
        assertEquals(listOf(e), repo.observeDay(5).first())
        assertEquals("dentist", t.db.customEntryDao().getById(e.id)?.textNorm)
    }

    @Test fun `add blank is rejected`() = runTest {
        assertEquals(AddCustomEntryResult.Blank, repo.add(5, "   "))
        assertTrue(repo.observeDay(5).first().isEmpty())
    }

    @Test fun `add duplicate same day by normalized text, other day ok`() = runTest {
        val first = add(5, "Ёлка")
        val dup = repo.add(5, " ёЛКА ")
        assertEquals(AddCustomEntryResult.Duplicate(first), dup)
        assertTrue(repo.add(6, "ёлка") is AddCustomEntryResult.Added)
    }

    @Test fun `observeRange inclusive ordered by createdAt`() = runTest {
        val b = add(6, "B")
        val a = add(5, "A")
        add(8, "outside")
        assertEquals(listOf(b, a), repo.observeRange(5, 7).first())
        assertEquals(listOf(a), repo.observeDay(5).first())
    }

    @Test fun `delete returns entry and restore brings it back with same id and createdAt`() = runTest {
        val e = add(5, "A", "n")
        assertEquals(e, repo.delete(e.id))
        assertNull(repo.delete(e.id))
        assertTrue(repo.observeDay(5).first().isEmpty())
        repo.restore(e)
        assertEquals(listOf(e), repo.observeDay(5).first())
    }

    @Test fun `restore is a no-op when duplicate now exists`() = runTest {
        val e = add(5, "A")
        repo.delete(e.id)
        val replacement = add(5, "a")
        repo.restore(e)
        assertEquals(listOf(replacement), repo.observeDay(5).first())
    }

    @Test fun `updateNote sets and clears, blank becomes null`() = runTest {
        val e = add(5, "A")
        repo.updateNote(e.id, "hello")
        assertEquals("hello", repo.observeDay(5).first().single().note)
        repo.updateNote(e.id, "  ")
        assertNull(repo.observeDay(5).first().single().note)
    }

    @Test fun `suggestions rank prefix before contains then frequency then alphabetical`() = runTest {
        add(1, "Walk")
        add(2, "walk")
        add(3, "Walk ")
        add(1, "Swalk")
        add(2, "Swalk")
        add(1, "Wallet")
        add(1, "Wall")
        assertEquals(listOf("Walk", "Wall", "Wallet", "Swalk"), repo.suggestions("wal", 10).map { it })
        assertEquals(listOf("Walk"), repo.suggestions("WALK", 1))
        assertEquals(emptyList<String>(), repo.suggestions("zzz"))
    }

    @Test fun `suggestions return most recent spelling and respect limit`() = runTest {
        add(1, "dentist")
        add(2, "DENTIST")
        add(3, "Gym")
        assertEquals(listOf("DENTIST", "Gym"), repo.suggestions(""))
        assertEquals(listOf("DENTIST"), repo.suggestions("", limit = 1))
    }

    @Test fun `convert creates type with unused palette color, no emoji, converts across days`() = runTest {
        t.eventTypes.create(EventTypeDraft("Other", null, EventTypePalette.colors[0]))
        val e1 = add(5, "Dentist", "note1")
        add(6, "dentist", "note2")
        add(7, "Other thing")
        val result = repo.convertToEventType(e1.id) as ConvertCustomEntryResult.Converted
        assertEquals(2, result.convertedCount)
        assertEquals("Dentist", result.eventType.name)
        assertNull(result.eventType.emoji)
        assertEquals(EventTypePalette.colors[1], result.eventType.color)
        assertEquals(1, result.eventType.sortOrder)
        assertEquals(listOf("Other", "Dentist"), t.eventTypes.observeEventTypes().first().map { it.name })
        val days = t.dayEntries.observeRange(0, 100).first()
        assertEquals(listOf(5L, 6L), days.map { it.epochDay })
        assertTrue(days.all { it.state == EntryState.HAPPENED && it.eventTypeId == result.eventType.id })
        assertEquals(listOf("note1", "note2"), days.map { it.note })
        assertEquals(listOf("Other thing"), repo.observeRange(0, 100).first().map { it.text })
    }

    @Test fun `convert reuses active type with same name case-insensitively`() = runTest {
        val existing = (t.eventTypes.create(EventTypeDraft("Ёлка", "🎄", 1)) as SaveEventTypeResult.Success).eventType
        val e = add(5, "ёлка")
        val result = repo.convertToEventType(e.id) as ConvertCustomEntryResult.Converted
        assertEquals(existing, result.eventType)
        assertEquals(1, t.eventTypes.observeEventTypes().first().size)
    }

    @Test fun `convert ignores archived type and creates a new one`() = runTest {
        val old = (t.eventTypes.create(EventTypeDraft("Gym", null, 1)) as SaveEventTypeResult.Success).eventType
        t.eventTypes.setArchived(old.id, true)
        val e = add(5, "gym")
        val result = repo.convertToEventType(e.id) as ConvertCustomEntryResult.Converted
        assertTrue(result.eventType.id != old.id)
    }

    @Test fun `convert existing day entry wins and custom is still deleted`() = runTest {
        val type = (t.eventTypes.create(EventTypeDraft("Gym", null, 1)) as SaveEventTypeResult.Success).eventType
        t.dayEntries.upsertDetails(5, type.id, EntryState.NOT_HAPPENED, note = "mine")
        val e = add(5, "Gym", "custom note")
        val result = repo.convertToEventType(e.id) as ConvertCustomEntryResult.Converted
        assertEquals(1, result.convertedCount)
        val entry = t.dayEntries.observeDay(5).first().single()
        assertEquals(EntryState.NOT_HAPPENED, entry.state)
        assertEquals("mine", entry.note)
        assertTrue(repo.observeDay(5).first().isEmpty())
    }

    @Test fun `convert unknown id is NotFound`() = runTest {
        assertEquals(ConvertCustomEntryResult.NotFound, repo.convertToEventType("nope"))
    }

    @Test fun `flows re-emit after writes`() = runTest {
        repo.observeDay(5).test {
            assertTrue(awaitItem().isEmpty())
            val e = add(5, "A")
            assertEquals(listOf(e), awaitItem())
            repo.updateNote(e.id, "x")
            assertEquals("x", awaitItem().single().note)
            repo.delete(e.id)
            assertTrue(awaitItem().isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
