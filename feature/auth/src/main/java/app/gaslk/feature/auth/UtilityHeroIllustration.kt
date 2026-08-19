package app.gaslk.feature.auth

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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

@Composable
internal fun UtilityBackdropBase(
    modifier: Modifier = Modifier,
    drawBottomPipe: Boolean = true,
) {
    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                0f to Color(0xFFEAF7FF),
                0.48f to Color(0xFFF8FCFF),
                1f to Color(0xFFE6F3FF),
            ),
        ),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            val wave1 = Path().apply {
                moveTo(-w * 0.10f, h * 0.49f)
                cubicTo(w * 0.14f, h * 0.41f, w * 0.36f, h * 0.55f, w * 0.58f, h * 0.49f)
                cubicTo(w * 0.80f, h * 0.43f, w * 0.93f, h * 0.36f, w * 1.10f, h * 0.40f)
            }
            drawPath(
                wave1,
                brush = Brush.horizontalGradient(
                    listOf(
                        UtilityBlue.copy(alpha = 0.09f),
                        UtilityBlue.copy(alpha = 0.18f),
                        UtilityDeepBlue.copy(alpha = 0.10f),
                    ),
                ),
                style = Stroke(width = h * 0.030f),
            )

            val wave2 = Path().apply {
                moveTo(-w * 0.12f, h * 0.67f)
                cubicTo(w * 0.18f, h * 0.57f, w * 0.42f, h * 0.72f, w * 0.68f, h * 0.63f)
                cubicTo(w * 0.82f, h * 0.59f, w * 0.94f, h * 0.56f, w * 1.10f, h * 0.59f)
            }
            drawPath(wave2, color = UtilityBlue.copy(alpha = 0.065f), style = Stroke(width = h * 0.018f))

            if (drawBottomPipe) {
                val bottomPipe = Path().apply {
                    moveTo(w * 0.38f, h * 0.96f)
                    cubicTo(w * 0.58f, h * 0.91f, w * 0.72f, h * 0.98f, w * 0.88f, h * 0.91f)
                    cubicTo(w * 0.96f, h * 0.87f, w * 0.99f, h * 0.81f, w * 1.05f, h * 0.79f)
                }
                drawPath(bottomPipe, color = UtilityOrange.copy(alpha = 0.82f), style = Stroke(width = h * 0.014f))
                drawPath(bottomPipe, color = Color.White.copy(alpha = 0.55f), style = Stroke(width = h * 0.003f))

                val leaf = Path().apply {
                    moveTo(w * 0.03f, h * 0.92f)
                    cubicTo(w * 0.07f, h * 0.84f, w * 0.13f, h * 0.86f, w * 0.12f, h * 0.94f)
                    cubicTo(w * 0.09f, h * 0.98f, w * 0.05f, h * 0.97f, w * 0.03f, h * 0.92f)
                    close()
                }
                drawPath(leaf, color = UtilityGreen.copy(alpha = 0.62f))
            }
        }
    }
}

@Composable
internal fun ApprovedHeroScene(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Box(modifier) {
        Image(
            painter = painterResource(R.drawable.gas_house_scene),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopEnd,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .fillMaxWidth(if (compact) 0.72f else 0.68f)
                .fillMaxHeight(),
        )

        Box(
            Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth(if (compact) 0.58f else 0.61f)
                .fillMaxHeight()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xFFF4FAFF).copy(alpha = 0.99f),
                            Color(0xFFF4FAFF).copy(alpha = 0.92f),
                            Color(0xFFF4FAFF).copy(alpha = 0.40f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )
    }
}

@Composable
internal fun UtilityFullScreenBackdrop(
    modifier: Modifier = Modifier,
    softenCenter: Boolean = true,
) {
    Box(modifier) {
        UtilityBackdropBase(Modifier.matchParentSize())
        ApprovedHeroScene(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(if (softenCenter) 330.dp else 270.dp),
            compact = !softenCenter,
        )
    }
}

@Composable
internal fun GasFlameMark(modifier: Modifier = Modifier) {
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

@Composable
internal fun UtilityHeroIllustration(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                listOf(
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                ),
            ),
            RoundedCornerShape(if (compact) 24.dp else 30.dp),
        ),
    ) {
        ApprovedHeroScene(Modifier.matchParentSize(), compact = true)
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
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
                    modifier = Modifier.size(if (compact) 54.dp else 64.dp),
                )
                Icon(
                    imageVector = Icons.Outlined.LocalFireDepartment,
                    contentDescription = null,
                    tint = UtilityOrange,
                    modifier = Modifier.size(if (compact) 30.dp else 36.dp),
                )
            }
        }
    }
}
