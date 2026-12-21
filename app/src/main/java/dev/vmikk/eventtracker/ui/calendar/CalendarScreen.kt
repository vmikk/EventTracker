package dev.vmikk.eventtracker.ui.calendar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.ui.components.rememberWindowLayout
import dev.vmikk.eventtracker.ui.day.DayPane
import dev.vmikk.eventtracker.ui.day.DayPreviewData
import dev.vmikk.eventtracker.ui.day.DaySheet
import dev.vmikk.eventtracker.ui.day.DaySheetActions
import dev.vmikk.eventtracker.ui.day.DaySheetContent
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import kotlin.math.abs

/** UI callbacks of the calendar screen (all delegate to [CalendarViewModel]). */
data class CalendarActions(
    val onMonthVisible: (YearMonth) -> Unit = {},
    val onDayClick: (LocalDate) -> Unit = {},
    val onDayLongPress: (LocalDate) -> Unit = {},
    val onQuickToggle: (LocalDate, String) -> Unit = { _, _ -> },
    val onQuickMenuDismiss: () -> Unit = {},
    val onTodayClick: (openSheet: Boolean) -> Unit = {},
    val onToggleFilter: (String) -> Unit = {},
    val onClearFilter: () -> Unit = {},
)

/**
 * Home screen: month pager, filter chips and the selected day, shown as a preview + modal day sheet, or inline in a
 * side pane on wide windows.
 */
@Composable
fun CalendarScreen(
    onManageEventTypes: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CalendarViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val actions = remember(viewModel, haptics) {
        CalendarActions(
            onMonthVisible = viewModel::onMonthVisible,
            onDayClick = viewModel::onDayClick,
            onDayLongPress = viewModel::onDayLongPress,
            onQuickToggle = { date, typeId ->
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                viewModel.onQuickToggle(date, typeId)
            },
            onQuickMenuDismiss = viewModel::onQuickMenuDismiss,
            onTodayClick = viewModel::onTodayClick,
            onToggleFilter = viewModel::onToggleFilter,
            onClearFilter = viewModel::onClearFilter,
        )
    }
    val twoPane = rememberWindowLayout().twoPane
    LaunchedEffect(twoPane) { viewModel.onPaneModeChanged(twoPane) }
    CalendarContent(
        state = state,
        actions = actions,
        modifier = modifier,
        dayPane = if (twoPane) {
            { paneModifier ->
                DayPane(
                    date = state.selectedDate,
                    onDateChange = viewModel::onSheetDateChange,
                    onManageEventTypes = onManageEventTypes,
                    modifier = paneModifier,
                )
            }
        } else {
            null
        },
    )
    // A restored sheetDate must not flash a sheet before the ViewModel learns about the two-pane layout.
    if (!twoPane) {
        state.sheetDate?.let { date ->
            DaySheet(
                date = date,
                onDateChange = viewModel::onSheetDateChange,
                onDismiss = viewModel::onSheetDismiss,
                onManageEventTypes = onManageEventTypes,
            )
        }
    }
}

private const val HEADER_DP = 40f
private const val FILTER_ROW_DP = 56f
private const val PREVIEW_RESERVE_DP = 120f
private const val FAB_CLEARANCE_DP = 88

private const val PANE_WIDTH_FRACTION = 0.45f
private const val PANE_MIN_DP = 320
private const val PANE_MAX_DP = 480
private const val PANE_GUTTER_DP = 8
private const val PANE_CORNER_DP = 28

/**
 * The calendar: month pager, filter row and, in single-pane mode ([dayPane] == null), the selected-day preview and a
 * FAB. When [dayPane] is given (two-pane layout) it is shown to the end of the calendar in a rounded surface and
 * receives the modifier to size itself with; the preview and FAB are omitted.
 */
@Composable
fun CalendarContent(
    state: CalendarUiState,
    actions: CalendarActions,
    modifier: Modifier = Modifier,
    dayPane: (@Composable (Modifier) -> Unit)? = null,
) {
    if (dayPane == null) {
        CalendarScaffold(state, actions, twoPane = false, modifier = modifier)
    } else {
        BoxWithConstraints(modifier) {
            val paneWidth = (maxWidth * PANE_WIDTH_FRACTION).coerceIn(PANE_MIN_DP.dp, PANE_MAX_DP.dp)
            Row(Modifier.fillMaxSize()) {
                CalendarScaffold(state, actions, twoPane = true, modifier = Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(PANE_CORNER_DP.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Top + WindowInsetsSides.End + WindowInsetsSides.Bottom,
                            ),
                        )
                        .padding(PANE_GUTTER_DP.dp)
                        .width(paneWidth - (2 * PANE_GUTTER_DP).dp)
                        .fillMaxHeight(),
                ) {
                    dayPane(Modifier.fillMaxSize())
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalendarScaffold(
    state: CalendarUiState,
    actions: CalendarActions,
    twoPane: Boolean,
    modifier: Modifier = Modifier,
) {
    var showFilters by rememberSaveable { mutableStateOf(false) }
    val currentMonth = YearMonth.from(state.today)
    val showToday = state.visibleMonth != currentMonth || (twoPane && state.selectedDate != state.today)
    // The two-pane day surface (a sibling) owns the end-edge insets.
    val insets = if (twoPane) {
        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Start + WindowInsetsSides.Bottom)
    } else {
        ScaffoldDefaults.contentWindowInsets
    }
    Scaffold(
        modifier = modifier,
        contentWindowInsets = insets,
        topBar = {
            TopAppBar(
                title = { MonthTitle(state.visibleMonth) },
                windowInsets = if (twoPane) {
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Start)
                } else {
                    TopAppBarDefaults.windowInsets
                },
                actions = {
                    if (showToday) {
                        TextButton(onClick = { actions.onTodayClick(false) }) {
                            Text(stringResource(R.string.calendar_today))
                        }
                    }
                    IconButton(
                        onClick = { showFilters = !showFilters },
                        colors = IconButtonDefaults.iconButtonColors(
                            contentColor = if (state.activeFilter.isNotEmpty()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        ),
                    ) {
                        Icon(Icons.Outlined.FilterList, contentDescription = stringResource(R.string.calendar_filter))
                    }
                },
            )
        },
        floatingActionButton = {
            if (!twoPane) {
                FloatingActionButton(onClick = { actions.onTodayClick(true) }) {
                    Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.calendar_open_today))
                }
            }
        },
    ) { padding ->
        BoxWithConstraints(Modifier.padding(padding).fillMaxSize()) {
            val fontScale = LocalDensity.current.fontScale
            val previewReserve = if (twoPane) 0f else PREVIEW_RESERVE_DP
            val reserved = HEADER_DP + previewReserve + if (showFilters) FILTER_ROW_DP else 0f
            val cellHeight = cellHeightDp(maxHeight.value - reserved, fontScale).dp
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                if (showFilters) {
                    FilterRow(
                        types = state.filterTypes,
                        activeFilter = state.activeFilter,
                        onToggle = actions.onToggleFilter,
                        onClear = actions.onClearFilter,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    )
                }
                WeekdayHeader(state.weekStart)
                MonthPager(state, actions, cellHeight)
                if (!twoPane) {
                    SelectedDayPreview(state.selectedDay)
                    Spacer(Modifier.height(FAB_CLEARANCE_DP.dp))
                }
            }
        }
    }
}

@Composable
private fun MonthTitle(month: YearMonth) {
    val locale = LocalConfiguration.current.locales[0]
    AnimatedContent(
        targetState = month,
        transitionSpec = {
            val direction = if (targetState > initialState) 1 else -1
            (slideInVertically { it * direction / 2 } + fadeIn()) togetherWith
                (slideOutVertically { -it * direction / 2 } + fadeOut()) using SizeTransform(clip = false)
        },
        label = "monthTitle",
    ) { target ->
        val text = remember(target, locale) { target.format(DateTimeFormatter.ofPattern("LLLL y", locale)) }
        // Polite live region: TalkBack announces the new month after a swipe.
        Text(
            text,
            maxLines = 1,
            modifier = Modifier.semantics {
                liveRegion = LiveRegionMode.Polite
                heading()
            },
        )
    }
}

@Composable
private fun WeekdayHeader(weekStart: DayOfWeek) {
    val locale = LocalConfiguration.current.locales[0]
    val days = remember(weekStart, locale) {
        (0L until GRID_DAYS_PER_WEEK).map { weekStart.plus(it) }
    }
    Row(Modifier.fillMaxWidth().height(HEADER_DP.dp).padding(horizontal = 0.dp)) {
        days.forEach { day ->
            val narrow = remember(day, locale) { day.getDisplayName(TextStyle.NARROW, locale) }
            val full = remember(day, locale) { day.getDisplayName(TextStyle.FULL, locale) }
            Text(
                text = narrow,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier
                    .weight(1f)
                    .align(Alignment.CenterVertically)
                    .semantics { contentDescription = full },
            )
        }
    }
}

@Composable
private fun MonthPager(state: CalendarUiState, actions: CalendarActions, cellHeight: androidx.compose.ui.unit.Dp) {
    val pagerState = rememberPagerState(initialPage = monthToPage(state.visibleMonth)) { MONTH_PAGE_COUNT }
    // VM-driven month changes (Today, tapping a leading/trailing day, sheet navigation) move the pager.
    LaunchedEffect(state.visibleMonth) {
        val target = monthToPage(state.visibleMonth)
        val distance = abs(pagerState.currentPage - target)
        when {
            distance == 0 -> Unit
            distance <= MAX_ANIMATED_DISTANCE -> pagerState.animateScrollToPage(target)
            else -> pagerState.scrollToPage(target)
        }
    }
    // User swipes are reported back once the pager settles.
    val onMonthVisible by rememberUpdatedState(actions.onMonthVisible)
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { onMonthVisible(pageToMonth(it)) }
    }
    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxWidth().height(cellHeight * GRID_WEEKS),
        key = { it },
    ) { page ->
        val month = pageToMonth(page)
        val grid = state.months[month] ?: remember(month, state.weekStart, state.today, state.maxMarkers) {
            buildMonthGrid(month, state.weekStart, state.today, state.maxMarkers)
        }
        MonthGridView(
            month = grid,
            selectedDate = state.selectedDate,
            cellHeight = cellHeight,
            quickMenu = state.quickMenu,
            onDayClick = actions.onDayClick,
            onDayLongPress = actions.onDayLongPress,
            onQuickToggle = actions.onQuickToggle,
            onQuickMenuDismiss = actions.onQuickMenuDismiss,
        )
    }
}

private const val MAX_ANIMATED_DISTANCE = 6

@Preview(widthDp = 891, heightDp = 411)
@Composable
private fun CalendarContentTwoPanePreview() {
    TrackerTheme(dynamicColor = false) {
        Surface {
            CalendarContent(PreviewCells.state, actions = CalendarActions()) { modifier ->
                DaySheetContent(DayPreviewData.populated, DaySheetActions(), modifier)
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun CalendarContentPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface {
            CalendarContent(PreviewCells.state, actions = CalendarActions())
        }
    }
}
