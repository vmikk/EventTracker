package dev.vmikk.eventtracker.ui.calendar

import dev.vmikk.eventtracker.domain.model.EventType
import java.time.LocalDate

/** Long-press quick action menu of one day: one entry per quick type. */
data class QuickMenuUi(
    val date: LocalDate,
    val items: List<QuickMenuItemUi>,
)

/** [happened] decides between "Mark <name>" and "Unmark <name>". */
data class QuickMenuItemUi(
    val type: EventType,
    val happened: Boolean,
)
