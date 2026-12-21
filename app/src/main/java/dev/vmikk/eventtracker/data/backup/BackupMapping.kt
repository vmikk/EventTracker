package dev.vmikk.eventtracker.data.backup

import dev.vmikk.eventtracker.data.db.dao.EntryValueRow
import dev.vmikk.eventtracker.data.db.entity.CategoryEntity
import dev.vmikk.eventtracker.data.db.entity.CustomEntryEntity
import dev.vmikk.eventtracker.data.db.entity.DayEntryEntity
import dev.vmikk.eventtracker.data.db.entity.EntryChoiceEntity
import dev.vmikk.eventtracker.data.db.entity.EventPropertyEntity
import dev.vmikk.eventtracker.data.db.entity.EventTypeEntity
import dev.vmikk.eventtracker.data.db.entity.PropertyOptionEntity
import dev.vmikk.eventtracker.data.db.mapper.assembleValues
import dev.vmikk.eventtracker.domain.backup.BackupCategory
import dev.vmikk.eventtracker.domain.backup.BackupCustomEntry
import dev.vmikk.eventtracker.domain.backup.BackupDayEntry
import dev.vmikk.eventtracker.domain.backup.BackupDocument
import dev.vmikk.eventtracker.domain.backup.BackupEventType
import dev.vmikk.eventtracker.domain.backup.BackupJson
import dev.vmikk.eventtracker.domain.backup.BackupOption
import dev.vmikk.eventtracker.domain.backup.BackupProperty
import dev.vmikk.eventtracker.domain.backup.BackupValue
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.domain.model.PropertyValue
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject

/** Everything the database holds, as read by one snapshot transaction. */
class DatabaseContent(
    val categories: List<CategoryEntity>,
    val eventTypes: List<EventTypeEntity>,
    val properties: List<EventPropertyEntity>,
    val options: List<PropertyOptionEntity>,
    val dayEntries: List<DayEntryEntity>,
    val valueRows: List<EntryValueRow>,
    val choices: List<EntryChoiceEntity>,
    val customEntries: List<CustomEntryEntity>,
)

/** Deterministic document of [content]: equal databases give equal documents (modulo [exportedAt]). */
fun DatabaseContent.toDocument(exportedAt: Instant): BackupDocument {
    val sortedTypes = eventTypes.sortedWith(compareBy({ it.sortOrder }, { it.id }))
    val typeRank = sortedTypes.withIndex().associate { it.value.id to it.index }
    val sortedProps = properties.sortedWith(compareBy({ it.sortOrder }, { it.id }))
    val propRank = sortedProps.withIndex().associate { it.value.id to it.index }
    val optionsByProperty = options.groupBy { it.propertyId }.mapValues { (_, list) ->
        list.sortedWith(compareBy({ it.sortOrder }, { it.id }))
    }
    val optionRank = optionsByProperty.values.flatten().withIndex().associate { it.value.id to it.index }
    val propsByType = sortedProps.groupBy { it.eventTypeId }
    val values = assembleValues(valueRows, choices)

    return BackupDocument(
        exportedAt = exportedAt.toString(),
        categories = categories.sortedWith(compareBy({ it.sortOrder }, { it.id }))
            .map { BackupCategory(it.id, it.name, it.sortOrder) },
        eventTypes = sortedTypes.map { type ->
            BackupEventType(
                id = type.id,
                name = type.name,
                emoji = type.emoji,
                color = type.color,
                categoryId = type.categoryId,
                sortOrder = type.sortOrder,
                archived = type.archived,
                createdAt = type.createdAt,
                updatedAt = type.updatedAt,
                properties = propsByType[type.id].orEmpty().map { p ->
                    p.toBackup(optionsByProperty[p.id].orEmpty())
                },
            )
        },
        dayEntries = dayEntries
            .sortedWith(compareBy({ it.epochDay }, { typeRank[it.eventTypeId] ?: Int.MAX_VALUE }, { it.eventTypeId }))
            .map { e ->
                val entryValues = if (e.state == EntryState.HAPPENED) {
                    values[e.epochDay to e.eventTypeId].orEmpty()
                } else {
                    emptyMap()
                }
                BackupDayEntry(
                    date = LocalDate.ofEpochDay(e.epochDay).toString(),
                    eventTypeId = e.eventTypeId,
                    state = e.state.name,
                    count = e.count,
                    note = e.note,
                    updatedAt = e.updatedAt,
                    values = entryValues.entries
                        .sortedBy { propRank[it.key] ?: Int.MAX_VALUE }
                        .map { (propertyId, value) -> value.toBackup(propertyId, optionRank) },
                )
            },
        customEntries = customEntries.sortedWith(compareBy({ it.epochDay }, { it.createdAt }, { it.id })).map {
            BackupCustomEntry(it.id, LocalDate.ofEpochDay(it.epochDay).toString(), it.text, it.note, it.createdAt)
        },
    )
}

private fun EventPropertyEntity.toBackup(options: List<PropertyOptionEntity>) = BackupProperty(
    id = id,
    name = name,
    kind = kind.name,
    unit = unit,
    sortOrder = sortOrder,
    archived = archived,
    config = parseConfig(config),
    createdAt = createdAt,
    updatedAt = updatedAt,
    options = options.map { BackupOption(it.id, it.label, it.sortOrder, it.archived) },
)

/** Stored config JSON → object; unparseable or not an object → null. */
internal fun parseConfig(config: String?): JsonObject? = config?.let {
    try {
        BackupJson.compact.parseToJsonElement(it) as? JsonObject
    } catch (_: SerializationException) {
        null
    }
}

private fun PropertyValue.toBackup(propertyId: String, optionRank: Map<String, Int>) = when (this) {
    is PropertyValue.Number -> BackupValue(propertyId, number = value)

    is PropertyValue.Duration -> BackupValue(propertyId, minutes = minutes)

    is PropertyValue.Bool -> BackupValue(propertyId, bool = value)

    is PropertyValue.Text -> BackupValue(propertyId, text = value)

    is PropertyValue.Choice -> BackupValue(
        propertyId,
        optionIds = optionIds.sortedWith(compareBy({ optionRank[it] ?: Int.MAX_VALUE }, { it })),
    )
}

/** Payload of this value for a property of [kind]; null when the payload does not match the kind. */
internal fun BackupValue.toDomain(kind: PropertyKind): PropertyValue? = when (kind) {
    PropertyKind.NUMBER -> number?.let { PropertyValue.Number(it) }
    PropertyKind.DURATION -> minutes?.let { PropertyValue.Duration(it) }
    PropertyKind.BOOLEAN -> bool?.let { PropertyValue.Bool(it) }
    PropertyKind.TEXT -> text?.let { PropertyValue.Text(it) }
    PropertyKind.SINGLE_CHOICE, PropertyKind.MULTI_CHOICE -> optionIds?.let { PropertyValue.Choice(it.toSet()) }
}

/** Serializes this optional JSON object to a string, or null when it is absent. */
internal fun JsonObject?.toConfigString(): String? = this?.toString()
