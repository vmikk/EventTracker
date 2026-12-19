package dev.vmikk.eventtracker.data.repo

import androidx.room.withTransaction
import dev.vmikk.eventtracker.data.db.AppDatabase
import dev.vmikk.eventtracker.data.db.dao.CategoryDao
import dev.vmikk.eventtracker.data.db.dao.DayEntryDao
import dev.vmikk.eventtracker.data.db.dao.EventTypeDao
import dev.vmikk.eventtracker.data.db.entity.CategoryEntity
import dev.vmikk.eventtracker.data.db.entity.EventTypeEntity
import dev.vmikk.eventtracker.data.db.mapper.toDomain
import dev.vmikk.eventtracker.domain.model.Category
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.EventTypeDraft
import dev.vmikk.eventtracker.domain.model.SaveEventTypeResult
import dev.vmikk.eventtracker.domain.repository.EventTypeRepository
import java.time.Clock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Room-backed [EventTypeRepository]. Name uniqueness is compared in Kotlin (SQLite `LOWER` is ASCII-only). */
@Singleton
class RoomEventTypeRepository @Inject constructor(
    private val db: AppDatabase,
    private val eventTypeDao: EventTypeDao,
    private val categoryDao: CategoryDao,
    private val dayEntryDao: DayEntryDao,
    private val clock: Clock,
) : EventTypeRepository {
    override fun observeEventTypes(includeArchived: Boolean): Flow<List<EventType>> =
        eventTypeDao.observeAll(includeArchived).map { list -> list.map { it.toDomain() } }

    override fun observeEventType(id: String): Flow<EventType?> = eventTypeDao.observeById(id).map { it?.toDomain() }

    override suspend fun getEventType(id: String): EventType? = eventTypeDao.getById(id)?.toDomain()

    private suspend fun nameTaken(name: String, exceptId: String?): Boolean {
        val key = name.trim().lowercase()
        return eventTypeDao.getActive().any { it.id != exceptId && it.name.trim().lowercase() == key }
    }

    override suspend fun create(draft: EventTypeDraft): SaveEventTypeResult = db.withTransaction {
        val name = draft.name.trim()
        when {
            name.isEmpty() -> SaveEventTypeResult.BlankName

            nameTaken(name, null) -> SaveEventTypeResult.NameTaken

            else -> {
                val now = clock.millis()
                val entity = EventTypeEntity(
                    id = UUID.randomUUID().toString(),
                    name = name,
                    emoji = draft.emoji?.takeIf { it.isNotBlank() },
                    color = draft.color,
                    categoryId = draft.categoryId,
                    valueKind = draft.valueKind,
                    valueUnit = draft.valueUnit?.takeIf { it.isNotBlank() },
                    sortOrder = (eventTypeDao.maxSortOrder() ?: -1) + 1,
                    archived = false,
                    createdAt = now,
                    updatedAt = now,
                )
                eventTypeDao.insert(entity)
                SaveEventTypeResult.Success(entity.toDomain())
            }
        }
    }

    override suspend fun update(id: String, draft: EventTypeDraft): SaveEventTypeResult = db.withTransaction {
        val existing = eventTypeDao.getById(id)
        val name = draft.name.trim()
        when {
            existing == null -> SaveEventTypeResult.NotFound

            name.isEmpty() -> SaveEventTypeResult.BlankName

            !existing.archived && nameTaken(name, id) -> SaveEventTypeResult.NameTaken

            else -> {
                val updated = existing.copy(
                    name = name,
                    emoji = draft.emoji?.takeIf { it.isNotBlank() },
                    color = draft.color,
                    categoryId = draft.categoryId,
                    valueKind = draft.valueKind,
                    valueUnit = draft.valueUnit?.takeIf { it.isNotBlank() },
                    updatedAt = clock.millis(),
                )
                eventTypeDao.update(updated)
                SaveEventTypeResult.Success(updated.toDomain())
            }
        }
    }

    override suspend fun setArchived(id: String, archived: Boolean): SaveEventTypeResult = db.withTransaction {
        val existing = eventTypeDao.getById(id)
        when {
            existing == null -> SaveEventTypeResult.NotFound

            !archived && nameTaken(existing.name, id) -> SaveEventTypeResult.NameTaken

            else -> {
                val sortOrder = if (archived) existing.sortOrder else (eventTypeDao.maxSortOrder() ?: -1) + 1
                val updated = existing.copy(archived = archived, sortOrder = sortOrder, updatedAt = clock.millis())
                eventTypeDao.update(updated)
                SaveEventTypeResult.Success(updated.toDomain())
            }
        }
    }

    override suspend fun reorder(idsInOrder: List<String>) {
        db.withTransaction {
            val all = eventTypeDao.getAll()
            val byId = all.associateBy { it.id }
            val listed = idsInOrder.distinct().filter { it in byId }
            val listedSet = listed.toSet()
            val ordered = listed + all.filter { it.id !in listedSet }.map { it.id }
            ordered.forEachIndexed { index, id ->
                if (byId.getValue(id).sortOrder != index) eventTypeDao.setSortOrder(id, index)
            }
        }
    }

    override suspend fun countDayEntries(id: String): Int = dayEntryDao.countForType(id)

    override suspend fun delete(id: String) = eventTypeDao.delete(id)

    override fun observeCategories(): Flow<List<Category>> =
        categoryDao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun createCategory(name: String): Category = db.withTransaction {
        val trimmed = name.trim()
        val key = trimmed.lowercase()
        val existing = categoryDao.getAll().firstOrNull { it.name.trim().lowercase() == key }
        if (existing != null) {
            existing.toDomain()
        } else {
            val entity = CategoryEntity(
                id = UUID.randomUUID().toString(),
                name = trimmed,
                sortOrder = (categoryDao.maxSortOrder() ?: -1) + 1,
            )
            categoryDao.insert(entity)
            entity.toDomain()
        }
    }

    override suspend fun deleteCategory(id: String) = categoryDao.delete(id)
}
