package dev.vmikk.eventtracker.ui.calendar

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.ui.components.EventTypeIcon

private const val NOT_HAPPENED_ALPHA = 0.7f
private const val STRIKE_LOW = 0.85f
private const val STRIKE_HIGH = 0.15f

/**
 * One marker: emoji or colored dot for event types, a neutral ring for custom entries.
 * NOT_HAPPENED is desaturated and struck through (never color only).
 */
@Composable
internal fun MarkerView(marker: MarkerUi, size: Dp, modifier: Modifier = Modifier) {
    when (marker) {
        is MarkerUi.Event -> {
            val strikeColor = MaterialTheme.colorScheme.onSurface
            val effect = if (marker.state == EntryState.NOT_HAPPENED) {
                Modifier.desaturatedAndStruck(strikeColor)
            } else {
                Modifier
            }
            Box(modifier.size(size).then(effect)) {
                EventTypeIcon(marker.emoji, marker.color, size = size)
            }
        }

        is MarkerUi.Custom -> Box(
            modifier
                .size(size)
                .padding(size / 5)
                .clip(CircleShape)
                .border(1.5.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape),
        )
    }
}

private fun Modifier.desaturatedAndStruck(strikeColor: Color): Modifier = drawWithContent {
    val paint = Paint().apply {
        colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
        alpha = NOT_HAPPENED_ALPHA
    }
    drawIntoCanvas { canvas ->
        canvas.saveLayer(Rect(Offset.Zero, size), paint)
        drawContent()
        canvas.restore()
    }
    drawLine(
        color = strikeColor,
        start = Offset(0f, size.height * STRIKE_LOW),
        end = Offset(size.width, size.height * STRIKE_HIGH),
        strokeWidth = 1.5.dp.toPx(),
    )
}
