package dev.vmikk.eventtracker.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import dev.vmikk.eventtracker.data.db.entity.DayEntryEntity
import kotlinx.coroutines.flow.Flow

/** Per-type count of HAPPENED entries. */
data class HappenedCountRow(val eventTypeId: String, val total: Int)

/** Queries for `day_entry`. */
@Dao
interface DayEntryDao {
    @Query("SELECT * FROM day_entry WHERE epoch_day BETWEEN :from AND :to ORDER BY epoch_day, event_type_id")
    fun observeRange(from: Long, to: Long): Flow<List<DayEntryEntity>>

    @Query("SELECT * FROM day_entry WHERE epoch_day BETWEEN :from AND :to ORDER BY epoch_day, event_type_id")
    suspend fun getRange(from: Long, to: Long): List<DayEntryEntity>

    @Query("SELECT * FROM day_entry WHERE epoch_day = :epochDay AND event_type_id = :eventTypeId")
    suspend fun get(epochDay: Long, eventTypeId: String): DayEntryEntity?

    @Upsert
    suspend fun upsert(entity: DayEntryEntity)

    @Query("DELETE FROM day_entry WHERE epoch_day = :epochDay AND event_type_id = :eventTypeId")
    suspend fun delete(epochDay: Long, eventTypeId: String)

    @Query("SELECT COUNT(*) FROM day_entry WHERE event_type_id = :eventTypeId")
    suspend fun countForType(eventTypeId: String): Int

    @Query(
        "SELECT event_type_id AS eventTypeId, COUNT(*) AS total FROM day_entry " +
            "WHERE state = 'HAPPENED' GROUP BY event_type_id",
    )
    fun observeHappenedCounts(): Flow<List<HappenedCountRow>>
}
