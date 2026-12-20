package dev.vmikk.eventtracker.tile

import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.quicklog.QuickType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TileModelTest {
    private fun quick(state: EntryState?, emoji: String? = "🏋️") = QuickType(
        EventType("t1", "Workout", emoji, 0, null, 0, false, 0, 0),
        state,
    )

    @Test
    fun `no type is inactive with default label and choose subtitle`() {
        val m = tileModelFor(null)
        assertFalse(m.active)
        assertNull(m.label)
        assertEquals(TileSubtitle.CHOOSE_TYPE, m.subtitle)
    }

    @Test
    fun `happened is active`() {
        val m = tileModelFor(quick(EntryState.HAPPENED))
        assertTrue(m.active)
        assertEquals("🏋️ Workout", m.label)
        assertEquals(TileSubtitle.HAPPENED, m.subtitle)
    }

    @Test
    fun `unset and not happened are inactive`() {
        val unset = tileModelFor(quick(null, emoji = null))
        assertFalse(unset.active)
        assertEquals("Workout", unset.label)
        assertEquals(TileSubtitle.UNSET, unset.subtitle)
        val no = tileModelFor(quick(EntryState.NOT_HAPPENED))
        assertFalse(no.active)
        assertEquals(TileSubtitle.NOT_HAPPENED, no.subtitle)
    }

    @Test
    fun `click opens settings without a type and toggles with one`() {
        assertEquals(TileClickAction.OpenSettings, tileClickAction(null))
        assertEquals(TileClickAction.Toggle("t1"), tileClickAction(quick(null)))
    }
}
