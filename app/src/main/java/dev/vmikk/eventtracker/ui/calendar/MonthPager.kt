package dev.vmikk.eventtracker.ui.calendar

import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** Effectively infinite pager: ±833 years around [MONTH_PAGE_ANCHOR]. Pure page ↔ month mapping. */
const val MONTH_PAGE_COUNT = 20_000

/** Index of the pager page that shows [MONTH_PAGE_ANCHOR]. */
const val MONTH_PAGE_CENTER = MONTH_PAGE_COUNT / 2

/** Month shown on the page at [MONTH_PAGE_CENTER]. */
val MONTH_PAGE_ANCHOR: YearMonth = YearMonth.of(2000, 1)

/** Pager page index for [month], clamped to the pager's range. */
fun monthToPage(month: YearMonth): Int =
    (MONTH_PAGE_CENTER + ChronoUnit.MONTHS.between(MONTH_PAGE_ANCHOR, month)).toInt()
        .coerceIn(0, MONTH_PAGE_COUNT - 1)

/** Month shown on pager page [page]. */
fun pageToMonth(page: Int): YearMonth = MONTH_PAGE_ANCHOR.plusMonths((page - MONTH_PAGE_CENTER).toLong())
