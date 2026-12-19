package dev.vmikk.eventtracker.data.repo

import androidx.room.withTransaction
import dev.vmikk.eventtracker.data.db.AppDatabase
import dev.vmikk.eventtracker.data.db.dao.DayEntryDao
import dev.vmikk.eventtracker.data.db.entity.DayEntryEntity
import dev.vmikk.eventtracker.data.db.mapper.toDomain
import dev.vmikk.eventtracker.domain.model.DayEntry
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.repository.DayEntryRepository
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Room-backed [DayEntryRepository]. */
@Singleton
class RoomDayEntryRepository @Inject constructor(
    private val db: AppDatabase,
    private val dayEntryDao: DayEntryDao,
    private val clock: Clock,
) : DayEntryRepository {
    override fun observeRange(fromEpochDay: Long, toEpochDay: Long): Flow<List<DayEntry>> =
        dayEntryDao.observeRange(fromEpochDay, toEpochDay).map { list -> list.map { it.toDomain() } }

    override fun observeDay(epochDay: Long): Flow<List<DayEntry>> = observeRange(epochDay, epochDay)

    override suspend fun setState(epochDay: Long, eventTypeId: String, state: EntryState?) {
        db.withTransaction {
            val existing = dayEntryDao.get(epochDay, eventTypeId)
            val now = clock.millis()
            when {
                state == null -> dayEntryDao.delete(epochDay, eventTypeId)

                existing == null -> dayEntryDao.upsert(
                    DayEntryEntity(epochDay, eventTypeId, state, count = 1, value = null, note = null, updatedAt = now),
                )

                state == EntryState.NOT_HAPPENED ->
                    dayEntryDao.upsert(existing.copy(state = state, count = 1, value = null, updatedAt = now))

                else -> dayEntryDao.upsert(existing.copy(state = state, updatedAt = now))
            }
        }
    }

    override suspend fun upsertDetails(
        epochDay: Long,
        eventTypeId: String,
        state: EntryState,
        count: Int,
        value: Double?,
        note: String?,
    ) {
        dayEntryDao.upsert(
            DayEntryEntity(
                epochDay = epochDay,
                eventTypeId = eventTypeId,
                state = state,
                count = count.coerceAtLeast(1),
                value = value,
                note = note?.takeIf { it.isNotBlank() },
                updatedAt = clock.millis(),
            ),
        )
    }

    override fun observeHappenedCounts(): Flow<Map<String, Int>> =
        dayEntryDao.observeHappenedCounts().map { rows -> rows.associate { it.eventTypeId to it.total } }
}
