package app.gaslk.core.designsystem

import android.graphics.Bitmap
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
        fun decode(rawId: Int) = runCatching {
            val encoded = context.resources
                .openRawResource(rawId)
                .bufferedReader()
                .use { it.readText() }
            val bytes = Base64.decode(encoded, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(
                bytes,
                0,
                bytes.size,
                BitmapFactory.Options().apply {
                    // The illustration has no alpha. Halve its decoded memory footprint.
                    inPreferredConfig = Bitmap.Config.RGB_565
                },
            )?.asImageBitmap()
        }.getOrNull()

        val primary = when {
            withStatusCard -> R.raw.loading_house_scene_b64
            glassLogin -> R.raw.glass_login_house_scene_b64
            else -> R.raw.house_login_scene_b64
        }

        // Artwork must never prevent the account screen from opening. The established
        // login scene is a visual fallback if the new glass asset cannot be decoded.
        decode(primary) ?: if (glassLogin) decode(R.raw.house_login_scene_b64) else null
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
