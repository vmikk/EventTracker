package dev.vmikk.eventtracker.data.repo

import app.cash.turbine.test
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventTypeDraft
import dev.vmikk.eventtracker.domain.model.SaveEventTypeResult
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
class RoomDayEntryRepositoryTest {
    private lateinit var t: TestDb
    private lateinit var typeId: String
    private val repo get() = t.dayEntries

    @Before fun setUp() {
        t = TestDb()
        typeId = kotlinx.coroutines.runBlocking {
            val r = t.eventTypes.create(EventTypeDraft("A", null, 1)) as SaveEventTypeResult.Success
            r.eventType.id
        }
    }

    @After fun tearDown() = t.close()

    private suspend fun entry(day: Long = 10, id: String = typeId) =
        repo.observeDay(day).first().firstOrNull { it.eventTypeId == id }

    @Test fun `setState creates entry with defaults`() = runTest {
        repo.setState(10, typeId, EntryState.HAPPENED)
        val e = requireNotNull(entry())
        assertEquals(EntryState.HAPPENED, e.state)
        assertEquals(1, e.count)
        assertNull(e.value)
        assertNull(e.note)
        assertEquals(t.clock.millis(), e.updatedAt)
    }

    @Test fun `setState null deletes and is no-op when absent`() = runTest {
        repo.setState(10, typeId, null)
        assertNull(entry())
        repo.setState(10, typeId, EntryState.HAPPENED)
        repo.setState(10, typeId, null)
        assertNull(entry())
    }

    @Test fun `state change keeps note and count and value for happened`() = runTest {
        repo.upsertDetails(10, typeId, EntryState.NOT_HAPPENED, count = 1, note = "n")
        repo.setState(10, typeId, EntryState.HAPPENED)
        assertEquals("n", entry()?.note)
        repo.upsertDetails(10, typeId, EntryState.HAPPENED, count = 3, value = 2.5, note = "n")
        repo.setState(10, typeId, EntryState.HAPPENED)
        assertEquals(3, entry()?.count)
    }

    @Test fun `NOT_HAPPENED resets count and value but keeps note`() = runTest {
        repo.upsertDetails(10, typeId, EntryState.HAPPENED, count = 3, value = 2.5, note = "keep")
        repo.setState(10, typeId, EntryState.NOT_HAPPENED)
        val e = requireNotNull(entry())
        assertEquals(EntryState.NOT_HAPPENED, e.state)
        assertEquals(1, e.count)
        assertNull(e.value)
        assertEquals("keep", e.note)
    }

    @Test fun `upsertDetails defaults, coerces count and blanks note`() = runTest {
        repo.upsertDetails(10, typeId)
        assertEquals(EntryState.HAPPENED, entry()?.state)
        repo.upsertDetails(10, typeId, count = 0, value = 4.0, note = "   ")
        val e = requireNotNull(entry())
        assertEquals(1, e.count)
        assertEquals(4.0, e.value)
        assertNull(e.note)
        repo.upsertDetails(10, typeId, count = -5, note = " x ")
        assertEquals(1, entry()?.count)
        assertEquals(" x ", entry()?.note)
        assertEquals(1, repo.observeDay(10).first().size)
    }

    @Test fun `observeRange is inclusive`() = runTest {
        listOf(9L, 10L, 11L, 12L).forEach { repo.setState(it, typeId, EntryState.HAPPENED) }
        assertEquals(listOf(10L, 11L), repo.observeRange(10, 11).first().map { it.epochDay })
        assertEquals(listOf(12L), repo.observeDay(12).first().map { it.epochDay })
    }

    @Test fun `observeHappenedCounts counts only HAPPENED per type`() = runTest {
        val b = (t.eventTypes.create(EventTypeDraft("B", null, 1)) as SaveEventTypeResult.Success).eventType.id
        repo.setState(1, typeId, EntryState.HAPPENED)
        repo.setState(2, typeId, EntryState.HAPPENED)
        repo.setState(3, typeId, EntryState.NOT_HAPPENED)
        repo.setState(1, b, EntryState.NOT_HAPPENED)
        assertEquals(mapOf(typeId to 2), repo.observeHappenedCounts().first())
    }

    @Test fun `flows re-emit after writes`() = runTest {
        repo.observeDay(10).test {
            assertTrue(awaitItem().isEmpty())
            repo.setState(10, typeId, EntryState.HAPPENED)
            assertEquals(EntryState.HAPPENED, awaitItem().single().state)
            repo.setState(10, typeId, EntryState.NOT_HAPPENED)
            assertEquals(EntryState.NOT_HAPPENED, awaitItem().single().state)
            cancelAndIgnoreRemainingEvents()
        }
        repo.observeHappenedCounts().test {
            assertTrue(awaitItem().isEmpty())
            repo.setState(11, typeId, EntryState.HAPPENED)
            assertEquals(mapOf(typeId to 1), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
