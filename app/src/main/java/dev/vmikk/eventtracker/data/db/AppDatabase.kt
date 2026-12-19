package dev.vmikk.eventtracker.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import dev.vmikk.eventtracker.data.db.entity.CategoryEntity
import dev.vmikk.eventtracker.data.db.entity.CustomEntryEntity
import dev.vmikk.eventtracker.data.db.entity.DayEntryEntity
import dev.vmikk.eventtracker.data.db.entity.EventTypeEntity

/**
 * Schema v1. Schemas are exported to `app/schemas/`; every future version bump must add an
 * `autoMigrations` entry (or a manual migration with a test).
 * DAOs are added in M1.
 */
@Database(
    entities = [
        EventTypeEntity::class,
        CategoryEntity::class,
        DayEntryEntity::class,
        CustomEntryEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    companion object {
        const val NAME = "tracker.db"
    }
}
