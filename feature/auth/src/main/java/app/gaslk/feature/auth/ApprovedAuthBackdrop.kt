package app.gaslk.feature.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource

/**
 * Clean 1080 x 2400 house scene used both as the page background and inside
 * the frosted panels. Keeping one decoded drawable prevents the former UI
 * mockup from appearing a second time inside a glass panel.
 */
@Composable
internal fun ApprovedAuthBackdrop(
    modifier: Modifier = Modifier,
    sceneScale: Float = 1f,
) {
    Box(modifier = modifier.background(Color(0xFFF4F9FD))) {
        Image(
            painter = painterResource(R.drawable.chmng_approved_house_bg_v2),
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = sceneScale
                    scaleY = sceneScale
                    transformOrigin = TransformOrigin.Center
                },
            contentScale = ContentScale.FillBounds,
        )
    }
}
