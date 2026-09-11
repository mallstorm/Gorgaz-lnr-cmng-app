package app.gaslk.feature.auth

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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext

/**
 * The approved pre-auth artwork is authored on a fixed 1080 x 2400 canvas.
 *
 * It is intentionally rendered with FillBounds rather than Crop: on the reference 1080x2400
 * device every pixel of the composition remains visible. Other aspect ratios scale the whole
 * canvas instead of re-cropping the house, meter, pipes, waves or lower foliage.
 */
@Composable
internal fun ApprovedAuthBackdrop(
    modifier: Modifier = Modifier,
    sceneScale: Float = 1f,
) {
    val context = LocalContext.current
    val image = remember(context.resources) {
        fun readRaw(rawId: Int): String =
            context.resources.openRawResource(rawId).bufferedReader().use { it.readText().trim() }

        val encoded = buildString(114_000) {
            append(readRaw(R.raw.chmng_login_bg_00))

            // Chunk 01 was split only to keep the repository text write deterministic.
            append(readRaw(R.raw.chmng_login_bg_01))
            append(readRaw(R.raw.chmng_login_bg_01_tail))

            append(readRaw(R.raw.chmng_login_bg_02))
            append(readRaw(R.raw.chmng_login_bg_03))
            append(readRaw(R.raw.chmng_login_bg_04))
            append(readRaw(R.raw.chmng_login_bg_05))

            // The stored chunk is one character shorter than the canonical payload at this
            // exact position. Restore it before decoding so the resulting bytes are identical
            // to the approved 1080x2400 WebP.
            val chunk06 = readRaw(R.raw.chmng_login_bg_06)
            append(chunk06.substring(0, 8382))
            append('n')
            append(chunk06.substring(8382))

            append(readRaw(R.raw.chmng_login_bg_07))
            append(readRaw(R.raw.chmng_login_bg_08))
            append(readRaw(R.raw.chmng_login_bg_09))
        }

        val bytes = Base64.decode(encoded, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }

    Box(
        modifier = modifier.background(Color(0xFFF4F9FD)),
    ) {
        image?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = sceneScale
                        scaleY = sceneScale
                        // Scale around the centre so the lower orange pipe stays close to the
                        // bottom action instead of being pulled upward with the house.
                        transformOrigin = TransformOrigin.Center
                    },
                contentScale = ContentScale.FillBounds,
            )
        }
    }
}
