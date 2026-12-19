package dev.vmikk.eventtracker.ui.day

import java.text.NumberFormat
import java.util.Locale

/**
 * Parses a user-typed decimal number. Accepts `,` or `.` as decimal separator and surrounding whitespace.
 * Returns null for blank, malformed, non-finite or negative input.
 */
fun parseDecimal(text: String): Double? {
    val normalized = text.trim().replace(',', '.')
    if (normalized.isEmpty()) return null
    val value = normalized.toDoubleOrNull() ?: return null
    return value.takeIf { it.isFinite() && it >= 0.0 }
}

/** True when [text] is empty (no value) or a valid number according to [parseDecimal]. */
fun isValidDecimalInput(text: String): Boolean = text.isBlank() || parseDecimal(text) != null

/** Locale-aware display form of [value] (no grouping, at most two decimals): `5`, `5.5`, `0.25`. */
fun formatNumber(value: Double, locale: Locale = Locale.getDefault()): String =
    NumberFormat.getNumberInstance(locale).apply {
        isGroupingUsed = false
        maximumFractionDigits = MAX_FRACTION_DIGITS
    }.format(value)

/** Form of [value] suitable for an editable field: empty for null, otherwise plain `.`-separated text. */
fun formatForInput(value: Double?): String = when {
    value == null -> ""
    value % 1.0 == 0.0 -> value.toLong().toString()
    else -> value.toBigDecimal().stripTrailingZeros().toPlainString()
}

private const val MAX_FRACTION_DIGITS = 2

private const val MINUTES_PER_HOUR = 60
private const val MAX_DURATION_HOURS = 9_999
private val CLOCK_DURATION = Regex("""(\d{1,4}):(\d{1,2})""")
private val WORDS_DURATION = Regex("""(?:(\d{1,4})\s*h(?:ours?|rs?)?)?\s*(?:(\d{1,4})\s*m(?:in(?:ute)?s?)?)?""")

/**
 * Parses a typed duration into whole minutes. Accepts plain minutes (`90`), `h:mm` (`1:30`) and word forms
 * (`1h 30m`, `1h`, `45m`, `1 hour 30 minutes`). Returns null for blank or malformed input.
 */
fun parseDurationMinutes(text: String): Int? {
    val input = text.trim().lowercase()
    if (input.isEmpty()) return null
    if (input.all(Char::isDigit)) return input.toIntOrNull()
    CLOCK_DURATION.matchEntire(input)?.let { match ->
        val (hours, minutes) = match.destructured
        return if (minutes.toInt() < MINUTES_PER_HOUR) hours.toInt() * MINUTES_PER_HOUR + minutes.toInt() else null
    }
    val match = WORDS_DURATION.matchEntire(input) ?: return null
    val hours = match.groupValues[1].toIntOrNull()
    val minutes = match.groupValues[2].toIntOrNull()
    if (hours == null && minutes == null) return null
    return (hours ?: 0).coerceAtMost(MAX_DURATION_HOURS) * MINUTES_PER_HOUR + (minutes ?: 0)
}

/** Editable form of [minutes]: empty for null, plain minutes below an hour, otherwise `h:mm`. Round-trips via [parseDurationMinutes]. */
fun formatDurationForInput(minutes: Int?): String = when {
    minutes == null -> ""
    minutes < MINUTES_PER_HOUR -> minutes.toString()
    else -> "${minutes / MINUTES_PER_HOUR}:${(minutes % MINUTES_PER_HOUR).toString().padStart(2, '0')}"
}
