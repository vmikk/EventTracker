package dev.vmikk.eventtracker.ui.day

import dev.vmikk.eventtracker.domain.model.EventProperty
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.domain.model.PropertyOption
import dev.vmikk.eventtracker.domain.model.PropertyValue
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun prop(
    id: String,
    kind: PropertyKind,
    order: Int,
    unit: String? = null,
    options: List<PropertyOption> = emptyList(),
    archived: Boolean = false,
) = EventProperty(id, "t", id, kind, unit, options, order, archived)

private val tod = prop(
    "tod",
    PropertyKind.SINGLE_CHOICE,
    2,
    options = listOf(
        PropertyOption("m", "Morning", 0),
        PropertyOption("e", "Evening", 1),
        PropertyOption("old", "Night", 2, archived = true),
    ),
)
private val tags = prop(
    "tags",
    PropertyKind.MULTI_CHOICE,
    5,
    options = listOf(PropertyOption("a", "A", 0), PropertyOption("b", "B", 1)),
)
private val props = listOf(
    prop("friends", PropertyKind.BOOLEAN, 3),
    prop("dist", PropertyKind.NUMBER, 0, unit = "km"),
    prop("time", PropertyKind.DURATION, 1),
    tod,
    tags,
    prop("note", PropertyKind.TEXT, 6),
)

class PropertyFormTest {
    @Test
    fun `fields are sorted by sort order`() {
        assertEquals(
            listOf("dist", "time", "tod", "friends", "tags", "note"),
            PropertyForm.create(props, emptyMap()).fields.map { it.property.id },
        )
    }

    @Test
    fun `empty form is valid and has no values`() {
        val form = PropertyForm.create(props, emptyMap())
        assertTrue(form.isValid)
        assertTrue(form.toValues().isEmpty())
    }

    @Test
    fun `typed input becomes values`() {
        val form = PropertyForm.create(props, emptyMap())
            .withText("dist", "5,5")
            .withText("time", "1:30")
            .withText("note", "  nice  ")
            .toggleFlag("friends", false)
            .toggleOption("tod", "m")
            .toggleOption("tags", "a")
            .toggleOption("tags", "b")
        assertEquals(
            mapOf(
                "dist" to PropertyValue.Number(5.5),
                "time" to PropertyValue.Duration(90),
                "note" to PropertyValue.Text("nice"),
                "friends" to PropertyValue.Bool(false),
                "tod" to PropertyValue.Choice(setOf("m")),
                "tags" to PropertyValue.Choice(setOf("a", "b")),
            ),
            form.toValues(),
        )
    }

    @Test
    fun `invalid number or duration blocks submit and is absent`() {
        val form = PropertyForm.create(props, emptyMap()).withText("dist", "abc").withText("time", "1:99")
        assertFalse(form.isValid)
        assertEquals(FieldError.INVALID_NUMBER, form.fields.first { it.property.id == "dist" }.error)
        assertEquals(FieldError.INVALID_DURATION, form.fields.first { it.property.id == "time" }.error)
        assertTrue(form.toValues().isEmpty())
        assertTrue(form.withText("dist", "").withText("time", "  ").isValid)
    }

    @Test
    fun `blank text is absent`() {
        assertTrue(PropertyForm.create(props, emptyMap()).withText("note", "   ").toValues().isEmpty())
    }

    @Test
    fun `boolean tap on selected answer clears it`() {
        val form = PropertyForm.create(props, emptyMap()).toggleFlag("friends", true)
        assertEquals(PropertyValue.Bool(true), form.toValues()["friends"])
        assertNull(form.toggleFlag("friends", true).toValues()["friends"])
        assertEquals(PropertyValue.Bool(false), form.toggleFlag("friends", false).toValues()["friends"])
    }

    @Test
    fun `single choice replaces and clears, multi choice toggles`() {
        var form = PropertyForm.create(props, emptyMap()).toggleOption("tod", "m").toggleOption("tod", "e")
        assertEquals(PropertyValue.Choice(setOf("e")), form.toValues()["tod"])
        form = form.toggleOption("tod", "e")
        assertNull(form.toValues()["tod"])
        form = form.toggleOption("tags", "a").toggleOption("tags", "b").toggleOption("tags", "a")
        assertEquals(PropertyValue.Choice(setOf("b")), form.toValues()["tags"])
    }

    @Test
    fun `initial values prefill the fields`() {
        val form = PropertyForm.create(
            props,
            mapOf(
                "dist" to PropertyValue.Number(5.0),
                "time" to PropertyValue.Duration(45),
                "friends" to PropertyValue.Bool(true),
                "tod" to PropertyValue.Choice(setOf("e")),
            ),
        )
        assertEquals("5", form.fields.first { it.property.id == "dist" }.text)
        assertEquals("45", form.fields.first { it.property.id == "time" }.text)
        assertEquals(
            mapOf(
                "dist" to PropertyValue.Number(5.0),
                "time" to PropertyValue.Duration(45),
                "friends" to PropertyValue.Bool(true),
                "tod" to PropertyValue.Choice(setOf("e")),
            ),
            form.toValues(),
        )
    }

    @Test
    fun `archived options are visible only while selected and survive submit`() {
        val unselected = PropertyForm.create(props, emptyMap()).fields.first { it.property.id == "tod" }
        assertEquals(listOf("m", "e"), unselected.visibleOptions.map { it.id })

        val form = PropertyForm.create(props, mapOf("tod" to PropertyValue.Choice(setOf("old"))))
        val selected = form.fields.first { it.property.id == "tod" }
        assertEquals(listOf("m", "e", "old"), selected.visibleOptions.map { it.id })
        assertEquals(PropertyValue.Choice(setOf("old")), form.toValues()["tod"])
        // Deselecting the archived option hides it again.
        val cleared = form.toggleOption("tod", "old").fields.first { it.property.id == "tod" }
        assertEquals(listOf("m", "e"), cleared.visibleOptions.map { it.id })
    }

    @Test
    fun `unknown option ids are dropped`() {
        val form = PropertyForm.create(props, mapOf("tod" to PropertyValue.Choice(setOf("ghost"))))
        assertNull(form.toValues()["tod"])
    }
}

private object TestText : SummaryText {
    override val locale: Locale = Locale.US

    override fun count(count: Int) = "×$count"

    override fun hours(hours: Int) = "$hours h"

    override fun minutes(minutes: Int) = "$minutes min"

    override fun hoursMinutes(hours: Int, minutes: Int) = "$hours h $minutes min"

    override fun negated(name: String) = "no $name"
}

class PropertyFormattingTest {
    @Test
    fun `formats durations`() {
        assertEquals("45 min", formatDuration(45, TestText))
        assertEquals("1 h", formatDuration(60, TestText))
        assertEquals("1 h 30 min", formatDuration(90, TestText))
        assertEquals("0 min", formatDuration(0, TestText))
    }

    @Test
    fun `summary joins count and values in property order`() {
        val values = mapOf(
            "friends" to PropertyValue.Bool(false),
            "dist" to PropertyValue.Number(5.5),
            "time" to PropertyValue.Duration(90),
            "tod" to PropertyValue.Choice(setOf("m")),
            "tags" to PropertyValue.Choice(setOf("b", "a")),
            "note" to PropertyValue.Text("easy"),
        )
        assertEquals(
            "×2 · 5.5 km · 1 h 30 min · Morning · no friends · A, B · easy",
            summarizeEntry(2, props, values, TestText),
        )
    }

    @Test
    fun `summary shows yes as name, hides count of one, and is null when empty`() {
        assertEquals("friends", summarizeEntry(1, props, mapOf("friends" to PropertyValue.Bool(true)), TestText))
        assertNull(summarizeEntry(1, props, emptyMap(), TestText))
        assertEquals("×3", summarizeEntry(3, props, emptyMap(), TestText))
    }

    @Test
    fun `summary includes archived properties and archived option labels, ignores unknown ids`() {
        val archived = prop("old", PropertyKind.NUMBER, 9, unit = "kg", archived = true)
        val values = mapOf(
            "old" to PropertyValue.Number(2.0),
            "tod" to PropertyValue.Choice(setOf("old")),
            "ghost" to PropertyValue.Number(1.0),
        )
        assertEquals("Night · 2 kg", summarizeEntry(1, props + archived, values, TestText))
    }

    @Test
    fun `number without unit has no suffix`() {
        assertEquals(
            "3",
            summarizeEntry(
                1,
                listOf(prop("n", PropertyKind.NUMBER, 0)),
                mapOf("n" to PropertyValue.Number(3.0)),
                TestText,
            ),
        )
    }
}
