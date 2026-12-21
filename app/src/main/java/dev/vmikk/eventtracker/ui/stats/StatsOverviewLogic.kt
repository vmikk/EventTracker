package dev.vmikk.eventtracker.ui.stats

import androidx.compose.material3.SelectableDates
import dev.vmikk.eventtracker.domain.stats.CustomFrequency
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Number of "Other events" shown before the user expands the list. */
const val COLLAPSED_CUSTOM_COUNT = 10

/** At most [COLLAPSED_CUSTOM_COUNT] rows unless [showAll]. */
fun visibleCustomFrequencies(all: List<CustomFrequency>, showAll: Boolean): List<CustomFrequency> =
    if (showAll) all else all.take(COLLAPSED_CUSTOM_COUNT)

/** What a horizontal swipe on the stats content does. */
enum class SwipeAction { PREVIOUS, NEXT }

/** Drag distance (px) needed to count as a swipe. */
const val SWIPE_THRESHOLD_PX = 120f

/** Dragging right (positive) goes to the previous period, left (negative) to the next one; small drags do nothing. */
fun swipeAction(totalDrag: Float, threshold: Float = SWIPE_THRESHOLD_PX): SwipeAction? = when {
    totalDrag >= threshold -> SwipeAction.PREVIOUS
    totalDrag <= -threshold -> SwipeAction.NEXT
    else -> null
}

/** Material date pickers work with UTC midnight timestamps. */
fun LocalDate.toPickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

/** Converts a date picker's UTC epoch-milliseconds value to a [LocalDate]. */
fun pickerMillisToDate(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()

/** The range chosen in the picker; a lone start date means a single-day range. Null when nothing is selected. */
fun pickedRange(startMillis: Long?, endMillis: Long?): Pair<LocalDate, LocalDate>? {
    val start = startMillis?.let(::pickerMillisToDate) ?: return null
    val end = endMillis?.let(::pickerMillisToDate) ?: start
    return start to end
}

/** Dates after [today] cannot be picked. */
class UpToDate(private val today: LocalDate) : SelectableDates {
    override fun isSelectableDate(utcTimeMillis: Long): Boolean = !pickerMillisToDate(utcTimeMillis).isAfter(today)

    override fun isSelectableYear(year: Int): Boolean = year <= today.year
}
