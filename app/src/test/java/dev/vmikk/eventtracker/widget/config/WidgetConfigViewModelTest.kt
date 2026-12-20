package dev.vmikk.eventtracker.widget.config

import android.appwidget.AppWidgetManager
import androidx.lifecycle.SavedStateHandle
import dev.vmikk.eventtracker.domain.widget.WidgetConfigRepository
import dev.vmikk.eventtracker.testing.FakeTrackerStore
import dev.vmikk.eventtracker.testing.MainDispatcherRule
import dev.vmikk.eventtracker.widget.MAX_TYPES
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private class InMemoryWidgetConfig(initial: Map<Int, List<String>?> = emptyMap()) : WidgetConfigRepository {
    val data = MutableStateFlow(initial)
    val writes = mutableListOf<Pair<Int, List<String>?>>()

    override fun observeTypeIds(appWidgetId: Int): Flow<List<String>?> = data.map { it[appWidgetId] }

    override suspend fun setTypeIds(appWidgetId: Int, typeIds: List<String>?) {
        writes += appWidgetId to typeIds
        data.update { it + (appWidgetId to typeIds?.takeIf { ids -> ids.isNotEmpty() }) }
    }

    override suspend fun remove(appWidgetIds: Collection<Int>) = data.update { it - appWidgetIds.toSet() }
}

class WidgetConfigViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val store = FakeTrackerStore()
    private val a = store.addType("A", id = "a")
    private val b = store.addType("B", id = "b")
    private val c = store.addType("C", id = "c")

    private fun vm(config: InMemoryWidgetConfig) = WidgetConfigViewModel(
        SavedStateHandle(mapOf(AppWidgetManager.EXTRA_APPWIDGET_ID to WIDGET_ID)),
        config,
        store.eventTypeRepository,
    )

    @Test
    fun unknownWidgetStartsAutomatic() {
        val state = vm(InMemoryWidgetConfig()).uiState.value
        assertFalse(state.loading)
        assertFalse(state.chooseMode)
        assertTrue(state.checkedIds.isEmpty())
        assertEquals(listOf("a", "b", "c"), state.types.orEmpty().map { it.id })
    }

    @Test
    fun savedListStartsInChooseMode() {
        val state = vm(InMemoryWidgetConfig(mapOf(WIDGET_ID to listOf("c", "a")))).uiState.value
        assertTrue(state.chooseMode)
        assertEquals(listOf("a", "c"), state.selectedIdsInOrder)
    }

    @Test
    fun archivedAndDeletedIdsAreDropped() = runTest {
        store.eventTypeRepository.setArchived("b", true)
        val config = InMemoryWidgetConfig(mapOf(WIDGET_ID to listOf("a", "b", "gone")))
        val vm = vm(config)
        assertEquals(listOf("a"), vm.uiState.value.selectedIdsInOrder)
        vm.onSave()
        assertEquals(listOf(WIDGET_ID to listOf("a")), config.writes)
    }

    @Test
    fun toggleThenSaveWritesUserOrder() {
        val config = InMemoryWidgetConfig()
        val vm = vm(config)
        vm.onChooseSelected()
        vm.onTypeToggled("c")
        vm.onTypeToggled("a")
        vm.onSave()
        assertEquals(listOf(WIDGET_ID to listOf("a", "c")), config.writes)
    }

    @Test
    fun automaticSaveWritesNull() {
        val config = InMemoryWidgetConfig(mapOf(WIDGET_ID to listOf("a")))
        val vm = vm(config)
        vm.onAutomaticSelected()
        vm.onSave()
        assertEquals(1, config.writes.size)
        assertNull(config.writes.single().second)
    }

    @Test
    fun chooseWithNothingCheckedCannotSave() {
        val config = InMemoryWidgetConfig()
        val vm = vm(config)
        vm.onChooseSelected()
        assertFalse(vm.uiState.value.canSave)
        vm.onSave()
        assertTrue(config.writes.isEmpty())
    }

    @Test
    fun checkedCountIsCappedAtMaxTypes() {
        repeat(MAX_TYPES) { store.addType("T$it", id = "t$it") }
        val vm = vm(InMemoryWidgetConfig())
        vm.onChooseSelected()
        (0 until MAX_TYPES).forEach { vm.onTypeToggled("t$it") }
        vm.onTypeToggled("a")
        val state = vm.uiState.value
        assertEquals(MAX_TYPES, state.selectedIdsInOrder.size)
        assertFalse(state.isEnabled("a"))
        assertTrue(state.isEnabled("t0"))
        vm.onTypeToggled("t0")
        assertTrue(vm.uiState.value.isEnabled("a"))
    }

    @Test
    fun switchingModesKeepsCheckedSet() {
        val vm = vm(InMemoryWidgetConfig())
        vm.onChooseSelected()
        vm.onTypeToggled("b")
        vm.onAutomaticSelected()
        vm.onChooseSelected()
        assertEquals(listOf("b"), vm.uiState.value.selectedIdsInOrder)
    }

    @Test
    fun savedSignalFiresOnce() = runTest {
        val config = InMemoryWidgetConfig()
        val vm = vm(config)
        val signals = mutableListOf<Unit>()
        val job = launch(mainRule.dispatcher) { vm.saved.collect { signals += it } }
        vm.onSave()
        vm.onSave()
        assertEquals(1, signals.size)
        assertEquals(1, config.writes.size)
        job.cancel()
    }

    @Test
    fun noTypesSavesAutomatic() {
        val emptyStore = FakeTrackerStore()
        val config = InMemoryWidgetConfig()
        val vm = WidgetConfigViewModel(
            SavedStateHandle(mapOf(AppWidgetManager.EXTRA_APPWIDGET_ID to WIDGET_ID)),
            config,
            emptyStore.eventTypeRepository,
        )
        assertTrue(vm.uiState.value.canSave)
        vm.onSave()
        assertNull(config.writes.single().second)
    }

    private companion object {
        const val WIDGET_ID = 42
    }
}
