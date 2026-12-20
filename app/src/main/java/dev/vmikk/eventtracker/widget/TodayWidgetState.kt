package dev.vmikk.eventtracker.widget

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.quicklog.QuickType
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Maximum number of types the widget ever shows. */
const val MAX_TYPES = 8

/**
 * The chip grid of one widget, computed from its ACTUAL size (`SizeMode.Exact`) — not from fixed buckets, so a wide
 * one-row widget gets more columns. Chips are at least [MIN_CHIP_WIDTH_TEXT] wide with names and
 * [MIN_CHIP_WIDTH_ICON] without, at least [MIN_CHIP_HEIGHT] high; at most [MAX_TYPES] chips.
 *
 * @property columns chips per row; [rows] rows available (the grid uses fewer when there are fewer types).
 * @property showHeader the date header is drawn (text on and the widget at least [HEADER_MIN_HEIGHT] high).
 * @property stacked names go under the icon (narrow but tall enough chips) instead of beside it.
 * @property gridHeight height left for the chips (rows split it, each capped at [MAX_CHIP_HEIGHT]).
 */
data class WidgetLayout(
    val columns: Int,
    val rows: Int,
    val showHeader: Boolean,
    val stacked: Boolean,
    val gridHeight: Dp,
) {
    /** How many chips fit. */
    val maxChips: Int get() = minOf(columns * rows, MAX_TYPES)

    /** Columns used for [chipCount] chips: fewer chips than [columns] share the full width instead of leaving gaps. */
    fun columnsFor(chipCount: Int): Int = chipCount.coerceIn(1, columns)

    /** Height of each row when [chipCount] chips are shown: the space split between the used rows, capped. */
    fun rowHeight(chipCount: Int): Dp {
        val count = chipCount.coerceIn(1, maxChips)
        val cols = columnsFor(count)
        return minOf(gridHeight / ((count + cols - 1) / cols), MAX_CHIP_HEIGHT)
    }

    companion object {
        val OUTER_PADDING = 6.dp
        val HEADER_HEIGHT = 22.dp
        val HEADER_MIN_HEIGHT = 110.dp
        val MIN_CHIP_WIDTH_TEXT = 48.dp
        val MIN_CHIP_WIDTH_ICON = 40.dp
        val MIN_CHIP_HEIGHT = 44.dp
        val MAX_CHIP_HEIGHT = 72.dp
        private val STACKED_MAX_WIDTH = 100.dp

        /** Layout for a widget of [size]; [showText] = date header and names allowed. */
        fun forSize(size: DpSize, showText: Boolean): WidgetLayout {
            val showHeader = showText && size.height >= HEADER_MIN_HEIGHT
            val gridWidth = (size.width - OUTER_PADDING * 2).coerceAtLeast(0.dp)
            val gridHeight = (size.height - OUTER_PADDING * 2 - if (showHeader) HEADER_HEIGHT else 0.dp)
                .coerceAtLeast(0.dp)
            val minWidth = if (showText) MIN_CHIP_WIDTH_TEXT else MIN_CHIP_WIDTH_ICON
            val columns = (gridWidth / minWidth).toInt().coerceIn(1, MAX_TYPES)
            val rows = (gridHeight / MIN_CHIP_HEIGHT).toInt().coerceIn(1, (MAX_TYPES + columns - 1) / columns)
            val stacked = showText && gridWidth / columns < STACKED_MAX_WIDTH && gridHeight / rows >= MIN_CHIP_HEIGHT
            return WidgetLayout(columns, rows, showHeader, stacked, gridHeight)
        }
    }
}

/** Resolves the widget's texts (string resources in production, fixed strings in tests). */
interface WidgetText {
    /** Text shown when there are no active event types. */
    val emptyText: String

    /** Content description of a chip: "<name>: happened / didn't happen / not logged". */
    fun chipDescription(name: String, state: EntryState?): String

    /** Glyph next to the name for [state]; `null` when unset. */
    fun marker(state: EntryState?): String?
}

/** One quick type as drawn by the widget. */
data class WidgetChip(
    val typeId: String,
    val name: String,
    val emoji: String?,
    val color: Int,
    val state: EntryState?,
    val marker: String?,
    val description: String,
)

/**
 * Everything [TodayWidgetContent] needs; [chips] holds all loaded types (the content shows as many as its size
 * layout allows). [showText] `false` = no date header and no names (icons + ✓/✕ only; the chip's content description
 * still names the type for TalkBack). [epochDay] is the rendered day, passed to the tap action so a tap acts on what is shown.
 */
data class TodayWidgetState(
    val dateLabel: String,
    val epochDay: Long,
    val chips: List<WidgetChip>,
    val loading: Boolean,
    val emptyText: String,
    val showText: Boolean = true,
) {
    /** Loaded, but there is no active event type. */
    val isEmpty: Boolean get() = !loading && chips.isEmpty()

    companion object {
        /** Maps quick types (`null` = still loading) of [date] to the widget state. */
        fun from(
            date: LocalDate,
            types: List<QuickType>?,
            dateFormatter: DateTimeFormatter,
            text: WidgetText,
            showText: Boolean = true,
        ) = TodayWidgetState(
            dateLabel = dateFormatter.format(date),
            epochDay = date.toEpochDay(),
            chips = types.orEmpty().map {
                WidgetChip(
                    typeId = it.type.id,
                    name = it.type.name,
                    emoji = it.type.emoji,
                    color = it.type.color,
                    state = it.state,
                    marker = text.marker(it.state),
                    description = text.chipDescription(it.type.name, it.state),
                )
            },
            loading = types == null,
            emptyText = text.emptyText,
            showText = showText,
        )
    }
}
