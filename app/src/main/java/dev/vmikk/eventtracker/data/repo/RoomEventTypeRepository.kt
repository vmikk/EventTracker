package dev.vmikk.eventtracker.data.repo

import dev.vmikk.eventtracker.data.db.AppDatabase
import dev.vmikk.eventtracker.domain.model.Category
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.EventTypeDraft
import dev.vmikk.eventtracker.domain.model.SaveEventTypeResult
import dev.vmikk.eventtracker.domain.repository.EventTypeRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

/** SKELETON (T1.1) — implementation is T1.2. Room-backed [EventTypeRepository]. */
@Singleton
class RoomEventTypeRepository @Inject constructor(
    private val db: AppDatabase,
) : EventTypeRepository {
    override fun observeEventTypes(includeArchived: Boolean): Flow<List<EventType>> = TODO("T1.2")

    override fun observeEventType(id: String): Flow<EventType?> = TODO("T1.2")

    override suspend fun getEventType(id: String): EventType? = TODO("T1.2")

    override suspend fun create(draft: EventTypeDraft): SaveEventTypeResult = TODO("T1.2")

    override suspend fun update(id: String, draft: EventTypeDraft): SaveEventTypeResult = TODO("T1.2")

    override suspend fun setArchived(id: String, archived: Boolean): SaveEventTypeResult = TODO("T1.2")

    override suspend fun reorder(idsInOrder: List<String>) = TODO("T1.2")

    override suspend fun countDayEntries(id: String): Int = TODO("T1.2")

    override suspend fun delete(id: String) = TODO("T1.2")

    override fun observeCategories(): Flow<List<Category>> = TODO("T1.2")

    override suspend fun createCategory(name: String): Category = TODO("T1.2")

    override suspend fun deleteCategory(id: String) = TODO("T1.2")
}
