package dev.vmikk.eventtracker.screenshots

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import dev.vmikk.eventtracker.domain.model.ThemeMode
import dev.vmikk.eventtracker.ui.theme.TrackerTheme

/** Theme × font-scale variants every screenshot is taken in, encoded in the file name suffix. */
enum class ShotVariant(val suffix: String, val themeMode: ThemeMode, val fontScale: Float) {
    LIGHT("light", ThemeMode.LIGHT, 1f),
    DARK("dark", ThemeMode.DARK, 1f),
    LIGHT_FONT_200("light_font200", ThemeMode.LIGHT, 2f),
}

/**
 * Exact match: Robolectric native rendering is deterministic on one machine, and any tolerance hides real changes in
 * tall images (a changed line of text was < 1 % of a settings screenshot). Re-record after JDK/Robolectric upgrades.
 */
private val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0f))

/**
 * Captures [content] as `src/test/screenshots/<name>_<variant>.png` for every entry of [variants], rendered in
 * [TrackerTheme] with the static (non-dynamic) palette on a [Surface], so images do not depend on the wallpaper.
 *
 * Use from a `@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE)` test; pin the device
 * size with `@Config(qualifiers = ...)` when layout depends on it. Content must be stateless (UiState + no-op
 * actions); never a `hiltViewModel()` screen.
 */
fun shoot(name: String, variants: List<ShotVariant> = ShotVariant.entries, content: @Composable () -> Unit) {
    variants.forEach { variant ->
        captureRoboImage(filePath = "src/test/screenshots/${name}_${variant.suffix}.png", roborazziOptions = options) {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, variant.fontScale)) {
                TrackerTheme(themeMode = variant.themeMode, dynamicColor = false) {
                    Surface { content() }
                }
            }
        }
    }
}
