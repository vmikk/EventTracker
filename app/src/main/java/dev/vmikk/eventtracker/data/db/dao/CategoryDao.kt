package dev.vmikk.eventtracker.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import dev.vmikk.eventtracker.data.db.entity.CategoryEntity
import kotlinx.coroutines.flow.Flow

/** Queries for `category`, ordered by `sort_order`. */
@Dao
interface CategoryDao {
    @Query("SELECT * FROM category ORDER BY sort_order, name")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM category ORDER BY sort_order, name")
    suspend fun getAll(): List<CategoryEntity>

    @Query("SELECT MAX(sort_order) FROM category")
    suspend fun maxSortOrder(): Int?

    @Insert
    suspend fun insert(entity: CategoryEntity)

    /** Event types referencing the category become uncategorized (FK `SET_NULL`). */
    @Query("DELETE FROM category WHERE id = :id")
    suspend fun delete(id: String)
}
