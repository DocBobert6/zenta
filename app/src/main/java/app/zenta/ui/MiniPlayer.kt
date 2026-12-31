package app.zenta.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zenta.Track
import kotlin.math.sin

// Floating rounded acrylic mini-player. Tapping it opens the
// now-playing layer; the circular button toggles real playback
// without opening it, as in the mockup.
@Composable
fun MiniPlayer(
    track: Track,
    accent: Color,
    playing: Boolean,
    buffering: Boolean,
    elapsedSeconds: Float,
    durationSeconds: Float,
    onTap: () -> Unit,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(ZentaTokens.Acrylic)
            .border(1.dp, ZentaTokens.AcrylicBorder, RoundedCornerShape(26.dp))
            .clickable { onTap() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TrackArtwork(
                track = track,
                modifier = Modifier.size(48.dp),
                radius = ZentaTokens.ThumbRadius,
                glyphSize = 40,
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    track.title,
                    color = ZentaTokens.Ink,
                    fontFamily = Selawik,
                    fontWeight = FontWeight.Normal,
                    fontSize = 18.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (buffering) "buffering…" else track.artist,
                    color = accent,
                    fontFamily = Selawik,
                    fontSize = 13.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            EqBars(accent, playing)
            Spacer(Modifier.width(14.dp))
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(accent)
                    .clickable { onTogglePlay() },
                contentAlignment = Alignment.Center,
            ) {
                PlayPauseIcon(playing, Color.Black, 20.dp)
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.12f)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(
                        (elapsedSeconds / durationSeconds.coerceAtLeast(1f))
                            .coerceIn(0f, 1f),
                    )
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
        }
    }
}

@Composable
private fun EqBars(accent: Color, playing: Boolean) {
    val transition = rememberInfiniteTransition(label = "eq")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "eq-phase",
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(20.dp),
    ) {
        for (i in 0 until 4) {
            val fraction = if (playing) {
                0.35f + 0.65f * (0.5f + 0.5f * sin(phase + i * 1.4f))
            } else {
                0.30f
            }
            Box(
                Modifier
                    .width(4.dp)
                    .height((20f * fraction).dp)
                    .clip(CircleShape)
                    .background(accent),
            )
        }
    }
}
