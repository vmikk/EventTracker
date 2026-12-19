package dev.vmikk.eventtracker.data.repo

import androidx.room.withTransaction
import dev.vmikk.eventtracker.data.db.AppDatabase
import dev.vmikk.eventtracker.data.db.dao.CustomEntryDao
import dev.vmikk.eventtracker.data.db.dao.DayEntryDao
import dev.vmikk.eventtracker.data.db.dao.EventTypeDao
import dev.vmikk.eventtracker.data.db.entity.CustomEntryEntity
import dev.vmikk.eventtracker.data.db.entity.DayEntryEntity
import dev.vmikk.eventtracker.data.db.entity.EventTypeEntity
import dev.vmikk.eventtracker.data.db.mapper.toDomain
import dev.vmikk.eventtracker.data.db.mapper.toEntity
import dev.vmikk.eventtracker.domain.model.AddCustomEntryResult
import dev.vmikk.eventtracker.domain.model.ConvertCustomEntryResult
import dev.vmikk.eventtracker.domain.model.CustomEntry
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventTypePalette
import dev.vmikk.eventtracker.domain.model.ValueKind
import dev.vmikk.eventtracker.domain.model.normalizeCustomText
import dev.vmikk.eventtracker.domain.repository.CustomEntryRepository
import java.time.Clock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Room-backed [CustomEntryRepository]. `text_norm` is always [normalizeCustomText] of the text. */
@Singleton
class RoomCustomEntryRepository @Inject constructor(
    private val db: AppDatabase,
    private val customEntryDao: CustomEntryDao,
    private val eventTypeDao: EventTypeDao,
    private val dayEntryDao: DayEntryDao,
    private val clock: Clock,
) : CustomEntryRepository {
    override fun observeRange(fromEpochDay: Long, toEpochDay: Long): Flow<List<CustomEntry>> =
        customEntryDao.observeRange(fromEpochDay, toEpochDay).map { list -> list.map { it.toDomain() } }

    override fun observeDay(epochDay: Long): Flow<List<CustomEntry>> = observeRange(epochDay, epochDay)

    override suspend fun add(epochDay: Long, text: String, note: String?): AddCustomEntryResult = db.withTransaction {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return@withTransaction AddCustomEntryResult.Blank
        val norm = normalizeCustomText(trimmed)
        val duplicate = customEntryDao.findByDayAndNorm(epochDay, norm)
        if (duplicate != null) return@withTransaction AddCustomEntryResult.Duplicate(duplicate.toDomain())
        val entity = CustomEntryEntity(
            id = UUID.randomUUID().toString(),
            epochDay = epochDay,
            text = trimmed,
            textNorm = norm,
            note = note?.takeIf { it.isNotBlank() },
            createdAt = clock.millis(),
        )
        customEntryDao.insert(entity)
        AddCustomEntryResult.Added(entity.toDomain())
    }

    override suspend fun delete(id: String): CustomEntry? = db.withTransaction {
        val entity = customEntryDao.getById(id)
        if (entity != null) customEntryDao.delete(id)
        entity?.toDomain()
    }

    override suspend fun restore(entry: CustomEntry) {
        db.withTransaction {
            val duplicate = customEntryDao.findByDayAndNorm(entry.epochDay, normalizeCustomText(entry.text))
            if (duplicate == null) customEntryDao.insert(entry.toEntity())
        }
    }

    override suspend fun updateNote(id: String, note: String?) =
        customEntryDao.updateNote(id, note?.takeIf { it.isNotBlank() })

    override suspend fun suggestions(query: String, limit: Int): List<String> {
        val q = normalizeCustomText(query)
        return customEntryDao.suggestionRows()
            .filter { q.isEmpty() || it.textNorm.contains(q) }
            .sortedWith(
                compareBy({ if (it.textNorm.startsWith(q)) 0 else 1 }, { -it.total }, { it.textNorm }),
            )
            .take(limit)
            .map { it.latestText }
    }

    override suspend fun convertToEventType(id: String): ConvertCustomEntryResult = db.withTransaction {
        val entry = customEntryDao.getById(id) ?: return@withTransaction ConvertCustomEntryResult.NotFound
        val norm = entry.textNorm
        val all = eventTypeDao.getAll()
        val type = all.firstOrNull { !it.archived && it.name.trim().lowercase() == norm } ?: run {
            val now = clock.millis()
            val created = EventTypeEntity(
                id = UUID.randomUUID().toString(),
                name = entry.text.trim(),
                emoji = null,
                color = EventTypePalette.colorFor(all.size),
                categoryId = null,
                valueKind = ValueKind.NONE,
                valueUnit = null,
                sortOrder = (eventTypeDao.maxSortOrder() ?: -1) + 1,
                archived = false,
                createdAt = now,
                updatedAt = now,
            )
            eventTypeDao.insert(created)
            created
        }
        val matching = customEntryDao.getByNorm(norm)
        val now = clock.millis()
        matching.forEach { custom ->
            if (dayEntryDao.get(custom.epochDay, type.id) == null) {
                dayEntryDao.upsert(
                    DayEntryEntity(
                        epochDay = custom.epochDay,
                        eventTypeId = type.id,
                        state = EntryState.HAPPENED,
                        count = 1,
                        value = null,
                        note = custom.note,
                        updatedAt = now,
                    ),
                )
            }
        }
        customEntryDao.deleteByNorm(norm)
        ConvertCustomEntryResult.Converted(type.toDomain(), matching.size)
    }
}
