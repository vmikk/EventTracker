package dev.vmikk.eventtracker.data.db

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import dev.vmikk.eventtracker.data.db.migration.LEGACY_VALUE_PROPERTY_PREFIX
import dev.vmikk.eventtracker.data.db.migration.Migration1To2
import dev.vmikk.eventtracker.data.repo.RoomDayEntryRepository
import dev.vmikk.eventtracker.data.repo.RoomEventTypeRepository
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.domain.model.PropertyValue
import dev.vmikk.eventtracker.testing.fixedClock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class Migration1To2Test {
    private val dbName = "migration-test"
    private val migration = Migration1To2(numberName = "Value", durationName = "Duration")

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test
    fun `v1 values become properties and entry values`() = runTest {
        helper.createDatabase(dbName, 1).use { db ->
            fun type(id: String, kind: String, unit: String?, order: Int) = db.execSQL(
                "INSERT INTO event_type (id, name, emoji, color, category_id, value_kind, value_unit, sort_order, " +
                    "archived, created_at, updated_at) VALUES (?, ?, NULL, 1, NULL, ?, ?, ?, 0, 5, 6)",
                arrayOf<Any?>(id, id.uppercase(), kind, unit, order),
            )
            type("run", "NUMBER", "km", 0)
            type("read", "DURATION", null, 1)
            type("beer", "NONE", "unused", 2)
            type("blank", "NUMBER", " ", 3)
            fun entry(day: Long, typeId: String, state: String, value: Double?, note: String? = null) = db.execSQL(
                "INSERT INTO day_entry (epoch_day, event_type_id, state, count, value, note, updated_at) " +
                    "VALUES (?, ?, ?, 2, ?, ?, 7)",
                arrayOf<Any?>(day, typeId, state, value, note),
            )
            entry(1, "run", "HAPPENED", 5.5, "nice")
            entry(2, "run", "HAPPENED", null)
            entry(3, "run", "NOT_HAPPENED", 9.0)
            entry(1, "read", "HAPPENED", 29.6)
            entry(1, "beer", "HAPPENED", 3.0)
        }

        helper.runMigrationsAndValidate(dbName, 2, true, migration).close()

        val db = Room.databaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            AppDatabase::class.java,
            dbName,
        ).addMigrations(migration).allowMainThreadQueries().build()
        try {
            val clock = fixedClock()
            val types = RoomEventTypeRepository(
                db,
                db.eventTypeDao(),
                db.categoryDao(),
                db.dayEntryDao(),
                db.propertyDao(),
                clock,
            )
            val entries = RoomDayEntryRepository(db, db.dayEntryDao(), db.entryValueDao(), db.propertyDao(), clock)

            val byId = types.observeEventTypes().first().associateBy { it.id }
            assertEquals(listOf("run", "read", "beer", "blank"), byId.keys.toList())
            val run = byId.getValue("run").properties.single()
            assertEquals(LEGACY_VALUE_PROPERTY_PREFIX + "run", run.id)
            assertEquals("Value", run.name)
            assertEquals(PropertyKind.NUMBER, run.kind)
            assertEquals("km", run.unit)
            val read = byId.getValue("read").properties.single()
            assertEquals("Duration", read.name)
            assertEquals(PropertyKind.DURATION, read.kind)
            assertEquals(null, read.unit)
            assertTrue(byId.getValue("beer").properties.isEmpty())
            assertEquals(null, byId.getValue("blank").properties.single().unit)

            val day1 = entries.observeDay(1).first().associateBy { it.eventTypeId }
            assertEquals(mapOf(run.id to PropertyValue.Number(5.5)), day1.getValue("run").values)
            assertEquals("nice", day1.getValue("run").note)
            assertEquals(2, day1.getValue("run").count)
            assertEquals(mapOf(read.id to PropertyValue.Duration(30)), day1.getValue("read").values)
            assertTrue(day1.getValue("beer").values.isEmpty())
            assertTrue(entries.observeDay(2).first().single().values.isEmpty())
            val notHappened = entries.observeDay(3).first().single()
            assertEquals(EntryState.NOT_HAPPENED, notHappened.state)
            assertTrue(notHappened.values.isEmpty())

            // Foreign keys still work after the table rebuild: deleting a type cascades to entries and values.
            types.delete("run")
            assertTrue(entries.observeDay(1).first().none { it.eventTypeId == "run" })
            db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM entry_value").use {
                it.moveToFirst()
                assertEquals(1, it.getInt(0))
            }
        } finally {
            db.close()
        }
    }
}
