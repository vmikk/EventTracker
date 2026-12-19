package dev.vmikk.eventtracker.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.vmikk.eventtracker.domain.model.ValueKind

/**
 * Name uniqueness (case-insensitive, among non-archived types) is enforced by the repository:
 * Room cannot declare partial/expression indexes.
 */
@Entity(
    tableName = "event_type",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("category_id")],
)
data class EventTypeEntity(
    @PrimaryKey val id: String,
    val name: String,
    val emoji: String?,
    val color: Int,
    @ColumnInfo(name = "category_id") val categoryId: String?,
    @ColumnInfo(name = "value_kind") val valueKind: ValueKind,
    @ColumnInfo(name = "value_unit") val valueUnit: String?,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    val archived: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)
