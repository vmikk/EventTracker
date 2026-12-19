package dev.vmikk.eventtracker.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import dev.vmikk.eventtracker.data.db.entity.EntryChoiceEntity
import dev.vmikk.eventtracker.data.db.entity.EntryValueEntity
import dev.vmikk.eventtracker.domain.model.PropertyKind

/** An `entry_value` row with its property's kind (needed to decode the payload). */
data class EntryValueRow(
    val epochDay: Long,
    val eventTypeId: String,
    val propertyId: String,
    val kind: PropertyKind,
    val numValue: Double?,
    val textValue: String?,
)

/** Queries for `entry_value` and `entry_choice`. Reads are one-shot; observation is done by the repository. */
@Dao
interface EntryValueDao {
    @Query(
        "SELECT v.epoch_day AS epochDay, v.event_type_id AS eventTypeId, v.property_id AS propertyId, " +
            "p.kind AS kind, v.num_value AS numValue, v.text_value AS textValue " +
            "FROM entry_value v JOIN event_property p ON p.id = v.property_id " +
            "WHERE v.epoch_day BETWEEN :from AND :to",
    )
    suspend fun getValueRows(from: Long, to: Long): List<EntryValueRow>

    @Query("SELECT * FROM entry_choice WHERE epoch_day BETWEEN :from AND :to")
    suspend fun getChoices(from: Long, to: Long): List<EntryChoiceEntity>

    @Insert
    suspend fun insertValues(values: List<EntryValueEntity>)

    @Insert
    suspend fun insertChoices(choices: List<EntryChoiceEntity>)

    @Query("DELETE FROM entry_value WHERE epoch_day = :epochDay AND event_type_id = :eventTypeId")
    suspend fun deleteValues(epochDay: Long, eventTypeId: String)

    @Query("DELETE FROM entry_choice WHERE epoch_day = :epochDay AND event_type_id = :eventTypeId")
    suspend fun deleteChoices(epochDay: Long, eventTypeId: String)
}
