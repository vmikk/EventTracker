package dev.vmikk.eventtracker.ui.export

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.vmikk.eventtracker.domain.export.CsvExport
import dev.vmikk.eventtracker.domain.model.CustomEntry
import dev.vmikk.eventtracker.domain.model.DayEntry
import dev.vmikk.eventtracker.domain.model.EventType
import java.time.LocalDate
import javax.inject.Inject

/** Seam over [CsvExport] so the ViewModel can be tested without the real formatter. */
interface CsvBuilder {
    fun wide(
        types: List<EventType>,
        entries: List<DayEntry>,
        customEntries: List<CustomEntry>,
        range: ClosedRange<LocalDate>,
        delimiter: Char,
    ): String

    fun long(
        types: List<EventType>,
        entries: List<DayEntry>,
        customEntries: List<CustomEntry>,
        range: ClosedRange<LocalDate>,
    ): String
}

/** Default [CsvBuilder] that delegates to [CsvExport]. */
class DefaultCsvBuilder @Inject constructor() : CsvBuilder {
    override fun wide(
        types: List<EventType>,
        entries: List<DayEntry>,
        customEntries: List<CustomEntry>,
        range: ClosedRange<LocalDate>,
        delimiter: Char,
    ): String = CsvExport.wide(types, entries, customEntries, range, delimiter)

    override fun long(
        types: List<EventType>,
        entries: List<DayEntry>,
        customEntries: List<CustomEntry>,
        range: ClosedRange<LocalDate>,
    ): String = CsvExport.long(types, entries, customEntries, range)
}

@Module
@InstallIn(SingletonComponent::class)
abstract class ExportModule {
    @Binds
    abstract fun bindCsvBuilder(impl: DefaultCsvBuilder): CsvBuilder
}
