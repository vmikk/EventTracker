package dev.vmikk.eventtracker.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import dev.vmikk.eventtracker.data.db.entity.EventTypeEntity
import kotlinx.coroutines.flow.Flow

/** Queries for `event_type`. Ordering is `sort_order, name`. */
@Dao
interface EventTypeDao {
    @Query("SELECT * FROM event_type WHERE (:includeArchived OR archived = 0) ORDER BY sort_order, name")
    fun observeAll(includeArchived: Boolean): Flow<List<EventTypeEntity>>

    @Query("SELECT * FROM event_type WHERE (:includeArchived OR archived = 0) ORDER BY sort_order, name")
    suspend fun getAllFiltered(includeArchived: Boolean): List<EventTypeEntity>

    @Query("SELECT * FROM event_type WHERE id = :id")
    fun observeById(id: String): Flow<EventTypeEntity?>

    @Query("SELECT * FROM event_type WHERE id = :id")
    suspend fun getById(id: String): EventTypeEntity?

    @Query("SELECT * FROM event_type ORDER BY sort_order, name")
    suspend fun getAll(): List<EventTypeEntity>

    @Query("SELECT * FROM event_type WHERE archived = 0")
    suspend fun getActive(): List<EventTypeEntity>

    @Query("SELECT MAX(sort_order) FROM event_type")
    suspend fun maxSortOrder(): Int?

    @Insert
    suspend fun insert(entity: EventTypeEntity)

    @Update
    suspend fun update(entity: EventTypeEntity)

    @Query("UPDATE event_type SET sort_order = :sortOrder WHERE id = :id")
    suspend fun setSortOrder(id: String, sortOrder: Int)

    @Query("DELETE FROM event_type WHERE id = :id")
    suspend fun delete(id: String)
}
