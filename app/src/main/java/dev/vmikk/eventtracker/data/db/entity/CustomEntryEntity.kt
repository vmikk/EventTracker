package dev.vmikk.eventtracker.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * @property textNorm [dev.vmikk.eventtracker.domain.model.normalizeCustomText] of [text]; maintained by the repository.
 */
@Entity(
    tableName = "custom_entry",
    indices = [Index("epoch_day"), Index("text_norm")],
)
data class CustomEntryEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "epoch_day") val epochDay: Long,
    val text: String,
    @ColumnInfo(name = "text_norm") val textNorm: String,
    val note: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)
