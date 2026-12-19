package dev.vmikk.eventtracker.data.repo

import app.cash.turbine.test
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.EventTypeDraft
import dev.vmikk.eventtracker.domain.model.OptionDraft
import dev.vmikk.eventtracker.domain.model.PropertyDraft
import dev.vmikk.eventtracker.domain.model.PropertyError
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.domain.model.PropertyValue
import dev.vmikk.eventtracker.domain.model.SaveEventTypeResult
import dev.vmikk.eventtracker.domain.model.toDraft
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Event properties: type editing (sync of properties/options) and per-entry values. */
@RunWith(RobolectricTestRunner::class)
class PropertyRepositoryTest {
    private lateinit var t: TestDb

    @Before fun setUp() {
        t = TestDb()
    }

    @After fun tearDown() = t.close()

    private val runDraft = EventTypeDraft(
        name = "Run",
        emoji = null,
        color = 1,
        properties = listOf(
            PropertyDraft(name = " Distance ", kind = PropertyKind.NUMBER, unit = " km "),
            PropertyDraft(
                name = "Time of day",
                kind = PropertyKind.SINGLE_CHOICE,
                unit = "ignored",
                options = listOf(OptionDraft(label = "Morning"), OptionDraft(label = " Evening ")),
            ),
            PropertyDraft(name = "With friends", kind = PropertyKind.BOOLEAN),
            PropertyDraft(
                name = "Surface",
                kind = PropertyKind.MULTI_CHOICE,
                options = listOf(OptionDraft(label = "Road"), OptionDraft(label = "Trail")),
            ),
            PropertyDraft(name = "Time", kind = PropertyKind.DURATION),
            PropertyDraft(name = "Route", kind = PropertyKind.TEXT),
        ),
    )

    private suspend fun createRun(): EventType =
        (t.eventTypes.create(runDraft) as SaveEventTypeResult.Success).eventType

    private suspend fun entry(day: Long, typeId: String) =
        t.dayEntries.observeDay(day).first().single { it.eventTypeId == typeId }

    @Test fun `create stores ordered trimmed properties and options`() = runTest {
        val run = createRun()
        assertEquals(
            listOf("Distance", "Time of day", "With friends", "Surface", "Time", "Route"),
            run.properties.map {
                it.name
            },
        )
        assertEquals(listOf(0, 1, 2, 3, 4, 5), run.properties.map { it.sortOrder })
        assertEquals("km", run.properties[0].unit)
        assertEquals(null, run.properties[1].unit)
        assertEquals(listOf("Morning", "Evening"), run.properties[1].options.map { it.label })
        assertEquals(run, t.eventTypes.getEventType(run.id))
        assertEquals(run, t.eventTypes.observeEventTypes().first().single())
    }

    @Test fun `invalid property drafts are rejected without writing`() = runTest {
        fun with(vararg props: PropertyDraft) = runDraft.copy(properties = props.toList())
        val number = PropertyDraft(name = "A", kind = PropertyKind.NUMBER)
        val cases = mapOf(
            with(number.copy(name = " ")) to SaveEventTypeResult.InvalidProperty(0, PropertyError.BLANK_NAME),
            with(number, number.copy(name = " a ")) to
                SaveEventTypeResult.InvalidProperty(1, PropertyError.DUPLICATE_NAME),
            with(PropertyDraft(name = "C", kind = PropertyKind.SINGLE_CHOICE)) to
                SaveEventTypeResult.InvalidProperty(0, PropertyError.NO_OPTIONS),
            with(
                PropertyDraft(
                    name = "C",
                    kind = PropertyKind.MULTI_CHOICE,
                    options = listOf(OptionDraft(label = "x", archived = true)),
                ),
            ) to SaveEventTypeResult.InvalidProperty(0, PropertyError.NO_OPTIONS),
            with(
                PropertyDraft(name = "C", kind = PropertyKind.SINGLE_CHOICE, options = listOf(OptionDraft(label = ""))),
            ) to
                SaveEventTypeResult.InvalidProperty(0, PropertyError.BLANK_OPTION),
            with(
                PropertyDraft(
                    name = "C",
                    kind = PropertyKind.SINGLE_CHOICE,
                    options = listOf(OptionDraft(label = "Ä"), OptionDraft(label = "ä ")),
                ),
            ) to SaveEventTypeResult.InvalidProperty(0, PropertyError.DUPLICATE_OPTION),
        )
        cases.forEach { (draft, expected) -> assertEquals(expected, t.eventTypes.create(draft)) }
        assertTrue(t.eventTypes.observeEventTypes().first().isEmpty())
    }

    @Test fun `kind of an existing property cannot change`() = runTest {
        val run = createRun()
        val draft = run.toDraft().let { d ->
            d.copy(
                properties = d.properties.mapIndexed { i, p ->
                    if (i ==
                        0
                    ) {
                        p.copy(kind = PropertyKind.DURATION)
                    } else {
                        p
                    }
                },
            )
        }
        assertEquals(
            SaveEventTypeResult.InvalidProperty(0, PropertyError.KIND_CHANGED),
            t.eventTypes.update(run.id, draft),
        )
    }

    @Test fun `values round-trip for every kind`() = runTest {
        val run = createRun()
        val p = run.properties
        val values = mapOf(
            p[0].id to PropertyValue.Number(5.5),
            p[1].id to PropertyValue.Choice(setOf(p[1].options[1].id)),
            p[2].id to PropertyValue.Bool(false),
            p[3].id to PropertyValue.Choice(setOf(p[3].options[0].id, p[3].options[1].id)),
            p[4].id to PropertyValue.Duration(42),
            p[5].id to PropertyValue.Text("Park loop"),
        )
        t.dayEntries.upsertDetails(10, run.id, values = values, note = "n")
        assertEquals(values, entry(10, run.id).values)
        assertEquals(1, t.eventTypes.countPropertyValues(p[3].id))
        assertEquals(1, t.eventTypes.countOptionUses(p[3].options[0].id))
        assertEquals(0, t.eventTypes.countOptionUses(p[1].options[0].id))
    }

    @Test fun `invalid values are dropped and upsert replaces values`() = runTest {
        val run = createRun()
        val p = run.properties
        t.dayEntries.upsertDetails(
            10,
            run.id,
            values = mapOf(
                p[0].id to PropertyValue.Text("wrong kind"),
                p[1].id to PropertyValue.Choice(setOf(p[1].options[0].id, p[1].options[1].id)),
                p[3].id to PropertyValue.Choice(setOf("unknown")),
                p[5].id to PropertyValue.Text("  "),
                "nope" to PropertyValue.Bool(true),
                p[2].id to PropertyValue.Bool(true),
            ),
        )
        assertEquals(mapOf(p[2].id to PropertyValue.Bool(true)), entry(10, run.id).values)
        t.dayEntries.upsertDetails(10, run.id, values = mapOf(p[0].id to PropertyValue.Number(1.0)))
        assertEquals(mapOf(p[0].id to PropertyValue.Number(1.0)), entry(10, run.id).values)
    }

    @Test fun `NOT_HAPPENED and unset remove values, HAPPENED keeps them`() = runTest {
        val run = createRun()
        val distance = run.properties[0].id
        val values = mapOf(distance to PropertyValue.Number(3.0))
        t.dayEntries.upsertDetails(10, run.id, values = values)
        t.dayEntries.setState(10, run.id, EntryState.HAPPENED)
        assertEquals(values, entry(10, run.id).values)
        t.dayEntries.setState(10, run.id, EntryState.NOT_HAPPENED)
        assertTrue(entry(10, run.id).values.isEmpty())
        t.dayEntries.upsertDetails(10, run.id, state = EntryState.NOT_HAPPENED, count = 5, values = values)
        assertTrue(entry(10, run.id).values.isEmpty())
        assertEquals(1, entry(10, run.id).count)
        t.dayEntries.upsertDetails(10, run.id, values = values)
        t.dayEntries.setState(10, run.id, null)
        t.dayEntries.upsertDetails(10, run.id)
        assertTrue(entry(10, run.id).values.isEmpty())
    }

    @Test fun `update syncs properties - rename keeps values, removal deletes them, order follows list`() = runTest {
        val run = createRun()
        val p = run.properties
        t.dayEntries.upsertDetails(
            10,
            run.id,
            values = mapOf(
                p[0].id to PropertyValue.Number(5.0),
                p[1].id to PropertyValue.Choice(setOf(p[1].options[0].id)),
                p[2].id to PropertyValue.Bool(true),
            ),
        )
        val draft = run.toDraft()
        val morning = draft.properties[1].options[0]
        val edited = draft.copy(
            properties = listOf(
                draft.properties[1].copy(
                    name = "Daytime",
                    options = listOf(OptionDraft(label = "Night"), morning.copy(label = "Early")),
                ),
                draft.properties[0].copy(unit = "mi", archived = true),
                PropertyDraft(name = "Mood", kind = PropertyKind.TEXT),
            ),
        )
        val updated = (t.eventTypes.update(run.id, edited) as SaveEventTypeResult.Success).eventType
        assertEquals(listOf("Daytime", "Distance", "Mood"), updated.properties.map { it.name })
        assertEquals(p[1].id, updated.properties[0].id)
        assertEquals(listOf("Night", "Early"), updated.properties[0].options.map { it.label })
        assertEquals(morning.id, updated.properties[0].options[1].id)
        assertEquals("mi", updated.properties[1].unit)
        assertTrue(updated.properties[1].archived)
        assertEquals(listOf("Daytime", "Mood"), updated.activeProperties.map { it.name })
        assertEquals(
            mapOf(p[0].id to PropertyValue.Number(5.0), p[1].id to PropertyValue.Choice(setOf(morning.id!!))),
            entry(10, run.id).values,
        )
        // Removing the selected option removes the selection.
        val withoutEarly = updated.toDraft().let { d ->
            d.copy(
                properties = d.properties.mapIndexed { i, prop ->
                    if (i ==
                        0
                    ) {
                        prop.copy(options = prop.options.take(1))
                    } else {
                        prop
                    }
                },
            )
        }
        t.eventTypes.update(run.id, withoutEarly)
        assertEquals(mapOf(p[0].id to PropertyValue.Number(5.0)), entry(10, run.id).values)
    }

    @Test fun `observers re-emit when properties or values change`() = runTest {
        val run = createRun()
        t.eventTypes.observeEventType(run.id).test {
            assertEquals(6, awaitItem()?.properties?.size)
            t.eventTypes.update(run.id, run.toDraft().copy(properties = emptyList()))
            assertEquals(0, awaitItem()?.properties?.size)
        }
        val distance = PropertyDraft(name = "Distance", kind = PropertyKind.NUMBER)
        val typed = (
            t.eventTypes.update(
                run.id,
                runDraft.copy(properties = listOf(distance)),
            ) as SaveEventTypeResult.Success
            )
            .eventType
        t.dayEntries.setState(10, typed.id, EntryState.HAPPENED)
        t.dayEntries.observeDay(10).test {
            assertTrue(awaitItem().single().values.isEmpty())
            val values = mapOf(typed.properties[0].id to PropertyValue.Number(2.0))
            t.dayEntries.upsertDetails(10, typed.id, values = values)
            assertEquals(values, awaitItem().single().values)
        }
    }

    @Test fun `deleting the type cascades to properties and values`() = runTest {
        val run = createRun()
        t.dayEntries.upsertDetails(10, run.id, values = mapOf(run.properties[0].id to PropertyValue.Number(5.0)))
        t.eventTypes.delete(run.id)
        val counts = listOf(
            "event_property",
            "property_option",
            "entry_value",
            "entry_choice",
            "day_entry",
        ).map { table ->
            t.db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use { c ->
                c.moveToFirst()
                c.getInt(0)
            }
        }
        assertEquals(listOf(0, 0, 0, 0, 0), counts)
    }
}
