package dev.vmikk.eventtracker.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EntryStateTest {
    @Test
    fun `tap cycle is unset - happened - not happened - unset`() {
        val unset: EntryState? = null
        assertEquals(EntryState.HAPPENED, unset.next())
        assertEquals(EntryState.NOT_HAPPENED, EntryState.HAPPENED.next())
        assertNull(EntryState.NOT_HAPPENED.next())
    }

    @Test
    fun `custom text normalization trims and lowercases`() {
        assertEquals("dentist", normalizeCustomText("  Dentist "))
    }
}
