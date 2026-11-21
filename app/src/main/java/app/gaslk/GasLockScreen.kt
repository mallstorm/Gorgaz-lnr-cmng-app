package app.gaslk

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Full-screen lock surface based on the approved gas + fingerprint concept.
 * The illustration is drawn locally in Compose; no personal data or remote image is required.
 */
@Composable
fun GasLockScreen(
    onUnlock: () -> Unit,
    onLogout: () -> Unit,
    onGuestReadings: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colorStops = arrayOf(
                        0.00f to Color(0xFFFFF7E8),
                        0.24f to Color(0xFFFFD48A),
                        0.48f to Color(0xFFF8F6E7),
                        0.64f to Color(0xFFD9EFE1),
                        1.00f to Color(0xFFBDE2F5),
                    ),
                    start = Offset.Zero,
                    end = Offset(1200f, 1900f),
                ),
            ),
    ) {
        GasUtilityBackdrop(Modifier.matchParentSize())

        IconButton(
            onClick = onLogout,
            modifier = Modifier
                .statusBarsPadding()
                .align(Alignment.TopEnd)
                .padding(top = 8.dp, end = 16.dp),
        ) {
            Icon(
                Icons.Outlined.Logout,
                contentDescription = "Выйти из кабинета",
                tint = Color(0xFF15639B),
                modifier = Modifier.size(27.dp),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(0.16f))

            Surface(
                modifier = Modifier.size(132.dp),
                shape = RoundedCornerShape(52.dp),
                color = Color.White.copy(alpha = 0.88f),
                shadowElevation = 12.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    GasFingerprintMark(Modifier.size(108.dp))
                }
            }

            Spacer(Modifier.height(22.dp))
            Text(
                text = "ЧМНГ Луганск",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF16324D),
            )
            Text(
                text = "Кабинет абонента",
                style = MaterialTheme.typography.titleMedium,
                color = Color(0xFF33526E),
            )
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier
                    .width(46.dp)
                    .height(3.dp)
                    .background(Color(0xFFFF8A1F), RoundedCornerShape(50)),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Используйте биометрию\nдля разблокировки приложения",
                textAlign = TextAlign.Center,
                fontSize = 17.sp,
                lineHeight = 23.sp,
                color = Color(0xFF244460),
            )

            Spacer(Modifier.weight(0.52f))

            Button(
                onClick = onUnlock,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 60.dp),
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFFF8A1F),
                    contentColor = Color.White,
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 7.dp),
            ) {
                Icon(Icons.Outlined.LockOpen, null, modifier = Modifier.size(25.dp))
                Spacer(Modifier.width(12.dp))
                Text("Разблокировать", fontSize = 19.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = onGuestReadings,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                shape = RoundedCornerShape(22.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = Color(0xFF15639B),
                    containerColor = Color.White.copy(alpha = 0.75f),
                ),
            ) {
                Icon(Icons.Outlined.Speed, null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text("Передать показания без входа", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.weight(0.08f))
        }
    }
}

@Composable
private fun GasFingerprintMark(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val blue = Color(0xFF168BCB)
        val orange = Color(0xFFFF8A1F)
        val green = Color(0xFF43A96B)
        val strokeWidth = size.minDimension * 0.055f
        val center = Offset(size.width * 0.50f, size.height * 0.49f)

        // Fingerprint arcs. Their lower opening forms the visual silhouette of a flame.
        val arcs = listOf(
            Triple(0.12f, 0.10f, 0.76f),
            Triple(0.20f, 0.18f, 0.60f),
            Triple(0.28f, 0.26f, 0.44f),
        )
        arcs.forEachIndexed { index, (left, top, span) ->
            drawArc(
                brush = Brush.sweepGradient(listOf(orange, blue, blue)),
                startAngle = 205f,
                sweepAngle = 275f,
                useCenter = false,
                topLeft = Offset(size.width * left, size.height * top),
                size = Size(size.width * span, size.height * span),
                style = Stroke(strokeWidth, cap = StrokeCap.Round),
            )
        }

        // Central gas flame.
        val outer = Path().apply {
            moveTo(center.x, size.height * 0.25f)
            cubicTo(size.width * 0.66f, size.height * 0.43f, size.width * 0.67f, size.height * 0.61f, center.x, size.height * 0.78f)
            cubicTo(size.width * 0.33f, size.height * 0.63f, size.width * 0.36f, size.height * 0.44f, center.x, size.height * 0.25f)
            close()
        }
        drawPath(outer, Brush.verticalGradient(listOf(Color(0xFF37B3E6), Color(0xFF0875B5))))

        val inner = Path().apply {
            moveTo(center.x, size.height * 0.47f)
            cubicTo(size.width * 0.58f, size.height * 0.59f, size.width * 0.57f, size.height * 0.69f, center.x, size.height * 0.76f)
            cubicTo(size.width * 0.43f, size.height * 0.68f, size.width * 0.44f, size.height * 0.58f, center.x, size.height * 0.47f)
            close()
        }
        drawPath(inner, Brush.verticalGradient(listOf(Color(0xFFFFB13B), orange)))

        // Green leaf accent from the approved mockup.
        val leaf = Path().apply {
            moveTo(size.width * 0.75f, size.height * 0.52f)
            cubicTo(size.width * 0.88f, size.height * 0.42f, size.width * 0.91f, size.height * 0.52f, size.width * 0.80f, size.height * 0.63f)
            cubicTo(size.width * 0.75f, size.height * 0.65f, size.width * 0.73f, size.height * 0.60f, size.width * 0.75f, size.height * 0.52f)
            close()
        }
        drawPath(leaf, green)
        drawLine(
            color = Color.White.copy(alpha = 0.8f),
            start = Offset(size.width * 0.77f, size.height * 0.60f),
            end = Offset(size.width * 0.84f, size.height * 0.49f),
            strokeWidth = strokeWidth * 0.28f,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun GasUtilityBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height

        // Soft flowing bands from orange to green to blue.
        val orangeBand = Path().apply {
            moveTo(0f, h * 0.60f)
            cubicTo(w * 0.22f, h * 0.51f, w * 0.34f, h * 0.66f, w * 0.55f, h * 0.61f)
            cubicTo(w * 0.72f, h * 0.57f, w * 0.84f, h * 0.49f, w, h * 0.52f)
            lineTo(w, h * 0.71f)
            cubicTo(w * 0.75f, h * 0.67f, w * 0.55f, h * 0.76f, w * 0.32f, h * 0.70f)
            cubicTo(w * 0.14f, h * 0.66f, w * 0.08f, h * 0.70f, 0f, h * 0.74f)
            close()
        }
        drawPath(
            orangeBand,
            Brush.horizontalGradient(
                listOf(
                    Color(0xFFFFA52B).copy(alpha = 0.72f),
                    Color(0xFFFFCF72).copy(alpha = 0.42f),
                    Color(0xFF62B987).copy(alpha = 0.22f),
                    Color(0xFF57B7DF).copy(alpha = 0.44f),
                ),
            ),
        )

        // Gas pipeline silhouette in the lower middle-left.
        val pipeColor = Color(0xFFCC7A19).copy(alpha = 0.42f)
        val pipeStroke = h * 0.009f
        drawLine(pipeColor, Offset(w * 0.12f, h * 0.67f), Offset(w * 0.55f, h * 0.67f), pipeStroke, StrokeCap.Round)
        drawLine(pipeColor, Offset(w * 0.55f, h * 0.67f), Offset(w * 0.55f, h * 0.74f), pipeStroke, StrokeCap.Round)
        drawLine(pipeColor, Offset(w * 0.42f, h * 0.645f), Offset(w * 0.42f, h * 0.695f), pipeStroke * 0.6f, StrokeCap.Round)
        drawOval(
            color = pipeColor,
            topLeft = Offset(w * 0.385f, h * 0.632f),
            size = Size(w * 0.07f, h * 0.018f),
            style = Stroke(pipeStroke * 0.35f),
        )

        // Home silhouette.
        val home = Path().apply {
            moveTo(w * 0.07f, h * 0.64f)
            lineTo(w * 0.14f, h * 0.59f)
            lineTo(w * 0.21f, h * 0.64f)
            lineTo(w * 0.21f, h * 0.70f)
            lineTo(w * 0.07f, h * 0.70f)
            close()
        }
        drawPath(home, Color(0xFFB86B17).copy(alpha = 0.20f))

        // Distant city / utility skyline on the blue side.
        val cityColor = Color(0xFF1786B4).copy(alpha = 0.14f)
        var x = w * 0.72f
        val widths = listOf(0.045f, 0.06f, 0.042f, 0.075f, 0.05f)
        widths.forEachIndexed { index, fraction ->
            val bw = w * fraction
            val bh = h * (0.08f + (index % 3) * 0.035f)
            drawRect(cityColor, Offset(x, h * 0.70f - bh), Size(bw, bh))
            x += bw + w * 0.012f
        }

        // Fine white energy lines on top of the bands.
        repeat(3) { index ->
            val y = h * (0.615f + index * 0.025f)
            val line = Path().apply {
                moveTo(0f, y)
                cubicTo(w * 0.30f, y - h * 0.025f, w * 0.55f, y + h * 0.04f, w, y - h * 0.02f)
            }
            drawPath(line, Color.White.copy(alpha = 0.42f), style = Stroke(h * 0.0014f, cap = StrokeCap.Round))
        }
    }
}
