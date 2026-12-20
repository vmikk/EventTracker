package dev.vmikk.eventtracker.domain.backup

import java.time.LocalDate

/** Entry point for the UI (and later the backup worker): builds, opens and restores backups. */
interface BackupService {
    /**
     * A complete backup file (container format, gzip; encrypted with [passphrase] when non-null) including portable
     * settings. Wipe [passphrase] after the call; the service does not keep it.
     */
    suspend fun createBackup(passphrase: CharArray?): ByteArray

    /**
     * Human-readable export: pretty, unencrypted, uncompressed JSON of the same document. With [range], only day and
     * custom entries inside it (inclusive) are included; all types/categories always are.
     */
    suspend fun exportJson(range: ClosedRange<LocalDate>? = null): ByteArray

    /**
     * Reads a backup container, a gzip'd JSON or a plain JSON document, then validates it.
     * @throws BackupException with PASSPHRASE_REQUIRED / WRONG_PASSPHRASE / CORRUPT / NOT_A_BACKUP / NEWER_FORMAT /
     *   INVALID_CONTENT.
     */
    suspend fun open(bytes: ByteArray, passphrase: CharArray?): OpenedBackup

    /** Restores [backup]; REPLACE also applies its portable settings. */
    suspend fun restore(backup: OpenedBackup, mode: RestoreMode): RestoreSummary
}
