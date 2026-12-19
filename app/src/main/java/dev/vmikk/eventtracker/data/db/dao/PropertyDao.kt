package dev.vmikk.eventtracker.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import dev.vmikk.eventtracker.data.db.entity.EventPropertyEntity
import dev.vmikk.eventtracker.data.db.entity.PropertyOptionEntity

/** Queries for `event_property` and `property_option`. */
@Dao
interface PropertyDao {
    @Query("SELECT * FROM event_property ORDER BY event_type_id, sort_order")
    suspend fun getAllProperties(): List<EventPropertyEntity>

    @Query("SELECT * FROM property_option ORDER BY property_id, sort_order")
    suspend fun getAllOptions(): List<PropertyOptionEntity>

    @Query("SELECT * FROM event_property WHERE event_type_id = :eventTypeId ORDER BY sort_order")
    suspend fun getForType(eventTypeId: String): List<EventPropertyEntity>

    @Query(
        "SELECT o.* FROM property_option o JOIN event_property p ON p.id = o.property_id " +
            "WHERE p.event_type_id = :eventTypeId ORDER BY o.property_id, o.sort_order",
    )
    suspend fun getOptionsForType(eventTypeId: String): List<PropertyOptionEntity>

    @Insert
    suspend fun insertProperty(entity: EventPropertyEntity)

    @Update
    suspend fun updateProperty(entity: EventPropertyEntity)

    @Query("DELETE FROM event_property WHERE id = :id")
    suspend fun deleteProperty(id: String)

    @Insert
    suspend fun insertOption(entity: PropertyOptionEntity)

    @Update
    suspend fun updateOption(entity: PropertyOptionEntity)

    @Query("DELETE FROM property_option WHERE id = :id")
    suspend fun deleteOption(id: String)

    @Query(
        "SELECT (SELECT COUNT(*) FROM entry_value WHERE property_id = :propertyId) + " +
            "(SELECT COUNT(DISTINCT epoch_day || '|' || event_type_id) FROM entry_choice WHERE property_id = :propertyId)",
    )
    suspend fun countPropertyValues(propertyId: String): Int

    @Query("SELECT COUNT(*) FROM entry_choice WHERE option_id = :optionId")
    suspend fun countOptionUses(optionId: String): Int
}
