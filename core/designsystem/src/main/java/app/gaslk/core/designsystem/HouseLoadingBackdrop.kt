package app.gaslk.core.designsystem

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext

/** Shared 1080 x 2400 artwork. Fit preserves its original proportions on every device. */
@Composable
fun HouseLoadingBackdrop(
    modifier: Modifier = Modifier,
    withStatusCard: Boolean = false,
    glassLogin: Boolean = false,
) {
    val context = LocalContext.current
    val image = remember(context.resources, withStatusCard, glassLogin) {
        val resource = when {
            withStatusCard -> R.raw.loading_house_scene_b64
            glassLogin -> R.raw.glass_login_house_scene_b64
            else -> R.raw.house_login_scene_b64
        }
        val encoded = context.resources
            .openRawResource(resource)
            .bufferedReader()
            .use { it.readText() }
        val bytes = Base64.decode(encoded, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }

    Box(modifier = modifier.background(Color(0xFFF4F9FD))) {
        image?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
        }
    }
}
