package dev.vmikk.eventtracker.ui.types

import androidx.lifecycle.SavedStateHandle
import dev.vmikk.eventtracker.domain.model.EventTypePalette
import dev.vmikk.eventtracker.domain.model.ValueKind
import dev.vmikk.eventtracker.testing.FakeTrackerStore
import dev.vmikk.eventtracker.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EventTypeEditViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val store = FakeTrackerStore()

    private fun newVm() = EventTypeEditViewModel(SavedStateHandle(), store.eventTypeRepository)

    private fun editVm(id: String) =
        EventTypeEditViewModel(SavedStateHandle(mapOf("typeId" to id)), store.eventTypeRepository)

    @Test
    fun `new type gets palette color by existing count including archived`() {
        store.addType("A")
        store.addType("B", archived = true)
        val state = newVm().uiState.value
        assertFalse(state.isLoading)
        assertTrue(state.isNew)
        assertEquals(EventTypePalette.colorFor(2), state.color)
    }

    @Test
    fun `edit loads existing type`() {
        val type = store.addType("Run", emoji = "🏃", valueKind = ValueKind.NUMBER, id = "type-1")
        store.types.value = store.types.value.map { it.copy(valueUnit = "km") }
        val state = editVm(type.id).uiState.value
        assertFalse(state.isNew)
        assertEquals("Run", state.name)
        assertEquals("🏃", state.emoji)
        assertEquals("km", state.valueUnit)
        assertEquals(ValueKind.NUMBER, state.valueKind)
        assertEquals(type.color, state.color)
    }

    @Test
    fun `save creates trimmed type and sets saved`() {
        val vm = newVm()
        vm.onNameChange("  Reading  ")
        vm.onEmojiChange("📚")
        vm.onSave()
        assertTrue(vm.uiState.value.saved)
        val created = store.types.value.single()
        assertEquals("Reading", created.name)
        assertEquals("📚", created.emoji)
    }

    @Test
    fun `blank name sets error and name edit clears it`() {
        val vm = newVm()
        vm.onNameChange("   ")
        vm.onSave()
        assertEquals(NameError.BLANK, vm.uiState.value.nameError)
        assertFalse(vm.uiState.value.saved)
        assertFalse(vm.uiState.value.isSaving)
        vm.onNameChange("x")
        assertNull(vm.uiState.value.nameError)
    }

    @Test
    fun `taken name sets error`() {
        store.addType("Run")
        val vm = newVm()
        vm.onNameChange("run")
        vm.onSave()
        assertEquals(NameError.TAKEN, vm.uiState.value.nameError)
        assertFalse(vm.uiState.value.saved)
        assertEquals(1, store.types.value.size)
    }

    @Test
    fun `edit updates existing type`() {
        val type = store.addType("Run", id = "type-1")
        val vm = editVm(type.id)
        vm.onNameChange("Jog")
        vm.onColorChange(0xFF010203.toInt())
        vm.onSave()
        assertTrue(vm.uiState.value.saved)
        assertEquals("Jog", store.types.value.single().name)
        assertEquals(0xFF010203.toInt(), store.types.value.single().color)
    }

    @Test
    fun `emoji keeps a single grapheme and typing after it replaces it`() {
        val vm = newVm()
        vm.onEmojiChange("🧑‍🤝‍🧑")
        assertEquals("🧑‍🤝‍🧑", vm.uiState.value.emoji)
        vm.onEmojiChange("🏋️")
        assertEquals("🏋️", vm.uiState.value.emoji)
        // Typed a new emoji after the existing one → replaced.
        vm.onEmojiChange("🏋️🏃")
        assertEquals("🏃", vm.uiState.value.emoji)
        // Pasted multi-grapheme text that does not start with the current emoji → first grapheme.
        vm.onEmojiChange("🍷🍺")
        assertEquals("🍷", vm.uiState.value.emoji)
        vm.onEmojiChange("ab")
        assertEquals("a", vm.uiState.value.emoji)
        vm.onEmojiChange("")
        assertEquals("", vm.uiState.value.emoji)
        vm.onEmojiChange("   ")
        assertEquals("", vm.uiState.value.emoji)
    }

    @Test
    fun `empty emoji saves as no emoji`() {
        val vm = newVm()
        vm.onNameChange("Plain")
        vm.onSave()
        assertNull(store.types.value.single().emoji)
    }

    @Test
    fun `unit is saved only for number kind`() {
        val vm = newVm()
        vm.onNameChange("Km")
        vm.onValueKindChange(ValueKind.NUMBER)
        vm.onValueUnitChange(" km ")
        vm.onSave()
        assertEquals("km", store.types.value.single().valueUnit)

        val vm2 = newVm()
        vm2.onNameChange("Time")
        vm2.onValueKindChange(ValueKind.DURATION)
        vm2.onValueUnitChange("km")
        vm2.onSave()
        assertNull(store.types.value.single { it.name == "Time" }.valueUnit)
    }

    @Test
    fun `create category selects it and categories are exposed`() {
        val vm = newVm()
        vm.onCreateCategory("Health")
        val state = vm.uiState.value
        assertEquals(listOf("Health"), state.categories.map { it.name })
        assertEquals(state.categories.single().id, state.categoryId)
        vm.onCategoryChange(null)
        assertNull(vm.uiState.value.categoryId)
    }

    @Test
    fun `blank category name is ignored`() {
        val vm = newVm()
        vm.onCreateCategory("  ")
        assertTrue(vm.uiState.value.categories.isEmpty())
    }
}
