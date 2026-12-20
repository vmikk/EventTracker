package dev.vmikk.eventtracker.domain.export

import dev.vmikk.eventtracker.domain.model.CustomEntry
import dev.vmikk.eventtracker.domain.model.DayEntry
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventProperty
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.domain.model.PropertyValue
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Spreadsheet exports. Pure functions; text is RFC 4180 (fields containing the delimiter, a quote, CR or LF are
 * quoted, quotes doubled), lines end with `\r\n`, no BOM (the caller adds [UTF8_BOM] for CSV files).
 * Numbers use `.` as decimal separator and no grouping (locale-independent); durations are whole minutes;
 * booleans `true`/`false`; dates ISO yyyy-MM-dd. Rows are sorted by date, then by type order of [types].
 */
object CsvExport {
    const val UTF8_BOM = "\uFEFF"

    /**
     * One row per day of [range] (every day, also empty ones), columns:
     * `date`, one column per type in [types] order (header = type name; `H` happened — `H3` if count > 1 —,
     * `N` didn't happen, empty = unset), then `custom_events` (texts of that day joined with "; ").
     * Duplicate type names get a ` (2)`, ` (3)` suffix in the header.
     */
    fun wide(
        types: List<EventType>,
        entries: List<DayEntry>,
        customEntries: List<CustomEntry>,
        range: ClosedRange<LocalDate>,
        delimiter: Char = ',',
    ): String {
        val usedNames = mutableMapOf<String, Int>()
        val headers = types.map { type ->
            val n = (usedNames[type.name] ?: 0) + 1
            usedNames[type.name] = n
            if (n == 1) type.name else "${type.name} ($n)"
        }
        val byDayType = entries.associateBy { it.epochDay to it.eventTypeId }
        val customByDay = customEntries.groupBy { it.epochDay }
        return buildString {
            appendRow(listOf("date") + headers + "custom_events", delimiter)
            var day = range.start
            while (day <= range.endInclusive) {
                val epoch = day.toEpochDay()
                val cells = mutableListOf(day.toString())
                types.forEach { type ->
                    val entry = byDayType[epoch to type.id]
                    cells += when (entry?.state) {
                        EntryState.HAPPENED -> if (entry.count > 1) "H${entry.count}" else "H"
                        EntryState.NOT_HAPPENED -> "N"
                        null -> ""
                    }
                }
                cells += customByDay[epoch].orEmpty()
                    .sortedWith(compareBy({ it.createdAt }, { it.id }))
                    .joinToString("; ") { it.text }
                appendRow(cells, delimiter)
                day = day.plusDays(1)
            }
        }
    }

    /**
     * Tidy/long format, header
     * `date,type_id,type_name,state,count,note,property,value,unit`:
     * one row per (entry, recorded property value) — entries without values get one row with empty property/value/
     * unit. state = `HAPPENED`/`NOT_HAPPENED`. value: number as plain decimal, duration minutes, `true`/`false`,
     * choice option labels joined with "; " (in option order), text as is. Custom entries are rows with empty
     * type_id, type_name = the text, state `HAPPENED`, count 1. Only entries inside [range].
     */
    fun long(
        types: List<EventType>,
        entries: List<DayEntry>,
        customEntries: List<CustomEntry>,
        range: ClosedRange<LocalDate>,
        delimiter: Char = ',',
    ): String {
        val first = range.start.toEpochDay()
        val last = range.endInclusive.toEpochDay()
        val typeIndex = types.withIndex().associate { it.value.id to it.index }
        val typesById = types.associateBy { it.id }
        val rows = mutableListOf<Pair<Long, List<String>>>()
        entries
            .filter { it.epochDay in first..last && it.eventTypeId in typesById }
            .sortedWith(compareBy({ it.epochDay }, { typeIndex.getValue(it.eventTypeId) }))
            .forEach { entry ->
                val type = typesById.getValue(entry.eventTypeId)
                val prefix = listOf(
                    LocalDate.ofEpochDay(entry.epochDay).toString(),
                    type.id,
                    type.name,
                    entry.state.name,
                    entry.count.toString(),
                    entry.note.orEmpty(),
                )
                val valueRows = type.properties.sortedBy { it.sortOrder }.mapNotNull { property ->
                    val value = entry.values[property.id]?.let { formatValue(property, it) }
                    value?.let { listOf(property.name, it, unitOf(property)) }
                }
                if (valueRows.isEmpty()) {
                    rows += entry.epochDay to prefix + listOf("", "", "")
                } else {
                    valueRows.forEach { rows += entry.epochDay to prefix + it }
                }
            }
        customEntries
            .filter { it.epochDay in first..last }
            .sortedWith(compareBy({ it.createdAt }, { it.id }))
            .forEach { custom ->
                val date = LocalDate.ofEpochDay(custom.epochDay).toString()
                rows += custom.epochDay to
                    listOf(date, "", custom.text, EntryState.HAPPENED.name, "1", custom.note.orEmpty(), "", "", "")
            }
        return buildString {
            appendRow(
                listOf("date", "type_id", "type_name", "state", "count", "note", "property", "value", "unit"),
                delimiter,
            )
            // Stable sort: typed entries (already ordered by type) stay before custom ones within a day.
            rows.sortedBy { it.first }.forEach { appendRow(it.second, delimiter) }
        }
    }

    private fun unitOf(property: EventProperty): String = when (property.kind) {
        PropertyKind.NUMBER -> property.unit.orEmpty()
        PropertyKind.DURATION -> "min"
        else -> ""
    }

    /** Null when the value has nothing to show (non-finite number, no known option selected). */
    private fun formatValue(property: EventProperty, value: PropertyValue): String? = when (value) {
        is PropertyValue.Number ->
            if (value.value.isFinite()) BigDecimal.valueOf(value.value).stripTrailingZeros().toPlainString() else null

        is PropertyValue.Duration -> value.minutes.toString()

        is PropertyValue.Bool -> value.value.toString()

        is PropertyValue.Text -> value.value

        is PropertyValue.Choice ->
            property.options.sortedBy { it.sortOrder }
                .filter { it.id in value.optionIds }
                .joinToString("; ") { it.label }
                .ifEmpty { null }
    }

    private fun StringBuilder.appendRow(cells: List<String>, delimiter: Char) {
        cells.forEachIndexed { index, cell ->
            if (index > 0) append(delimiter)
            append(escape(cell, delimiter))
        }
        append("\r\n")
    }

    private fun escape(field: String, delimiter: Char): String {
        val needsQuotes = field.any { it == delimiter || it == '"' || it == '\r' || it == '\n' }
        return if (needsQuotes) "\"" + field.replace("\"", "\"\"") + "\"" else field
    }
}

/** Export formats offered in the UI. */
enum class ExportFormat(val extension: String, val mimeType: String) {
    JSON("json", "application/json"),
    CSV_WIDE("csv", "text/csv"),
    TSV_WIDE("tsv", "text/tab-separated-values"),
    CSV_LONG("csv", "text/csv"),
}
