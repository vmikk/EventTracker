package dev.vmikk.eventtracker.ui.backup

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.backup.BackupIssue
import dev.vmikk.eventtracker.domain.model.BackupFrequency

/** "Action needed" card, only for an unresolved [BackupIssue]. */
internal fun LazyListScope.actionNeededItem(state: BackupUiState, actions: BackupActions) {
    val issue = state.autoBackup.issue ?: return
    item(key = "action-needed") { ActionNeededCard(issue, actions) }
}

@Composable
internal fun ActionNeededCard(issue: BackupIssue, actions: BackupActions, modifier: Modifier = Modifier) {
    val (text, fix) = when (issue) {
        BackupIssue.DRIVE_AUTH_REQUIRED ->
            R.string.backup_issue_drive_auth to (R.string.backup_drive_reconnect to actions.onConnectDrive)

        BackupIssue.DRIVE_NOT_CONFIGURED -> R.string.backup_issue_drive_not_configured to null

        BackupIssue.DRIVE_NO_SPACE -> R.string.backup_issue_drive_no_space to null

        BackupIssue.FOLDER_UNAVAILABLE ->
            R.string.backup_issue_folder to (R.string.backup_choose_folder to actions.onChooseFolder)

        BackupIssue.PASSPHRASE_UNAVAILABLE ->
            R.string.backup_issue_passphrase to (R.string.backup_issue_set_passphrase to actions.onChangePassphrase)
    }
    Card(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Text(
            text = stringResource(R.string.backup_issue_title),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
        )
        Text(
            text = stringResource(text),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        if (fix != null) {
            TextButton(onClick = fix.second, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp)) {
                Text(stringResource(fix.first))
            }
        } else {
            Spacer(Modifier.height(8.dp))
        }
    }
}

/**
 * "Automatic backup" section. [onAutoBackupChange] is wired by the screen (which also asks for the notification
 * permission when the switch is turned on).
 */
internal fun LazyListScope.autoBackupSection(state: BackupUiState, actions: BackupActions) {
    val auto = state.autoBackup
    item { SectionHeader(stringResource(R.string.backup_section_auto)) }
    item {
        ListItem(
            checked = auto.enabled,
            onCheckedChange = actions.onAutoBackupChange,
            enabled = auto.available,
            supportingContent = if (auto.available) {
                null
            } else {
                { Text(stringResource(R.string.backup_auto_unavailable)) }
            },
            leadingContent = { Icon(Icons.Outlined.Schedule, contentDescription = null) },
            trailingContent = { Switch(checked = auto.enabled, onCheckedChange = null, enabled = auto.available) },
        ) {
            Text(stringResource(R.string.backup_auto_switch))
        }
    }
    if (auto.enabled) {
        item {
            val options = BackupFrequency.entries
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                options.forEachIndexed { index, frequency ->
                    SegmentedButton(
                        selected = auto.frequency == frequency,
                        onClick = { actions.onBackupFrequencyChange(frequency) },
                        shape = SegmentedButtonDefaults.itemShape(index, options.size),
                    ) {
                        Text(
                            stringResource(
                                when (frequency) {
                                    BackupFrequency.DAILY -> R.string.backup_auto_daily
                                    BackupFrequency.WEEKLY -> R.string.backup_auto_weekly
                                },
                            ),
                        )
                    }
                }
            }
        }
    }
}
