package dev.vmikk.eventtracker.data.repo

import androidx.room.withTransaction
import dev.vmikk.eventtracker.data.db.AppDatabase
import dev.vmikk.eventtracker.data.db.dao.CategoryDao
import dev.vmikk.eventtracker.data.db.dao.DayEntryDao
import dev.vmikk.eventtracker.data.db.dao.EventTypeDao
import dev.vmikk.eventtracker.data.db.dao.PropertyDao
import dev.vmikk.eventtracker.data.db.entity.CategoryEntity
import dev.vmikk.eventtracker.data.db.entity.EventPropertyEntity
import dev.vmikk.eventtracker.data.db.entity.EventTypeEntity
import dev.vmikk.eventtracker.data.db.entity.PropertyOptionEntity
import dev.vmikk.eventtracker.data.db.mapper.assembleProperties
import dev.vmikk.eventtracker.data.db.mapper.toDomain
import dev.vmikk.eventtracker.domain.model.Category
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.EventTypeDraft
import dev.vmikk.eventtracker.domain.model.OptionDraft
import dev.vmikk.eventtracker.domain.model.PropertyDraft
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.domain.model.SaveEventTypeResult
import dev.vmikk.eventtracker.domain.model.validatePropertyDrafts
import dev.vmikk.eventtracker.domain.repository.EventTypeRepository
import java.time.Clock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Room-backed [EventTypeRepository]. Name uniqueness is compared in Kotlin (SQLite `LOWER` is ASCII-only).
 * Types are observed together with their properties/options: one consistent read per invalidation.
 */
@Singleton
class RoomEventTypeRepository @Inject constructor(
    private val db: AppDatabase,
    private val eventTypeDao: EventTypeDao,
    private val categoryDao: CategoryDao,
    private val dayEntryDao: DayEntryDao,
    private val propertyDao: PropertyDao,
    private val clock: Clock,
) : EventTypeRepository {
    override fun observeEventTypes(includeArchived: Boolean): Flow<List<EventType>> =
        db.invalidationTracker.createFlow(*TABLES)
            .map { db.withTransaction { loadTypes(includeArchived) } }
            .distinctUntilChanged()

    override fun observeEventType(id: String): Flow<EventType?> = db.invalidationTracker.createFlow(*TABLES)
        .map { db.withTransaction { getEventType(id) } }
        .distinctUntilChanged()

    override suspend fun getEventType(id: String): EventType? = db.withTransaction {
        eventTypeDao.getById(id)?.let { entity ->
            val properties = assembleProperties(propertyDao.getForType(id), propertyDao.getOptionsForType(id))
            entity.toDomain(properties[id].orEmpty())
        }
    }

    private suspend fun loadTypes(includeArchived: Boolean): List<EventType> {
        val types = eventTypeDao.getAllFiltered(includeArchived)
        val properties = assembleProperties(propertyDao.getAllProperties(), propertyDao.getAllOptions())
        return types.map { it.toDomain(properties[it.id].orEmpty()) }
    }

    private suspend fun nameTaken(name: String, exceptId: String?): Boolean {
        val key = name.trim().lowercase()
        return eventTypeDao.getActive().any { it.id != exceptId && it.name.trim().lowercase() == key }
    }

    override suspend fun create(draft: EventTypeDraft): SaveEventTypeResult = db.withTransaction {
        val name = draft.name.trim()
        val invalidProperty = validatePropertyDrafts(draft.properties)
        when {
            name.isEmpty() -> SaveEventTypeResult.BlankName

            nameTaken(name, null) -> SaveEventTypeResult.NameTaken

            invalidProperty != null -> invalidProperty

            else -> {
                val now = clock.millis()
                val entity = EventTypeEntity(
                    id = UUID.randomUUID().toString(),
                    name = name,
                    emoji = draft.emoji?.takeIf { it.isNotBlank() },
                    color = draft.color,
                    categoryId = draft.categoryId,
                    sortOrder = (eventTypeDao.maxSortOrder() ?: -1) + 1,
                    archived = false,
                    createdAt = now,
                    updatedAt = now,
                )
                eventTypeDao.insert(entity)
                syncProperties(entity.id, draft.properties, now)
                SaveEventTypeResult.Success(checkNotNull(getEventType(entity.id)))
            }
        }
    }

    override suspend fun update(id: String, draft: EventTypeDraft): SaveEventTypeResult = db.withTransaction {
        val existing = eventTypeDao.getById(id)
        val name = draft.name.trim()
        val storedKinds = propertyDao.getForType(id).associate { it.id to it.kind }
        val invalidProperty = validatePropertyDrafts(draft.properties, storedKinds)
        when {
            existing == null -> SaveEventTypeResult.NotFound

            name.isEmpty() -> SaveEventTypeResult.BlankName

            !existing.archived && nameTaken(name, id) -> SaveEventTypeResult.NameTaken

            invalidProperty != null -> invalidProperty

            else -> {
                val now = clock.millis()
                val updated = existing.copy(
                    name = name,
                    emoji = draft.emoji?.takeIf { it.isNotBlank() },
                    color = draft.color,
                    categoryId = draft.categoryId,
                    updatedAt = now,
                )
                eventTypeDao.update(updated)
                syncProperties(id, draft.properties, now)
                SaveEventTypeResult.Success(checkNotNull(getEventType(id)))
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
                SaveEventTypeResult.Success(checkNotNull(getEventType(id)))
            }
        }
    }

    /** Makes the stored properties of [typeId] equal to [drafts] (already validated). Call inside a transaction. */
    private suspend fun syncProperties(typeId: String, drafts: List<PropertyDraft>, now: Long) {
        val stored = propertyDao.getForType(typeId).associateBy { it.id }
        val keptIds = drafts.mapNotNull { it.id }.filter { it in stored }.toSet()
        stored.keys.filterNot { it in keptIds }.forEach { propertyDao.deleteProperty(it) }
        val storedOptions = propertyDao.getOptionsForType(typeId).groupBy { it.propertyId }
        drafts.forEachIndexed { index, draft ->
            val current = draft.id?.let { stored[it] }
            val unit = draft.unit?.trim()?.takeIf { it.isNotEmpty() && draft.kind == PropertyKind.NUMBER }
            val propertyId = if (current != null) {
                propertyDao.updateProperty(
                    current.copy(
                        name = draft.name.trim(),
                        unit = unit,
                        sortOrder = index,
                        archived = draft.archived,
                        updatedAt = now,
                    ),
                )
                current.id
            } else {
                val newId = UUID.randomUUID().toString()
                propertyDao.insertProperty(
                    EventPropertyEntity(
                        id = newId,
                        eventTypeId = typeId,
                        name = draft.name.trim(),
                        kind = draft.kind,
                        unit = unit,
                        sortOrder = index,
                        archived = draft.archived,
                        config = null,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
                newId
            }
            val options = if (draft.kind.isChoice) draft.options else emptyList()
            syncOptions(propertyId, options, storedOptions[propertyId].orEmpty())
        }
    }

    private suspend fun syncOptions(propertyId: String, drafts: List<OptionDraft>, stored: List<PropertyOptionEntity>) {
        val byId = stored.associateBy { it.id }
        val keptIds = drafts.mapNotNull { it.id }.filter { it in byId }.toSet()
        stored.filterNot { it.id in keptIds }.forEach { propertyDao.deleteOption(it.id) }
        drafts.forEachIndexed { index, draft ->
            val current = draft.id?.let { byId[it] }
            if (current != null) {
                propertyDao.updateOption(
                    current.copy(label = draft.label.trim(), sortOrder = index, archived = draft.archived),
                )
            } else {
                propertyDao.insertOption(
                    PropertyOptionEntity(
                        id = UUID.randomUUID().toString(),
                        propertyId = propertyId,
                        label = draft.label.trim(),
                        sortOrder = index,
                        archived = draft.archived,
                    ),
                )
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

    override suspend fun countPropertyValues(propertyId: String): Int = propertyDao.countPropertyValues(propertyId)

    override suspend fun countOptionUses(optionId: String): Int = propertyDao.countOptionUses(optionId)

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

    private companion object {
        val TABLES = arrayOf("event_type", "event_property", "property_option")
    }
}
