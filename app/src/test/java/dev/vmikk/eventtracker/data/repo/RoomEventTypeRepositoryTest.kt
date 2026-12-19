package dev.vmikk.eventtracker.data.repo

import app.cash.turbine.test
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.EventTypeDraft
import dev.vmikk.eventtracker.domain.model.SaveEventTypeResult
import dev.vmikk.eventtracker.domain.model.ValueKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoomEventTypeRepositoryTest {
    private lateinit var t: TestDb
    private val repo get() = t.eventTypes

    @Before fun setUp() {
        t = TestDb()
    }

    @After fun tearDown() = t.close()

    private fun draft(name: String, emoji: String? = null, categoryId: String? = null) =
        EventTypeDraft(name = name, emoji = emoji, color = 0xFF112233.toInt(), categoryId = categoryId)

    private suspend fun create(name: String): EventType =
        (repo.create(draft(name)) as SaveEventTypeResult.Success).eventType

    private suspend fun names(includeArchived: Boolean = false) =
        repo.observeEventTypes(includeArchived).first().map { it.name }

    @Test fun `create trims name and appends at end`() = runTest {
        val a = repo.create(draft("  Run  ", emoji = " ", categoryId = null)) as SaveEventTypeResult.Success
        val b = create("Swim")
        assertEquals("Run", a.eventType.name)
        assertNull(a.eventType.emoji)
        assertEquals(0, a.eventType.sortOrder)
        assertEquals(1, b.sortOrder)
        assertEquals(t.clock.millis(), a.eventType.createdAt)
        assertEquals(a.eventType, repo.getEventType(a.eventType.id))
    }

    @Test fun `create rejects blank name`() = runTest {
        assertEquals(SaveEventTypeResult.BlankName, repo.create(draft("   ")))
    }

    @Test fun `create rejects taken name case-insensitively including non-ASCII`() = runTest {
        create("Ёлка")
        assertEquals(SaveEventTypeResult.NameTaken, repo.create(draft(" ёЛКА ")))
        create("Run")
        assertEquals(SaveEventTypeResult.NameTaken, repo.create(draft("rUN")))
    }

    @Test fun `create allows name of an archived type`() = runTest {
        val a = create("Run")
        repo.setArchived(a.id, true)
        assertTrue(repo.create(draft("run")) is SaveEventTypeResult.Success)
    }

    @Test fun `update changes fields and keeps order`() = runTest {
        val a = create("Run")
        val cat = repo.createCategory("Sport")
        val result = repo.update(
            a.id,
            EventTypeDraft("Jog", "🏃", 5, cat.id, ValueKind.NUMBER, "km"),
        ) as SaveEventTypeResult.Success
        assertEquals("Jog", result.eventType.name)
        assertEquals("🏃", result.eventType.emoji)
        assertEquals(cat.id, result.eventType.categoryId)
        assertEquals(ValueKind.NUMBER, result.eventType.valueKind)
        assertEquals("km", result.eventType.valueUnit)
        assertEquals(a.sortOrder, result.eventType.sortOrder)
        assertEquals(result.eventType, repo.getEventType(a.id))
    }

    @Test fun `update to own name differing by case is allowed`() = runTest {
        val a = create("Run")
        assertTrue(repo.update(a.id, draft("RUN")) is SaveEventTypeResult.Success)
    }

    @Test fun `update blank, taken and missing`() = runTest {
        val a = create("Run")
        create("Swim")
        assertEquals(SaveEventTypeResult.BlankName, repo.update(a.id, draft(" ")))
        assertEquals(SaveEventTypeResult.NameTaken, repo.update(a.id, draft("swim")))
        assertEquals(SaveEventTypeResult.NotFound, repo.update("nope", draft("x")))
    }

    @Test fun `update of archived type skips uniqueness check`() = runTest {
        val a = create("Run")
        repo.setArchived(a.id, true)
        create("Swim")
        assertTrue(repo.update(a.id, draft("Swim")) is SaveEventTypeResult.Success)
    }

    @Test fun `archive hides type and keeps order, unarchive moves to end`() = runTest {
        val a = create("A")
        create("B")
        create("C")
        val archived = repo.setArchived(a.id, true) as SaveEventTypeResult.Success
        assertTrue(archived.eventType.archived)
        assertEquals(0, archived.eventType.sortOrder)
        assertEquals(listOf("B", "C"), names())
        assertEquals(listOf("A", "B", "C"), names(includeArchived = true))
        val back = repo.setArchived(a.id, false) as SaveEventTypeResult.Success
        assertEquals(3, back.eventType.sortOrder)
        assertEquals(listOf("B", "C", "A"), names())
    }

    @Test fun `unarchive conflicts with active type of same name`() = runTest {
        val a = create("Run")
        repo.setArchived(a.id, true)
        create("RUN")
        assertEquals(SaveEventTypeResult.NameTaken, repo.setArchived(a.id, false))
        assertTrue(repo.getEventType(a.id)?.archived == true)
        assertEquals(SaveEventTypeResult.NotFound, repo.setArchived("nope", true))
    }

    @Test fun `reorder sets indices and keeps unlisted after in relative order`() = runTest {
        val a = create("A")
        val b = create("B")
        val c = create("C")
        val d = create("D")
        repo.reorder(listOf(c.id, a.id))
        assertEquals(listOf("C", "A", "B", "D"), names())
        assertEquals(listOf(0, 1, 2, 3), repo.observeEventTypes().first().map { it.sortOrder })
        repo.reorder(listOf(d.id, "unknown", b.id))
        assertEquals(listOf("D", "B", "C", "A"), names())
    }

    @Test fun `types with equal sort order are ordered by name`() = runTest {
        val a = create("B")
        val b = create("A")
        t.db.eventTypeDao().setSortOrder(a.id, 0)
        t.db.eventTypeDao().setSortOrder(b.id, 0)
        assertEquals(listOf("A", "B"), names())
    }

    @Test fun `delete cascades day entries and countDayEntries counts all states`() = runTest {
        val a = create("A")
        val b = create("B")
        t.dayEntries.setState(1, a.id, EntryState.HAPPENED)
        t.dayEntries.setState(2, a.id, EntryState.NOT_HAPPENED)
        t.dayEntries.setState(1, b.id, EntryState.HAPPENED)
        assertEquals(2, repo.countDayEntries(a.id))
        repo.delete(a.id)
        assertNull(repo.getEventType(a.id))
        assertEquals(0, repo.countDayEntries(a.id))
        assertEquals(listOf(b.id), t.dayEntries.observeRange(0, 10).first().map { it.eventTypeId })
    }

    @Test fun `createCategory creates at end or reuses case-insensitively`() = runTest {
        val a = repo.createCategory(" Health ")
        val b = repo.createCategory("Ёлка")
        assertEquals("Health", a.name)
        assertEquals(0, a.sortOrder)
        assertEquals(1, b.sortOrder)
        assertEquals(a, repo.createCategory("hEALTH"))
        assertEquals(b, repo.createCategory("ёлка"))
        assertEquals(listOf(a, b), repo.observeCategories().first())
    }

    @Test fun `deleteCategory nulls categoryId of its types`() = runTest {
        val cat = repo.createCategory("Sport")
        val a = (repo.create(draft("A", categoryId = cat.id)) as SaveEventTypeResult.Success).eventType
        assertEquals(cat.id, a.categoryId)
        repo.deleteCategory(cat.id)
        assertNull(repo.getEventType(a.id)?.categoryId)
        assertNotNull(repo.getEventType(a.id))
        assertTrue(repo.observeCategories().first().isEmpty())
    }

    @Test fun `flows re-emit after writes`() = runTest {
        repo.observeEventTypes().test {
            assertTrue(awaitItem().isEmpty())
            val a = create("A")
            assertEquals(listOf("A"), awaitItem().map { it.name })
            repo.update(a.id, draft("B"))
            assertEquals(listOf("B"), awaitItem().map { it.name })
            cancelAndIgnoreRemainingEvents()
        }
        repo.observeEventType("x").test {
            assertNull(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        repo.observeCategories().test {
            assertTrue(awaitItem().isEmpty())
            repo.createCategory("C")
            assertEquals(1, awaitItem().size)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
