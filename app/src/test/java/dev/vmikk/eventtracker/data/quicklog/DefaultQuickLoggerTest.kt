package dev.vmikk.eventtracker.data.quicklog

import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.PropertyValue
import dev.vmikk.eventtracker.testing.FakeCustomEntryRepository
import dev.vmikk.eventtracker.testing.FakeDayEntryRepository
import dev.vmikk.eventtracker.testing.FakeEventTypeRepository
import dev.vmikk.eventtracker.testing.FakeTrackerStore
import dev.vmikk.eventtracker.testing.fixedClock
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultQuickLoggerTest {
    private val day = LocalDate.of(2026, 12, 17)
    private val store = FakeTrackerStore()
    private val entries = FakeDayEntryRepository(store)
    private val custom = FakeCustomEntryRepository(store)
    private val logger = DefaultQuickLogger(FakeEventTypeRepository(store), entries, custom, fixedClock(day))

    private suspend fun state(typeId: String) =
        entries.observeDay(day.toEpochDay()).first().firstOrNull { it.eventTypeId == typeId }?.state

    @Test
    fun `today comes from the clock`() {
        assertEquals(day, logger.today())
    }

    @Test
    fun `quick types are the first active types in user order with their states`() = runTest {
        val a = store.addType("A")
        store.addType("Hidden", archived = true)
        val b = store.addType("B")
        store.addType("C")
        entries.setState(day.toEpochDay(), b.id, EntryState.NOT_HAPPENED)
        entries.setState(day.plusDays(1).toEpochDay(), a.id, EntryState.HAPPENED) // other day: ignored

        val quick = logger.observeQuickTypes(day, limit = 2).first()

        assertEquals(listOf("A", "B"), quick.map { it.type.name })
        assertEquals(listOf(null, EntryState.NOT_HAPPENED), quick.map { it.state })
    }

    @Test
    fun `chosen types keep the given order, skip archived and missing ids, and respect the limit`() = runTest {
        val a = store.addType("A")
        val hidden = store.addType("Hidden", archived = true)
        val b = store.addType("B")
        val c = store.addType("C")
        entries.setState(day.toEpochDay(), c.id, EntryState.HAPPENED)

        val chosen = logger.observeTypes(day, listOf(c.id, hidden.id, "gone", a.id, b.id, c.id), limit = 2).first()

        assertEquals(listOf("C", "A"), chosen.map { it.type.name })
        assertEquals(listOf(EntryState.HAPPENED, null), chosen.map { it.state })
        assertEquals(emptyList<String>(), logger.observeTypes(day, emptyList(), limit = 4).first())
    }

    @Test
    fun `observeType is null for missing or archived types`() = runTest {
        val a = store.addType("A")
        val hidden = store.addType("Hidden", archived = true)
        entries.setState(day.toEpochDay(), a.id, EntryState.HAPPENED)

        assertEquals(EntryState.HAPPENED, logger.observeType(a.id, day).first()?.state)
        assertNull(logger.observeType(hidden.id, day).first())
        assertNull(logger.observeType("nope", day).first())
    }

    @Test
    fun `cycle goes unset - happened - not happened - unset`() = runTest {
        val a = store.addType("A")
        logger.cycle(a.id, day)
        assertEquals(EntryState.HAPPENED, state(a.id))
        logger.cycle(a.id, day)
        assertEquals(EntryState.NOT_HAPPENED, state(a.id))
        logger.cycle(a.id, day)
        assertNull(state(a.id))
    }

    @Test
    fun `toggleHappened switches between happened and unset`() = runTest {
        val a = store.addType("A")
        logger.toggleHappened(a.id, day)
        assertEquals(EntryState.HAPPENED, state(a.id))
        logger.toggleHappened(a.id, day)
        assertNull(state(a.id))
        entries.setState(day.toEpochDay(), a.id, EntryState.NOT_HAPPENED)
        logger.toggleHappened(a.id, day)
        assertEquals(EntryState.HAPPENED, state(a.id))
    }

    @Test
    fun `markHappened keeps an existing happened entry untouched`() = runTest {
        val a = store.addType("A")
        entries.upsertDetails(day.toEpochDay(), a.id, count = 3, values = emptyMap<String, PropertyValue>(), note = "n")
        logger.markHappened(a.id, day)
        val entry = entries.observeDay(day.toEpochDay()).first().single()
        assertEquals(3, entry.count)
        assertEquals("n", entry.note)

        val b = store.addType("B")
        entries.setState(day.toEpochDay(), b.id, EntryState.NOT_HAPPENED)
        logger.markHappened(b.id, day)
        assertEquals(EntryState.HAPPENED, state(b.id))
    }

    @Test
    fun `hasAnyEntry sees day entries of either state and custom entries`() = runTest {
        val a = store.addType("A")
        assertFalse(logger.hasAnyEntry(day))
        entries.setState(day.toEpochDay(), a.id, EntryState.NOT_HAPPENED)
        assertTrue(logger.hasAnyEntry(day))
        entries.setState(day.toEpochDay(), a.id, null)
        custom.add(day.toEpochDay(), "Dentist")
        assertTrue(logger.hasAnyEntry(day))
        assertFalse(logger.hasAnyEntry(day.plusDays(1)))
    }
}
