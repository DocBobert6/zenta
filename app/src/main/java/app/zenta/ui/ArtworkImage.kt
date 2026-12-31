package app.zenta.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.zenta.Track
import app.zenta.playback.PlaybackEngine
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import kotlin.math.max
import kotlin.math.min

/**
 * Real YouTube Music artwork when the track has resolved, with the
 * generated mockup artwork underneath as the loading and fallback
 * layer, so the approved look never flashes blank.
 */
@Composable
fun TrackArtwork(
    track: Track,
    modifier: Modifier = Modifier,
    radius: Dp = ZentaTokens.TileRadius,
    glyphSize: Int = 96,
) {
    Box(modifier.clip(RoundedCornerShape(radius))) {
        Artwork(track.art, track.pattern, track.glyph, Modifier.fillMaxSize(), radius, glyphSize)
        val url = track.thumbnailUrl
        if (url != null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(url)
                    .crossfade(true)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Download a thumbnail and extract a vibrant accent colour from it. */
suspend fun extractAccent(url: String): Color? = withContext(Dispatchers.IO) {
    val bitmap = try {
        PlaybackEngine.okHttp.newCall(Request.Builder().url(url).build())
            .execute()
            .use { response ->
                if (!response.isSuccessful) return@withContext null
                val bytes = response.body?.bytes() ?: return@withContext null
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
    } catch (error: Exception) {
        if (error is kotlinx.coroutines.CancellationException) throw error
        null
    } ?: return@withContext null
    accentFromBitmap(bitmap)
}

/**
 * Saturation-weighted average colour, brightened into the range the
 * black canvas needs. Grey or near-black artwork yields null and the
 * caller keeps the track's sample accent.
 */
fun accentFromBitmap(bitmap: Bitmap): Color? {
    val scaled = Bitmap.createScaledBitmap(bitmap, 24, 24, true)
    var rSum = 0.0
    var gSum = 0.0
    var bSum = 0.0
    var weightSum = 0.0
    for (y in 0 until scaled.height) {
        for (x in 0 until scaled.width) {
            val pixel = scaled.getPixel(x, y)
            val r = android.graphics.Color.red(pixel) / 255.0
            val g = android.graphics.Color.green(pixel) / 255.0
            val b = android.graphics.Color.blue(pixel) / 255.0
            val maxChannel = max(r, max(g, b))
            val minChannel = min(r, min(g, b))
            val saturation = if (maxChannel == 0.0) {
                0.0
            } else {
                (maxChannel - minChannel) / maxChannel
            }
            // Favour saturated, mid-bright pixels; ignore near-black
            // and near-white so the accent reads on the black canvas.
            val weight = saturation * saturation *
                (1.0 - kotlin.math.abs(maxChannel - 0.55))
            if (weight <= 0.01) continue
            rSum += r * weight
            gSum += g * weight
            bSum += b * weight
            weightSum += weight
        }
    }
    if (weightSum <= 0.0) return null
    var r = (rSum / weightSum).toFloat()
    var g = (gSum / weightSum).toFloat()
    var b = (bSum / weightSum).toFloat()
    val peak = max(r, max(g, b))
    if (peak < 0.55f && peak > 0f) {
        val boost = 0.55f / peak
        r = min(1f, r * boost)
        g = min(1f, g * boost)
        b = min(1f, b * boost)
    }
    return Color(r, g, b)
}
