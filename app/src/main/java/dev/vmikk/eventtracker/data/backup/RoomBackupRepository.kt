package dev.vmikk.eventtracker.data.backup

import androidx.room.withTransaction
import dev.vmikk.eventtracker.data.db.AppDatabase
import dev.vmikk.eventtracker.data.db.dao.BackupDao
import dev.vmikk.eventtracker.data.db.entity.CategoryEntity
import dev.vmikk.eventtracker.data.db.entity.CustomEntryEntity
import dev.vmikk.eventtracker.data.db.entity.DayEntryEntity
import dev.vmikk.eventtracker.data.db.entity.EntryChoiceEntity
import dev.vmikk.eventtracker.data.db.entity.EntryValueEntity
import dev.vmikk.eventtracker.data.db.entity.EventPropertyEntity
import dev.vmikk.eventtracker.data.db.entity.EventTypeEntity
import dev.vmikk.eventtracker.data.db.entity.PropertyOptionEntity
import dev.vmikk.eventtracker.data.db.mapper.assembleProperties
import dev.vmikk.eventtracker.data.db.mapper.toDomain
import dev.vmikk.eventtracker.data.db.mapper.toRows
import dev.vmikk.eventtracker.domain.backup.BackupDayEntry
import dev.vmikk.eventtracker.domain.backup.BackupDocument
import dev.vmikk.eventtracker.domain.backup.BackupEventType
import dev.vmikk.eventtracker.domain.backup.BackupException
import dev.vmikk.eventtracker.domain.backup.BackupProblem
import dev.vmikk.eventtracker.domain.backup.BackupProperty
import dev.vmikk.eventtracker.domain.backup.BackupRepository
import dev.vmikk.eventtracker.domain.backup.RestoreMode
import dev.vmikk.eventtracker.domain.backup.RestoreSummary
import dev.vmikk.eventtracker.domain.backup.validateBackup
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventProperty
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.domain.model.PropertyValue
import dev.vmikk.eventtracker.domain.model.accepts
import dev.vmikk.eventtracker.domain.model.normalizeCustomText
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject

/** Room implementation of [BackupRepository]; see its KDoc for REPLACE / MERGE semantics. */
class RoomBackupRepository @Inject constructor(
    private val db: AppDatabase,
) : BackupRepository {
    private val dao: BackupDao get() = db.backupDao()

    override suspend fun snapshot(exportedAt: Instant): BackupDocument = db.withTransaction {
        DatabaseContent(
            categories = dao.getCategories(),
            eventTypes = dao.getEventTypes(),
            properties = dao.getProperties(),
            options = dao.getOptions(),
            dayEntries = dao.getDayEntries(),
            valueRows = dao.getValueRows(),
            choices = dao.getChoices(),
            customEntries = dao.getCustomEntries(),
        ).toDocument(exportedAt)
    }

    override suspend fun restore(document: BackupDocument, mode: RestoreMode): RestoreSummary {
        validateBackup(document)?.let { (problem, detail) -> throw BackupException(problem, detail) }
        // Any exception thrown inside the block rolls the whole transaction back.
        return db.withTransaction {
            when (mode) {
                RestoreMode.REPLACE -> replace(document)
                RestoreMode.MERGE -> merge(document)
            }
        }
    }

    // ---------------------------------------------------------------- REPLACE

    private suspend fun replace(doc: BackupDocument): RestoreSummary {
        dao.deleteAllCustomEntries()
        dao.deleteAllEventTypes()
        dao.deleteAllCategories()

        dao.insertCategories(doc.categories.map { CategoryEntity(it.id, it.name, it.sortOrder) })
        dao.insertEventTypes(doc.eventTypes.map { it.toEntity(it.categoryId) })
        val props = doc.eventTypes.flatMap { t -> t.properties.map { it.toEntity(t.id, it.id, t) } }
        dao.insertProperties(props)
        dao.insertOptions(
            doc.eventTypes.flatMap { t ->
                t.properties.flatMap { p ->
                    p.options.map { PropertyOptionEntity(it.id, p.id, it.label, it.sortOrder, it.archived) }
                }
            },
        )
        val targetProps = assembleProperties(props, dao.getOptions()).values.flatten().associateBy { it.id }
        val docKinds = docKinds(doc)

        val entries = ArrayList<DayEntryEntity>()
        val writer = ValueWriter()
        for (e in doc.dayEntries) {
            val epochDay = LocalDate.parse(e.date).toEpochDay()
            entries += e.toEntity(epochDay, e.eventTypeId)
            writer.add(e, epochDay, e.eventTypeId, docKinds, emptyMap(), emptyMap(), targetProps)
        }
        dao.insertDayEntries(entries)
        dao.insertValues(writer.values)
        dao.insertChoices(writer.choices)

        val custom = doc.customEntries.map {
            CustomEntryEntity(
                it.id,
                LocalDate.parse(it.date).toEpochDay(),
                it.text,
                normalizeCustomText(it.text),
                it.note,
                it.createdAt,
            )
        }
        dao.insertCustomEntries(custom)
        return RestoreSummary(doc.eventTypes.size, entries.size, custom.size, writer.dropped)
    }

    // ------------------------------------------------------------------ MERGE

    private suspend fun merge(doc: BackupDocument): RestoreSummary {
        val categoryMap = mergeCategories(doc)
        val structure = mergeEventTypes(doc, categoryMap)
        val targetProps = assembleProperties(dao.getProperties(), dao.getOptions()).values.flatten()
            .associateBy { it.id }
        val docKinds = docKinds(doc)

        var dayEntries = 0
        val writer = ValueWriter()
        val dayDao = db.dayEntryDao()
        val valueDao = db.entryValueDao()
        for (e in doc.dayEntries.sortedWith(compareBy({ it.date }, { it.eventTypeId }))) {
            val epochDay = LocalDate.parse(e.date).toEpochDay()
            val typeId = structure.typeMap.getValue(e.eventTypeId)
            val existing = dayDao.get(epochDay, typeId)
            if (existing != null && e.updatedAt <= existing.updatedAt) continue
            if (existing != null) {
                valueDao.deleteValues(epochDay, typeId)
                valueDao.deleteChoices(epochDay, typeId)
            }
            dayDao.upsert(e.toEntity(epochDay, typeId))
            writer.add(e, epochDay, typeId, docKinds, structure.propertyMap, structure.optionMap, targetProps)
            dayEntries++
        }
        dao.insertValues(writer.values)
        dao.insertChoices(writer.choices)

        var customEntries = 0
        val customDao = db.customEntryDao()
        for (c in doc.customEntries.sortedWith(compareBy({ it.date }, { it.createdAt }, { it.id }))) {
            val epochDay = LocalDate.parse(c.date).toEpochDay()
            val norm = normalizeCustomText(c.text)
            if (customDao.getById(c.id) != null || customDao.findByDayAndNorm(epochDay, norm) != null) continue
            customDao.insert(CustomEntryEntity(c.id, epochDay, c.text, norm, c.note, c.createdAt))
            customEntries++
        }
        return RestoreSummary(structure.writtenTypes, dayEntries, customEntries, writer.dropped)
    }

    /** Doc category id → target category id (matched by id, else name; unmatched inserted). */
    private suspend fun mergeCategories(doc: BackupDocument): Map<String, String> {
        val existing = dao.getCategories()
        val ids = existing.mapTo(HashSet()) { it.id }
        val byName = HashMap<String, String>()
        existing.sortedBy { it.sortOrder }.forEach { byName.putIfAbsent(nameKey(it.name), it.id) }
        var nextSort = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
        val map = HashMap<String, String>()
        for (c in doc.categories.sortedWith(compareBy({ it.sortOrder }, { it.id }))) {
            val target = if (c.id in ids) c.id else byName[nameKey(c.name)]
            if (target != null) {
                map[c.id] = target
            } else {
                dao.insertCategories(listOf(CategoryEntity(c.id, c.name, nextSort++)))
                ids += c.id
                byName[nameKey(c.name)] = c.id
                map[c.id] = c.id
            }
        }
        return map
    }

    private class MergeStructure(
        val typeMap: Map<String, String>,
        val propertyMap: Map<String, String>,
        val optionMap: Map<String, String>,
        val writtenTypes: Int,
    )

    private suspend fun mergeEventTypes(doc: BackupDocument, categoryMap: Map<String, String>): MergeStructure {
        val existingTypes = dao.getEventTypes()
        val typesById = existingTypes.associateByTo(HashMap()) { it.id }
        val typesByName = HashMap<String, String>()
        existingTypes.sortedWith(compareBy({ it.archived }, { it.sortOrder })).forEach {
            typesByName.putIfAbsent(nameKey(it.name), it.id)
        }
        var nextTypeSort = (existingTypes.maxOfOrNull { it.sortOrder } ?: -1) + 1

        val propsByType = dao.getProperties().groupByTo(HashMap()) { it.eventTypeId }
        val optionsByProp = dao.getOptions().groupByTo(HashMap()) { it.propertyId }
        val takenPropertyIds = propsByType.values.flatten().mapTo(HashSet()) { it.id }
        val takenOptionIds = optionsByProp.values.flatten().mapTo(HashSet()) { it.id }

        val typeMap = HashMap<String, String>()
        val propertyMap = HashMap<String, String>()
        val optionMap = HashMap<String, String>()
        var written = 0

        for ((ti, t) in doc.eventTypes.withIndex().sortedWith(compareBy({ it.value.sortOrder }, { it.value.id }))) {
            val categoryId = t.categoryId?.let { categoryMap[it] }
            val matchedId = if (t.id in typesById) t.id else typesByName[nameKey(t.name)]
            val matched = matchedId?.let { typesById.getValue(it) }
            val newer = matched != null && t.updatedAt > matched.updatedAt
            val typeId: String
            if (matched == null) {
                val entity = t.toEntity(categoryId).copy(sortOrder = nextTypeSort++)
                dao.insertEventTypes(listOf(entity))
                typesById[entity.id] = entity
                typesByName[nameKey(entity.name)] = entity.id
                typeId = entity.id
                written++
            } else {
                typeId = matched.id
                if (newer) {
                    val updated = matched.copy(
                        name = t.name,
                        emoji = t.emoji,
                        color = t.color,
                        categoryId = categoryId,
                        archived = t.archived,
                        updatedAt = t.updatedAt,
                    )
                    db.eventTypeDao().update(updated)
                    typesById[typeId] = updated
                    written++
                }
            }
            typeMap[t.id] = typeId

            val props = propsByType.getOrPut(typeId) { ArrayList() }
            for ((pi, p) in t.properties.withIndex().sortedWith(compareBy({ it.value.sortOrder }, { it.value.id }))) {
                val kind = PropertyKind.valueOf(p.kind)
                val byId = props.firstOrNull { it.id == p.id }
                if (byId != null && byId.kind != kind) {
                    throw BackupException(
                        BackupProblem.INVALID_CONTENT,
                        "eventTypes[$ti].properties[$pi]: property ${p.id} is ${byId.kind} here but $kind in the backup",
                    )
                }
                val match = byId ?: props.firstOrNull { it.kind == kind && nameKey(it.name) == nameKey(p.name) }
                val target: EventPropertyEntity
                if (match == null) {
                    val sort = (props.maxOfOrNull { it.sortOrder } ?: -1) + 1
                    val id = if (takenPropertyIds.add(p.id)) p.id else freshId()
                    target = p.toEntity(typeId, id, t).copy(
                        name = uniquePropertyName(p.name, props),
                        sortOrder = sort,
                    )
                    dao.insertProperties(listOf(target))
                    props += target
                } else {
                    target = if (newer) {
                        match.copy(
                            name = p.name.takeIf { nameKey(it) == nameKey(match.name) } ?: match.name,
                            unit = p.unit,
                            archived = p.archived,
                            config = p.config.toConfigString(),
                            updatedAt = t.updatedAt,
                        ).also {
                            db.propertyDao().updateProperty(it)
                            props[props.indexOf(match)] = it
                        }
                    } else {
                        match
                    }
                }
                propertyMap[p.id] = target.id
                mergeOptions(p, target, newer, optionsByProp, takenOptionIds, optionMap)
            }
        }
        return MergeStructure(typeMap, propertyMap, optionMap, written)
    }

    private suspend fun mergeOptions(
        p: BackupProperty,
        target: EventPropertyEntity,
        newer: Boolean,
        optionsByProp: MutableMap<String, MutableList<PropertyOptionEntity>>,
        takenOptionIds: MutableSet<String>,
        optionMap: MutableMap<String, String>,
    ) {
        val existing = optionsByProp.getOrPut(target.id) { ArrayList() }
        for (o in p.options.sortedWith(compareBy({ it.sortOrder }, { it.id }))) {
            val match =
                existing.firstOrNull { it.id == o.id } ?: existing.firstOrNull { nameKey(it.label) == nameKey(o.label) }
            if (match == null) {
                val id = if (takenOptionIds.add(o.id)) o.id else freshId()
                val entity = PropertyOptionEntity(
                    id = id,
                    propertyId = target.id,
                    label = o.label,
                    sortOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1,
                    archived = o.archived,
                )
                dao.insertOptions(listOf(entity))
                existing += entity
                optionMap[o.id] = id
            } else {
                optionMap[o.id] = match.id
                if (newer) {
                    val updated = match.copy(archived = o.archived)
                    db.propertyDao().updateOption(updated)
                    existing[existing.indexOf(match)] = updated
                }
            }
        }
    }

    // ---------------------------------------------------------------- helpers

    /** Converts, remaps and sanitizes the values of day entries; collects rows to insert and counts dropped values. */
    private class ValueWriter {
        val values = ArrayList<EntryValueEntity>()
        val choices = ArrayList<EntryChoiceEntity>()
        var dropped = 0

        fun add(
            entry: BackupDayEntry,
            epochDay: Long,
            typeId: String,
            docKinds: Map<String, PropertyKind>,
            propertyMap: Map<String, String>,
            optionMap: Map<String, String>,
            targetProps: Map<String, EventProperty>,
        ) {
            if (entry.state != EntryState.HAPPENED.name) return
            val resolved = LinkedHashMap<String, PropertyValue>()
            for (v in entry.values) {
                val targetId = propertyMap[v.propertyId] ?: v.propertyId
                val value = docKinds[v.propertyId]?.let { v.toDomain(it) }?.let { pv ->
                    if (pv is PropertyValue.Choice) {
                        PropertyValue.Choice(pv.optionIds.mapTo(LinkedHashSet()) { optionMap[it] ?: it })
                    } else {
                        pv
                    }
                }
                if (value == null || targetProps[targetId]?.accepts(value) != true || targetId in resolved) {
                    dropped++
                } else {
                    resolved[targetId] = value
                }
            }
            resolved.forEach { (propertyId, value) ->
                val (row, selected) = value.toRows(epochDay, typeId, propertyId)
                row?.let(values::add)
                choices += selected
            }
        }
    }

    private fun docKinds(doc: BackupDocument): Map<String, PropertyKind> =
        doc.eventTypes.flatMap { it.properties }.associate { it.id to PropertyKind.valueOf(it.kind) }

    private fun nameKey(name: String) = name.trim().lowercase()

    private fun freshId() = UUID.randomUUID().toString()

    private fun uniquePropertyName(name: String, existing: List<EventPropertyEntity>): String {
        val taken = existing.mapTo(HashSet()) { nameKey(it.name) }
        var candidate = name
        var n = 2
        while (nameKey(candidate) in taken) candidate = "$name ($n)".also { n++ }
        return candidate
    }

    private fun BackupEventType.toEntity(categoryId: String?) = EventTypeEntity(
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

    private fun BackupProperty.toEntity(typeId: String, id: String, type: BackupEventType) = EventPropertyEntity(
        id = id,
        eventTypeId = typeId,
        name = name,
        kind = PropertyKind.valueOf(kind),
        unit = unit,
        sortOrder = sortOrder,
        archived = archived,
        config = config.toConfigString(),
        createdAt = createdAt ?: type.createdAt,
        updatedAt = updatedAt ?: type.updatedAt,
    )

    private fun BackupDayEntry.toEntity(epochDay: Long, typeId: String) = DayEntryEntity(
        epochDay = epochDay,
        eventTypeId = typeId,
        state = EntryState.valueOf(state),
        count = count,
        note = note,
        updatedAt = updatedAt,
    )
}
