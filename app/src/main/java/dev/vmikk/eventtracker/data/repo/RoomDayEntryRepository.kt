package dev.vmikk.eventtracker.data.repo

import androidx.room.withTransaction
import dev.vmikk.eventtracker.data.db.AppDatabase
import dev.vmikk.eventtracker.data.db.dao.DayEntryDao
import dev.vmikk.eventtracker.data.db.dao.EntryValueDao
import dev.vmikk.eventtracker.data.db.dao.PropertyDao
import dev.vmikk.eventtracker.data.db.entity.DayEntryEntity
import dev.vmikk.eventtracker.data.db.entity.EntryChoiceEntity
import dev.vmikk.eventtracker.data.db.entity.EntryValueEntity
import dev.vmikk.eventtracker.data.db.mapper.assembleProperties
import dev.vmikk.eventtracker.data.db.mapper.assembleValues
import dev.vmikk.eventtracker.data.db.mapper.toDomain
import dev.vmikk.eventtracker.data.db.mapper.toRows
import dev.vmikk.eventtracker.domain.model.DayEntry
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.PropertyValue
import dev.vmikk.eventtracker.domain.model.sanitizeValues
import dev.vmikk.eventtracker.domain.repository.DayEntryRepository
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Room-backed [DayEntryRepository]. Entries and their values are read in one transaction per invalidation of
 * `day_entry` / `entry_value` / `entry_choice`, so observers never see an entry without its values.
 */
@Singleton
class RoomDayEntryRepository @Inject constructor(
    private val db: AppDatabase,
    private val dayEntryDao: DayEntryDao,
    private val entryValueDao: EntryValueDao,
    private val propertyDao: PropertyDao,
    private val clock: Clock,
) : DayEntryRepository {
    override fun observeRange(fromEpochDay: Long, toEpochDay: Long): Flow<List<DayEntry>> =
        db.invalidationTracker.createFlow(*TABLES)
            .map { db.withTransaction { loadRange(fromEpochDay, toEpochDay) } }
            .distinctUntilChanged()

    override fun observeDay(epochDay: Long): Flow<List<DayEntry>> = observeRange(epochDay, epochDay)

    private suspend fun loadRange(from: Long, to: Long): List<DayEntry> {
        val entries = dayEntryDao.getRange(from, to)
        if (entries.isEmpty()) return emptyList()
        val values = assembleValues(entryValueDao.getValueRows(from, to), entryValueDao.getChoices(from, to))
        return entries.map { it.toDomain(values[it.epochDay to it.eventTypeId].orEmpty()) }
    }

    override suspend fun setState(epochDay: Long, eventTypeId: String, state: EntryState?) {
        db.withTransaction {
            val existing = dayEntryDao.get(epochDay, eventTypeId)
            val now = clock.millis()
            when {
                // Values go with the row (FK cascade).
                state == null -> dayEntryDao.delete(epochDay, eventTypeId)

                existing == null -> dayEntryDao.upsert(
                    DayEntryEntity(epochDay, eventTypeId, state, count = 1, note = null, updatedAt = now),
                )

                state == EntryState.NOT_HAPPENED -> {
                    dayEntryDao.upsert(existing.copy(state = state, count = 1, updatedAt = now))
                    clearValues(epochDay, eventTypeId)
                }

                else -> dayEntryDao.upsert(existing.copy(state = state, updatedAt = now))
            }
        }
    }

    override suspend fun upsertDetails(
        epochDay: Long,
        eventTypeId: String,
        state: EntryState,
        count: Int,
        values: Map<String, PropertyValue>,
        note: String?,
    ) {
        db.withTransaction {
            val happened = state == EntryState.HAPPENED
            dayEntryDao.upsert(
                DayEntryEntity(
                    epochDay = epochDay,
                    eventTypeId = eventTypeId,
                    state = state,
                    count = if (happened) count.coerceAtLeast(1) else 1,
                    note = note?.takeIf { it.isNotBlank() },
                    updatedAt = clock.millis(),
                ),
            )
            clearValues(epochDay, eventTypeId)
            if (happened && values.isNotEmpty()) {
                val properties = assembleProperties(
                    propertyDao.getForType(eventTypeId),
                    propertyDao.getOptionsForType(eventTypeId),
                )[eventTypeId].orEmpty()
                val scalars = mutableListOf<EntryValueEntity>()
                val choices = mutableListOf<EntryChoiceEntity>()
                sanitizeValues(properties, values).forEach { (propertyId, value) ->
                    val (scalar, selected) = value.toRows(epochDay, eventTypeId, propertyId)
                    scalar?.let(scalars::add)
                    choices += selected
                }
                if (scalars.isNotEmpty()) entryValueDao.insertValues(scalars)
                if (choices.isNotEmpty()) entryValueDao.insertChoices(choices)
            }
        }
    }

    private suspend fun clearValues(epochDay: Long, eventTypeId: String) {
        entryValueDao.deleteValues(epochDay, eventTypeId)
        entryValueDao.deleteChoices(epochDay, eventTypeId)
    }

    override fun observeHappenedCounts(): Flow<Map<String, Int>> =
        dayEntryDao.observeHappenedCounts().map { rows -> rows.associate { it.eventTypeId to it.total } }

    private companion object {
        val TABLES = arrayOf("day_entry", "entry_value", "entry_choice", "event_property")
    }
}
