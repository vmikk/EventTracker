package dev.vmikk.eventtracker.ui.day

import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import java.time.LocalDate

/**
 * CONTRACT (T1.1) — implementation is T1.4. Modal bottom sheet for one day. The caller owns [date]
 * (prev/next arrows call [onDateChange]); all edits persist immediately via [DaySheetViewModel].
 */
@Composable
fun DaySheet(
    date: LocalDate,
    onDateChange: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    onManageEventTypes: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DaySheetViewModel = hiltViewModel(),
) {
    ModalBottomSheet(onDismissRequest = onDismiss, modifier = modifier) {}
}
