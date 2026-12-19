package dev.vmikk.eventtracker.data.repo

import dev.vmikk.eventtracker.data.db.AppDatabase
import dev.vmikk.eventtracker.domain.model.DayEntry
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.repository.DayEntryRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

/** SKELETON (T1.1) — implementation is T1.2. Room-backed [DayEntryRepository]. */
@Singleton
class RoomDayEntryRepository @Inject constructor(
    private val db: AppDatabase,
) : DayEntryRepository {
    override fun observeRange(fromEpochDay: Long, toEpochDay: Long): Flow<List<DayEntry>> = TODO("T1.2")

    override fun observeDay(epochDay: Long): Flow<List<DayEntry>> = TODO("T1.2")

    override suspend fun setState(epochDay: Long, eventTypeId: String, state: EntryState?) = TODO("T1.2")

    override suspend fun upsertDetails(
        epochDay: Long,
        eventTypeId: String,
        state: EntryState,
        count: Int,
        value: Double?,
        note: String?,
    ) = TODO("T1.2")

    override fun observeHappenedCounts(): Flow<Map<String, Int>> = TODO("T1.2")
}
