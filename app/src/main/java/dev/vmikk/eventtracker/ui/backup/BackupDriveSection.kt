package dev.vmikk.eventtracker.ui.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.backup.DestinationProblem

/** "Google Drive" section: connect / account + last backup + disconnect. */
internal fun LazyListScope.driveSection(state: BackupUiState, actions: BackupActions) {
    item { SectionHeader(stringResource(R.string.backup_section_drive)) }
    val drive = state.drive
    if (drive.connected) {
        item {
            ListItem(
                supportingContent = {
                    Text(
                        drive.lastBackupAt?.let {
                            stringResource(R.string.backup_drive_last, formatDateTime(it, state.zone))
                        } ?: stringResource(R.string.backup_drive_never),
                    )
                },
                leadingContent = { Icon(Icons.Outlined.Cloud, contentDescription = null) },
            ) {
                Text(drive.account.orEmpty())
            }
        }
        item {
            // Own row (not trailing content): a long account name keeps the full width at large font scales.
            TextButton(
                onClick = actions.onDisconnectDrive,
                enabled = !state.busy,
                modifier = Modifier.padding(horizontal = 8.dp),
            ) {
                Text(stringResource(R.string.backup_drive_disconnect))
            }
        }
    } else {
        item {
            Text(
                text = stringResource(R.string.backup_drive_explanation),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        drive.connectError?.let { problem ->
            item {
                Text(
                    text = stringResource(connectErrorText(problem)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
        item {
            Button(
                onClick = actions.onConnectDrive,
                enabled = !drive.connecting,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (drive.connecting) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(
                        stringResource(
                            if (drive.connecting) R.string.backup_drive_connecting else R.string.backup_drive_connect,
                        ),
                    )
                }
            }
        }
    }
}

private fun connectErrorText(problem: DestinationProblem): Int = when (problem) {
    DestinationProblem.NOT_CONFIGURED -> R.string.backup_drive_error_not_configured
    DestinationProblem.TRANSIENT -> R.string.backup_drive_error_transient
    else -> R.string.backup_drive_error_failed
}
