package dev.vmikk.eventtracker.ui.export

import dev.vmikk.eventtracker.domain.export.ExportFormat
import java.time.LocalDate

/** One-shot snackbar messages, consumed with `onMessageShown`. */
enum class ExportMessage { EXPORTED, FAILED }

/**
 * @property range the chosen custom date range; null = all time.
 * @property today latest selectable date of the range picker.
 */
data class ExportUiState(
    val format: ExportFormat = ExportFormat.JSON,
    val range: ClosedRange<LocalDate>? = null,
    val today: LocalDate = LocalDate.now(),
    val busy: Boolean = false,
    val message: ExportMessage? = null,
)
