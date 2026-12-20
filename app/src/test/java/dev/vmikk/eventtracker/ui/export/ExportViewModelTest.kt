package dev.vmikk.eventtracker.ui.export

import dev.vmikk.eventtracker.domain.export.ExportFormat
import dev.vmikk.eventtracker.domain.model.CustomEntry
import dev.vmikk.eventtracker.domain.model.DayEntry
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.testing.CallLog
import dev.vmikk.eventtracker.testing.FakeBackupService
import dev.vmikk.eventtracker.testing.FakeDocumentStore
import dev.vmikk.eventtracker.testing.FakeTrackerStore
import dev.vmikk.eventtracker.testing.MainDispatcherRule
import dev.vmikk.eventtracker.testing.fixedClock
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ExportViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val today = LocalDate.of(2026, 12, 19)
    private val store = FakeTrackerStore()
    private val service = FakeBackupService()
    private val documents = FakeDocumentStore(CallLog())
    private val csv = RecordingCsvBuilder()

    private class Call(val kind: String, val range: ClosedRange<LocalDate>, val delimiter: Char?, val types: Int)

    private class RecordingCsvBuilder : CsvBuilder {
        val calls = mutableListOf<Call>()

        override fun wide(
            types: List<EventType>,
            entries: List<DayEntry>,
            customEntries: List<CustomEntry>,
            range: ClosedRange<LocalDate>,
            delimiter: Char,
        ): String {
            calls += Call("wide", range, delimiter, types.size)
            return "date${delimiter}x\r\n"
        }

        override fun long(
            types: List<EventType>,
            entries: List<DayEntry>,
            customEntries: List<CustomEntry>,
            range: ClosedRange<LocalDate>,
        ): String {
            calls += Call("long", range, null, types.size)
            return "date,type_id\r\n"
        }
    }

    private fun viewModel() = ExportViewModel(
        service,
        documents,
        store.eventTypeRepository,
        store.dayEntryRepository,
        store.customEntryRepository,
        csv,
        fixedClock(today),
    )

    /** CSV building runs on `Dispatchers.Default`, so wait until the export is over. */
    private suspend fun ExportViewModel.exportAndAwait(uri: String) {
        onExportTo(uri)
        uiState.first { !it.busy }
    }

    private fun written(uri: String = URI) = documents.documents[uri]!!.decodeToString()

    @Test
    fun `defaults to JSON all time`() {
        val state = viewModel().uiState.value
        assertEquals(ExportFormat.JSON, state.format)
        assertNull(state.range)
        assertEquals(today, state.today)
    }

    @Test
    fun `suggested name uses today and format extension`() {
        val vm = viewModel()
        assertEquals("eventtracker-export-2026-12-19.json", vm.suggestedFileName())
        vm.onFormatSelected(ExportFormat.TSV_WIDE)
        assertEquals("eventtracker-export-2026-12-19.tsv", vm.suggestedFileName())
        vm.onFormatSelected(ExportFormat.CSV_LONG)
        assertEquals("eventtracker-export-2026-12-19.csv", vm.suggestedFileName())
    }

    @Test
    fun `json all time passes null range`() = runTest {
        service.exportJsonResult = "{\"a\":1}".toByteArray()
        val vm = viewModel()
        vm.exportAndAwait(URI)
        assertEquals(listOf<ClosedRange<LocalDate>?>(null), service.exportJsonRanges)
        assertEquals("{\"a\":1}", written())
        assertEquals(ExportMessage.EXPORTED, vm.uiState.value.message)
        assertEquals(false, vm.uiState.value.busy)
    }

    @Test
    fun `json custom range is passed through`() = runTest {
        val vm = viewModel()
        vm.onCustomRange(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31))
        vm.exportAndAwait(URI)
        assertEquals(LocalDate.of(2026, 3, 1)..LocalDate.of(2026, 3, 31), service.exportJsonRanges.single())
        vm.onAllTime()
        assertNull(vm.uiState.value.range)
    }

    @Test
    fun `custom range is normalised`() {
        val vm = viewModel()
        vm.onCustomRange(LocalDate.of(2027, 1, 10), LocalDate.of(2026, 12, 1))
        assertEquals(LocalDate.of(2026, 12, 1)..today, vm.uiState.value.range)
    }

    @Test
    fun `csv wide has BOM, comma delimiter and the all-time range from first entry to today`() = runTest {
        val type = store.addType("Run")
        store.dayEntryRepository.setState(LocalDate.of(2026, 2, 3).toEpochDay(), type.id, EntryState.HAPPENED)
        store.dayEntryRepository.setState(LocalDate.of(2026, 5, 1).toEpochDay(), type.id, EntryState.HAPPENED)
        val vm = viewModel()
        vm.onFormatSelected(ExportFormat.CSV_WIDE)
        vm.exportAndAwait(URI)
        assertEquals("\uFEFFdate,x\r\n", written())
        val bytes = documents.documents[URI]!!
        assertEquals(listOf(0xEF, 0xBB, 0xBF), bytes.take(3).map { it.toInt() and 0xFF })
        val call = csv.calls.single()
        assertEquals("wide", call.kind)
        assertEquals(',', call.delimiter)
        assertEquals(LocalDate.of(2026, 2, 3)..today, call.range)
        assertEquals(1, call.types)
    }

    @Test
    fun `tsv wide uses tab delimiter`() = runTest {
        val vm = viewModel()
        vm.onFormatSelected(ExportFormat.TSV_WIDE)
        vm.exportAndAwait(URI)
        assertEquals("\uFEFFdate\tx\r\n", written())
        assertEquals('\t', csv.calls.single().delimiter)
    }

    @Test
    fun `csv long includes archived types and custom entries in the all-time range`() = runTest {
        store.addType("Old", archived = true)
        store.customEntryRepository.add(LocalDate.of(2025, 12, 24).toEpochDay(), "Party")
        val vm = viewModel()
        vm.onFormatSelected(ExportFormat.CSV_LONG)
        vm.exportAndAwait(URI)
        assertEquals("\uFEFFdate,type_id\r\n", written())
        val call = csv.calls.single()
        assertEquals("long", call.kind)
        assertEquals(1, call.types)
        assertEquals(LocalDate.of(2025, 12, 24)..today, call.range)
    }

    @Test
    fun `csv with custom range only asks for that range`() = runTest {
        val type = store.addType("Run")
        store.dayEntryRepository.setState(LocalDate.of(2026, 1, 1).toEpochDay(), type.id, EntryState.HAPPENED)
        val vm = viewModel()
        vm.onFormatSelected(ExportFormat.CSV_WIDE)
        vm.onCustomRange(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 30))
        vm.exportAndAwait(URI)
        assertEquals(LocalDate.of(2026, 6, 1)..LocalDate.of(2026, 6, 30), csv.calls.single().range)
    }

    @Test
    fun `no data gives today to today`() {
        assertEquals(today..today, allTimeRange(emptyList(), emptyList(), today))
    }

    @Test
    fun `future entries extend the range end`() {
        val future = DayEntry(today.plusDays(3).toEpochDay(), "t", EntryState.HAPPENED, updatedAt = 1)
        assertEquals(today..today.plusDays(3), allTimeRange(listOf(future), emptyList(), today))
    }

    @Test
    fun `write error shows failure and clears busy`() = runTest {
        documents.failWrites = true
        val vm = viewModel()
        vm.exportAndAwait(URI)
        assertEquals(ExportMessage.FAILED, vm.uiState.value.message)
        assertEquals(false, vm.uiState.value.busy)
        vm.onMessageShown()
        assertNull(vm.uiState.value.message)
    }

    @Test
    fun `service error shows failure`() = runTest {
        val failing = object : dev.vmikk.eventtracker.domain.backup.BackupService by service {
            override suspend fun exportJson(range: ClosedRange<LocalDate>?): ByteArray = error("boom")
        }
        val vm = ExportViewModel(
            failing,
            documents,
            store.eventTypeRepository,
            store.dayEntryRepository,
            store.customEntryRepository,
            csv,
            fixedClock(today),
        )
        vm.exportAndAwait(URI)
        assertEquals(ExportMessage.FAILED, vm.uiState.value.message)
        assertTrue(documents.documents.isEmpty())
    }

    private companion object {
        const val URI = "content://export/1"
    }
}
