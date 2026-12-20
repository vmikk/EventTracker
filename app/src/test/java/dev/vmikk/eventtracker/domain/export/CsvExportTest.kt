package dev.vmikk.eventtracker.domain.export

import dev.vmikk.eventtracker.domain.model.CustomEntry
import dev.vmikk.eventtracker.domain.model.DayEntry
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventProperty
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.domain.model.PropertyOption
import dev.vmikk.eventtracker.domain.model.PropertyValue
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class CsvExportTest {
    private val d1 = LocalDate.of(2025, 3, 1)
    private val d2 = LocalDate.of(2025, 3, 2)
    private val d3 = LocalDate.of(2025, 3, 3)

    private fun type(id: String, name: String, order: Int, props: List<EventProperty> = emptyList()) = EventType(
        id = id,
        name = name,
        emoji = null,
        color = 0,
        categoryId = null,
        sortOrder = order,
        archived = false,
        createdAt = 0,
        updatedAt = 0,
        properties = props,
    )

    private fun entry(
        day: LocalDate,
        typeId: String,
        state: EntryState = EntryState.HAPPENED,
        count: Int = 1,
        values: Map<String, PropertyValue> = emptyMap(),
        note: String? = null,
    ) = DayEntry(day.toEpochDay(), typeId, state, count, values, note, 0)

    private fun custom(id: String, day: LocalDate, text: String, created: Long = 0, note: String? = null) =
        CustomEntry(id, day.toEpochDay(), text, note, created)

    private fun lines(s: String) = s.split("\r\n").also { assertEquals("", it.last()) }.dropLast(1)

    private val run = type("t1", "Run", 0)
    private val coffee = type("t2", "Coffee", 1)

    @Test
    fun wideAllDaysWithStates() {
        val out = CsvExport.wide(
            types = listOf(run, coffee),
            entries = listOf(
                entry(d1, "t1"),
                entry(d1, "t2", count = 3),
                entry(d2, "t1", EntryState.NOT_HAPPENED),
                entry(d2, "gone"),
            ),
            customEntries = listOf(
                custom("c2", d1, "Dentist", created = 2),
                custom("c1", d1, "Call mom", created = 1),
            ),
            range = d1..d3,
        )
        assertEquals(
            listOf(
                "date,Run,Coffee,custom_events",
                "2025-03-01,H,H3,Call mom; Dentist",
                "2025-03-02,N,,",
                "2025-03-03,,,",
            ),
            lines(out),
        )
    }

    @Test
    fun wideDuplicateNamesGetSuffix() {
        val out = CsvExport.wide(
            listOf(type("a", "Tea", 0), type("b", "Tea", 1), type("c", "Tea", 2)),
            emptyList(),
            emptyList(),
            d1..d1,
        )
        assertEquals("date,Tea,Tea (2),Tea (3),custom_events", lines(out).first())
    }

    @Test
    fun wideTsvAndQuoting() {
        val tricky = type("t", "a,b \"q\"", 0)
        val out = CsvExport.wide(
            listOf(tricky),
            emptyList(),
            listOf(custom("c", d1, "line1\nline2, \"x\"")),
            d1..d1,
        )
        assertEquals(
            "date,\"a,b \"\"q\"\"\",custom_events\r\n2025-03-01,,\"line1\nline2, \"\"x\"\"\"\r\n",
            out,
        )
        val tsv = CsvExport.wide(listOf(tricky), emptyList(), listOf(custom("c", d1, "a\tb, c")), d1..d1, '\t')
        assertEquals(
            "date\ta,b \"q\"\tcustom_events\r\n2025-03-01\t\t\"a\tb, c\"\r\n".replace(
                "a,b \"q\"",
                "\"a,b \"\"q\"\"\"",
            ).let {
                // comma is not special with a tab delimiter, but the quote character is
                it.replace("\"a,b \"\"q\"\"\"", "\"a,b \"\"q\"\"\"")
            },
            tsv,
        )
    }

    @Test
    fun wideLineEndingsAreCrlf() {
        val out = CsvExport.wide(listOf(run), emptyList(), emptyList(), d1..d2)
        assertEquals(3, out.split("\r\n").size - 1)
        assertEquals(out.replace("\r\n", ""), out.replace("\r", "").replace("\n", ""))
    }

    private val distance = EventProperty("p1", "t1", "Distance", PropertyKind.NUMBER, unit = "km", sortOrder = 0)
    private val time = EventProperty("p2", "t1", "Time", PropertyKind.DURATION, sortOrder = 1)
    private val shoes = EventProperty("p3", "t1", "Shoes", PropertyKind.BOOLEAN, sortOrder = 2)
    private val mood = EventProperty(
        "p4",
        "t1",
        "Mood",
        PropertyKind.MULTI_CHOICE,
        options = listOf(
            PropertyOption("o1", "Happy", 0),
            PropertyOption("o2", "Tired", 1, archived = true),
            PropertyOption("o3", "Calm", 2),
        ),
        sortOrder = 3,
    )
    private val place = EventProperty(
        "p5",
        "t1",
        "Place",
        PropertyKind.SINGLE_CHOICE,
        options = listOf(PropertyOption("s1", "Park", 0)),
        sortOrder = 4,
    )
    private val remark = EventProperty("p6", "t1", "Remark", PropertyKind.TEXT, sortOrder = 5)
    private val rich = type("t1", "Run", 0, listOf(remark, place, mood, shoes, time, distance))

    @Test
    fun longRowsPerValue() {
        val e = entry(
            d1,
            "t1",
            count = 2,
            note = "n, 1",
            values = mapOf(
                "p1" to PropertyValue.Number(5.0),
                "p2" to PropertyValue.Duration(45),
                "p3" to PropertyValue.Bool(true),
                "p4" to PropertyValue.Choice(setOf("o3", "o1", "o2", "unknown")),
                "p5" to PropertyValue.Choice(setOf("s1")),
                "p6" to PropertyValue.Text("fine"),
                "zz" to PropertyValue.Text("orphan"),
            ),
        )
        val out = CsvExport.long(listOf(rich), listOf(e), emptyList(), d1..d1)
        val prefix = "2025-03-01,t1,Run,HAPPENED,2,\"n, 1\""
        assertEquals(
            listOf(
                "date,type_id,type_name,state,count,note,property,value,unit",
                "$prefix,Distance,5,km",
                "$prefix,Time,45,min",
                "$prefix,Shoes,true,",
                "$prefix,Mood,Happy; Tired; Calm,",
                "$prefix,Place,Park,",
                "$prefix,Remark,fine,",
            ),
            lines(out),
        )
    }

    @Test
    fun longNumberFormatting() {
        fun fmt(v: Double): String {
            val e = entry(d1, "t1", values = mapOf("p1" to PropertyValue.Number(v)))
            return lines(CsvExport.long(listOf(rich), listOf(e), emptyList(), d1..d1))[1].split(",")[7]
        }
        assertEquals("5", fmt(5.0))
        assertEquals("5.5", fmt(5.50))
        assertEquals("100", fmt(100.0))
        assertEquals("0.000012", fmt(0.000012))
        assertEquals("-3.25", fmt(-3.25))
        assertEquals("1234567.89", fmt(1234567.89))
    }

    @Test
    fun longEntriesWithoutValuesAndNotHappened() {
        val out = CsvExport.long(
            listOf(rich, coffee),
            listOf(
                entry(d1, "t2"),
                entry(d1, "t1", EntryState.NOT_HAPPENED, note = "sick"),
                entry(d2, "missing"),
            ),
            emptyList(),
            d1..d2,
        )
        assertEquals(
            listOf(
                "date,type_id,type_name,state,count,note,property,value,unit",
                "2025-03-01,t1,Run,NOT_HAPPENED,1,sick,,,",
                "2025-03-01,t2,Coffee,HAPPENED,1,,,,",
            ),
            lines(out),
        )
    }

    @Test
    fun longCustomEntriesAndRangeFilter() {
        val out = CsvExport.long(
            listOf(run),
            listOf(entry(d1, "t1"), entry(d2, "t1"), entry(d3, "t1")),
            listOf(custom("c1", d2, "Dentist", note = "9am"), custom("c2", d3, "Out of range")),
            d1..d2,
        )
        assertEquals(
            listOf(
                "date,type_id,type_name,state,count,note,property,value,unit",
                "2025-03-01,t1,Run,HAPPENED,1,,,,",
                "2025-03-02,t1,Run,HAPPENED,1,,,,",
                "2025-03-02,,Dentist,HAPPENED,1,9am,,,",
            ),
            lines(out),
        )
    }

    @Test
    fun longDelimiterAndQuotingInValues() {
        val e = entry(d1, "t1", values = mapOf("p6" to PropertyValue.Text("a\tb \"c\"")))
        val out = CsvExport.long(listOf(rich), listOf(e), emptyList(), d1..d1, '\t')
        assertEquals(
            "2025-03-01\tt1\tRun\tHAPPENED\t1\t\tRemark\t\"a\tb \"\"c\"\"\"\t",
            lines(out)[1],
        )
    }

    @Test
    fun localeIndependent() {
        val old = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            val e = entry(d1, "t1", values = mapOf("p1" to PropertyValue.Number(1234.5)))
            val out = CsvExport.long(listOf(rich), listOf(e), emptyList(), d1..d1)
            assertEquals("2025-03-01,t1,Run,HAPPENED,1,,Distance,1234.5,km", lines(out)[1])
        } finally {
            Locale.setDefault(old)
        }
    }
}
