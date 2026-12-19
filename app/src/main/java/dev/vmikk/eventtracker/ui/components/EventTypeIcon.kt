package dev.vmikk.eventtracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vmikk.eventtracker.ui.theme.TrackerTheme

/**
 * Visual identity of an event type: its emoji, or a filled circle of its color when there is no emoji.
 * Decorative only (no content description) — callers describe the type/state in their own semantics.
 */
@Composable
fun EventTypeIcon(emoji: String?, color: Int, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        if (!emoji.isNullOrBlank()) {
            Text(
                text = emoji,
                fontSize = (size.value * EMOJI_SCALE).sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        } else {
            Box(
                Modifier
                    .size(size * DOT_SCALE)
                    .clip(CircleShape)
                    .background(Color(color)),
            )
        }
    }
}

private const val EMOJI_SCALE = 0.75f
private const val DOT_SCALE = 0.6f

@PreviewLightDark
@Composable
private fun EventTypeIconPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface {
            Row {
                EventTypeIcon(emoji = "🏋️", color = 0xFF43A047.toInt(), size = 40.dp)
                EventTypeIcon(emoji = null, color = 0xFF1E88E5.toInt(), size = 40.dp)
            }
        }
    }
}
