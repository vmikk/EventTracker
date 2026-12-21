package dev.vmikk.eventtracker.data.quicklog

import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.next
import dev.vmikk.eventtracker.domain.quicklog.QuickLogger
import dev.vmikk.eventtracker.domain.quicklog.QuickType
import dev.vmikk.eventtracker.domain.repository.CustomEntryRepository
import dev.vmikk.eventtracker.domain.repository.DayEntryRepository
import dev.vmikk.eventtracker.domain.repository.EventTypeRepository
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first

/** Default [QuickLogger] that reads and writes quick logs through the repositories. */
class DefaultQuickLogger @Inject constructor(
    private val eventTypes: EventTypeRepository,
    private val dayEntries: DayEntryRepository,
    private val customEntries: CustomEntryRepository,
    private val clock: Clock,
) : QuickLogger {
    override fun today(): LocalDate = LocalDate.now(clock)

    override fun observeQuickTypes(date: LocalDate, limit: Int): Flow<List<QuickType>> = combine(
        eventTypes.observeEventTypes(includeArchived = false),
        dayEntries.observeDay(date.toEpochDay()),
    ) { types, entries ->
        val states = entries.associate { it.eventTypeId to it.state }
        types.take(limit.coerceAtLeast(0)).map { QuickType(it, states[it.id]) }
    }.distinctUntilChanged()

    override fun observeTypes(date: LocalDate, typeIds: List<String>, limit: Int): Flow<List<QuickType>> = combine(
        eventTypes.observeEventTypes(includeArchived = false),
        dayEntries.observeDay(date.toEpochDay()),
    ) { types, entries ->
        val byId = types.associateBy { it.id }
        val states = entries.associate { it.eventTypeId to it.state }
        typeIds.distinct().mapNotNull { byId[it] }.take(limit.coerceAtLeast(0)).map { QuickType(it, states[it.id]) }
    }.distinctUntilChanged()

    override fun observeType(typeId: String, date: LocalDate): Flow<QuickType?> = combine(
        eventTypes.observeEventType(typeId),
        dayEntries.observeDay(date.toEpochDay()),
    ) { type, entries ->
        val active = type?.takeUnless { it.archived } ?: return@combine null
        QuickType(active, entries.firstOrNull { it.eventTypeId == typeId }?.state)
    }.distinctUntilChanged()

    override suspend fun cycle(typeId: String, date: LocalDate) {
        dayEntries.setState(date.toEpochDay(), typeId, stateOf(typeId, date).next())
    }

    override suspend fun toggleHappened(typeId: String, date: LocalDate) {
        val next = if (stateOf(typeId, date) == EntryState.HAPPENED) null else EntryState.HAPPENED
        dayEntries.setState(date.toEpochDay(), typeId, next)
    }

    override suspend fun markHappened(typeId: String, date: LocalDate) {
        if (stateOf(typeId, date) != EntryState.HAPPENED) {
            dayEntries.setState(date.toEpochDay(), typeId, EntryState.HAPPENED)
        }
    }

    override suspend fun hasAnyEntry(date: LocalDate): Boolean {
        val day = date.toEpochDay()
        return dayEntries.observeDay(day).first().isNotEmpty() || customEntries.observeDay(day).first().isNotEmpty()
    }

    private suspend fun stateOf(typeId: String, date: LocalDate): EntryState? =
        dayEntries.observeDay(date.toEpochDay()).first().firstOrNull { it.eventTypeId == typeId }?.state
}
