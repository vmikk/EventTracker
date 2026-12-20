package dev.vmikk.eventtracker.ui.export

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vmikk.eventtracker.domain.backup.BackupService
import dev.vmikk.eventtracker.domain.backup.DocumentStore
import dev.vmikk.eventtracker.domain.export.CsvExport
import dev.vmikk.eventtracker.domain.export.ExportFormat
import dev.vmikk.eventtracker.domain.model.CustomEntry
import dev.vmikk.eventtracker.domain.model.DayEntry
import dev.vmikk.eventtracker.domain.repository.CustomEntryRepository
import dev.vmikk.eventtracker.domain.repository.DayEntryRepository
import dev.vmikk.eventtracker.domain.repository.EventTypeRepository
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Export screen: chooses format and range, then writes the file to a document picked by the user. */
@HiltViewModel
class ExportViewModel @Inject constructor(
    private val backupService: BackupService,
    private val documentStore: DocumentStore,
    private val eventTypeRepository: EventTypeRepository,
    private val dayEntryRepository: DayEntryRepository,
    private val customEntryRepository: CustomEntryRepository,
    private val csvBuilder: CsvBuilder,
    private val clock: Clock,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ExportUiState(today = LocalDate.now(clock)))
    val uiState: StateFlow<ExportUiState> = _uiState.asStateFlow()

    fun onFormatSelected(format: ExportFormat) = _uiState.update { it.copy(format = format) }

    fun onAllTime() = _uiState.update { it.copy(range = null) }

    /** Custom range (swapped if reversed, end clamped to today). */
    fun onCustomRange(start: LocalDate, end: LocalDate) {
        val today = LocalDate.now(clock)
        val hi = minOf(maxOf(start, end), today)
        val lo = minOf(minOf(start, end), hi)
        _uiState.update { it.copy(range = lo..hi, today = today) }
    }

    fun onMessageShown() = _uiState.update { it.copy(message = null) }

    /** `eventtracker-export-<yyyy-MM-dd>.<ext>` for the "create document" picker. */
    fun suggestedFileName(): String = "eventtracker-export-${LocalDate.now(clock)}.${_uiState.value.format.extension}"

    /** Builds the export for the selected format/range and writes it to [uri]. */
    fun onExportTo(uri: String) {
        if (_uiState.value.busy) return
        val format = _uiState.value.format
        val range = _uiState.value.range
        _uiState.update { it.copy(busy = true) }
        viewModelScope.launch {
            val message = try {
                documentStore.write(uri, build(format, range))
                ExportMessage.EXPORTED
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ExportMessage.FAILED
            }
            _uiState.update { it.copy(busy = false, message = message) }
        }
    }

    private suspend fun build(format: ExportFormat, range: ClosedRange<LocalDate>?): ByteArray {
        if (format == ExportFormat.JSON) return backupService.exportJson(range)
        val types = eventTypeRepository.observeEventTypes(includeArchived = true).first()
        val days: List<DayEntry>
        val customs: List<CustomEntry>
        if (range != null) {
            days = dayEntryRepository.observeRange(range.start.toEpochDay(), range.endInclusive.toEpochDay()).first()
            customs =
                customEntryRepository.observeRange(range.start.toEpochDay(), range.endInclusive.toEpochDay()).first()
        } else {
            days = dayEntryRepository.observeRange(Long.MIN_VALUE, Long.MAX_VALUE).first()
            customs = customEntryRepository.observeRange(Long.MIN_VALUE, Long.MAX_VALUE).first()
        }
        val effective = range ?: allTimeRange(days, customs, LocalDate.now(clock))
        return withContext(Dispatchers.Default) {
            val text = when (format) {
                ExportFormat.CSV_WIDE -> csvBuilder.wide(types, days, customs, effective, ',')
                ExportFormat.TSV_WIDE -> csvBuilder.wide(types, days, customs, effective, '\t')
                ExportFormat.CSV_LONG -> csvBuilder.long(types, days, customs, effective)
                ExportFormat.JSON -> error("handled above")
            }
            (CsvExport.UTF8_BOM + text).toByteArray(Charsets.UTF_8)
        }
    }
}

/**
 * Earliest entry date … today (or the latest entry, if that lies in the future, so nothing is cut off); today…today
 * when there is no data.
 */
fun allTimeRange(days: List<DayEntry>, customs: List<CustomEntry>, today: LocalDate): ClosedRange<LocalDate> {
    val epochDays = days.map { it.epochDay } + customs.map { it.epochDay }
    if (epochDays.isEmpty()) return today..today
    val first = LocalDate.ofEpochDay(epochDays.min())
    val last = LocalDate.ofEpochDay(epochDays.max())
    return minOf(first, today)..maxOf(last, today)
}
