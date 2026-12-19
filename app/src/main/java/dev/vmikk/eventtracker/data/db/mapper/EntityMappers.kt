package dev.vmikk.eventtracker.data.db.mapper

import dev.vmikk.eventtracker.data.db.entity.CategoryEntity
import dev.vmikk.eventtracker.data.db.entity.CustomEntryEntity
import dev.vmikk.eventtracker.data.db.entity.DayEntryEntity
import dev.vmikk.eventtracker.data.db.entity.EventTypeEntity
import dev.vmikk.eventtracker.domain.model.Category
import dev.vmikk.eventtracker.domain.model.CustomEntry
import dev.vmikk.eventtracker.domain.model.DayEntry
import dev.vmikk.eventtracker.domain.model.EventProperty
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.PropertyValue
import dev.vmikk.eventtracker.domain.model.normalizeCustomText

fun EventTypeEntity.toDomain(properties: List<EventProperty> = emptyList()) = EventType(
    id = id,
    name = name,
    emoji = emoji,
    color = color,
    categoryId = categoryId,
    sortOrder = sortOrder,
    archived = archived,
    createdAt = createdAt,
    updatedAt = updatedAt,
    properties = properties,
)

/** Properties are stored separately (see `event_property`). */
fun EventType.toEntity() = EventTypeEntity(
    id = id,
    name = name,
    emoji = emoji,
    color = color,
    categoryId = categoryId,
    sortOrder = sortOrder,
    archived = archived,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun CategoryEntity.toDomain() = Category(id = id, name = name, sortOrder = sortOrder)

fun Category.toEntity() = CategoryEntity(id = id, name = name, sortOrder = sortOrder)

fun DayEntryEntity.toDomain(values: Map<String, PropertyValue> = emptyMap()) = DayEntry(
    epochDay = epochDay,
    eventTypeId = eventTypeId,
    state = state,
    count = count,
    values = values,
    note = note,
    updatedAt = updatedAt,
)

/** Values are stored separately (see `entry_value` / `entry_choice`). */
fun DayEntry.toEntity() = DayEntryEntity(
    epochDay = epochDay,
    eventTypeId = eventTypeId,
    state = state,
    count = count,
    note = note,
    updatedAt = updatedAt,
)

fun CustomEntryEntity.toDomain() = CustomEntry(
    id = id,
    epochDay = epochDay,
    text = text,
    note = note,
    createdAt = createdAt,
)

/** `text_norm` is always derived from the text. */
fun CustomEntry.toEntity() = CustomEntryEntity(
    id = id,
    epochDay = epochDay,
    text = text,
    textNorm = normalizeCustomText(text),
    note = note,
    createdAt = createdAt,
)
