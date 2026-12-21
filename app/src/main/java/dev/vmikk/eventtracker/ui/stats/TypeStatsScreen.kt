package dev.vmikk.eventtracker.ui.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventProperty
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.domain.model.PropertyOption
import dev.vmikk.eventtracker.domain.stats.HeatDay
import dev.vmikk.eventtracker.domain.stats.PeriodKind
import dev.vmikk.eventtracker.domain.stats.PropertyStats
import dev.vmikk.eventtracker.domain.stats.SeriesBucket
import dev.vmikk.eventtracker.domain.stats.StatsPeriod
import dev.vmikk.eventtracker.domain.stats.TypeStats
import dev.vmikk.eventtracker.ui.components.EventTypeIcon
import dev.vmikk.eventtracker.ui.stats.charts.SeriesBarChart
import dev.vmikk.eventtracker.ui.stats.charts.WeekdayBarChart
import dev.vmikk.eventtracker.ui.stats.charts.YearHeatmap
import dev.vmikk.eventtracker.ui.stats.charts.weekdayOrder
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** User intents of the type stats screen. */
data class TypeStatsActions(
    val onBack: () -> Unit = {},
    val onPreviousPeriod: () -> Unit = {},
    val onNextPeriod: () -> Unit = {},
    val onPreviousYear: () -> Unit = {},
    val onNextYear: () -> Unit = {},
)

/** Detail stats of one event type. */
@Composable
fun TypeStatsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TypeStatsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnBack by rememberUpdatedState(onBack)
    LaunchedEffect(state.notFound) {
        if (state.notFound) currentOnBack()
    }
    val actions = remember(viewModel) {
        TypeStatsActions(
            onBack = { currentOnBack() },
            onPreviousPeriod = viewModel::onPreviousPeriod,
            onNextPeriod = viewModel::onNextPeriod,
            onPreviousYear = { viewModel.onHeatmapYearChange(-1) },
            onNextYear = { viewModel.onHeatmapYearChange(1) },
        )
    }
    TypeStatsContent(state, actions, modifier)
}

/** Stateless content of the type stats screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TypeStatsContent(state: TypeStatsUiState, actions: TypeStatsActions, modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { state.type?.let { TypeTitle(it) } },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.stats_detail_back))
                    }
                },
            )
        },
    ) { padding ->
        val type = state.type
        val stats = state.stats
        val period = state.period
        if (type == null || stats == null || period == null) {
            if (state.isLoading) {
                Column(
                    Modifier.fillMaxSize().padding(padding),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) { CircularProgressIndicator() }
            }
            return@Scaffold
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            PeriodStepper(period, state.canGoNext, actions.onPreviousPeriod, actions.onNextPeriod)
            SummaryTiles(stats)
            val color = Color(type.color)
            Section(R.string.stats_detail_section_over_time) { OverTimeChart(type, period, stats, color) }
            Section(R.string.stats_detail_section_weekday) { WeekdaySection(stats, state.weekStart, color) }
            if (stats.properties.isNotEmpty()) {
                Section(R.string.stats_detail_section_properties) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        stats.properties.forEach { PropertyStatsBlock(it, color) }
                    }
                }
            }
            Section(R.string.stats_detail_section_year) { YearSection(state, color, actions) }
        }
    }
}

@Composable
private fun TypeTitle(type: EventType) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        EventTypeIcon(type.emoji, type.color, label = type.name)
        Text(type.name, maxLines = 1, modifier = Modifier.padding(start = 12.dp))
    }
}

@Composable
private fun Section(titleRes: Int, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(titleRes),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        content()
    }
}

@Composable
private fun SummaryTiles(stats: TypeStats) {
    val none = stringResource(R.string.stats_detail_no_value)
    val empty = stats.applicableDays == 0
    val tiles = buildList {
        add(
            R.string.stats_detail_tile_percent_label to if (empty) {
                none
            } else {
                stringResource(R.string.stats_detail_tile_percent_value, (stats.happenedRatio * PERCENT).roundToInt())
            },
        )
        add(
            R.string.stats_detail_tile_happened_label to if (empty) {
                none
            } else {
                stringResource(R.string.stats_detail_tile_happened_value, stats.happenedDays, stats.applicableDays)
            },
        )
        add(R.string.stats_detail_tile_not_happened_label to if (empty) none else stats.notHappenedDays.toString())
        add(
            R.string.stats_detail_tile_current_streak_label to
                pluralStringResource(R.plurals.stats_detail_days, stats.currentStreak, stats.currentStreak),
        )
        add(
            R.string.stats_detail_tile_best_streak_label to
                pluralStringResource(R.plurals.stats_detail_days, stats.bestStreak, stats.bestStreak),
        )
        if (stats.totalCount > stats.happenedDays) {
            add(
                R.string.stats_detail_tile_total_label to
                    pluralStringResource(R.plurals.stats_detail_times, stats.totalCount, stats.totalCount),
            )
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.forEach { (label, value) -> StatTile(stringResource(label), value) }
    }
    if (empty) {
        Text(
            stringResource(R.string.stats_detail_empty_period),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StatTile(label: String, value: String) {
    val description = stringResource(R.string.stats_detail_tile_description, label, value)
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.semantics(mergeDescendants = true) {
            this.contentDescription = description
        },
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge)
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun OverTimeChart(type: EventType, period: StatsPeriod, stats: TypeStats, color: Color) {
    val locale = LocalConfiguration.current.locales[0]
    // "Workout, December 2026: 12 of 31 days"
    val description = stringResource(
        R.string.stats_detail_series_description,
        type.name,
        formatPeriodLabel(period, locale, stringResource(R.string.stats_period_range)),
        pluralStringResource(R.plurals.stats_days_of, stats.applicableDays, stats.happenedDays, stats.applicableDays),
    )
    Column {
        SeriesBarChart(stats.series, color, description, height = 120.dp)
        if (stats.series.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                AxisLabel(formatShortDate(stats.series.first().start, locale))
                AxisLabel(formatShortDate(stats.series.last().end, locale))
            }
        }
    }
}

@Composable
private fun AxisLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun WeekdaySection(stats: TypeStats, weekStart: DayOfWeek, color: Color) {
    val locale = LocalConfiguration.current.locales[0]
    val items = weekdayOrder(weekStart).map { day ->
        stringResource(
            R.string.stats_detail_weekday_item,
            day.getDisplayName(TextStyle.SHORT, locale),
            stats.weekdays[day] ?: 0,
        )
    }
    val description = stringResource(R.string.stats_detail_weekday_description, items.joinToString(", "))
    WeekdayBarChart(stats.weekdays, weekStart, color, description)
}

@Composable
private fun YearSection(state: TypeStatsUiState, color: Color, actions: TypeStatsActions) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = actions.onPreviousYear) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.stats_detail_year_previous),
                )
            }
            Text(
                state.heatmapYear.toString(),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = actions.onNextYear, enabled = state.canGoNextYear) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.stats_detail_year_next),
                )
            }
        }
        YearHeatmap(
            year = state.heatmapYear,
            days = state.heatmap,
            weekStart = state.weekStart,
            color = color,
            scrollToEnd = !state.canGoNextYear,
        )
    }
}

/** Month and day without year in the locale's order ("Dec 17" / "17 дек."). */
private fun formatShortDate(date: LocalDate, locale: Locale): String {
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "MMMd")
    return java.time.format.DateTimeFormatter.ofPattern(pattern, locale).format(date)
}

private const val PERCENT = 100

private val previewType = EventType(
    id = "t",
    name = "Run",
    emoji = "🏃",
    color = 0xFF1E88E5.toInt(),
    categoryId = null,
    sortOrder = 0,
    archived = false,
    createdAt = 0,
    updatedAt = 0,
)

/** Sample [TypeStatsUiState] for previews, with or without data. */
internal fun previewState(withData: Boolean): TypeStatsUiState {
    val today = LocalDate.of(2026, 12, 17)
    val period = StatsPeriod.containing(PeriodKind.MONTH, today, DayOfWeek.MONDAY)
    val series = (0 until period.dayCount).map { i ->
        val day = period.start.plusDays(i.toLong())
        val applicable = if (withData && !day.isAfter(today)) 1 else 0
        SeriesBucket(day, day, if (applicable == 1 && i % 3 == 0) 1 else 0, applicable)
    }
    val distance = EventProperty("p1", "t", "Distance", PropertyKind.NUMBER, "km", sortOrder = 0)
    val timeOfDay = EventProperty(
        "p2",
        "t",
        "Time of day",
        PropertyKind.SINGLE_CHOICE,
        options = listOf(PropertyOption("o1", "Morning", 0), PropertyOption("o2", "Evening", 1)),
        sortOrder = 1,
    )
    val stats = TypeStats(
        typeId = "t",
        applicableDays = if (withData) 17 else 0,
        happenedDays = if (withData) 6 else 0,
        notHappenedDays = if (withData) 4 else 0,
        unsetDays = if (withData) 7 else 0,
        happenedRatio = if (withData) 6 / 17.0 else 0.0,
        totalCount = if (withData) 8 else 0,
        currentStreak = if (withData) 2 else 0,
        bestStreak = if (withData) 4 else 0,
        properties = if (withData) {
            listOf(
                PropertyStats.Numeric(distance, 6, 31.5, 5.25, 3.0, 10.0),
                PropertyStats.Choice(timeOfDay, 6, timeOfDay.options.zip(listOf(4, 2))),
            )
        } else {
            emptyList()
        },
        series = series,
        weekdays = DayOfWeek.entries.associateWith { if (withData) it.value % 3 else 0 },
    )
    val heatmap = (0 until 365).map { i ->
        val date = LocalDate.of(2026, 1, 1).plusDays(i.toLong())
        val state = if (withData) {
            when {
                i % 6 == 0 -> EntryState.HAPPENED
                i % 5 == 0 -> EntryState.NOT_HAPPENED
                else -> null
            }
        } else {
            null
        }
        HeatDay(date, state, if (state == EntryState.HAPPENED) 1 + i % 3 else 0, date.isAfter(today))
    }
    return TypeStatsUiState(
        isLoading = false,
        today = today,
        type = previewType,
        period = period,
        stats = stats,
        heatmapYear = 2026,
        heatmap = heatmap,
    )
}

@PreviewLightDark
@Composable
private fun TypeStatsContentPreview() {
    TrackerTheme(dynamicColor = false) { TypeStatsContent(previewState(withData = true), TypeStatsActions()) }
}

@PreviewLightDark
@Composable
private fun TypeStatsContentEmptyPreview() {
    TrackerTheme(dynamicColor = false) { TypeStatsContent(previewState(withData = false), TypeStatsActions()) }
}
