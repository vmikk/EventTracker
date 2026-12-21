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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import java.text.BreakIterator

/**
 * Visual identity of an event type: its emoji, or a filled circle of its color when there is no emoji. When [label]
 * (the type name) is given and [size] is at least 14 dp, the dot carries the label's first letter so the type is not
 * identified by color alone.
 * Decorative only (no content description) — callers describe the type/state in their own semantics.
 */
@Composable
fun EventTypeIcon(emoji: String?, color: Int, modifier: Modifier = Modifier, size: Dp = 24.dp, label: String? = null) {
    val density = LocalDensity.current
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        if (!emoji.isNullOrBlank()) {
            Text(
                text = emoji,
                // Sized from the box in dp (not sp): the box already scales with the font where callers want that.
                fontSize = with(density) { (size * EMOJI_SCALE).toSp() },
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        } else {
            val letter = if (size >= MIN_LETTER_SIZE) firstGrapheme(label) else null
            val dotSize = size * if (letter != null) LETTER_DOT_SCALE else DOT_SCALE
            val dotColor = Color(color)
            Box(
                Modifier
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(dotColor),
                contentAlignment = Alignment.Center,
            ) {
                if (letter != null) {
                    Text(
                        text = letter,
                        color = if (dotColor.luminance() > LIGHT_DOT_LUMINANCE) Color.Black else Color.White,
                        fontSize = with(density) { (dotSize * LETTER_SCALE).toSp() },
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private const val EMOJI_SCALE = 0.75f
private const val DOT_SCALE = 0.6f
private const val LETTER_DOT_SCALE = 0.9f
private const val LETTER_SCALE = 0.6f
private const val LIGHT_DOT_LUMINANCE = 0.5f
private val MIN_LETTER_SIZE = 14.dp

/** First user-perceived character (grapheme cluster) of [text], upper-cased; null for null/blank text. */
fun firstGrapheme(text: String?): String? {
    val trimmed = text?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    val iterator = BreakIterator.getCharacterInstance()
    iterator.setText(trimmed)
    return trimmed.substring(0, iterator.next()).uppercase()
}

@PreviewLightDark
@Composable
private fun EventTypeIconPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface {
            Row {
                EventTypeIcon(emoji = "🏋️", color = 0xFF43A047.toInt(), size = 40.dp)
                EventTypeIcon(emoji = null, color = 0xFF1E88E5.toInt(), size = 40.dp, label = "Reading")
            }
        }
    }
}
