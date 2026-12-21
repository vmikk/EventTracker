package dev.vmikk.eventtracker.ui.calendar

import android.content.res.Resources
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.EntryState
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Spoken description of a day cell, e.g. "Tuesday, 17 December, today, selected: Workout happened, Dentist". */
internal fun describeDay(
    resources: Resources,
    cell: DayCellUi,
    locale: Locale = Locale.getDefault(),
    selected: Boolean = false,
): String {
    val date = DateTimeFormatter.ofPattern("EEEE, d MMMM", locale).format(cell.date)
    val today = if (cell.isToday) resources.getString(R.string.calendar_cd_today, date) else date
    val label = if (selected) resources.getString(R.string.calendar_cd_selected, today) else today
    // Every entry is read, also those hidden behind "+N" ([DayCellUi.hiddenMarkers]); a count stands in only for
    // hidden entries the UI model does not carry (hand-built cells).
    val unknownHidden = (cell.overflowCount - cell.hiddenMarkers.size).coerceAtLeast(0)
    val parts = (cell.markers + cell.hiddenMarkers).map { it.describe(resources) } +
        listOfNotNull(
            unknownHidden.takeIf { it > 0 }
                ?.let { resources.getQuantityString(R.plurals.calendar_cd_more, it, it) },
        )
    val content = if (parts.isEmpty()) {
        resources.getString(R.string.calendar_cd_no_entries)
    } else {
        parts.joinToString(", ")
    }
    return resources.getString(R.string.calendar_cd_day, label, content)
}

private fun MarkerUi.describe(resources: Resources): String = when (this) {
    is MarkerUi.Event -> resources.getString(
        if (state == EntryState.HAPPENED) R.string.calendar_cd_happened else R.string.calendar_cd_not_happened,
        name,
    )

    is MarkerUi.Custom -> text
}
