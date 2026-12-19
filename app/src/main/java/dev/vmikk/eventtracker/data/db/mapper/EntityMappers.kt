package dev.vmikk.eventtracker.data.db.mapper

import dev.vmikk.eventtracker.data.db.entity.CategoryEntity
import dev.vmikk.eventtracker.data.db.entity.CustomEntryEntity
import dev.vmikk.eventtracker.data.db.entity.DayEntryEntity
import dev.vmikk.eventtracker.data.db.entity.EventTypeEntity
import dev.vmikk.eventtracker.domain.model.Category
import dev.vmikk.eventtracker.domain.model.CustomEntry
import dev.vmikk.eventtracker.domain.model.DayEntry
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.normalizeCustomText

fun EventTypeEntity.toDomain() = EventType(
    id = id,
    name = name,
    emoji = emoji,
    color = color,
    categoryId = categoryId,
    valueKind = valueKind,
    valueUnit = valueUnit,
    sortOrder = sortOrder,
    archived = archived,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun EventType.toEntity() = EventTypeEntity(
    id = id,
    name = name,
    emoji = emoji,
    color = color,
    categoryId = categoryId,
    valueKind = valueKind,
    valueUnit = valueUnit,
    sortOrder = sortOrder,
    archived = archived,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun CategoryEntity.toDomain() = Category(id = id, name = name, sortOrder = sortOrder)

fun Category.toEntity() = CategoryEntity(id = id, name = name, sortOrder = sortOrder)

fun DayEntryEntity.toDomain() = DayEntry(
    epochDay = epochDay,
    eventTypeId = eventTypeId,
    state = state,
    count = count,
    value = value,
    note = note,
    updatedAt = updatedAt,
)

fun DayEntry.toEntity() = DayEntryEntity(
    epochDay = epochDay,
    eventTypeId = eventTypeId,
    state = state,
    count = count,
    value = value,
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
