package app.gaslk.feature.auth

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

private val UtilityOrange = Color(0xFFFF8B2C)
private val UtilityGreen = Color(0xFF65B97E)
private val UtilityBlue = Color(0xFF0874D1)
private val UtilityDeepBlue = Color(0xFF0A4E86)

/**
 * Full-screen backdrop matching the approved reference more closely.
 *
 * The recognisable house/gas-meter/pipeline scene is a small bundled WebP derived from the
 * approved composition, while the surrounding waves/pipe accents are still native Compose.
 * There is no network dependency and no UI text is baked into the bitmap.
 */
@Composable
internal fun UtilityFullScreenBackdrop(
    modifier: Modifier = Modifier,
    softenCenter: Boolean = true,
) {
    val surface = MaterialTheme.colorScheme.surface

    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                0f to Color(0xFFEAF7FF),
                0.46f to Color(0xFFF8FCFF),
                1f to Color(0xFFE4F2FF),
            ),
        ),
    ) {
        // Detailed visual anchor from the approved mock-up. Keep it on the right so native
        // CHMNG/title copy remains readable on the left.
        Image(
            painter = painterResource(R.drawable.gas_house_scene),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopEnd,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .fillMaxWidth(0.70f)
                .fillMaxHeight(0.44f),
        )

        // White-to-transparent veil prevents the raster art from fighting the title on compact
        // phones while preserving the detailed house and meter on the right.
        Box(
            Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth(0.69f)
                .fillMaxHeight(0.44f)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xFFF4FAFF).copy(alpha = 0.98f),
                            Color(0xFFF4FAFF).copy(alpha = 0.88f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )

        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Distant city and service infrastructure remain intentionally subtle.
            val skylineBase = h * 0.39f
            val city = listOf(
                0.02f to 0.15f,
                0.10f to 0.09f,
                0.18f to 0.13f,
                0.30f to 0.08f,
                0.40f to 0.17f,
                0.50f to 0.10f,
            )
            city.forEachIndexed { index, (x, heightFactor) ->
                val bw = if (index % 2 == 0) w * 0.045f else w * 0.065f
                drawRoundRect(
                    color = UtilityBlue.copy(alpha = 0.05f),
                    topLeft = Offset(w * x, skylineBase - h * heightFactor),
                    size = Size(bw, h * heightFactor),
                    cornerRadius = CornerRadius(7f, 7f),
                )
            }

            // Blue ribbons from the approved composition.
            val blueFlow = Path().apply {
                moveTo(-w * 0.10f, h * 0.48f)
                cubicTo(w * 0.15f, h * 0.39f, w * 0.34f, h * 0.53f, w * 0.57f, h * 0.48f)
                cubicTo(w * 0.80f, h * 0.42f, w * 0.91f, h * 0.35f, w * 1.11f, h * 0.40f)
            }
            drawPath(
                blueFlow,
                brush = Brush.horizontalGradient(
                    listOf(
                        UtilityBlue.copy(alpha = 0.10f),
                        UtilityBlue.copy(alpha = 0.20f),
                        UtilityDeepBlue.copy(alpha = 0.11f),
                    ),
                ),
                style = Stroke(width = h * 0.033f),
            )

            val blueFlow2 = Path().apply {
                moveTo(-w * 0.08f, h * 0.63f)
                cubicTo(w * 0.22f, h * 0.55f, w * 0.43f, h * 0.69f, w * 0.69f, h * 0.61f)
                cubicTo(w * 0.82f, h * 0.57f, w * 0.94f, h * 0.54f, w * 1.10f, h * 0.57f)
            }
            drawPath(
                blueFlow2,
                color = UtilityBlue.copy(alpha = 0.075f),
                style = Stroke(width = h * 0.020f),
            )

            // Orange pipe reappears around the content near the bottom, as in the accepted mock-up.
            val bottomPipe = Path().apply {
                moveTo(w * 0.39f, h * 0.96f)
                cubicTo(w * 0.58f, h * 0.91f, w * 0.72f, h * 0.98f, w * 0.88f, h * 0.91f)
                cubicTo(w * 0.96f, h * 0.87f, w * 0.98f, h * 0.81f, w * 1.05f, h * 0.79f)
            }
            drawPath(bottomPipe, color = UtilityOrange.copy(alpha = 0.80f), style = Stroke(width = h * 0.014f))
            drawPath(bottomPipe, color = Color.White.copy(alpha = 0.54f), style = Stroke(width = h * 0.003f))

            // Small greenery accents. Blue/orange stay dominant.
            drawOval(
                color = UtilityGreen.copy(alpha = 0.55f),
                topLeft = Offset(w * 0.02f, h * 0.88f),
                size = Size(w * 0.14f, h * 0.07f),
            )
            drawOval(
                color = UtilityGreen.copy(alpha = 0.38f),
                topLeft = Offset(w * 0.89f, h * 0.54f),
                size = Size(w * 0.07f, h * 0.04f),
            )

            if (softenCenter) {
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            surface.copy(alpha = 0.22f),
                            surface.copy(alpha = 0.12f),
                        ),
                        startY = h * 0.30f,
                        endY = h * 0.90f,
                    ),
                    topLeft = Offset(w * 0.01f, h * 0.28f),
                    size = Size(w * 0.98f, h * 0.66f),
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
