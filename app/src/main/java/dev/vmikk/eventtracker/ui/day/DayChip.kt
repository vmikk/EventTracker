package dev.vmikk.eventtracker.ui.day

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.next
import dev.vmikk.eventtracker.ui.components.EventTypeIcon
import dev.vmikk.eventtracker.ui.theme.TrackerTheme

/** Localized label for an entry [state]; null means no state yet. */
@Composable
internal fun stateLabel(state: EntryState?): String = stringResource(
    when (state) {
        EntryState.HAPPENED -> R.string.day_state_happened
        EntryState.NOT_HAPPENED -> R.string.day_state_not_happened
        null -> R.string.day_state_unset
    },
)

/**
 * Large tri-state chip. The state is conveyed by icon, text decoration and colour, never colour alone.
 * Tap = [onClick] (cycle), long press = [onLongClick] (details).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DayChip(chip: DayChipUi, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val accent = Color(chip.type.color)
    val shape = MaterialTheme.shapes.large

    val container by animateColorAsState(
        targetValue = when (chip.state) {
            EntryState.HAPPENED -> lerp(scheme.surface, accent, HAPPENED_TINT)
            EntryState.NOT_HAPPENED -> scheme.surfaceVariant
            null -> Color.Transparent
        },
        label = "chipContainer",
    )
    val content by animateColorAsState(
        targetValue = if (chip.state == EntryState.NOT_HAPPENED) scheme.onSurfaceVariant else scheme.onSurface,
        label = "chipContent",
    )
    val borderColor by animateColorAsState(
        targetValue = if (chip.state == EntryState.HAPPENED) accent else scheme.outline,
        label = "chipBorder",
    )

    val pop = remember { Animatable(1f) }
    LaunchedEffect(chip.state) {
        pop.snapTo(POP_FROM)
        pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
    }

    val stateText = stateLabel(chip.state)
    val details = detailText(chip)
    val description = if (details == null) {
        stringResource(R.string.day_chip_description, chip.type.name, stateText)
    } else {
        stringResource(R.string.day_chip_description_with_details, chip.type.name, stateText, details)
    }

    Surface(
        color = container,
        contentColor = content,
        shape = shape,
        border = BorderStroke(if (chip.state == EntryState.HAPPENED) 2.dp else 1.dp, borderColor),
        modifier = modifier
            .scale(pop.value)
            .clip(shape)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.day_chip_change_state),
                onLongClickLabel = stringResource(R.string.day_chip_edit_details),
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
                onClick = {
                    haptic.performHapticFeedback(hapticFor(chip.state.next()))
                    onClick()
                },
            )
            .clearAndSetSemantics {
                contentDescription = description
                stateDescription = stateText
                role = Role.Button
                // Click/long-click actions come from combinedClickable semantics merged above.
            },
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = MIN_TOUCH_TARGET)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .animateContentSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EventTypeIcon(
                emoji = chip.type.emoji,
                color = chip.type.color,
                size = scaledDp(ICON_SP.sp),
                label = chip.type.name,
            )
            Text(
                text = chip.type.name,
                style = MaterialTheme.typography.titleMedium,
                textDecoration = if (chip.state == EntryState.NOT_HAPPENED) TextDecoration.LineThrough else null,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 180.dp),
            )
            if (details != null) {
                Text(
                    text = details,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 220.dp),
                )
            }
            Crossfade(targetState = chip.state, label = "chipStateIcon") { state ->
                Box(Modifier.size(scaledDp(STATE_ICON_SP.sp)), contentAlignment = Alignment.Center) {
                    when (state) {
                        EntryState.HAPPENED -> Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                        )

                        EntryState.NOT_HAPPENED -> Icon(
                            Icons.Filled.Block,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                        )

                        null -> Box(Modifier.width(0.dp))
                    }
                }
            }
        }
    }
}

/** Count (`×3`) and property values (`5.5 km · morning`) shown on a happened chip. */
@Composable
private fun detailText(chip: DayChipUi): String? {
    if (chip.state != EntryState.HAPPENED) return null
    val text = rememberSummaryText()
    return remember(chip, text) { summarizeEntry(chip.count, chip.type.properties, chip.values, text) }
}

private fun hapticFor(next: EntryState?): HapticFeedbackType = when (next) {
    EntryState.HAPPENED -> HapticFeedbackType.ToggleOn
    EntryState.NOT_HAPPENED -> HapticFeedbackType.Reject
    null -> HapticFeedbackType.ToggleOff
}

/** A dp size that grows with the font scale, like [sp] text does. */
@Composable
private fun scaledDp(sp: TextUnit): Dp = with(LocalDensity.current) { sp.toDp() }

private val MIN_TOUCH_TARGET = 48.dp
private const val ICON_SP = 28f
private const val STATE_ICON_SP = 20f
private const val HAPPENED_TINT = 0.28f
private const val POP_FROM = 0.94f

@PreviewLightDark
@Composable
private fun DayChipUnsetPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface { DayChip(DayChipUi(DayPreviewData.coffee, null), onClick = {}, onLongClick = {}) }
    }
}

@PreviewLightDark
@Composable
private fun DayChipHappenedPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface { DayChip(DayChipUi(DayPreviewData.workout, EntryState.HAPPENED), onClick = {}, onLongClick = {}) }
    }
}

@PreviewLightDark
@Composable
private fun DayChipNotHappenedPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface { DayChip(DayChipUi(DayPreviewData.workout, EntryState.NOT_HAPPENED), onClick = {}, onLongClick = {}) }
    }
}

@PreviewLightDark
@Composable
private fun DayChipCountPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface {
            DayChip(DayChipUi(DayPreviewData.coffee, EntryState.HAPPENED, count = 3), onClick = {}, onLongClick = {})
        }
    }
}

@PreviewLightDark
@Composable
private fun DayChipValuePreview() {
    TrackerTheme(dynamicColor = false) {
        Surface {
            DayChip(
                DayChipUi(DayPreviewData.runFull, EntryState.HAPPENED, count = 2, values = DayPreviewData.runValues),
                onClick = {},
                onLongClick = {},
            )
        }
    }
}
