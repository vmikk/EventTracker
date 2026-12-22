package dev.vmikk.eventtracker.ui.types

import androidx.lifecycle.SavedStateHandle
import dev.vmikk.eventtracker.domain.model.DayEntry
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventTypePalette
import dev.vmikk.eventtracker.domain.model.OptionDraft
import dev.vmikk.eventtracker.domain.model.PropertyDraft
import dev.vmikk.eventtracker.domain.model.PropertyError
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.domain.model.PropertyValue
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
    fun `new type gets first palette color unused by existing types including archived`() {
        store.addType("A")
        store.addType("B", archived = true)
        val state = newVm().uiState.value
        assertFalse(state.isLoading)
        assertTrue(state.isNew)
        assertEquals(EventTypePalette.colors[2], state.color)
    }

    @Test
    fun `edit loads existing type`() {
        val type = store.addType("Run", emoji = "🏃", id = "type-1")
        val state = editVm(type.id).uiState.value
        assertFalse(state.isNew)
        assertEquals("Run", state.name)
        assertEquals("🏃", state.emoji)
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

    // ---- properties ----

    private fun runWithProperties() = store.addType(
        "Run",
        id = "type-run",
        properties = listOf(
            PropertyDraft(name = "Distance", kind = PropertyKind.NUMBER, unit = "km"),
            PropertyDraft(
                name = "Time of day",
                kind = PropertyKind.SINGLE_CHOICE,
                options = listOf(OptionDraft(label = "Morning"), OptionDraft(label = "Evening")),
            ),
        ),
    )

    private fun recordValue(typeId: String, epochDay: Long, propertyId: String, value: PropertyValue) {
        store.dayEntries.value = store.dayEntries.value + DayEntry(
            epochDay = epochDay,
            eventTypeId = typeId,
            state = EntryState.HAPPENED,
            values = mapOf(propertyId to value),
            updatedAt = 0,
        )
    }

    private fun EventTypeEditViewModel.addProperty(draft: PropertyDraft) {
        onAddProperty()
        onPropertyEditorSubmit(draft)
    }

    @Test
    fun `load maps properties in order with value counts`() {
        val type = runWithProperties()
        val distance = type.properties[0]
        recordValue(type.id, 1, distance.id, PropertyValue.Number(5.0))
        recordValue(type.id, 2, distance.id, PropertyValue.Number(7.0))
        val rows = editVm(type.id).uiState.value.properties
        assertEquals(listOf(distance.id, type.properties[1].id), rows.map { it.key })
        assertEquals(listOf(2, 0), rows.map { it.valueCount })
        assertEquals("km", rows[0].draft.unit)
        assertEquals(listOf("Morning", "Evening"), rows[1].draft.options.map { it.label })
        assertEquals(distance.id, rows[0].draft.id)
    }

    @Test
    fun `add opens editor with a number draft and submit appends a new row`() {
        val vm = newVm()
        vm.onAddProperty()
        val editor = vm.uiState.value.propertyEditor!!
        assertNull(editor.key)
        assertEquals(PropertyKind.NUMBER, editor.initial.kind)
        assertFalse(editor.kindLocked)
        vm.onPropertyEditorSubmit(PropertyDraft(name = " Distance ", kind = PropertyKind.NUMBER, unit = " km "))
        val state = vm.uiState.value
        assertNull(state.propertyEditor)
        val row = state.properties.single()
        assertEquals("new-1", row.key)
        assertNull(row.draft.id)
        assertEquals("Distance", row.draft.name)
        assertEquals("km", row.draft.unit)
        vm.addProperty(PropertyDraft(name = "Mood", kind = PropertyKind.TEXT))
        assertEquals(listOf("new-1", "new-2"), vm.uiState.value.properties.map { it.key })
    }

    @Test
    fun `submit normalizes unit and options by kind`() {
        val vm = newVm()
        vm.addProperty(
            PropertyDraft(
                name = "Done",
                kind = PropertyKind.BOOLEAN,
                unit = "km",
                options = listOf(OptionDraft(label = "x")),
            ),
        )
        vm.addProperty(PropertyDraft(name = "Blank unit", kind = PropertyKind.NUMBER, unit = "  "))
        vm.addProperty(
            PropertyDraft(
                name = "Mood",
                kind = PropertyKind.MULTI_CHOICE,
                unit = "km",
                options = listOf(OptionDraft(label = " Happy "), OptionDraft(label = "Sad", archived = true)),
            ),
        )
        val drafts = vm.uiState.value.properties.map { it.draft }
        assertNull(drafts[0].unit)
        assertTrue(drafts[0].options.isEmpty())
        assertNull(drafts[1].unit)
        assertNull(drafts[2].unit)
        assertEquals(listOf("Happy", "Sad"), drafts[2].options.map { it.label })
        assertEquals(listOf(false, true), drafts[2].options.map { it.archived })
    }

    @Test
    fun `invalid submit keeps the editor open with the error`() {
        val vm = newVm()
        vm.onAddProperty()
        vm.onPropertyEditorSubmit(PropertyDraft(name = "  ", kind = PropertyKind.NUMBER))
        assertEquals(PropertyError.BLANK_NAME, vm.uiState.value.propertyEditor?.error)
        assertTrue(vm.uiState.value.properties.isEmpty())

        vm.onPropertyEditorSubmit(PropertyDraft(name = "Mood", kind = PropertyKind.SINGLE_CHOICE))
        assertEquals(PropertyError.NO_OPTIONS, vm.uiState.value.propertyEditor?.error)

        vm.onPropertyEditorSubmit(
            PropertyDraft(name = "Mood", kind = PropertyKind.SINGLE_CHOICE, options = listOf(OptionDraft(label = " "))),
        )
        assertEquals(PropertyError.BLANK_OPTION, vm.uiState.value.propertyEditor?.error)

        vm.onPropertyEditorSubmit(
            PropertyDraft(
                name = "Mood",
                kind = PropertyKind.SINGLE_CHOICE,
                options = listOf(OptionDraft(label = "A"), OptionDraft(label = "a")),
            ),
        )
        assertEquals(PropertyError.DUPLICATE_OPTION, vm.uiState.value.propertyEditor?.error)

        vm.onPropertyEditorDismiss()
        assertNull(vm.uiState.value.propertyEditor)
    }

    @Test
    fun `duplicate names are rejected case-insensitively for new and edited rows`() {
        val vm = newVm()
        vm.addProperty(PropertyDraft(name = "Distance", kind = PropertyKind.NUMBER))
        vm.addProperty(PropertyDraft(name = "Mood", kind = PropertyKind.TEXT))
        vm.onAddProperty()
        vm.onPropertyEditorSubmit(PropertyDraft(name = " distance ", kind = PropertyKind.NUMBER))
        assertEquals(PropertyError.DUPLICATE_NAME, vm.uiState.value.propertyEditor?.error)
        vm.onPropertyEditorDismiss()

        // Editing the FIRST row to the name of the second is flagged at the edited row.
        vm.onEditProperty("new-1")
        vm.onPropertyEditorSubmit(PropertyDraft(name = "MOOD", kind = PropertyKind.TEXT))
        assertEquals(PropertyError.DUPLICATE_NAME, vm.uiState.value.propertyEditor?.error)
        assertEquals(2, vm.uiState.value.properties.size)

        // Keeping its own name is fine.
        vm.onPropertyEditorSubmit(PropertyDraft(name = "distance", kind = PropertyKind.NUMBER))
        assertNull(vm.uiState.value.propertyEditor)
        assertEquals("distance", vm.uiState.value.properties[0].draft.name)
    }

    @Test
    fun `edit locks kind of stored properties only and rejects a kind change`() {
        val type = runWithProperties()
        val storedId = type.properties[0].id
        val vm = editVm(type.id)
        vm.onEditProperty(storedId)
        val editor = vm.uiState.value.propertyEditor!!
        assertEquals(storedId, editor.key)
        assertTrue(editor.kindLocked)
        assertEquals("Distance", editor.initial.name)

        vm.onPropertyEditorSubmit(editor.initial.copy(kind = PropertyKind.TEXT))
        assertEquals(PropertyError.KIND_CHANGED, vm.uiState.value.propertyEditor?.error)
        assertEquals(PropertyKind.NUMBER, vm.uiState.value.properties[0].draft.kind)

        vm.onPropertyEditorSubmit(editor.initial.copy(name = "Length", unit = "mi"))
        assertNull(vm.uiState.value.propertyEditor)
        val row = vm.uiState.value.properties[0]
        assertEquals(storedId, row.key)
        assertEquals(storedId, row.draft.id)
        assertEquals("Length", row.draft.name)

        vm.addProperty(PropertyDraft(name = "New", kind = PropertyKind.BOOLEAN))
        vm.onEditProperty("new-1")
        assertFalse(vm.uiState.value.propertyEditor!!.kindLocked)
    }

    @Test
    fun `edit loads option use counts for stored options`() {
        val type = runWithProperties()
        val time = type.properties[1]
        val morning = time.options[0].id
        val evening = time.options[1].id
        recordValue(type.id, 1, time.id, PropertyValue.Choice(setOf(morning)))
        recordValue(type.id, 2, time.id, PropertyValue.Choice(setOf(morning)))
        val vm = editVm(type.id)
        vm.onEditProperty(time.id)
        assertEquals(mapOf(morning to 2, evening to 0), vm.uiState.value.propertyEditor?.optionUses)
        vm.onEditProperty("missing")
        assertEquals(time.id, vm.uiState.value.propertyEditor?.key)
    }

    @Test
    fun `move reorders and ignores invalid indices`() {
        val vm = newVm()
        listOf("A", "B", "C").forEach { vm.addProperty(PropertyDraft(name = it, kind = PropertyKind.TEXT)) }
        vm.onMoveProperty(0, 2)
        assertEquals(listOf("B", "C", "A"), vm.uiState.value.properties.map { it.draft.name })
        vm.onMoveProperty(2, 1)
        assertEquals(listOf("B", "A", "C"), vm.uiState.value.properties.map { it.draft.name })
        vm.onMoveProperty(5, 0)
        vm.onMoveProperty(1, 1)
        assertEquals(listOf("B", "A", "C"), vm.uiState.value.properties.map { it.draft.name })
    }

    @Test
    fun `remove without values is immediate`() {
        val type = runWithProperties()
        val vm = editVm(type.id)
        vm.onRemoveProperty(type.properties[0].id)
        assertNull(vm.uiState.value.pendingPropertyRemoval)
        assertEquals(listOf("Time of day"), vm.uiState.value.properties.map { it.draft.name })
    }

    @Test
    fun `remove with values asks for confirmation`() {
        val type = runWithProperties()
        val distance = type.properties[0]
        recordValue(type.id, 1, distance.id, PropertyValue.Number(1.0))
        val vm = editVm(type.id)
        vm.onRemoveProperty(distance.id)
        assertEquals(PendingPropertyRemovalUi(distance.id, "Distance", 1), vm.uiState.value.pendingPropertyRemoval)
        assertEquals(2, vm.uiState.value.properties.size)

        vm.onDismissPropertyRemoval()
        assertNull(vm.uiState.value.pendingPropertyRemoval)
        assertEquals(2, vm.uiState.value.properties.size)

        vm.onRemoveProperty(distance.id)
        vm.onConfirmPropertyRemoval()
        assertNull(vm.uiState.value.pendingPropertyRemoval)
        assertEquals(listOf("Time of day"), vm.uiState.value.properties.map { it.draft.name })
    }

    @Test
    fun `nothing is persisted before save and save stores properties keeping ids`() {
        val type = runWithProperties()
        val distance = type.properties[0]
        val time = type.properties[1]
        val vm = editVm(type.id)
        vm.onEditProperty(distance.id)
        vm.onPropertyEditorSubmit(vm.uiState.value.propertyEditor!!.initial.copy(name = "Length"))
        vm.addProperty(PropertyDraft(name = "With friends", kind = PropertyKind.BOOLEAN))
        vm.onMoveProperty(0, 2)
        assertEquals(listOf("Distance", "Time of day"), store.types.value.single().properties.map { it.name })

        vm.onSave()
        assertTrue(vm.uiState.value.saved)
        val saved = store.types.value.single().properties
        assertEquals(listOf("Time of day", "With friends", "Length"), saved.map { it.name })
        assertEquals(time.id, saved[0].id)
        assertEquals(distance.id, saved[2].id)
        assertEquals(PropertyKind.BOOLEAN, saved[1].kind)
        assertEquals(time.options.map { it.id }, saved[0].options.map { it.id })
    }

    @Test
    fun `new type can be created with properties`() {
        val vm = newVm()
        vm.onNameChange("Run")
        vm.addProperty(PropertyDraft(name = "Distance", kind = PropertyKind.NUMBER, unit = "km"))
        vm.onSave()
        val property = store.types.value.single().properties.single()
        assertEquals("Distance", property.name)
        assertEquals("km", property.unit)
    }

    @Test
    fun `save removing a property deletes it from the stored type`() {
        val type = runWithProperties()
        val vm = editVm(type.id)
        vm.onRemoveProperty(type.properties[1].id)
        vm.onSave()
        assertEquals(listOf("Distance"), store.types.value.single().properties.map { it.name })
    }

    @Test
    fun `invalid property reported by the repository reopens the editor for that row`() {
        // Stored data that violates the rules (possible only for legacy data): duplicate names.
        val type = store.addType(
            "Run",
            properties = listOf(
                PropertyDraft(name = "Distance", kind = PropertyKind.NUMBER),
                PropertyDraft(name = "distance", kind = PropertyKind.NUMBER),
            ),
        )
        val vm = editVm(type.id)
        vm.onSave()
        val state = vm.uiState.value
        assertFalse(state.saved)
        assertFalse(state.isSaving)
        val editor = state.propertyEditor!!
        assertEquals(type.properties[1].id, editor.key)
        assertEquals(PropertyError.DUPLICATE_NAME, editor.error)
        assertTrue(editor.kindLocked)
    }
}
