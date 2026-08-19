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

/**
 * Local vector-style gas utility illustration shared by authentication and guest readings.
 * It deliberately has no network/image dependency and scales cleanly across phones/tablets.
 */
@Composable
internal fun UtilityHeroIllustration(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val primary = MaterialTheme.colorScheme.primary
    val primarySoft = MaterialTheme.colorScheme.primaryContainer
    val surface = MaterialTheme.colorScheme.surface
    val orange = Color(0xFFF29A55)
    val green = Color(0xFF5FAE7B)
    val deepBlue = Color(0xFF1C6EA4)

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

            // Soft utility flows: blue gas network + warm orange energy line.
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
            drawPath(
                orangeFlow,
                color = orange.copy(alpha = 0.34f),
                style = Stroke(width = h * 0.055f),
            )

            // Distant city/home silhouette.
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

            // Gas pipeline entering the home.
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
            drawCircle(
                color = orange.copy(alpha = 0.90f),
                radius = h * 0.035f,
                center = Offset(w * 0.757f, pipeY - h * 0.19f),
            )

            // Small green accent: utility/eco leaf, intentionally secondary.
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
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(if (compact) 30.dp else 36.dp),
                )
            }
        }
    }
}
