package app.gaslk.feature.auth

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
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
internal fun ApprovedAuthBackdrop(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val image = remember(context.resources) {
        val chunks = intArrayOf(
            R.raw.chmng_login_bg_00,
            R.raw.chmng_login_bg_01,
            R.raw.chmng_login_bg_02,
            R.raw.chmng_login_bg_03,
            R.raw.chmng_login_bg_04,
            R.raw.chmng_login_bg_05,
            R.raw.chmng_login_bg_06,
            R.raw.chmng_login_bg_07,
            R.raw.chmng_login_bg_08,
            R.raw.chmng_login_bg_09,
        )
        val encoded = buildString(114_000) {
            chunks.forEach { rawId ->
                context.resources.openRawResource(rawId).bufferedReader().use { reader ->
                    append(reader.readText().trim())
                }
            }
        }
        val bytes = Base64.decode(encoded, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }

    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.background),
    ) {
        image?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds,
            )
        }
    }
}
