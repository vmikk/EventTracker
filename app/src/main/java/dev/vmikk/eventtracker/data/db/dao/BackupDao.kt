package dev.vmikk.eventtracker.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import dev.vmikk.eventtracker.data.db.entity.CategoryEntity
import dev.vmikk.eventtracker.data.db.entity.CustomEntryEntity
import dev.vmikk.eventtracker.data.db.entity.DayEntryEntity
import dev.vmikk.eventtracker.data.db.entity.EntryChoiceEntity
import dev.vmikk.eventtracker.data.db.entity.EntryValueEntity
import dev.vmikk.eventtracker.data.db.entity.EventPropertyEntity
import dev.vmikk.eventtracker.data.db.entity.EventTypeEntity
import dev.vmikk.eventtracker.data.db.entity.PropertyOptionEntity

/** Bulk reads/writes for backup snapshot and restore (T3.3). Call inside a transaction. Ordering is done by callers. */
@Dao
interface BackupDao {
    @Query("SELECT * FROM category")
    suspend fun getCategories(): List<CategoryEntity>

    @Query("SELECT * FROM event_type")
    suspend fun getEventTypes(): List<EventTypeEntity>

    @Query("SELECT * FROM event_property")
    suspend fun getProperties(): List<EventPropertyEntity>

    @Query("SELECT * FROM property_option")
    suspend fun getOptions(): List<PropertyOptionEntity>

    @Query("SELECT * FROM day_entry")
    suspend fun getDayEntries(): List<DayEntryEntity>

    @Query(
        "SELECT v.epoch_day AS epochDay, v.event_type_id AS eventTypeId, v.property_id AS propertyId, " +
            "p.kind AS kind, v.num_value AS numValue, v.text_value AS textValue " +
            "FROM entry_value v JOIN event_property p ON p.id = v.property_id",
    )
    suspend fun getValueRows(): List<EntryValueRow>

    @Query("SELECT * FROM entry_choice")
    suspend fun getChoices(): List<EntryChoiceEntity>

    @Query("SELECT * FROM custom_entry")
    suspend fun getCustomEntries(): List<CustomEntryEntity>

    @Query("DELETE FROM custom_entry")
    suspend fun deleteAllCustomEntries()

    /** Cascades properties, options, day entries, values and choices. */
    @Query("DELETE FROM event_type")
    suspend fun deleteAllEventTypes()

    @Query("DELETE FROM category")
    suspend fun deleteAllCategories()

    @Insert
    suspend fun insertCategories(items: List<CategoryEntity>)

    @Insert
    suspend fun insertEventTypes(items: List<EventTypeEntity>)

    @Insert
    suspend fun insertProperties(items: List<EventPropertyEntity>)

    @Insert
    suspend fun insertOptions(items: List<PropertyOptionEntity>)

    @Insert
    suspend fun insertDayEntries(items: List<DayEntryEntity>)

    @Insert
    suspend fun insertValues(items: List<EntryValueEntity>)

    @Insert
    suspend fun insertChoices(items: List<EntryChoiceEntity>)

    @Insert
    suspend fun insertCustomEntries(items: List<CustomEntryEntity>)
}
