package dev.vmikk.eventtracker.ui.types

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.ui.theme.TrackerTheme

/** Confirmation stating how many entries [PendingDeleteUi.type] deletion removes. */
@Composable
fun DeleteTypeDialog(pending: PendingDeleteUi, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.types_delete_title)) },
        text = {
            Text(
                pluralStringResource(
                    R.plurals.types_delete_message,
                    pending.entryCount,
                    pending.type.name,
                    pending.entryCount,
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.types_delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.types_cancel)) }
        },
    )
}

/** Asks for a category name; blank input is rejected by the ViewModel, so the button just forwards the text. */
@Composable
fun NewCategoryDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.types_category_new_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.types_category_new_name)) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }) { Text(stringResource(R.string.types_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.types_cancel)) }
        },
    )
}

@PreviewLightDark
@Composable
private fun DeleteTypeDialogPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface {
            DeleteTypeDialog(
                pending = PendingDeleteUi(previewType("1", "Running", "🏃"), entryCount = 42),
                onConfirm = {},
                onDismiss = {},
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun NewCategoryDialogPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface { NewCategoryDialog(onConfirm = {}, onDismiss = {}) }
    }
}
