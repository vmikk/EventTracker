package dev.vmikk.eventtracker.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.quicklog.QuickType
import dev.vmikk.eventtracker.testing.FakeTrackerStore
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

internal object FakeWidgetText : WidgetText {
    override val emptyText = "Add event types in the app"
    override fun chipDescription(name: String, state: EntryState?) = when (state) {
        EntryState.HAPPENED -> "$name: happened"
        EntryState.NOT_HAPPENED -> "$name: didn't happen"
        null -> "$name: not logged"
    }
    override fun marker(state: EntryState?) = when (state) {
        EntryState.HAPPENED -> "✓"
        EntryState.NOT_HAPPENED -> "✕"
        null -> null
    }
}

class TodayWidgetStateTest {
    private val day = LocalDate.of(2026, 12, 20)
    private val formatter = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
    private val store = FakeTrackerStore()

    private fun state(types: List<QuickType>?) = TodayWidgetState.from(day, types, formatter, FakeWidgetText)

    @Test
    fun `chips keep the given order with state marker and description`() {
        val a = store.addType("Run", emoji = "🏃")
        val b = store.addType("Read")
        val c = store.addType("Tea")
        val s = state(
            listOf(
                QuickType(a, EntryState.HAPPENED),
                QuickType(b, EntryState.NOT_HAPPENED),
                QuickType(c, null),
            ),
        )

        assertEquals("Sun 20 Dec", s.dateLabel)
        assertEquals(day.toEpochDay(), s.epochDay)
        assertEquals(listOf("Run", "Read", "Tea"), s.chips.map { it.name })
        assertEquals(listOf(a.id, b.id, c.id), s.chips.map { it.typeId })
        assertEquals(listOf("✓", "✕", null), s.chips.map { it.marker })
        assertEquals(
            listOf("Run: happened", "Read: didn't happen", "Tea: not logged"),
            s.chips.map { it.description },
        )
        assertEquals("🏃", s.chips[0].emoji)
        assertNull(s.chips[1].emoji)
        assertFalse(s.loading)
        assertFalse(s.isEmpty)
    }

    @Test
    fun `no types is the empty state and null is loading`() {
        val empty = state(emptyList())
        assertTrue(empty.isEmpty)
        assertEquals("Add event types in the app", empty.emptyText)

        val loading = state(null)
        assertTrue(loading.loading)
        assertFalse(loading.isEmpty)
    }

    @Test
    fun `size bucket decides the chip count`() {
        assertEquals(2, WidgetSizeBucket.forSize(DpSize(110.dp, 40.dp)).maxChips)
        assertEquals(2, WidgetSizeBucket.forSize(DpSize(100.dp, 30.dp)).maxChips)
        assertEquals(4, WidgetSizeBucket.forSize(DpSize(110.dp, 110.dp)).maxChips) // 2×2 cells: header + 4
        assertEquals(WidgetSizeBucket.SQUARE, WidgetSizeBucket.forSize(DpSize(170.dp, 130.dp)))
        assertEquals(6, WidgetSizeBucket.forSize(DpSize(180.dp, 110.dp)).maxChips)
        assertEquals(8, WidgetSizeBucket.forSize(DpSize(250.dp, 110.dp)).maxChips)
        assertEquals(8, WidgetSizeBucket.forSize(DpSize(320.dp, 300.dp)).maxChips)
        assertEquals(2, WidgetSizeBucket.forSize(DpSize(320.dp, 60.dp)).maxChips)
        assertEquals(MAX_TYPES, WidgetSizeBucket.entries.maxOf { it.maxChips })
    }
}
