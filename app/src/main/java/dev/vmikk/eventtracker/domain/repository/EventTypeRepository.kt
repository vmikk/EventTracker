package dev.vmikk.eventtracker.domain.repository

import dev.vmikk.eventtracker.domain.model.Category
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.EventTypeDraft
import dev.vmikk.eventtracker.domain.model.SaveEventTypeResult
import kotlinx.coroutines.flow.Flow

/** Event types and their categories. All flows re-emit on any relevant DB change. */
interface EventTypeRepository {
    /** Types ordered by `sortOrder` (then name). Archived types only when [includeArchived]. */
    fun observeEventTypes(includeArchived: Boolean = false): Flow<List<EventType>>

    fun observeEventType(id: String): Flow<EventType?>

    suspend fun getEventType(id: String): EventType?

    /**
     * Creates a type at the end of the order. Name is trimmed; uniqueness is checked case-insensitively
     * against non-archived types.
     */
    suspend fun create(draft: EventTypeDraft): SaveEventTypeResult

    /** Updates the editable fields of [id]; same name rules as [create] (excluding itself). */
    suspend fun update(id: String, draft: EventTypeDraft): SaveEventTypeResult

    /**
     * Archives/unarchives. Unarchiving fails with [SaveEventTypeResult.NameTaken] if an active type now has the same
     * name. Unarchived types go to the end of the order.
     */
    suspend fun setArchived(id: String, archived: Boolean): SaveEventTypeResult

    /** Persists a new order: `sortOrder` = index in [idsInOrder]. Ids not listed keep relative order after them. */
    suspend fun reorder(idsInOrder: List<String>)

    /** Number of day entries (any state) that [delete] would remove. */
    suspend fun countDayEntries(id: String): Int

    /** Deletes the type and (via FK cascade) all its day entries. */
    suspend fun delete(id: String)

    fun observeCategories(): Flow<List<Category>>

    /** Creates a category at the end, or returns the existing one with the same name (case-insensitive). */
    suspend fun createCategory(name: String): Category

    /** Deletes a category; its types become uncategorized. */
    suspend fun deleteCategory(id: String)
}
