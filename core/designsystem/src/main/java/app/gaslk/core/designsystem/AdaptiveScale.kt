package app.gaslk.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

/**
 * Keeps the layout proportional on phones with an enlarged "Display size" or font size.
 *
 * The cabinet screens are designed for a 360 dp wide phone. With system zoom a 1080 px phone can
 * report only 300–330 dp, and a 1.3–1.5 font scale on top of that made the hero card break words
 * ("Задолженнос-ть") and squeezed equipment names into a few characters per line. The density is
 * reduced only as far as needed to restore the reference width (never more than [MIN_DENSITY_RATIO]),
 * and the font scale is capped at [MAX_FONT_SCALE] so text stays larger than default but no longer
 * breaks the layout.
 */
object AdaptiveScale {
    const val REFERENCE_WIDTH_DP = 360f
    const val MAX_FONT_SCALE = 1.15f
    const val MIN_DENSITY_RATIO = 0.80f

    data class Result(val density: Float, val fontScale: Float)

    /**
     * [userScale] is the interface scale chosen in Settings (0.9 / 1.0 / 1.1). It scales the
     * whole layout uniformly after the zoom/font protection, so 90% makes everything denser
     * without breaking proportions.
     */
    fun adapt(density: Float, fontScale: Float, smallestWidthDp: Int, userScale: Float = 1f): Result {
        val base = adaptSystem(density, fontScale, smallestWidthDp)
        return base.copy(density = base.density * userScale.coerceIn(0.85f, 1.15f))
    }

    private fun adaptSystem(density: Float, fontScale: Float, smallestWidthDp: Int): Result {
        val widthDp = smallestWidthDp.toFloat()
        val adaptedDensity = if (widthDp >= 1f && widthDp < REFERENCE_WIDTH_DP) {
            val widthPx = widthDp * density
            max(widthPx / REFERENCE_WIDTH_DP, density * MIN_DENSITY_RATIO)
        } else {
            density
        }
        return Result(adaptedDensity, min(fontScale, MAX_FONT_SCALE))
    }
}

@Composable
fun AdaptiveDensity(userScale: Float = 1f, content: @Composable () -> Unit) {
    val system = LocalDensity.current
    val configuration = LocalConfiguration.current
    val adapted = remember(system.density, system.fontScale, configuration.smallestScreenWidthDp, userScale) {
        val result = AdaptiveScale.adapt(system.density, system.fontScale, configuration.smallestScreenWidthDp, userScale)
        if (result.density == system.density && result.fontScale == system.fontScale) system
        else Density(result.density, result.fontScale)
    }
    CompositionLocalProvider(LocalDensity provides adapted, content = content)
}

/**
 * Width available for text-heavy layouts, corrected by the active font scale. Use it for
 * "one or two columns" decisions so a large font switches to the stacked layout early enough.
 */
@Composable
fun textAwareWidth(width: Dp): Dp = width / max(LocalDensity.current.fontScale, 1f)

/** Reference breakpoints shared by all screens. */
object GasBreakpoints {
    val Compact: Dp = 360.dp
    val TwoPane: Dp = 380.dp
    val Wide: Dp = 760.dp
}
