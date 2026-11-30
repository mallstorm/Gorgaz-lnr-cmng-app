package app.gaslk.core.designsystem

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Shared 1080 x 2400 loading artwork. Fit preserves its proportions on every device.
 *
 * The WebP is decoded off the main thread (RGB_565, the art has no alpha) and cached for the
 * process, so the start-up loading screen never blocks the first frame on a 2.6 MP decode.
 */
@Composable
fun HouseLoadingBackdrop(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val image by produceState(initialValue = cached) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    BitmapFactory.decodeResource(
                        context.resources,
                        R.drawable.loading_house_scene,
                        BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 },
                    )?.asImageBitmap()
                }.getOrNull()
            }?.also { cached = it }
        }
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

@Volatile private var cached: ImageBitmap? = null
