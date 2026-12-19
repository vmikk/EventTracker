package dev.vmikk.eventtracker.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import dev.vmikk.eventtracker.domain.model.EntryState

/** One row per (day, event type) that is not "unset". Absence of a row = unset. Values: [EntryValueEntity], [EntryChoiceEntity]. */
@Entity(
    tableName = "day_entry",
    primaryKeys = ["epoch_day", "event_type_id"],
    foreignKeys = [
        ForeignKey(
            entity = EventTypeEntity::class,
            parentColumns = ["id"],
            childColumns = ["event_type_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("epoch_day"), Index("event_type_id")],
)
data class DayEntryEntity(
    @ColumnInfo(name = "epoch_day") val epochDay: Long,
    @ColumnInfo(name = "event_type_id") val eventTypeId: String,
    val state: EntryState,
    @ColumnInfo(defaultValue = "1") val count: Int = 1,
    val note: String?,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)
