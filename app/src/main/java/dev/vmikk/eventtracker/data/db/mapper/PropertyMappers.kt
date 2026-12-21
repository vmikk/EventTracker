package dev.vmikk.eventtracker.data.db.mapper

import dev.vmikk.eventtracker.data.db.dao.EntryValueRow
import dev.vmikk.eventtracker.data.db.entity.EntryChoiceEntity
import dev.vmikk.eventtracker.data.db.entity.EntryValueEntity
import dev.vmikk.eventtracker.data.db.entity.EventPropertyEntity
import dev.vmikk.eventtracker.data.db.entity.PropertyOptionEntity
import dev.vmikk.eventtracker.domain.model.EventProperty
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.domain.model.PropertyOption
import dev.vmikk.eventtracker.domain.model.PropertyValue

/** Converts this row to its domain model. */
fun PropertyOptionEntity.toDomain() = PropertyOption(id = id, label = label, sortOrder = sortOrder, archived = archived)

/** Converts this row to its domain model, attaching its [options]. */
fun EventPropertyEntity.toDomain(options: List<PropertyOptionEntity>) = EventProperty(
    id = id,
    eventTypeId = eventTypeId,
    name = name,
    kind = kind,
    unit = unit,
    options = options.sortedBy { it.sortOrder }.map { it.toDomain() },
    sortOrder = sortOrder,
    archived = archived,
)

/** Groups properties (with their options) by event type id, each list ordered by `sortOrder`. */
fun assembleProperties(
    properties: List<EventPropertyEntity>,
    options: List<PropertyOptionEntity>,
): Map<String, List<EventProperty>> {
    val optionsByProperty = options.groupBy { it.propertyId }
    return properties
        .sortedBy { it.sortOrder }
        .groupBy({ it.eventTypeId }, { it.toDomain(optionsByProperty[it.id].orEmpty()) })
}

/** Entry key: (epochDay, eventTypeId). */
typealias EntryKey = Pair<Long, String>

/** Decodes stored values/choices into per-entry maps (property id → value). Rows with a null payload are skipped. */
fun assembleValues(
    rows: List<EntryValueRow>,
    choices: List<EntryChoiceEntity>,
): Map<EntryKey, Map<String, PropertyValue>> {
    val result = mutableMapOf<EntryKey, MutableMap<String, PropertyValue>>()
    rows.forEach { row ->
        val value = row.decode() ?: return@forEach
        result.getOrPut(row.epochDay to row.eventTypeId) { mutableMapOf() }[row.propertyId] = value
    }
    choices.groupBy { Triple(it.epochDay, it.eventTypeId, it.propertyId) }.forEach { (key, selected) ->
        result.getOrPut(key.first to key.second) { mutableMapOf() }[key.third] =
            PropertyValue.Choice(selected.mapTo(linkedSetOf()) { it.optionId })
    }
    return result
}

private fun EntryValueRow.decode(): PropertyValue? = when (kind) {
    PropertyKind.NUMBER -> numValue?.let { PropertyValue.Number(it) }
    PropertyKind.DURATION -> numValue?.let { PropertyValue.Duration(Math.round(it).toInt()) }
    PropertyKind.BOOLEAN -> numValue?.let { PropertyValue.Bool(it != 0.0) }
    PropertyKind.TEXT -> textValue?.let { PropertyValue.Text(it) }
    PropertyKind.SINGLE_CHOICE, PropertyKind.MULTI_CHOICE -> null
}

/** Encodes one (already sanitized) value: a scalar row or choice rows. */
fun PropertyValue.toRows(
    epochDay: Long,
    eventTypeId: String,
    propertyId: String,
): Pair<EntryValueEntity?, List<EntryChoiceEntity>> {
    fun scalar(num: Double? = null, text: String? = null) =
        EntryValueEntity(epochDay, eventTypeId, propertyId, numValue = num, textValue = text) to
            emptyList<EntryChoiceEntity>()
    return when (this) {
        is PropertyValue.Number -> scalar(num = value)
        is PropertyValue.Duration -> scalar(num = minutes.toDouble())
        is PropertyValue.Bool -> scalar(num = if (value) 1.0 else 0.0)
        is PropertyValue.Text -> scalar(text = value.trim())
        is PropertyValue.Choice -> null to optionIds.map { EntryChoiceEntity(epochDay, eventTypeId, propertyId, it) }
    }
}
