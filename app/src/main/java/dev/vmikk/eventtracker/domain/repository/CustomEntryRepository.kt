package dev.vmikk.eventtracker.domain.repository

import dev.vmikk.eventtracker.domain.model.AddCustomEntryResult
import dev.vmikk.eventtracker.domain.model.ConvertCustomEntryResult
import dev.vmikk.eventtracker.domain.model.CustomEntry
import kotlinx.coroutines.flow.Flow

/** Free-text one-off entries. Ranges are inclusive epoch days. Lists are ordered by `createdAt`. */
interface CustomEntryRepository {
    fun observeRange(fromEpochDay: Long, toEpochDay: Long): Flow<List<CustomEntry>>

    fun observeDay(epochDay: Long): Flow<List<CustomEntry>>

    /** Adds trimmed [text]. Rejects blank text and same-day duplicates (by normalized text). */
    suspend fun add(epochDay: Long, text: String, note: String? = null): AddCustomEntryResult

    /** Deletes and returns the entry (for undo), or null if it did not exist. */
    suspend fun delete(id: String): CustomEntry?

    /** Re-inserts a previously deleted entry with its original id/createdAt (undo). No-op if a duplicate now exists. */
    suspend fun restore(entry: CustomEntry)

    suspend fun updateNote(id: String, note: String?)

    /**
     * Past custom texts whose normalized form starts with (or, ranked lower, contains) the normalized [query],
     * most frequent first, one per normalized text (most recent original spelling). Empty query → most frequent.
     */
    suspend fun suggestions(query: String, limit: Int = 5): List<String>

    /**
     * Turns the entry's text into an event type: reuses an active type with the same name or creates one (no emoji,
     * next unused palette color). Then, in one transaction, every custom entry with the same normalized text (on any day)
     * becomes a HAPPENED day entry of that type (keeping notes; existing day entries win) and is deleted.
     */
    suspend fun convertToEventType(id: String): ConvertCustomEntryResult
}
