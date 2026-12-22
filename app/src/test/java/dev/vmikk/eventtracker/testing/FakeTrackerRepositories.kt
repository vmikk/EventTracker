package dev.vmikk.eventtracker.testing

import dev.vmikk.eventtracker.domain.model.AddCustomEntryResult
import dev.vmikk.eventtracker.domain.model.Category
import dev.vmikk.eventtracker.domain.model.ConvertCustomEntryResult
import dev.vmikk.eventtracker.domain.model.CustomEntry
import dev.vmikk.eventtracker.domain.model.DayEntry
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventProperty
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.EventTypeDraft
import dev.vmikk.eventtracker.domain.model.EventTypePalette
import dev.vmikk.eventtracker.domain.model.PropertyDraft
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.domain.model.PropertyOption
import dev.vmikk.eventtracker.domain.model.PropertyValue
import dev.vmikk.eventtracker.domain.model.SaveEventTypeResult
import dev.vmikk.eventtracker.domain.model.normalizeCustomText
import dev.vmikk.eventtracker.domain.model.sanitizeValues
import dev.vmikk.eventtracker.domain.model.validatePropertyDrafts
import dev.vmikk.eventtracker.domain.repository.CustomEntryRepository
import dev.vmikk.eventtracker.domain.repository.DayEntryRepository
import dev.vmikk.eventtracker.domain.repository.EventTypeRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * Shared in-memory store backing the three fake repositories, so cross-repository behaviour
 * (cascade delete, convert custom → type) works in ViewModel tests. Follows the repository KDoc contracts.
 * Ids are deterministic ("type-1", "prop-2", "opt-3", "custom-4", ...); time comes from [now].
 */
class FakeTrackerStore(var now: Long = 1_000L) {
    val types = MutableStateFlow<List<EventType>>(emptyList())
    val categories = MutableStateFlow<List<Category>>(emptyList())
    val dayEntries = MutableStateFlow<List<DayEntry>>(emptyList())
    val customEntries = MutableStateFlow<List<CustomEntry>>(emptyList())
    private var nextId = 1

    fun newId(prefix: String) = "$prefix-${nextId++}"

    /**
     * Convenience for tests: adds a type directly and returns it. [properties] get fresh ids ("prop-N", options
     * "opt-N"); look them up on the returned type, e.g. `type.properties[0].options[1].id`.
     */
    fun addType(
        name: String,
        emoji: String? = null,
        properties: List<PropertyDraft> = emptyList(),
        archived: Boolean = false,
        id: String = newId("type"),
    ): EventType {
        val type = EventType(
            id = id,
            name = name,
            emoji = emoji,
            color = EventTypePalette.colorFor(types.value.size),
            categoryId = null,
            sortOrder = types.value.size,
            archived = archived,
            createdAt = now,
            updatedAt = now,
            properties = buildProperties(id, properties, emptyList()),
        )
        types.update { it + type }
        return type
    }

    /** Applies [drafts] to [current] like the Room repository does (ids kept when known, new ones generated). */
    fun buildProperties(
        typeId: String,
        drafts: List<PropertyDraft>,
        current: List<EventProperty>,
    ): List<EventProperty> {
        val byId = current.associateBy { it.id }
        return drafts.mapIndexed { index, draft ->
            val existing = draft.id?.let { byId[it] }
            val existingOptions = existing?.options.orEmpty().associateBy { it.id }
            EventProperty(
                id = existing?.id ?: newId("prop"),
                eventTypeId = typeId,
                name = draft.name.trim(),
                kind = draft.kind,
                unit = draft.unit?.trim()?.takeIf { it.isNotEmpty() && draft.kind == PropertyKind.NUMBER },
                options = if (!draft.kind.isChoice) {
                    emptyList()
                } else {
                    draft.options.mapIndexed { i, option ->
                        PropertyOption(
                            id = option.id?.takeIf { it in existingOptions } ?: newId("opt"),
                            label = option.label.trim(),
                            sortOrder = i,
                            archived = option.archived,
                        )
                    }
                },
                sortOrder = index,
                archived = draft.archived,
            )
        }
    }

    /** Drops stored values whose property/option no longer exists on the type (mirrors FK cascades). */
    fun pruneValues(type: EventType) {
        dayEntries.update { list ->
            list.map { entry ->
                if (entry.eventTypeId !=
                    type.id
                ) {
                    entry
                } else {
                    entry.copy(values = sanitizeValues(type.properties, entry.values))
                }
            }
        }
    }

    val eventTypeRepository = FakeEventTypeRepository(this)
    val dayEntryRepository = FakeDayEntryRepository(this)
    val customEntryRepository = FakeCustomEntryRepository(this)
}

class FakeEventTypeRepository(private val store: FakeTrackerStore) : EventTypeRepository {
    private fun sorted(list: List<EventType>) = list.sortedWith(compareBy({ it.sortOrder }, { it.name }))

    override fun observeEventTypes(includeArchived: Boolean): Flow<List<EventType>> =
        store.types.map { all -> sorted(all.filter { includeArchived || !it.archived }) }.distinctUntilChanged()

    override fun observeEventType(id: String): Flow<EventType?> =
        store.types.map { all -> all.firstOrNull { it.id == id } }.distinctUntilChanged()

    override suspend fun getEventType(id: String): EventType? = store.types.value.firstOrNull { it.id == id }

    private fun nameTaken(name: String, exceptId: String?): Boolean = store.types.value.any {
        !it.archived && it.id != exceptId && it.name.trim().equals(name.trim(), ignoreCase = true)
    }

    override suspend fun create(draft: EventTypeDraft): SaveEventTypeResult {
        val name = draft.name.trim()
        if (name.isEmpty()) return SaveEventTypeResult.BlankName
        if (nameTaken(name, null)) return SaveEventTypeResult.NameTaken
        validatePropertyDrafts(draft.properties)?.let { return it }
        val id = store.newId("type")
        val type = EventType(
            id = id,
            name = name,
            emoji = draft.emoji?.takeIf { it.isNotBlank() },
            color = draft.color,
            categoryId = draft.categoryId,
            sortOrder = (store.types.value.maxOfOrNull { it.sortOrder } ?: -1) + 1,
            archived = false,
            createdAt = store.now,
            updatedAt = store.now,
            properties = store.buildProperties(id, draft.properties, emptyList()),
        )
        store.types.update { it + type }
        return SaveEventTypeResult.Success(type)
    }

    override suspend fun update(id: String, draft: EventTypeDraft): SaveEventTypeResult {
        val existing = getEventType(id) ?: return SaveEventTypeResult.NotFound
        val name = draft.name.trim()
        if (name.isEmpty()) return SaveEventTypeResult.BlankName
        if (!existing.archived && nameTaken(name, id)) return SaveEventTypeResult.NameTaken
        validatePropertyDrafts(draft.properties, existing.properties.associate { it.id to it.kind })?.let { return it }
        val updated = existing.copy(
            name = name,
            emoji = draft.emoji?.takeIf { it.isNotBlank() },
            color = draft.color,
            categoryId = draft.categoryId,
            updatedAt = store.now,
            properties = store.buildProperties(id, draft.properties, existing.properties),
        )
        store.types.update { list -> list.map { if (it.id == id) updated else it } }
        store.pruneValues(updated)
        return SaveEventTypeResult.Success(updated)
    }

    override suspend fun setArchived(id: String, archived: Boolean): SaveEventTypeResult {
        val existing = getEventType(id) ?: return SaveEventTypeResult.NotFound
        if (!archived && nameTaken(existing.name, id)) return SaveEventTypeResult.NameTaken
        val sortOrder = if (archived) {
            existing.sortOrder
        } else {
            (store.types.value.maxOfOrNull { it.sortOrder } ?: -1) + 1
        }
        val updated = existing.copy(archived = archived, sortOrder = sortOrder, updatedAt = store.now)
        store.types.update { list -> list.map { if (it.id == id) updated else it } }
        return SaveEventTypeResult.Success(updated)
    }

    override suspend fun reorder(idsInOrder: List<String>) {
        store.types.update { list ->
            val rest = sorted(list.filter { it.id !in idsInOrder })
            val ordered = idsInOrder.mapNotNull { id -> list.firstOrNull { it.id == id } } + rest
            ordered.mapIndexed { index, type -> type.copy(sortOrder = index) }
        }
    }

    override suspend fun countPropertyValues(propertyId: String): Int =
        store.dayEntries.value.count { propertyId in it.values }

    override suspend fun countOptionUses(optionId: String): Int = store.dayEntries.value.count { entry ->
        entry.values.values.any { it is PropertyValue.Choice && optionId in it.optionIds }
    }

    override suspend fun countDayEntries(id: String): Int = store.dayEntries.value.count { it.eventTypeId == id }

    override suspend fun delete(id: String) {
        store.types.update { list -> list.filterNot { it.id == id } }
        store.dayEntries.update { list -> list.filterNot { it.eventTypeId == id } }
    }

    override fun observeCategories(): Flow<List<Category>> = store.categories.map { it.sortedBy(Category::sortOrder) }

    override suspend fun createCategory(name: String): Category {
        store.categories.value.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }?.let { return it }
        val category = Category(store.newId("cat"), name.trim(), store.categories.value.size)
        store.categories.update { it + category }
        return category
    }

    override suspend fun deleteCategory(id: String) {
        store.categories.update { list -> list.filterNot { it.id == id } }
        store.types.update { list -> list.map { if (it.categoryId == id) it.copy(categoryId = null) else it } }
    }
}

class FakeDayEntryRepository(private val store: FakeTrackerStore) : DayEntryRepository {
    override fun observeRange(fromEpochDay: Long, toEpochDay: Long): Flow<List<DayEntry>> =
        store.dayEntries.map { list -> list.filter { it.epochDay in fromEpochDay..toEpochDay } }.distinctUntilChanged()

    override fun observeDay(epochDay: Long): Flow<List<DayEntry>> = observeRange(epochDay, epochDay)

    private fun find(epochDay: Long, typeId: String) =
        store.dayEntries.value.firstOrNull { it.epochDay == epochDay && it.eventTypeId == typeId }

    private fun put(entry: DayEntry) = store.dayEntries.update { list ->
        list.filterNot { it.epochDay == entry.epochDay && it.eventTypeId == entry.eventTypeId } + entry
    }

    override suspend fun setState(epochDay: Long, eventTypeId: String, state: EntryState?) {
        val existing = find(epochDay, eventTypeId)
        when {
            state == null -> store.dayEntries.update { list ->
                list.filterNot { it.epochDay == epochDay && it.eventTypeId == eventTypeId }
            }

            existing == null -> put(DayEntry(epochDay, eventTypeId, state, updatedAt = store.now))

            state == EntryState.NOT_HAPPENED ->
                put(existing.copy(state = state, count = 1, values = emptyMap(), updatedAt = store.now))

            else -> put(existing.copy(state = state, updatedAt = store.now))
        }
    }

    override suspend fun upsertDetails(
        epochDay: Long,
        eventTypeId: String,
        state: EntryState,
        count: Int,
        values: Map<String, PropertyValue>,
        note: String?,
    ) {
        val happened = state == EntryState.HAPPENED
        val properties = store.types.value.firstOrNull { it.id == eventTypeId }?.properties.orEmpty()
        put(
            DayEntry(
                epochDay = epochDay,
                eventTypeId = eventTypeId,
                state = state,
                count = if (happened) count.coerceAtLeast(1) else 1,
                values = if (happened) sanitizeValues(properties, values) else emptyMap(),
                note = note?.takeIf { it.isNotBlank() },
                updatedAt = store.now,
            ),
        )
    }

    override fun observeHappenedCounts(): Flow<Map<String, Int>> = store.dayEntries.map { list ->
        list.filter { it.state == EntryState.HAPPENED }.groupingBy { it.eventTypeId }.eachCount()
    }.distinctUntilChanged()
}

class FakeCustomEntryRepository(private val store: FakeTrackerStore) : CustomEntryRepository {
    override fun observeRange(fromEpochDay: Long, toEpochDay: Long): Flow<List<CustomEntry>> =
        store.customEntries.map { list ->
            list.filter { it.epochDay in fromEpochDay..toEpochDay }.sortedBy { it.createdAt }
        }.distinctUntilChanged()

    override fun observeDay(epochDay: Long): Flow<List<CustomEntry>> = observeRange(epochDay, epochDay)

    override suspend fun add(epochDay: Long, text: String, note: String?): AddCustomEntryResult {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return AddCustomEntryResult.Blank
        val norm = normalizeCustomText(trimmed)
        store.customEntries.value.firstOrNull { it.epochDay == epochDay && it.textNorm == norm }
            ?.let { return AddCustomEntryResult.Duplicate(it) }
        val entry = CustomEntry(store.newId("custom"), epochDay, trimmed, note, store.now)
        store.customEntries.update { it + entry }
        return AddCustomEntryResult.Added(entry)
    }

    override suspend fun delete(id: String): CustomEntry? {
        val entry = store.customEntries.value.firstOrNull { it.id == id } ?: return null
        store.customEntries.update { list -> list.filterNot { it.id == id } }
        return entry
    }

    override suspend fun restore(entry: CustomEntry) {
        val duplicate = store.customEntries.value.any { it.epochDay == entry.epochDay && it.textNorm == entry.textNorm }
        if (!duplicate) store.customEntries.update { it + entry }
    }

    override suspend fun updateNote(id: String, note: String?) {
        store.customEntries.update { list ->
            list.map { if (it.id == id) it.copy(note = note?.takeIf { n -> n.isNotBlank() }) else it }
        }
    }

    override suspend fun suggestions(query: String, limit: Int): List<String> {
        val q = normalizeCustomText(query)
        val groups = store.customEntries.value.groupBy { it.textNorm }
        val ranked = groups.entries
            .filter { (norm, _) -> q.isEmpty() || norm.contains(q) }
            .sortedWith(
                compareBy<Map.Entry<String, List<CustomEntry>>> { (norm, _) -> if (norm.startsWith(q)) 0 else 1 }
                    .thenByDescending { it.value.size }
                    .thenBy { it.key },
            )
        return ranked.take(limit).map { (_, entries) -> entries.maxBy { it.createdAt }.text }
    }

    override suspend fun convertToEventType(id: String): ConvertCustomEntryResult {
        val entry = store.customEntries.value.firstOrNull { it.id == id } ?: return ConvertCustomEntryResult.NotFound
        val types = store.eventTypeRepository
        val type = store.types.value.firstOrNull {
            !it.archived && it.name.trim().equals(entry.text.trim(), ignoreCase = true)
        } ?: (
            types.create(
                EventTypeDraft(
                    name = entry.text,
                    emoji = null,
                    color = EventTypePalette.nextColor(store.types.value.map { it.color }),
                ),
            ) as SaveEventTypeResult.Success
            ).eventType
        val matching = store.customEntries.value.filter { it.textNorm == entry.textNorm }
        matching.forEach { custom ->
            val exists = store.dayEntries.value.any { it.epochDay == custom.epochDay && it.eventTypeId == type.id }
            if (!exists) {
                store.dayEntries.update {
                    it +
                        DayEntry(
                            custom.epochDay,
                            type.id,
                            EntryState.HAPPENED,
                            note = custom.note,
                            updatedAt = store.now,
                        )
                }
            }
        }
        store.customEntries.update { list -> list.filterNot { it.textNorm == entry.textNorm } }
        return ConvertCustomEntryResult.Converted(type, matching.size)
    }
}
