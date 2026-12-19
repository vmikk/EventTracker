package dev.vmikk.eventtracker.data.db.migration

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Deterministic id of the property created from a v1 type's single value: `v1value-<typeId>`. */
const val LEGACY_VALUE_PROPERTY_PREFIX = "v1value-"

/**
 * v1 → v2: introduces event properties (docs/data-model.md). Each v1 type with `value_kind` NUMBER / DURATION gets
 * one property of the same kind (named [numberName] / [durationName], NUMBER keeps the unit); non-null values of
 * HAPPENED entries move to `entry_value` (durations rounded to whole minutes). `event_type` and `day_entry` are then
 * rebuilt without the old columns (no `DROP COLUMN` on API 33's SQLite).
 *
 * Room runs migrations before enabling `foreign_keys`, so dropping/renaming parent tables does not cascade.
 */
class Migration1To2(private val numberName: String, private val durationName: String) : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        createPropertyTables(db)
        db.execSQL(
            """
            INSERT INTO event_property (id, event_type_id, name, kind, unit, sort_order, archived, config,
                created_at, updated_at)
            SELECT '$LEGACY_VALUE_PROPERTY_PREFIX' || id, id,
                CASE value_kind WHEN 'DURATION' THEN ? ELSE ? END,
                value_kind,
                CASE WHEN value_kind = 'NUMBER' AND TRIM(COALESCE(value_unit, '')) != '' THEN value_unit END,
                0, 0, NULL, created_at, updated_at
            FROM event_type WHERE value_kind IN ('NUMBER', 'DURATION')
            """.trimIndent(),
            arrayOf<Any?>(durationName, numberName),
        )
        db.execSQL(
            """
            INSERT INTO entry_value (epoch_day, event_type_id, property_id, num_value, text_value)
            SELECT d.epoch_day, d.event_type_id, '$LEGACY_VALUE_PROPERTY_PREFIX' || d.event_type_id,
                CASE t.value_kind WHEN 'DURATION' THEN ROUND(d.value) ELSE d.value END, NULL
            FROM day_entry d JOIN event_type t ON t.id = d.event_type_id
            WHERE d.value IS NOT NULL AND d.state = 'HAPPENED' AND t.value_kind IN ('NUMBER', 'DURATION')
            """.trimIndent(),
        )
        rebuildEventType(db)
        rebuildDayEntry(db)
    }

    private fun createPropertyTables(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `event_property` (`id` TEXT NOT NULL, `event_type_id` TEXT NOT NULL, " +
                "`name` TEXT NOT NULL, `kind` TEXT NOT NULL, `unit` TEXT, `sort_order` INTEGER NOT NULL, " +
                "`archived` INTEGER NOT NULL, `config` TEXT, `created_at` INTEGER NOT NULL, " +
                "`updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`event_type_id`) " +
                "REFERENCES `event_type`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_event_property_event_type_id` ON `event_property` (`event_type_id`)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `property_option` (`id` TEXT NOT NULL, `property_id` TEXT NOT NULL, " +
                "`label` TEXT NOT NULL, `sort_order` INTEGER NOT NULL, `archived` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`), FOREIGN KEY(`property_id`) REFERENCES `event_property`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_property_option_property_id` ON `property_option` (`property_id`)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `entry_value` (`epoch_day` INTEGER NOT NULL, `event_type_id` TEXT NOT NULL, " +
                "`property_id` TEXT NOT NULL, `num_value` REAL, `text_value` TEXT, " +
                "PRIMARY KEY(`epoch_day`, `event_type_id`, `property_id`), " +
                "FOREIGN KEY(`epoch_day`, `event_type_id`) REFERENCES `day_entry`(`epoch_day`, `event_type_id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`property_id`) " +
                "REFERENCES `event_property`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_entry_value_property_id` ON `entry_value` (`property_id`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `entry_choice` (`epoch_day` INTEGER NOT NULL, " +
                "`event_type_id` TEXT NOT NULL, `property_id` TEXT NOT NULL, `option_id` TEXT NOT NULL, " +
                "PRIMARY KEY(`epoch_day`, `event_type_id`, `property_id`, `option_id`), " +
                "FOREIGN KEY(`epoch_day`, `event_type_id`) REFERENCES `day_entry`(`epoch_day`, `event_type_id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`property_id`) " +
                "REFERENCES `event_property`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`option_id`) REFERENCES `property_option`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_entry_choice_property_id` ON `entry_choice` (`property_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_entry_choice_option_id` ON `entry_choice` (`option_id`)")
    }

    private fun rebuildEventType(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE `_new_event_type` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `emoji` TEXT, " +
                "`color` INTEGER NOT NULL, `category_id` TEXT, `sort_order` INTEGER NOT NULL, " +
                "`archived` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`), FOREIGN KEY(`category_id`) REFERENCES `category`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE SET NULL )",
        )
        db.execSQL(
            "INSERT INTO `_new_event_type` (id, name, emoji, color, category_id, sort_order, archived, created_at, " +
                "updated_at) SELECT id, name, emoji, color, category_id, sort_order, archived, created_at, " +
                "updated_at FROM `event_type`",
        )
        db.execSQL("DROP TABLE `event_type`")
        db.execSQL("ALTER TABLE `_new_event_type` RENAME TO `event_type`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_event_type_category_id` ON `event_type` (`category_id`)")
    }

    private fun rebuildDayEntry(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE `_new_day_entry` (`epoch_day` INTEGER NOT NULL, `event_type_id` TEXT NOT NULL, " +
                "`state` TEXT NOT NULL, `count` INTEGER NOT NULL DEFAULT 1, `note` TEXT, " +
                "`updated_at` INTEGER NOT NULL, PRIMARY KEY(`epoch_day`, `event_type_id`), " +
                "FOREIGN KEY(`event_type_id`) REFERENCES `event_type`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL(
            "INSERT INTO `_new_day_entry` (epoch_day, event_type_id, state, count, note, updated_at) " +
                "SELECT epoch_day, event_type_id, state, count, note, updated_at FROM `day_entry`",
        )
        db.execSQL("DROP TABLE `day_entry`")
        db.execSQL("ALTER TABLE `_new_day_entry` RENAME TO `day_entry`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_day_entry_epoch_day` ON `day_entry` (`epoch_day`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_day_entry_event_type_id` ON `day_entry` (`event_type_id`)")
    }
}
