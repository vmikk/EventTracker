package dev.vmikk.eventtracker.ui.backup

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import dev.vmikk.eventtracker.domain.backup.BackupFile
import dev.vmikk.eventtracker.domain.backup.BackupIssue
import dev.vmikk.eventtracker.domain.backup.DestinationProblem
import dev.vmikk.eventtracker.ui.theme.TrackerTheme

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

@Composable
private fun PreviewHost(state: BackupUiState) {
    TrackerTheme(dynamicColor = false) {
        Surface { BackupContent(state, BackupActions.None) }
    }
}

@PreviewLightDark
@Composable
private fun DriveNotConnectedPreview() = PreviewHost(previewState(folder = false))

@PreviewLightDark
@Composable
private fun DriveConnectingPreview() =
    PreviewHost(previewState(folder = false).copy(drive = DriveState(connecting = true)))

@PreviewLightDark
@Composable
private fun DriveConnectedPreview() = PreviewHost(
    previewState().copy(
        drive = connectedDrive,
        autoBackup = AutoBackupState(available = true),
    ),
)

@PreviewLightDark
@Composable
private fun DriveNotConfiguredPreview() = PreviewHost(
    previewState(folder = false).copy(drive = DriveState(connectError = DestinationProblem.NOT_CONFIGURED)),
)

@PreviewLightDark
@Composable
private fun ActionNeededPreview() = PreviewHost(
    previewState().copy(
        drive = connectedDrive.copy(backups = emptyList(), backupsError = DestinationProblem.AUTH_REQUIRED),
        autoBackup = AutoBackupState(enabled = true, available = true, issue = BackupIssue.DRIVE_AUTH_REQUIRED),
    ),
)

@PreviewLightDark
@Composable
private fun AutoBackupEnabledPreview() = PreviewHost(
    previewState().copy(drive = connectedDrive, autoBackup = AutoBackupState(enabled = true, available = true)),
)
