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
    fun `a wide one-row widget gets more columns, more still without names`() {
        val narrow = WidgetLayout.forSize(DpSize(110.dp, 60.dp), showText = true)
        assertEquals(2, narrow.columns)
        assertEquals(1, narrow.rows)
        assertFalse(narrow.showHeader)

        val wide = WidgetLayout.forSize(DpSize(320.dp, 60.dp), showText = true)
        assertEquals(1, wide.rows)
        assertEquals(6, wide.maxChips) // (320 - 12) / 48
        assertEquals(7, WidgetLayout.forSize(DpSize(320.dp, 60.dp), showText = false).maxChips) // / 40
    }

    @Test
    fun `tall widgets get the date header and more rows, capped at MAX_TYPES`() {
        val medium = WidgetLayout.forSize(DpSize(180.dp, 120.dp), showText = true)
        assertTrue(medium.showHeader)
        assertEquals(3, medium.columns)
        assertEquals(1, medium.rows) // 120 - 12 - 22 = 86 -> one 44 dp row
        val large = WidgetLayout.forSize(DpSize(277.dp, 210.dp), showText = true)
        assertEquals(5, large.columns)
        assertEquals(2, large.rows) // more would fit, but 2 rows of 5 already exceed MAX_TYPES
        assertEquals(MAX_TYPES, large.maxChips)
        assertFalse(WidgetLayout.forSize(DpSize(277.dp, 210.dp), showText = false).showHeader)
        assertEquals(MAX_TYPES, WidgetLayout.forSize(DpSize(600.dp, 600.dp), showText = false).maxChips)
    }

    @Test
    fun `rows of a sparse grid are capped instead of stretching`() {
        val large = WidgetLayout.forSize(DpSize(277.dp, 210.dp), showText = true)
        assertEquals(WidgetLayout.MAX_CHIP_HEIGHT, large.rowHeight(1))
        // Few chips share the width: 3 types on a 5-column widget use 3 columns, 7 use 5 + 2.
        assertEquals(3, large.columnsFor(3))
        assertEquals(5, large.columnsFor(7))
        assertEquals(1, large.columnsFor(0))
        assertEquals(1, WidgetLayout.forSize(DpSize(10.dp, 10.dp), showText = true).maxChips) // never 0
    }
}
