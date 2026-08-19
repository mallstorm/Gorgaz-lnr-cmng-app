package app.gaslk.feature.auth

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

private val UtilityOrange = Color(0xFFFF8B2C)
private val UtilityGreen = Color(0xFF65B97E)
private val UtilityBlue = Color(0xFF0874D1)
private val UtilityDeepBlue = Color(0xFF0A4E86)

/**
 * Full-screen local vector backdrop for the approved login/guest-reading visual language.
 * No remote asset is required: the house, meter, pipeline, city and landscape are drawn in
 * Compose and therefore remain crisp on different Android resolutions and work offline.
 */
@Composable
internal fun UtilityFullScreenBackdrop(
    modifier: Modifier = Modifier,
    softenCenter: Boolean = true,
) {
    val surface = MaterialTheme.colorScheme.surface
    val primary = MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                0f to Color(0xFFEAF7FF),
                0.42f to Color(0xFFF8FCFF),
                1f to Color(0xFFE7F4FF),
            ),
        ),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Distant city: intentionally low contrast so the form stays readable.
            val skylineBase = h * 0.38f
            val city = listOf(
                0.03f to 0.19f,
                0.10f to 0.11f,
                0.18f to 0.15f,
                0.30f to 0.09f,
                0.39f to 0.18f,
                0.47f to 0.12f,
                0.56f to 0.23f,
                0.66f to 0.14f,
                0.77f to 0.20f,
                0.90f to 0.12f,
            )
            city.forEachIndexed { index, (x, heightFactor) ->
                val bw = if (index % 3 == 0) w * 0.045f else w * 0.065f
                drawRoundRect(
                    color = UtilityBlue.copy(alpha = 0.055f),
                    topLeft = Offset(w * x, skylineBase - h * heightFactor),
                    size = Size(bw, h * heightFactor),
                    cornerRadius = CornerRadius(7f, 7f),
                )
            }

            // Blue utility flow across the full composition.
            val blueFlow = Path().apply {
                moveTo(-w * 0.10f, h * 0.48f)
                cubicTo(w * 0.16f, h * 0.38f, w * 0.36f, h * 0.54f, w * 0.56f, h * 0.49f)
                cubicTo(w * 0.78f, h * 0.43f, w * 0.90f, h * 0.34f, w * 1.12f, h * 0.39f)
            }
            drawPath(
                blueFlow,
                brush = Brush.horizontalGradient(
                    listOf(
                        UtilityBlue.copy(alpha = 0.10f),
                        UtilityBlue.copy(alpha = 0.22f),
                        UtilityDeepBlue.copy(alpha = 0.12f),
                    ),
                ),
                style = Stroke(width = h * 0.035f),
            )

            // Warm gas pipeline sweeping behind the cards and returning at the bottom-right.
            val orangeFlow = Path().apply {
                moveTo(-w * 0.06f, h * 0.31f)
                cubicTo(w * 0.18f, h * 0.24f, w * 0.42f, h * 0.35f, w * 0.63f, h * 0.29f)
                cubicTo(w * 0.79f, h * 0.24f, w * 0.91f, h * 0.19f, w * 1.08f, h * 0.22f)
            }
            drawPath(
                orangeFlow,
                color = UtilityOrange.copy(alpha = 0.36f),
                style = Stroke(width = h * 0.009f),
            )

            val bottomPipe = Path().apply {
                moveTo(w * 0.40f, h * 0.94f)
                cubicTo(w * 0.61f, h * 0.90f, w * 0.72f, h * 0.98f, w * 0.88f, h * 0.91f)
                cubicTo(w * 0.95f, h * 0.88f, w * 0.98f, h * 0.82f, w * 1.04f, h * 0.80f)
            }
            drawPath(
                bottomPipe,
                color = UtilityOrange.copy(alpha = 0.74f),
                style = Stroke(width = h * 0.014f),
            )
            drawPath(
                bottomPipe,
                color = Color.White.copy(alpha = 0.50f),
                style = Stroke(width = h * 0.003f),
            )

            // Approved visual anchor: detailed house in the upper-right quadrant.
            val houseLeft = w * 0.57f
            val houseTop = h * 0.045f
            val houseW = w * 0.39f
            val houseH = h * 0.25f
            drawRoundRect(
                color = Color(0xFFF7FBFF).copy(alpha = 0.98f),
                topLeft = Offset(houseLeft, houseTop + h * 0.055f),
                size = Size(houseW, houseH),
                cornerRadius = CornerRadius(18f, 18f),
            )
            val roof = Path().apply {
                moveTo(houseLeft - w * 0.035f, houseTop + h * 0.075f)
                lineTo(houseLeft + houseW * 0.48f, houseTop)
                lineTo(houseLeft + houseW + w * 0.035f, houseTop + h * 0.075f)
                lineTo(houseLeft + houseW * 0.91f, houseTop + h * 0.095f)
                lineTo(houseLeft + houseW * 0.48f, houseTop + h * 0.028f)
                lineTo(houseLeft + houseW * 0.06f, houseTop + h * 0.095f)
                close()
            }
            drawPath(roof, color = UtilityDeepBlue.copy(alpha = 0.84f))

            // Door and warm window.
            drawRoundRect(
                color = UtilityDeepBlue.copy(alpha = 0.90f),
                topLeft = Offset(houseLeft + houseW * 0.14f, houseTop + houseH * 0.62f),
                size = Size(houseW * 0.20f, houseH * 0.45f),
                cornerRadius = CornerRadius(8f, 8f),
            )
            drawRoundRect(
                color = Color(0xFFFFD78A).copy(alpha = 0.88f),
                topLeft = Offset(houseLeft + houseW * 0.58f, houseTop + houseH * 0.33f),
                size = Size(houseW * 0.19f, houseH * 0.20f),
                cornerRadius = CornerRadius(6f, 6f),
            )
            drawLine(
                color = UtilityBlue.copy(alpha = 0.35f),
                start = Offset(houseLeft + houseW * 0.675f, houseTop + houseH * 0.33f),
                end = Offset(houseLeft + houseW * 0.675f, houseTop + houseH * 0.53f),
                strokeWidth = 2f,
            )

            // Wall gas-box and orange supply line.
            drawRoundRect(
                color = Color.White.copy(alpha = 0.96f),
                topLeft = Offset(houseLeft + houseW * 0.79f, houseTop + houseH * 0.36f),
                size = Size(houseW * 0.11f, houseW * 0.11f),
                cornerRadius = CornerRadius(8f, 8f),
            )
            val housePipe = Path().apply {
                moveTo(houseLeft + houseW * 0.845f, houseTop + houseH * 0.47f)
                lineTo(houseLeft + houseW * 0.845f, houseTop + houseH * 0.72f)
                quadraticTo(
                    houseLeft + houseW * 0.84f,
                    houseTop + houseH * 0.78f,
                    houseLeft + houseW * 0.77f,
                    houseTop + houseH * 0.78f,
                )
                lineTo(houseLeft + houseW * 0.54f, houseTop + houseH * 0.78f)
            }
            drawPath(housePipe, color = UtilityOrange, style = Stroke(width = h * 0.006f))

            // Gas meter on the right, intentionally recognisable but decorative.
            val meterLeft = w * 0.76f
            val meterTop = h * 0.235f
            val meterW = w * 0.20f
            val meterH = h * 0.12f
            drawRoundRect(
                color = Color(0xFFF6FAFE).copy(alpha = 0.99f),
                topLeft = Offset(meterLeft, meterTop),
                size = Size(meterW, meterH),
                cornerRadius = CornerRadius(22f, 22f),
            )
            drawRoundRect(
                color = UtilityDeepBlue.copy(alpha = 0.90f),
                topLeft = Offset(meterLeft + meterW * 0.16f, meterTop + meterH * 0.34f),
                size = Size(meterW * 0.68f, meterH * 0.26f),
                cornerRadius = CornerRadius(7f, 7f),
            )
            // Meter pipes.
            drawRoundRect(
                color = UtilityDeepBlue.copy(alpha = 0.75f),
                topLeft = Offset(meterLeft + meterW * 0.24f, meterTop - h * 0.032f),
                size = Size(meterW * 0.14f, h * 0.035f),
                cornerRadius = CornerRadius(7f, 7f),
            )
            drawRoundRect(
                color = UtilityDeepBlue.copy(alpha = 0.75f),
                topLeft = Offset(meterLeft + meterW * 0.62f, meterTop - h * 0.032f),
                size = Size(meterW * 0.14f, h * 0.035f),
                cornerRadius = CornerRadius(7f, 7f),
            )

            // Green landscape accents, deliberately secondary to blue/orange.
            drawOval(
                color = UtilityGreen.copy(alpha = 0.55f),
                topLeft = Offset(w * 0.53f, h * 0.20f),
                size = Size(w * 0.11f, h * 0.065f),
            )
            drawOval(
                color = UtilityGreen.copy(alpha = 0.46f),
                topLeft = Offset(w * 0.90f, h * 0.14f),
                size = Size(w * 0.07f, h * 0.04f),
            )
            drawOval(
                color = UtilityGreen.copy(alpha = 0.50f),
                topLeft = Offset(w * 0.02f, h * 0.88f),
                size = Size(w * 0.13f, h * 0.07f),
            )

            // A soft white veil beneath the interactive center keeps text/forms readable while
            // still allowing the illustration to remain visible around and behind the cards.
            if (softenCenter) {
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.05f),
                            surface.copy(alpha = 0.34f),
                            surface.copy(alpha = 0.14f),
                        ),
                        startY = h * 0.30f,
                        endY = h * 0.88f,
                    ),
                    topLeft = Offset(w * 0.02f, h * 0.28f),
                    size = Size(w * 0.96f, h * 0.64f),
                    cornerRadius = CornerRadius(42f, 42f),
                )
            }
        }
    }
}

/** Blue outer flame with a warm orange inner flame, matching the approved CHMNG mock-up. */
@Composable
internal fun GasFlameMark(
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val outer = Path().apply {
            moveTo(w * 0.50f, h * 0.03f)
            cubicTo(w * 0.45f, h * 0.24f, w * 0.18f, h * 0.34f, w * 0.18f, h * 0.61f)
            cubicTo(w * 0.18f, h * 0.85f, w * 0.34f, h * 0.97f, w * 0.50f, h * 0.98f)
            cubicTo(w * 0.70f, h * 0.97f, w * 0.83f, h * 0.83f, w * 0.82f, h * 0.61f)
            cubicTo(w * 0.81f, h * 0.43f, w * 0.67f, h * 0.31f, w * 0.58f, h * 0.20f)
            cubicTo(w * 0.54f, h * 0.15f, w * 0.52f, h * 0.09f, w * 0.50f, h * 0.03f)
            close()
        }
        drawPath(outer, color = UtilityBlue, style = Stroke(width = w * 0.08f))

        val inner = Path().apply {
            moveTo(w * 0.50f, h * 0.40f)
            cubicTo(w * 0.46f, h * 0.55f, w * 0.34f, h * 0.62f, w * 0.35f, h * 0.75f)
            cubicTo(w * 0.36f, h * 0.88f, w * 0.44f, h * 0.93f, w * 0.51f, h * 0.94f)
            cubicTo(w * 0.62f, h * 0.92f, w * 0.68f, h * 0.84f, w * 0.67f, h * 0.74f)
            cubicTo(w * 0.66f, h * 0.62f, w * 0.56f, h * 0.54f, w * 0.50f, h * 0.40f)
            close()
        }
        drawPath(inner, color = UtilityOrange, style = Stroke(width = w * 0.07f))
    }
}

/**
 * Legacy compact hero remains available for smaller auth sub-flows and compatibility screens.
 */
@Composable
internal fun UtilityHeroIllustration(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val primary = MaterialTheme.colorScheme.primary
    val primarySoft = MaterialTheme.colorScheme.primaryContainer
    val surface = MaterialTheme.colorScheme.surface
    val orange = UtilityOrange
    val green = UtilityGreen
    val deepBlue = UtilityDeepBlue

    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                listOf(
                    primarySoft.copy(alpha = 0.55f),
                    surface.copy(alpha = 0.96f),
                ),
            ),
            RoundedCornerShape(if (compact) 24.dp else 32.dp),
        ),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            val blueFlow = Path().apply {
                moveTo(-w * 0.06f, h * 0.66f)
                cubicTo(w * 0.23f, h * 0.46f, w * 0.54f, h * 0.83f, w * 1.08f, h * 0.50f)
            }
            drawPath(
                blueFlow,
                brush = Brush.horizontalGradient(listOf(primary.copy(alpha = 0.20f), deepBlue.copy(alpha = 0.36f))),
                style = Stroke(width = h * 0.12f),
            )

            val orangeFlow = Path().apply {
                moveTo(-w * 0.04f, h * 0.30f)
                cubicTo(w * 0.24f, h * 0.12f, w * 0.52f, h * 0.38f, w * 1.06f, h * 0.18f)
            }
            drawPath(orangeFlow, color = orange.copy(alpha = 0.34f), style = Stroke(width = h * 0.055f))

            val groundY = h * 0.82f
            drawRoundRect(
                color = deepBlue.copy(alpha = 0.10f),
                topLeft = Offset(w * 0.06f, groundY),
                size = Size(w * 0.88f, h * 0.045f),
                cornerRadius = CornerRadius(h * 0.02f),
            )

            val houseLeft = w * 0.10f
            val houseTop = h * 0.55f
            val houseW = w * 0.22f
            val houseH = h * 0.23f
            drawRoundRect(
                color = deepBlue.copy(alpha = 0.20f),
                topLeft = Offset(houseLeft, houseTop + h * 0.06f),
                size = Size(houseW, houseH - h * 0.06f),
                cornerRadius = CornerRadius(h * 0.02f),
            )
            val roof = Path().apply {
                moveTo(houseLeft - w * 0.02f, houseTop + h * 0.07f)
                lineTo(houseLeft + houseW * 0.50f, houseTop)
                lineTo(houseLeft + houseW + w * 0.02f, houseTop + h * 0.07f)
                close()
            }
            drawPath(roof, color = primary.copy(alpha = 0.30f))
            drawRoundRect(
                color = orange.copy(alpha = 0.42f),
                topLeft = Offset(houseLeft + houseW * 0.62f, houseTop + houseH * 0.47f),
                size = Size(houseW * 0.18f, houseH * 0.22f),
                cornerRadius = CornerRadius(4f),
            )

            val pipeY = h * 0.74f
            drawRoundRect(
                color = primary.copy(alpha = 0.55f),
                topLeft = Offset(w * 0.28f, pipeY),
                size = Size(w * 0.60f, h * 0.035f),
                cornerRadius = CornerRadius(h * 0.02f),
            )
            drawRoundRect(
                color = primary.copy(alpha = 0.55f),
                topLeft = Offset(w * 0.74f, pipeY - h * 0.18f),
                size = Size(h * 0.035f, h * 0.19f),
                cornerRadius = CornerRadius(h * 0.02f),
            )
            drawCircle(color = orange.copy(alpha = 0.90f), radius = h * 0.035f, center = Offset(w * 0.757f, pipeY - h * 0.19f))

            val leaf = Path().apply {
                moveTo(w * 0.86f, h * 0.28f)
                cubicTo(w * 0.96f, h * 0.18f, w * 0.99f, h * 0.31f, w * 0.89f, h * 0.38f)
                cubicTo(w * 0.85f, h * 0.35f, w * 0.84f, h * 0.31f, w * 0.86f, h * 0.28f)
                close()
            }
            drawPath(leaf, color = green.copy(alpha = 0.78f))
        }

        Surface(
            modifier = Modifier
                .align(Alignment.Center)
                .size(if (compact) 76.dp else 92.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
            tonalElevation = 2.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.Fingerprint,
                    contentDescription = null,
                    tint = primary.copy(alpha = 0.78f),
                    modifier = Modifier.size(if (compact) 54.dp else 64.dp),
                )
                Icon(
                    imageVector = Icons.Outlined.LocalFireDepartment,
                    contentDescription = null,
                    tint = orange,
                    modifier = Modifier.align(Alignment.Center).size(if (compact) 30.dp else 36.dp),
                )
            }
        }
    }
}
