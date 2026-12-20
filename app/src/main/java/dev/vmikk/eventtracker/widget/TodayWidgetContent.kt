package dev.vmikk.eventtracker.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.vmikk.eventtracker.MainActivity
import dev.vmikk.eventtracker.domain.model.EntryState

/** Parameter keys of [CycleTypeAction]. */
internal object CycleParams {
    val typeKey = ActionParameters.Key<String>("typeId")
    val dayKey = ActionParameters.Key<Long>("epochDay")

    fun of(typeId: String, epochDay: Long): ActionParameters = actionParametersOf(typeKey to typeId, dayKey to epochDay)
}

/** Stateless widget layout: date header (opens the app), chip grid sized by [layout], or an empty state. */
@Composable
fun TodayWidgetContent(state: TodayWidgetState, layout: WidgetLayout, modifier: GlanceModifier = GlanceModifier) {
    val openApp = actionStartActivity<MainActivity>()
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(GlanceTheme.colors.widgetBackground)
            .padding(6.dp),
    ) {
        if (layout.showHeader) {
            Text(
                text = state.dateLabel,
                style = TextStyle(
                    color = GlanceTheme.colors.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
                modifier = GlanceModifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)
                    .clickable(openApp),
            )
        }
        when {
            state.loading -> Box(GlanceModifier.fillMaxSize()) {}

            state.isEmpty -> Box(
                modifier = GlanceModifier.fillMaxSize().clickable(openApp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = state.emptyText,
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
                )
            }

            else -> ChipGrid(state, layout)
        }
    }
}

@Composable
private fun ChipGrid(state: TodayWidgetState, layout: WidgetLayout) {
    val chips = state.chips.take(layout.maxChips)
    val rowHeight = layout.rowHeight(chips.size)
    val columns = layout.columnsFor(chips.size)
    // Rows have a capped height and the grid is centred, so a few chips don't stretch to the full widget height.
    Column(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        chips.chunked(columns).forEach { row ->
            Row(GlanceModifier.fillMaxWidth().height(rowHeight)) {
                row.forEach { chip ->
                    Chip(
                        chip,
                        state.epochDay,
                        stacked = layout.stacked,
                        showText = state.showText,
                        modifier = GlanceModifier.defaultWeight(),
                    )
                }
                repeat(columns - row.size) { Spacer(GlanceModifier.defaultWeight()) }
            }
        }
    }
}

@Composable
private fun Chip(chip: WidgetChip, epochDay: Long, stacked: Boolean, showText: Boolean, modifier: GlanceModifier) {
    val colors = GlanceTheme.colors
    val (background, foreground) = when (chip.state) {
        EntryState.HAPPENED -> colors.primaryContainer to colors.onPrimaryContainer
        EntryState.NOT_HAPPENED -> colors.surfaceVariant to colors.onSurfaceVariant
        null -> colors.surface to colors.onSurface
    }
    val nameStyle = TextStyle(
        color = foreground,
        fontSize = 12.sp,
        textDecoration = if (chip.state == EntryState.NOT_HAPPENED) TextDecoration.LineThrough else null,
    )
    Box(modifier = modifier.fillMaxHeight().padding(2.dp)) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(background)
                .cornerRadius(12.dp)
                .padding(horizontal = 6.dp, vertical = 2.dp)
                .semantics { contentDescription = chip.description }
                .clickable(actionRunCallback<CycleTypeAction>(CycleParams.of(chip.typeId, epochDay))),
            contentAlignment = Alignment.Center,
        ) {
            if (!showText) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TypeIcon(chip, large = true)
                    Marker(chip, foreground)
                }
            } else if (stacked) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = GlanceModifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TypeIcon(chip)
                        Marker(chip, foreground)
                    }
                    Text(chip.name, style = nameStyle, maxLines = 1)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
                    TypeIcon(chip)
                    Spacer(GlanceModifier.size(4.dp))
                    Text(chip.name, style = nameStyle, maxLines = 1, modifier = GlanceModifier.defaultWeight())
                    Marker(chip, foreground)
                }
            }
        }
    }
}

@Composable
private fun TypeIcon(chip: WidgetChip, large: Boolean = false) {
    if (!chip.emoji.isNullOrBlank()) {
        Text(chip.emoji, style = TextStyle(fontSize = if (large) 22.sp else 16.sp), maxLines = 1)
    } else {
        val dot = if (large) 18.dp else 12.dp
        Box(GlanceModifier.size(if (large) 28.dp else 20.dp), contentAlignment = Alignment.Center) {
            Box(GlanceModifier.size(dot).background(ColorProvider(Color(chip.color))).cornerRadius(dot / 2)) {}
        }
    }
}

@Composable
private fun Marker(chip: WidgetChip, color: ColorProvider) {
    val marker = chip.marker ?: return
    Text(
        text = marker,
        style = TextStyle(color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold),
        modifier = GlanceModifier.padding(start = 2.dp),
    )
}
