package dev.vmikk.eventtracker.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import dev.vmikk.eventtracker.data.db.entity.CustomEntryEntity
import kotlinx.coroutines.flow.Flow

/** One normalized custom text with its usage count and most recent original spelling. */
data class SuggestionRow(val textNorm: String, val total: Int, val latestText: String)

/** Queries for `custom_entry`, ordered by `created_at`. */
@Dao
interface CustomEntryDao {
    @Query("SELECT * FROM custom_entry WHERE epoch_day BETWEEN :from AND :to ORDER BY created_at, id")
    fun observeRange(from: Long, to: Long): Flow<List<CustomEntryEntity>>

    @Query("SELECT * FROM custom_entry WHERE id = :id")
    suspend fun getById(id: String): CustomEntryEntity?

    @Query("SELECT * FROM custom_entry WHERE epoch_day = :epochDay AND text_norm = :textNorm LIMIT 1")
    suspend fun findByDayAndNorm(epochDay: Long, textNorm: String): CustomEntryEntity?

    @Query("SELECT * FROM custom_entry WHERE text_norm = :textNorm ORDER BY created_at, id")
    suspend fun getByNorm(textNorm: String): List<CustomEntryEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: CustomEntryEntity)

    @Query("UPDATE custom_entry SET note = :note WHERE id = :id")
    suspend fun updateNote(id: String, note: String?)

    @Query("DELETE FROM custom_entry WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM custom_entry WHERE text_norm = :textNorm")
    suspend fun deleteByNorm(textNorm: String)

    @Query(
        "SELECT c.text_norm AS textNorm, COUNT(*) AS total, " +
            "(SELECT t.text FROM custom_entry t WHERE t.text_norm = c.text_norm " +
            "ORDER BY t.created_at DESC, t.id DESC LIMIT 1) AS latestText " +
            "FROM custom_entry c GROUP BY c.text_norm",
    )
    suspend fun suggestionRows(): List<SuggestionRow>
}
