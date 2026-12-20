package dev.vmikk.eventtracker.ui.stats

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.stats.PeriodKind
import dev.vmikk.eventtracker.domain.stats.StatsPeriod
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * Human label of [period]: MONTH "December 2026", YEAR "2026", WEEK/CUSTOM a date range ("Dec 14, 2026 – Dec 20, 2026",
 * a single date when start == end). [rangePattern] joins two dates (`R.string.stats_period_range`, "%1$s – %2$s").
 */
fun formatPeriodLabel(period: StatsPeriod, locale: Locale, rangePattern: String): String = when (period.kind) {
    PeriodKind.MONTH -> DateTimeFormatter.ofPattern("LLLL yyyy", locale).format(period.start)
        .replaceFirstChar { it.titlecase(locale) }

    PeriodKind.YEAR -> period.start.year.toString()

    PeriodKind.WEEK, PeriodKind.CUSTOM -> {
        val format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
        if (period.start == period.end) {
            format.format(period.start)
        } else {
            rangePattern.format(format.format(period.start), format.format(period.end))
        }
    }
}

/** "‹ label ›" row to step through periods. [canGoNext] disables the forward arrow. */
@Composable
fun PeriodStepper(
    period: StatsPeriod,
    canGoNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrevious) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = stringResource(R.string.stats_previous_period),
            )
        }
        Text(
            text = formatPeriodLabel(period, locale, stringResource(R.string.stats_period_range)),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .weight(1f)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        IconButton(onClick = onNext, enabled = canGoNext) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.stats_next_period),
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun PeriodStepperPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface {
            PeriodStepper(
                period = StatsPeriod.containing(PeriodKind.MONTH, LocalDate.of(2026, 12, 17), DayOfWeek.MONDAY),
                canGoNext = false,
                onPrevious = {},
                onNext = {},
            )
        }
    }
}
