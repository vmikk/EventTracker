package dev.vmikk.eventtracker.domain.repository

import dev.vmikk.eventtracker.domain.model.Category
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.EventTypeDraft
import dev.vmikk.eventtracker.domain.model.SaveEventTypeResult
import kotlinx.coroutines.flow.Flow

/** Event types and their categories. All flows re-emit on any relevant DB change. */
interface EventTypeRepository {
    /**
     * Types ordered by `sortOrder` (then name), each with its [EventType.properties] (incl. archived properties and
     * options, ordered). Archived types only when [includeArchived]. Re-emits on any type/property/option change.
     */
    fun observeEventTypes(includeArchived: Boolean = false): Flow<List<EventType>>

    fun observeEventType(id: String): Flow<EventType?>

    suspend fun getEventType(id: String): EventType?

    /**
     * Creates a type at the end of the order, with its properties. Name is trimmed; uniqueness is checked
     * case-insensitively against non-archived types. Properties are validated per docs/data-model.md (names/labels
     * trimmed); the first invalid one yields [SaveEventTypeResult.InvalidProperty] and nothing is written.
     */
    suspend fun create(draft: EventTypeDraft): SaveEventTypeResult

    /**
     * Updates the editable fields of [id] and syncs its properties/options to [EventTypeDraft.properties] in one
     * transaction (see [dev.vmikk.eventtracker.domain.model.PropertyDraft] for list semantics: unlisted → deleted
     * with their values). Same name rules as [create] (excluding itself). Unknown property/option ids in the draft
     * are treated as new.
     */
    suspend fun update(id: String, draft: EventTypeDraft): SaveEventTypeResult

    /**
     * Archives/unarchives. Unarchiving fails with [SaveEventTypeResult.NameTaken] if an active type now has the same
     * name. Unarchived types go to the end of the order.
     */
    suspend fun setArchived(id: String, archived: Boolean): SaveEventTypeResult

    /** Persists a new order: `sortOrder` = index in [idsInOrder]. Ids not listed keep relative order after them. */
    suspend fun reorder(idsInOrder: List<String>)

    /** Number of recorded values of a property (entries with a value or ≥ 1 selected option). */
    suspend fun countPropertyValues(propertyId: String): Int

    /** Number of day entries where the option is selected. */
    suspend fun countOptionUses(optionId: String): Int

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
