package dev.vmikk.eventtracker.domain.backup

import java.time.Instant

/** Database side of backups: a consistent snapshot of all tracked data, and restore. Settings are not handled here. */
interface BackupRepository {
    /**
     * All categories, event types (incl. archived, with properties/options incl. archived), day entries with values,
     * and custom entries, read in ONE transaction. `settings` and `app` are left null for the caller to fill.
     */
    suspend fun snapshot(exportedAt: Instant): BackupDocument

    /**
     * Validates [document] completely ([validateBackup]) and then writes it in ONE Room transaction; on any problem
     * nothing is written and [BackupException] is thrown (INVALID_CONTENT / NOT_A_BACKUP / NEWER_FORMAT).
     * Observing flows update live; no restart needed.
     *
     * REPLACE: delete all categories, event types (cascades properties, options, entries, values) and custom entries,
     * then insert everything from the backup with ids preserved.
     *
     * MERGE (import into existing data):
     * - Category: matched by id, else by name (case-insensitive); unmatched are inserted. Existing ones keep their fields.
     * - Event type: matched by id, else by name (case-insensitive, also against archived). Unmatched → inserted with
     *   its properties/options (ids preserved). Matched → fields updated from the backup only if the backup's
     *   `updatedAt` is newer. Its properties are matched by id, else by name (case-insensitive) AND same kind; options
     *   by id, else by label (case-insensitive); unmatched properties/options are added (appended to sort order).
     *   A property matched by id but with a different kind → INVALID_CONTENT.
     * - Day entry (date + mapped type id): absent → inserted; present → the one with the newer `updatedAt` wins,
     *   including its values (values are mapped onto the matched property/option ids).
     * - Custom entry: skipped if the same id exists, or an entry with the same date and normalized text exists.
     *
     * Values that do not fit their (mapped) property are dropped and counted in [RestoreSummary.droppedValues].
     */
    suspend fun restore(document: BackupDocument, mode: RestoreMode): RestoreSummary
}
