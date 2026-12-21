package dev.vmikk.eventtracker.ui.calendar

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.ui.theme.TrackerTheme

private const val OTHER_MONTH_ALPHA = 0.38f
private const val FUTURE_ALPHA = 0.7f
private const val MARKER_SP = 16f
private val MarkerGap = 2.dp
private val CellInset = 4.dp
private val MinNumberSize = 24.dp
private const val BADGE_PADDING_DP = 2

/**
 * A single day of the month grid; one accessibility node (description, role, click label, quick-menu action).
 * Marker count is reduced to what fits (font scale aware) instead of clipping.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun DayCell(
    cell: DayCellUi,
    selected: Boolean,
    height: Dp,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    val description = remember(cell, selected, resources, locale) { describeDay(resources, cell, locale, selected) }
    val quickActionsLabel = stringResource(R.string.calendar_quick_actions)
    val shape = RoundedCornerShape(8.dp)
    val alpha = when {
        !cell.inMonth -> OTHER_MONTH_ALPHA
        cell.isFuture -> FUTURE_ALPHA
        else -> 1f
    }
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(
        modifier
            .height(height)
            .padding(1.dp)
            .clip(shape)
            .then(if (selected) Modifier.border(2.dp, colors.primary, shape) else Modifier)
            .combinedClickable(
                onClickLabel = stringResource(R.string.calendar_open_day),
                onLongClickLabel = quickActionsLabel,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .semantics(mergeDescendants = true) {
                contentDescription = description
                this.selected = selected
                customActions = listOf(
                    CustomAccessibilityAction(quickActionsLabel) {
                        onLongClick()
                        true
                    },
                )
            }
            .padding(CellInset),
    ) {
        val density = LocalDensity.current
        val markerSize = with(density) { MARKER_SP.sp.toDp() }
        val numberStyle = MaterialTheme.typography.labelLarge
        val numberSize = with(density) { numberStyle.lineHeight.toDp() }.coerceAtLeast(MinNumberSize)
        val columns = markerColumns(maxWidth.value, markerSize.value, MarkerGap.value).coerceAtLeast(1)
        val rows = markerRows((maxHeight - numberSize - MarkerGap).value, markerSize.value, MarkerGap.value)
        // Always at least one slot, so "+N" is visible whenever entries are hidden.
        val capacity = (columns * rows).coerceAtLeast(1)
        val fitted = remember(cell, capacity) { fitMarkers(cell.markers, cell.overflowCount, capacity) }
        Column(verticalArrangement = Arrangement.spacedBy(MarkerGap)) {
            Text(
                text = cell.date.dayOfMonth.toString(),
                style = numberStyle,
                color = if (cell.isToday) colors.onPrimary else colors.onSurface.copy(alpha = alpha),
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier
                    .then(if (cell.isToday) Modifier.background(colors.primary, CircleShape) else Modifier)
                    .circularBadge(MinNumberSize),
            )
            val slots: List<MarkerUi?> = if (fitted.overflow > 0) fitted.shown + null else fitted.shown
            slots.chunked(columns).forEach { rowSlots ->
                Row(horizontalArrangement = Arrangement.spacedBy(MarkerGap)) {
                    rowSlots.forEach { marker ->
                        if (marker != null) {
                            MarkerView(marker, markerSize, Modifier.alpha(alpha))
                        } else {
                            OverflowBadge(fitted.overflow, markerSize, colors.onSurfaceVariant.copy(alpha = alpha))
                        }
                    }
                }
            }
        }
    }
}

/** The "+N" slot: at least one marker slot wide so it is never dropped or wrapped. */
@Composable
private fun OverflowBadge(count: Int, size: Dp, color: Color) {
    Box(Modifier.defaultMinSize(minWidth = size).height(size), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(R.string.calendar_overflow_badge, count),
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** Sizes the content to a square of at least [minSize] so the background stays a circle at any font scale. */
private fun Modifier.circularBadge(minSize: Dp): Modifier = layout { measurable, constraints ->
    val minPx = minSize.roundToPx()
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    val side = maxOf(placeable.width + BADGE_PADDING_DP.dp.roundToPx() * 2, placeable.height, minPx)
    layout(side, side) {
        placeable.placeRelative((side - placeable.width) / 2, (side - placeable.height) / 2)
    }
}

@PreviewLightDark
@Composable
private fun DayCellVariantsPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface {
            FlowRow {
                PreviewCells.variants.forEach { (cell, selected) ->
                    DayCell(cell, selected, 72.dp, {}, {}, Modifier.width(52.dp))
                }
            }
        }
    }
}
