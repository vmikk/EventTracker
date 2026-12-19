package dev.vmikk.eventtracker.ui.calendar

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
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
private const val NUMBER_SP = 20f
private val MarkerGap = 2.dp
private val CellInset = 4.dp
private val MinNumberSize = 24.dp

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
    val description = remember(cell, resources, locale) { describeDay(resources, cell, locale) }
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
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .semantics(mergeDescendants = true) {
                contentDescription = description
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
        val numberHeight = with(density) { NUMBER_SP.sp.toDp() }.coerceAtLeast(MinNumberSize)
        val capacity = markerCapacity(
            widthDp = (maxWidth).value,
            heightDp = (maxHeight - numberHeight).value,
            markerDp = markerSize.value,
            gapDp = MarkerGap.value,
        )
        val fitted = remember(cell, capacity) { fitMarkers(cell.markers, cell.overflowCount, capacity) }
        Column(verticalArrangement = Arrangement.spacedBy(MarkerGap)) {
            Text(
                text = cell.date.dayOfMonth.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = if (cell.isToday) colors.onPrimary else colors.onSurface.copy(alpha = alpha),
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier
                    .defaultMinSize(minWidth = MinNumberSize, minHeight = MinNumberSize)
                    .clip(CircleShape)
                    .then(if (cell.isToday) Modifier.background(colors.primary) else Modifier)
                    .padding(horizontal = 2.dp, vertical = 2.dp),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(MarkerGap),
                verticalArrangement = Arrangement.spacedBy(MarkerGap),
            ) {
                fitted.shown.forEach { marker ->
                    MarkerView(marker, markerSize, Modifier.alpha(alpha))
                }
                if (fitted.overflow > 0) {
                    Text(
                        text = stringResource(R.string.calendar_overflow_badge, fitted.overflow),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant.copy(alpha = alpha),
                        maxLines = 1,
                    )
                }
            }
        }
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
