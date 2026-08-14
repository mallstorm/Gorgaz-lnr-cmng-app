package app.gaslk.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF0B6E8E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD2F2FF),
    onPrimaryContainer = Color(0xFF002E3D),
    secondary = Color(0xFF386A20),
    tertiary = Color(0xFF2D7885),
    surface = Color(0xFFFAFCFE),
    surfaceContainer = Color(0xFFF0F5F8),
    background = Color(0xFFF5F9FC),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF73D1F3),
    primaryContainer = Color(0xFF004D65),
    secondary = Color(0xFFA3D18B),
    tertiary = Color(0xFF87D1DA),
    surface = Color(0xFF101417),
    surfaceContainer = Color(0xFF1B2024),
    background = Color(0xFF0D1114),
)

@Composable
fun GasTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        content = content,
    )
}
