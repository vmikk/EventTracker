package dev.vmikk.eventtracker.screenshots

import androidx.compose.ui.test.junit4.v2.createComposeRule
import dev.vmikk.eventtracker.domain.backup.BackupFile
import dev.vmikk.eventtracker.domain.backup.BackupIssue
import dev.vmikk.eventtracker.domain.backup.DestinationProblem
import dev.vmikk.eventtracker.ui.backup.AutoBackupState
import dev.vmikk.eventtracker.ui.backup.BackupActions
import dev.vmikk.eventtracker.ui.backup.BackupContent
import dev.vmikk.eventtracker.ui.backup.BackupItem
import dev.vmikk.eventtracker.ui.backup.BackupSource
import dev.vmikk.eventtracker.ui.backup.DriveState
import dev.vmikk.eventtracker.ui.backup.previewState
import dev.vmikk.eventtracker.ui.backup.previewTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screenshots of the backup screen states (tall window so every section is composed). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h1900dp-xxhdpi")
class BackupScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun driveItem(id: String, name: String) =
        BackupItem(BackupFile(id, name, 24_576, previewTime, deviceName = "Pixel 8"), previewTime, BackupSource.DRIVE)

    private val connectedDrive = DriveState(
        account = "me@example.com",
        lastBackupAt = previewTime,
        backups = listOf(
            driveItem("d1", "eventtracker-2026-12-19-210000.etbk"),
            driveItem("d2", "eventtracker-2026-12-18-210000.etbk"),
        ),
    )

    @Test
    fun backup_not_configured() = shoot("backup_not_configured") {
        BackupContent(previewState(folder = false), BackupActions.None)
    }

    @Test
    fun backup_drive_connected() = shoot("backup_drive_connected") {
        BackupContent(
            previewState(encrypted = true).copy(
                drive = connectedDrive,
                autoBackup = AutoBackupState(enabled = true, available = true),
            ),
            BackupActions.None,
        )
    }

    @Test
    fun backup_action_needed() = shoot("backup_action_needed") {
        BackupContent(
            previewState().copy(
                drive = connectedDrive.copy(backups = emptyList(), backupsError = DestinationProblem.AUTH_REQUIRED),
                autoBackup = AutoBackupState(enabled = true, available = true, issue = BackupIssue.DRIVE_AUTH_REQUIRED),
            ),
            BackupActions.None,
        )
    }
}
