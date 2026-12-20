package dev.vmikk.eventtracker.widget

import dev.vmikk.eventtracker.data.quicklog.DefaultQuickLogger
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.testing.FakeCustomEntryRepository
import dev.vmikk.eventtracker.testing.FakeDayEntryRepository
import dev.vmikk.eventtracker.testing.FakeEventTypeRepository
import dev.vmikk.eventtracker.testing.FakeTrackerStore
import dev.vmikk.eventtracker.testing.MutableClock
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CycleRenderedDayTest {
    private val rendered = LocalDate.of(2026, 12, 20)
    private val store = FakeTrackerStore()
    private val entries = FakeDayEntryRepository(store)
    private val clock = MutableClock(Instant.parse("2026-12-20T10:00:00Z"))
    private val logger = DefaultQuickLogger(
        FakeEventTypeRepository(store),
        entries,
        FakeCustomEntryRepository(store),
        clock,
    )

    private suspend fun stateOn(day: LocalDate, typeId: String) =
        entries.observeDay(day.toEpochDay()).first().firstOrNull { it.eventTypeId == typeId }?.state

    @Test
    fun `cycles unset - happened - not happened - unset`() = runTest {
        val type = store.addType("A")
        assertTrue(cycleRenderedDay(logger, type.id, rendered.toEpochDay()))
        assertEquals(EntryState.HAPPENED, stateOn(rendered, type.id))
        cycleRenderedDay(logger, type.id, rendered.toEpochDay())
        assertEquals(EntryState.NOT_HAPPENED, stateOn(rendered, type.id))
        cycleRenderedDay(logger, type.id, rendered.toEpochDay())
        assertNull(stateOn(rendered, type.id))
    }

    @Test
    fun `acts on the rendered day even after midnight passed`() = runTest {
        val type = store.addType("A")
        clock.instant = Instant.parse("2026-12-21T00:30:00Z") // widget still shows the 20th
        cycleRenderedDay(logger, type.id, rendered.toEpochDay())
        assertEquals(EntryState.HAPPENED, stateOn(rendered, type.id))
        assertNull(stateOn(rendered.plusDays(1), type.id))
    }

    @Test
    fun `missing parameters do nothing`() = runTest {
        val type = store.addType("A")
        assertFalse(cycleRenderedDay(logger, null, rendered.toEpochDay()))
        assertFalse(cycleRenderedDay(logger, type.id, null))
        assertNull(stateOn(rendered, type.id))
    }
}
