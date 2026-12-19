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
