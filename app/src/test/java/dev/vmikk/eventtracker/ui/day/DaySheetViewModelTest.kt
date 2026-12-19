package dev.vmikk.eventtracker.ui.day

import app.cash.turbine.test
import dev.vmikk.eventtracker.domain.model.DayEntry
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.PropertyDraft
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.domain.model.PropertyValue
import dev.vmikk.eventtracker.testing.FakeTrackerStore
import dev.vmikk.eventtracker.testing.MainDispatcherRule
import dev.vmikk.eventtracker.testing.fixedClock
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DaySheetViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val today = LocalDate.of(2026, 12, 17)
    private val store = FakeTrackerStore()

    private fun viewModel() = DaySheetViewModel(
        store.eventTypeRepository,
        store.dayEntryRepository,
        store.customEntryRepository,
        fixedClock(today),
    )

    private fun entry(typeId: String, day: LocalDate = today, state: EntryState = EntryState.HAPPENED) =
        DayEntry(day.toEpochDay(), typeId, state, updatedAt = 0)

    /** Starts the VM on [day] with an active collector so WhileSubscribed keeps state live. */
    private suspend fun kotlinx.coroutines.test.TestScope.started(
        day: LocalDate = today,
        block: suspend (DaySheetViewModel, StateFlow<DaySheetUiState>) -> Unit,
    ) {
        val vm = viewModel()
        vm.setDate(day)
        vm.uiState.test {
            // Drain until loaded.
            do {
                val item = awaitItem()
            } while (item.isLoading)
            block(vm, vm.uiState)
            cancelAndIgnoreRemainingEvents()
        }
    }

    private fun entryOf(typeId: String, day: LocalDate = today) =
        store.dayEntries.value.firstOrNull { it.eventTypeId == typeId && it.epochDay == day.toEpochDay() }

    @Test
    fun `chips follow user order and exclude archived types`() = runTest {
        val a = store.addType("A")
        store.addType("Hidden", archived = true)
        val b = store.addType("B")
        started { _, state ->
            assertEquals(listOf(a.id, b.id), state.value.chips.map { it.type.id })
            assertTrue(state.value.chips.all { it.state == null })
            assertEquals(today, state.value.date)
            assertTrue(state.value.isToday)
        }
    }

    @Test
    fun `isToday false for other days`() = runTest {
        started(today.minusDays(1)) { _, state -> assertFalse(state.value.isToday) }
    }

    @Test
    fun `tap cycles state and keeps note`() = runTest {
        val t = store.addType("Coffee")
        started { vm, state ->
            vm.onChipClick(t.id)
            assertEquals(EntryState.HAPPENED, state.value.chips.single().state)
            store.dayEntryRepository.upsertDetails(today.toEpochDay(), t.id, EntryState.HAPPENED, 2, emptyMap(), "note")
            vm.onChipClick(t.id)
            assertEquals(EntryState.NOT_HAPPENED, state.value.chips.single().state)
            assertEquals("note", state.value.chips.single().note)
            vm.onChipClick(t.id)
            assertNull(state.value.chips.single().state)
            assertNull(entryOf(t.id))
            assertNull(state.value.valuePrompt)
        }
    }

    private val distance = PropertyDraft(name = "Distance", kind = PropertyKind.NUMBER, unit = "km")
    private val minutes = PropertyDraft(name = "Time", kind = PropertyKind.DURATION)

    @Test
    fun `value prompt opens for types with properties and submit stores values`() = runTest {
        val t = store.addType("Run", properties = listOf(distance))
        val values = mapOf(t.properties[0].id to PropertyValue.Number(5.5))
        started { vm, state ->
            vm.onChipClick(t.id)
            assertEquals(t.id, state.value.valuePrompt?.type?.id)
            vm.onValuesSubmit(t.id, values)
            assertNull(state.value.valuePrompt)
            assertEquals(values, state.value.chips.single().values)
            assertEquals(EntryState.HAPPENED, state.value.chips.single().state)
        }
    }

    @Test
    fun `value prompt skip keeps entry without values`() = runTest {
        val t = store.addType("Reading", properties = listOf(minutes))
        started { vm, state ->
            vm.onChipClick(t.id)
            assertTrue(state.value.valuePrompt != null)
            vm.onValuePromptDismiss()
            assertNull(state.value.valuePrompt)
            assertEquals(EntryState.HAPPENED, state.value.chips.single().state)
            assertTrue(state.value.chips.single().values.isEmpty())
        }
    }

    @Test
    fun `values of archived properties survive prompt and detail saves`() = runTest {
        val t = store.addType("Run", properties = listOf(distance, minutes.copy(archived = true)))
        val (km, time) = t.properties.map { it.id }
        val day = today.toEpochDay()
        store.dayEntryRepository.upsertDetails(day, t.id, values = mapOf(time to PropertyValue.Duration(30)))
        started { vm, state ->
            vm.onValuesSubmit(t.id, mapOf(km to PropertyValue.Number(3.0), time to PropertyValue.Duration(99)))
            assertEquals(
                mapOf(time to PropertyValue.Duration(30), km to PropertyValue.Number(3.0)),
                state.value.chips.single().values,
            )
            vm.onDetailSave(t.id, EntryState.HAPPENED, 1, emptyMap(), null)
            assertEquals(mapOf(time to PropertyValue.Duration(30)), state.value.chips.single().values)
        }
    }

    @Test
    fun `no prompt for plain types and other chip closes prompt`() = runTest {
        val run = store.addType("Run", properties = listOf(distance))
        val plain = store.addType("Plain")
        started { vm, state ->
            vm.onChipClick(plain.id)
            assertNull(state.value.valuePrompt)
            vm.onChipClick(run.id)
            assertTrue(state.value.valuePrompt != null)
            vm.onChipClick(plain.id)
            assertNull(state.value.valuePrompt)
        }
    }

    @Test
    fun `value prompt dismiss closes it`() = runTest {
        val run = store.addType("Run", properties = listOf(distance))
        started { vm, state ->
            vm.onChipClick(run.id)
            vm.onValuePromptDismiss()
            assertNull(state.value.valuePrompt)
        }
    }

    @Test
    fun `long click opens editor with current data and save persists`() = runTest {
        val t = store.addType("Run", properties = listOf(distance))
        val values = mapOf(t.properties[0].id to PropertyValue.Number(7.0))
        started { vm, state ->
            vm.onChipLongClick(t.id)
            val editor = state.value.detailEditor!!
            assertNull(editor.state)
            assertEquals(1, editor.count)
            vm.onDetailSave(t.id, EntryState.HAPPENED, 3, values, "fast")
            assertNull(state.value.detailEditor)
            val chip = state.value.chips.single()
            assertEquals(EntryState.HAPPENED, chip.state)
            assertEquals(3, chip.count)
            assertEquals(values, chip.values)
            assertEquals("fast", chip.note)
        }
    }

    @Test
    fun `detail save ignores unknown values and drops values when not happened`() = runTest {
        val t = store.addType("Run", properties = listOf(distance))
        val km = t.properties[0].id
        started { vm, state ->
            vm.onDetailSave(t.id, EntryState.HAPPENED, 2, mapOf("nope" to PropertyValue.Number(9.0)), null)
            assertTrue(state.value.chips.single().values.isEmpty())
            vm.onDetailSave(t.id, EntryState.NOT_HAPPENED, 4, mapOf(km to PropertyValue.Number(1.0)), "skipped")
            assertTrue(state.value.chips.single().values.isEmpty())
            assertEquals(1, state.value.chips.single().count)
            assertEquals(EntryState.NOT_HAPPENED, state.value.chips.single().state)
        }
    }

    @Test
    fun `detail save with unset deletes entry and dismiss closes editor`() = runTest {
        val t = store.addType("Plain")
        started { vm, state ->
            vm.onChipClick(t.id)
            vm.onChipLongClick(t.id)
            assertEquals(EntryState.HAPPENED, state.value.detailEditor?.state)
            vm.onDetailDismiss()
            assertNull(state.value.detailEditor)
            vm.onDetailSave(t.id, null, 1, emptyMap(), null)
            assertNull(state.value.chips.single().state)
            assertNull(entryOf(t.id))
        }
    }

    @Test
    fun `setDate switches data and clears transient state but keeps message`() = runTest {
        val run = store.addType("Run", properties = listOf(distance))
        val tomorrow = today.plusDays(1)
        store.dayEntries.value = listOf(entry(run.id, tomorrow, EntryState.NOT_HAPPENED))
        started { vm, state ->
            vm.onChipClick(run.id)
            vm.onChipLongClick(run.id)
            vm.onCustomInputChange("abc")
            store.customEntryRepository.add(today.toEpochDay(), "dup")
            vm.onCustomInputChange("dup")
            vm.onAddCustom()
            assertTrue(state.value.message is DaySheetMessage.Duplicate)
            vm.setDate(tomorrow)
            runCurrent()
            val s = state.value
            assertEquals(tomorrow, s.date)
            assertEquals(EntryState.NOT_HAPPENED, s.chips.single().state)
            assertEquals("", s.customInput)
            assertTrue(s.suggestions.isEmpty())
            assertNull(s.valuePrompt)
            assertNull(s.detailEditor)
            assertTrue(s.message is DaySheetMessage.Duplicate)
            assertTrue(s.customEntries.isEmpty())
        }
    }

    @Test
    fun `adding custom entry trims and clears input`() = runTest {
        started { vm, state ->
            vm.onCustomInputChange("  Dentist  ")
            vm.onAddCustom()
            assertEquals(listOf("Dentist"), state.value.customEntries.map { it.text })
            assertEquals("", state.value.customInput)
        }
    }

    @Test
    fun `blank add does nothing and duplicate shows message`() = runTest {
        started { vm, state ->
            vm.onCustomInputChange("   ")
            vm.onAddCustom()
            assertTrue(state.value.customEntries.isEmpty())
            assertNull(state.value.message)

            vm.onCustomInputChange("Dentist")
            vm.onAddCustom()
            vm.onCustomInputChange(" dentist ")
            vm.onAddCustom()
            assertEquals(1, state.value.customEntries.size)
            assertEquals(DaySheetMessage.Duplicate("Dentist"), state.value.message)
            assertEquals(" dentist ", state.value.customInput)
            vm.onMessageShown()
            assertNull(state.value.message)
        }
    }

    @Test
    fun `suggestions exclude same day texts and exact input and debounce`() = runTest {
        val yesterday = today.minusDays(1).toEpochDay()
        val repo = store.customEntryRepository
        repo.add(yesterday, "Dentist")
        repo.add(yesterday, "Desk")
        repo.add(yesterday, "Dentistry")
        repo.add(today.toEpochDay(), "desk")
        started { vm, state ->
            vm.onCustomInputChange("de")
            assertTrue(state.value.suggestions.isEmpty())
            advanceTimeBy(149)
            assertTrue(state.value.suggestions.isEmpty())
            advanceTimeBy(2)
            runCurrent()
            // "Desk" is already on this day (normalized compare).
            assertEquals(listOf("Dentist", "Dentistry"), state.value.suggestions)

            vm.onCustomInputChange("dentist")
            advanceTimeBy(200)
            runCurrent()
            assertEquals(listOf("Dentistry"), state.value.suggestions)

            vm.onCustomInputChange("")
            assertTrue(state.value.suggestions.isEmpty())
        }
    }

    @Test
    fun `suggestion click adds immediately and clears input`() = runTest {
        store.customEntryRepository.add(today.minusDays(1).toEpochDay(), "Dentist")
        started { vm, state ->
            vm.onCustomInputChange("den")
            advanceTimeBy(200)
            runCurrent()
            assertEquals(listOf("Dentist"), state.value.suggestions)
            vm.onSuggestionClick("Dentist")
            assertEquals(listOf("Dentist"), state.value.customEntries.map { it.text })
            assertEquals("", state.value.customInput)
            assertTrue(state.value.suggestions.isEmpty())
        }
    }

    @Test
    fun `delete shows message and undo restores`() = runTest {
        started { vm, state ->
            vm.onCustomInputChange("Dentist")
            vm.onAddCustom()
            val id = state.value.customEntries.single().id
            vm.onDeleteCustom(id)
            assertTrue(state.value.customEntries.isEmpty())
            val message = state.value.message as DaySheetMessage.Deleted
            assertEquals("Dentist", message.entry.text)
            vm.onUndoDelete()
            assertEquals(listOf(id), state.value.customEntries.map { it.id })
            assertNull(state.value.message)
        }
    }

    @Test
    fun `convert reports type name and count`() = runTest {
        val repo = store.customEntryRepository
        repo.add(today.toEpochDay(), "Yoga")
        repo.add(today.minusDays(3).toEpochDay(), "yoga")
        started { vm, state ->
            vm.onConvertCustom(state.value.customEntries.single().id)
            assertEquals(DaySheetMessage.Converted("Yoga", 2), state.value.message)
            assertTrue(state.value.customEntries.isEmpty())
            assertEquals("Yoga", state.value.chips.single().type.name)
            assertEquals(EntryState.HAPPENED, state.value.chips.single().state)
        }
    }

    @Test
    fun `isLoading is true before first data`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            assertTrue(awaitItem().isLoading)
            vm.setDate(today)
            assertFalse(awaitItem().isLoading)
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(today, vm.uiState.first { !it.isLoading }.date)
    }
}
