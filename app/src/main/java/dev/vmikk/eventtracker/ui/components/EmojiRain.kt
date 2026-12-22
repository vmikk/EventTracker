package dev.vmikk.eventtracker.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import kotlin.random.Random

/** One kind of falling thing: an [emoji], or a dot in [color] (ARGB) for event types without one. */
data class RainItem(val emoji: String?, val color: Int)

private const val DROP_COUNT = 40
private const val RAIN_MS = 3_000
private const val EMOJI_DP = 32
private const val MAX_START = 0.45f
private const val MIN_FALL = 0.4f
private const val MAX_TILT = 40f

/**
 * A drop's path, in fractions of the screen and the animation: it starts at [start], takes [fall] to cross the
 * height (`start + fall <= 1`, so every drop has left the screen at the end) and turns by [tilt] degrees each way.
 */
private class Drop(val x: Float, val start: Float, val fall: Float, val tilt: Float)

private fun randomDrops(random: Random) = List(DROP_COUNT) {
    val start = random.nextFloat() * MAX_START
    Drop(
        x = random.nextFloat(),
        start = start,
        fall = MIN_FALL + random.nextFloat() * (1f - start - MIN_FALL),
        tilt = (random.nextFloat() * 2 - 1) * MAX_TILT,
    )
}

/**
 * Decorative overlay: [items] fall down the screen once, then [onFinished] is called. It takes no touches and is
 * invisible to TalkBack. Callers skip it when [rememberReduceMotion] is true.
 */
@Composable
fun EmojiRain(items: List<RainItem>, onFinished: () -> Unit, modifier: Modifier = Modifier) {
    val progress = remember { Animatable(0f) }
    val currentOnFinished by rememberUpdatedState(onFinished)
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(RAIN_MS, easing = LinearEasing))
        currentOnFinished()
    }
    val drops = remember { randomDrops(Random.Default) }
    RainFrame(items, drops, { progress.value }, modifier)
}

@Composable
private fun RainFrame(items: List<RainItem>, drops: List<Drop>, progress: () -> Float, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    // Sized in dp: decoration does not grow with the font scale.
    val fontSize = with(LocalDensity.current) { EMOJI_DP.dp.toSp() }
    val glyphs = remember(items, measurer, fontSize) {
        items.map { item -> item.emoji?.let { measurer.measure(it, TextStyle(fontSize = fontSize)) } }
    }
    Canvas(modifier.fillMaxSize()) {
        if (items.isEmpty()) return@Canvas
        val margin = EMOJI_DP.dp.toPx()
        drops.forEachIndexed { index, drop ->
            val t = (progress() - drop.start) / drop.fall
            if (t <= 0f || t >= 1f) return@forEachIndexed
            val center = Offset(drop.x * size.width, -margin + t * (size.height + 2 * margin))
            val glyph = glyphs[index % items.size]
            if (glyph == null) {
                drawCircle(Color(items[index % items.size].color), radius = margin / 3, center = center)
            } else {
                rotate(drop.tilt * (2 * t - 1), pivot = center) {
                    drawText(glyph, topLeft = center - Offset(glyph.size.width / 2f, glyph.size.height / 2f))
                }
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun EmojiRainPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface {
            val items = listOf(
                RainItem("🏋️", 0xFF43A047.toInt()),
                RainItem("📚", 0xFF1E88E5.toInt()),
                RainItem(null, 0xFFE53935.toInt()),
            )
            RainFrame(items, remember { randomDrops(Random(1)) }, { 0.5f })
        }
    }
}
