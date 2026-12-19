package dev.vmikk.eventtracker.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.vmikk.eventtracker.domain.model.PropertyKind

/**
 * A named, typed field of an event type (schema v2). See docs/data-model.md.
 * [config] is a reserved JSON object for kind-specific settings; preserve unknown keys.
 */
@Entity(
    tableName = "event_property",
    foreignKeys = [
        ForeignKey(
            entity = EventTypeEntity::class,
            parentColumns = ["id"],
            childColumns = ["event_type_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("event_type_id")],
)
data class EventPropertyEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "event_type_id") val eventTypeId: String,
    val name: String,
    val kind: PropertyKind,
    val unit: String?,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    val archived: Boolean,
    val config: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/** One option of a SINGLE_CHOICE / MULTI_CHOICE property. */
@Entity(
    tableName = "property_option",
    foreignKeys = [
        ForeignKey(
            entity = EventPropertyEntity::class,
            parentColumns = ["id"],
            childColumns = ["property_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("property_id")],
)
data class PropertyOptionEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "property_id") val propertyId: String,
    val label: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    val archived: Boolean,
)

/**
 * Scalar value of a property on a day entry. NUMBER / DURATION (minutes) / BOOLEAN (0/1) use [numValue],
 * TEXT uses [textValue].
 */
@Entity(
    tableName = "entry_value",
    primaryKeys = ["epoch_day", "event_type_id", "property_id"],
    foreignKeys = [
        ForeignKey(
            entity = DayEntryEntity::class,
            parentColumns = ["epoch_day", "event_type_id"],
            childColumns = ["epoch_day", "event_type_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = EventPropertyEntity::class,
            parentColumns = ["id"],
            childColumns = ["property_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("property_id")],
)
data class EntryValueEntity(
    @ColumnInfo(name = "epoch_day") val epochDay: Long,
    @ColumnInfo(name = "event_type_id") val eventTypeId: String,
    @ColumnInfo(name = "property_id") val propertyId: String,
    @ColumnInfo(name = "num_value") val numValue: Double?,
    @ColumnInfo(name = "text_value") val textValue: String?,
)

/** One selected option of a choice property on a day entry. */
@Entity(
    tableName = "entry_choice",
    primaryKeys = ["epoch_day", "event_type_id", "property_id", "option_id"],
    foreignKeys = [
        ForeignKey(
            entity = DayEntryEntity::class,
            parentColumns = ["epoch_day", "event_type_id"],
            childColumns = ["epoch_day", "event_type_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = EventPropertyEntity::class,
            parentColumns = ["id"],
            childColumns = ["property_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = PropertyOptionEntity::class,
            parentColumns = ["id"],
            childColumns = ["option_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("property_id"), Index("option_id")],
)
data class EntryChoiceEntity(
    @ColumnInfo(name = "epoch_day") val epochDay: Long,
    @ColumnInfo(name = "event_type_id") val eventTypeId: String,
    @ColumnInfo(name = "property_id") val propertyId: String,
    @ColumnInfo(name = "option_id") val optionId: String,
)
