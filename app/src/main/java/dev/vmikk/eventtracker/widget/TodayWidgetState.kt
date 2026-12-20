package dev.vmikk.eventtracker.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.quicklog.QuickType
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Maximum number of types the widget ever shows (largest size bucket). */
const val MAX_TYPES = 8

/**
 * Widget size buckets (`SizeMode.Responsive`): about 2×1, 2×2, 3×2 and 4×2 home-screen cells.
 * @property size the smallest widget size that uses this bucket.
 * @property columns chips per row, [rows] rows of chips; [showHeader] whether the date header fits.
 */
enum class WidgetSizeBucket(val size: DpSize, val columns: Int, val rows: Int, val showHeader: Boolean) {
    COMPACT(DpSize(110.dp, 40.dp), columns = 2, rows = 1, showHeader = false),
    SQUARE(DpSize(110.dp, 110.dp), columns = 2, rows = 2, showHeader = true),
    MEDIUM(DpSize(180.dp, 110.dp), columns = 3, rows = 2, showHeader = true),
    LARGE(DpSize(250.dp, 110.dp), columns = 4, rows = 2, showHeader = true),
    ;

    /** How many chips fit in this bucket. */
    val maxChips: Int get() = columns * rows

    companion object {
        /** The largest bucket that fits into [available]; the smallest one when none does. */
        fun forSize(available: DpSize): WidgetSizeBucket = entries
            .filter { available.width >= it.size.width && available.height >= it.size.height }
            .maxByOrNull { it.maxChips } ?: COMPACT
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
 * bucket allows). [epochDay] is the rendered day, passed to the tap action so a tap acts on what is shown.
 */
data class TodayWidgetState(
    val dateLabel: String,
    val epochDay: Long,
    val chips: List<WidgetChip>,
    val loading: Boolean,
    val emptyText: String,
) {
    /** Loaded, but there is no active event type. */
    val isEmpty: Boolean get() = !loading && chips.isEmpty()

    companion object {
        /** Maps quick types (`null` = still loading) of [date] to the widget state. */
        fun from(date: LocalDate, types: List<QuickType>?, dateFormatter: DateTimeFormatter, text: WidgetText) =
            TodayWidgetState(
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
            )
    }
}
