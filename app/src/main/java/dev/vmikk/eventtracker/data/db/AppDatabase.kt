package dev.vmikk.eventtracker.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import dev.vmikk.eventtracker.data.db.dao.BackupDao
import dev.vmikk.eventtracker.data.db.dao.CategoryDao
import dev.vmikk.eventtracker.data.db.dao.CustomEntryDao
import dev.vmikk.eventtracker.data.db.dao.DayEntryDao
import dev.vmikk.eventtracker.data.db.dao.EntryValueDao
import dev.vmikk.eventtracker.data.db.dao.EventTypeDao
import dev.vmikk.eventtracker.data.db.dao.PropertyDao
import dev.vmikk.eventtracker.data.db.entity.CategoryEntity
import dev.vmikk.eventtracker.data.db.entity.CustomEntryEntity
import dev.vmikk.eventtracker.data.db.entity.DayEntryEntity
import dev.vmikk.eventtracker.data.db.entity.EntryChoiceEntity
import dev.vmikk.eventtracker.data.db.entity.EntryValueEntity
import dev.vmikk.eventtracker.data.db.entity.EventPropertyEntity
import dev.vmikk.eventtracker.data.db.entity.EventTypeEntity
import dev.vmikk.eventtracker.data.db.entity.PropertyOptionEntity

/**
 * Schema v2 (event properties, see docs/data-model.md). v1→v2: [dev.vmikk.eventtracker.data.db.migration.Migration1To2].
 * Schemas are exported to `app/schemas/`; every future version bump must add an
 * `autoMigrations` entry (or a manual migration with a test).
 */
@Database(
    entities = [
        EventTypeEntity::class,
        CategoryEntity::class,
        DayEntryEntity::class,
        CustomEntryEntity::class,
        EventPropertyEntity::class,
        PropertyOptionEntity::class,
        EntryValueEntity::class,
        EntryChoiceEntity::class,
    ],
    version = AppDatabase.VERSION,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun eventTypeDao(): EventTypeDao

    abstract fun categoryDao(): CategoryDao

    abstract fun dayEntryDao(): DayEntryDao

    abstract fun customEntryDao(): CustomEntryDao

    abstract fun propertyDao(): PropertyDao

    abstract fun entryValueDao(): EntryValueDao

    abstract fun backupDao(): BackupDao

    companion object {
        const val NAME = "tracker.db"
        const val VERSION = 2
    }
}
