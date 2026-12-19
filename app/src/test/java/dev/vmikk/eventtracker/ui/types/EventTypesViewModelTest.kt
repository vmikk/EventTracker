package dev.vmikk.eventtracker.ui.types

import app.cash.turbine.test
import dev.vmikk.eventtracker.domain.model.DayEntry
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.testing.FakeTrackerStore
import dev.vmikk.eventtracker.testing.MainDispatcherRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class EventTypesViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val store = FakeTrackerStore()

    private fun viewModel() = EventTypesViewModel(store.eventTypeRepository)

    private suspend fun EventTypesViewModel.loaded() = uiState.first { !it.isLoading }

    @Test
    fun `groups active in order and archived by name with category names`() = runTest {
        val cat = store.eventTypeRepository.createCategory("Fitness")
        store.addType("Zumba")
        store.addType("Yoga")
        store.addType("Swim", archived = true)
        store.addType("Archery", archived = true)
        store.types.value = store.types.value.map { if (it.name == "Zumba") it.copy(categoryId = cat.id) else it }

        val vm = viewModel()
        vm.uiState.test {
            val state = expectMostRecentItem().takeUnless { it.isLoading } ?: awaitItem()
            assertEquals(listOf("Zumba", "Yoga"), state.active.map { it.type.name })
            assertEquals("Fitness", state.active.first().categoryName)
            assertNull(state.active.last().categoryName)
            assertEquals(listOf("Archery", "Swim"), state.archived.map { it.type.name })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `move overrides order locally and finishing persists it`() = runTest {
        store.addType("A")
        store.addType("B")
        store.addType("C")
        val vm = viewModel()
        vm.uiState.test {
            awaitLoaded()
            vm.onMove(0, 2)
            assertEquals(listOf("B", "C", "A"), awaitNames())
            // not persisted yet
            assertEquals(listOf("A", "B", "C"), store.eventTypeRepository.observeEventTypes().first().map { it.name })
            vm.onMoveFinished()
            assertEquals(listOf("B", "C", "A"), store.eventTypeRepository.observeEventTypes().first().map { it.name })
            assertEquals(listOf("B", "C", "A"), vm.uiState.value.active.map { it.type.name })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `out of range moves are ignored`() = runTest {
        store.addType("A")
        val vm = viewModel()
        vm.uiState.test {
            awaitLoaded()
            vm.onMove(0, 5)
            vm.onMove(-1, 0)
            assertEquals(listOf("A"), vm.uiState.value.active.map { it.type.name })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `archive and unarchive move rows between sections`() = runTest {
        val a = store.addType("A")
        store.addType("B")
        val vm = viewModel()
        vm.uiState.test {
            awaitLoaded()
            vm.onArchive(a.id)
            assertEquals(listOf("B"), vm.uiState.value.active.map { it.type.name })
            assertEquals(listOf("A"), vm.uiState.value.archived.map { it.type.name })
            vm.onUnarchive(a.id)
            assertEquals(listOf("B", "A"), vm.uiState.value.active.map { it.type.name })
            assertTrue(vm.uiState.value.archived.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `unarchive with taken name shows message until shown`() = runTest {
        store.addType("Run")
        val archived = store.addType("run", archived = true)
        val vm = viewModel()
        vm.uiState.test {
            awaitLoaded()
            vm.onUnarchive(archived.id)
            assertEquals(EventTypesMessage.UnarchiveNameTaken("run"), vm.uiState.value.message)
            assertEquals(1, vm.uiState.value.archived.size)
            vm.onMessageShown()
            assertNull(vm.uiState.value.message)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `delete flow loads entry count then deletes on confirm`() = runTest {
        val a = store.addType("A")
        store.addType("B")
        store.dayEntries.value = listOf(
            DayEntry(1, a.id, EntryState.HAPPENED, updatedAt = 0),
            DayEntry(2, a.id, EntryState.NOT_HAPPENED, updatedAt = 0),
        )
        val vm = viewModel()
        vm.uiState.test {
            awaitLoaded()
            vm.onRequestDelete(a.id)
            assertEquals(2, vm.uiState.value.pendingDelete?.entryCount)
            assertEquals(a.id, vm.uiState.value.pendingDelete?.type?.id)
            vm.onDismissDelete()
            assertNull(vm.uiState.value.pendingDelete)
            assertEquals(2, store.types.value.size)

            vm.onRequestDelete(a.id)
            vm.onConfirmDelete()
            assertNull(vm.uiState.value.pendingDelete)
            assertEquals(listOf("B"), store.types.value.map { it.name })
            assertTrue(store.dayEntries.value.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `empty store is loaded with no rows`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            val s = expectMostRecentItem().takeUnless { it.isLoading } ?: awaitItem()
            assertTrue(s.active.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    private suspend fun app.cash.turbine.ReceiveTurbine<EventTypesUiState>.awaitLoaded(): EventTypesUiState {
        var item = awaitItem()
        while (item.isLoading) item = awaitItem()
        return item
    }

    private suspend fun app.cash.turbine.ReceiveTurbine<EventTypesUiState>.awaitNames(): List<String> =
        awaitItem().active.map { it.type.name }
}
