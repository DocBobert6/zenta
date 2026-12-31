package app.zenta.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zenta.ZentaFormat
import app.zenta.HeartState
import app.zenta.Track
import app.zenta.heartCaption
import kotlin.math.roundToInt

// Now-playing layer over the panorama, matching the approved mockup:
// full-bleed real artwork with oversized drifting artist type, then a
// rounded acrylic sheet carrying song, lyric, progress, circular
// transport and the lyrics/queue/mixview/artist pills. Position,
// duration and state are the real player's. Repeat lives at the end
// of the pill row so the mockup transport row stays untouched.
@Composable
fun NowPlayingLayer(
    track: Track,
    tracks: List<Track>,
    accent: Color,
    playing: Boolean,
    buffering: Boolean,
    elapsedSeconds: Float,
    durationSeconds: Float,
    shuffle: Boolean,
    repeatMode: Int,
    heart: HeartState,
    hearts: List<HeartState>,
    currentTrack: Int,
    panel: String,
    lyrics: app.zenta.LyricsResult?,
    error: String?,
    onClose: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onHeart: () -> Unit,
    onPanel: (String) -> Unit,
    onSeek: (Float) -> Unit,
    onJumpTrack: (Int) -> Unit,
    onRetry: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(ZentaTokens.Canvas),
    ) {
        NpArtHeader(
            track = track,
            onClose = onClose,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.38f),
        )
        NpSheet(
            track = track,
            tracks = tracks,
            accent = accent,
            playing = playing,
            buffering = buffering,
            elapsedSeconds = elapsedSeconds,
            durationSeconds = durationSeconds,
            shuffle = shuffle,
            repeatMode = repeatMode,
            heart = heart,
            hearts = hearts,
            currentTrack = currentTrack,
            panel = panel,
            lyrics = lyrics,
            error = error,
            onTogglePlay = onTogglePlay,
            onNext = onNext,
            onPrevious = onPrevious,
            onShuffle = onShuffle,
            onRepeat = onRepeat,
            onHeart = onHeart,
            onPanel = onPanel,
            onSeek = onSeek,
            onJumpTrack = onJumpTrack,
            onRetry = onRetry,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.68f),
        )
    }
}

@Composable
private fun NpArtHeader(track: Track, onClose: () -> Unit, modifier: Modifier) {
    var dragTotal by remember { mutableFloatStateOf(0f) }
    BoxWithConstraints(
        modifier.pointerInput(Unit) {
            detectVerticalDragGestures(
                onDragStart = { dragTotal = 0f },
                onVerticalDrag = { change, dragAmount ->
                    change.consume()
                    dragTotal += dragAmount
                },
                onDragEnd = {
                    // Swipe down on the artwork dismisses the layer;
                    // the sheet's own lists keep vertical gestures.
                    if (dragTotal > 140f) onClose()
                    dragTotal = 0f
                },
            )
        },
    ) {
        TrackArtwork(
            track = track,
            modifier = Modifier.fillMaxSize(),
            radius = 0.dp,
            glyphSize = 340,
        )
        DriftingArtist(track.artist, maxWidth.value)
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.22f),
                        0.35f to Color.Transparent,
                        0.52f to Color.Transparent,
                        0.99f to Color.Black.copy(alpha = 0.72f),
                    ),
                ),
        )
        // Minimise control. The mockup circle relied on backdrop
        // blur and a soft shadow to read over artwork; without
        // blur the translucent fill washed out on bright covers,
        // so the fill is deeper, the rim brighter, the chevron a
        // bold drawn stroke, and the target a full 52dp.
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = 28.dp, end = 28.dp)
                .size(52.dp)
                .shadow(14.dp, CircleShape)
                .clip(CircleShape)
                .background(Color(0xC70C0C0E))
                .border(1.5.dp, Color.White.copy(alpha = 0.38f), CircleShape)
                .clickable { onClose() }
                .semantics { contentDescription = "Close now playing" },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(24.dp)) {
                val w = size.width
                val h = size.height
                val stroke = Stroke(
                    width = w * 0.16f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                )
                val path = Path().apply {
                    moveTo(w * 0.16f, h * 0.34f)
                    lineTo(w * 0.50f, h * 0.68f)
                    lineTo(w * 0.84f, h * 0.34f)
                }
                drawPath(path, Color.White, style = stroke)
            }
        }
    }
}

@Composable
private fun DriftingArtist(artist: String, widthDp: Float) {
    val transition = rememberInfiniteTransition(label = "drift")
    val fraction by transition.animateFloat(
        initialValue = 0.04f,
        targetValue = -0.46f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "drift-x",
    )
    Text(
        text = artist,
        color = Color.White.copy(alpha = 0.95f),
        fontFamily = Selawik,
        fontWeight = FontWeight.Light,
        fontSize = 104.sp,
        // Taller than the type size: a line height equal to the
        // font size trims Selawik ascenders in Compose.
        lineHeight = 122.sp,
        letterSpacing = (-4).sp,
        maxLines = 1,
        softWrap = false,
        style = androidx.compose.ui.text.TextStyle(
            shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 4f), 26f),
        ),
        // Clear of the status bar, then the mockup drop into the
        // artwork. The old width-based offset parked the glyph
        // tops under the status area, clipping them.
        modifier = Modifier
            .statusBarsPadding()
            .padding(top = 34.dp)
            .offset {
                IntOffset((widthDp * fraction * density).roundToInt(), 0)
            },
    )
}

@Composable
private fun NpSheet(
    track: Track,
    tracks: List<Track>,
    accent: Color,
    playing: Boolean,
    buffering: Boolean,
    elapsedSeconds: Float,
    durationSeconds: Float,
    shuffle: Boolean,
    repeatMode: Int,
    heart: HeartState,
    hearts: List<HeartState>,
    currentTrack: Int,
    panel: String,
    lyrics: app.zenta.LyricsResult?,
    error: String?,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onHeart: () -> Unit,
    onPanel: (String) -> Unit,
    onSeek: (Float) -> Unit,
    onJumpTrack: (Int) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier,
) {
    val progressFraction =
        (elapsedSeconds / durationSeconds.coerceAtLeast(1f)).coerceIn(0f, 1f)
    // Lit line from real timestamps when timed; plain lyrics
    // show no fake progress line.
    val litLyric = lyrics?.let { result ->
        if (result.isTimed) {
            val index = app.zenta.LyricsLogic.litIndex(
                result.timed,
                (elapsedSeconds * 1000).toLong(),
            )
            result.timed.getOrNull(index)?.text ?: ""
        } else {
            ""
        }
    } ?: ""
    val sheetShape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)
    Column(
        modifier
            .clip(sheetShape)
            .background(Color(0xF0111013))
            .border(1.dp, Color.White.copy(alpha = 0.16f), sheetShape)
            .padding(start = 23.dp, end = 23.dp, top = 21.dp),
    ) {
        Text(
            track.title,
            color = ZentaTokens.Ink,
            fontFamily = Selawik,
            fontWeight = FontWeight.Light,
            fontSize = 34.sp,
            lineHeight = 38.sp,
            letterSpacing = (-0.5).sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            track.artist,
            color = accent,
            fontFamily = Selawik,
            fontWeight = FontWeight.Normal,
            fontSize = 20.sp,
            modifier = Modifier.padding(top = 5.dp),
        )
        Text(
            listOf(track.album, track.year)
                .filter { it.isNotBlank() }.joinToString(" · "),
            color = ZentaTokens.Dim,
            fontFamily = Selawik,
            fontSize = 14.sp,
        )
        Text(
            if (buffering) "buffering…" else litLyric,
            color = accent,
            fontFamily = Selawik,
            fontWeight = FontWeight.Light,
            fontSize = 19.sp,
            lineHeight = 27.sp,
            modifier = Modifier.padding(top = 14.dp, bottom = 2.dp),
        )
        NpProgress(track, accent, elapsedSeconds, durationSeconds, onSeek)
        TransportRow(
            accent = accent,
            playing = playing,
            shuffle = shuffle,
            heart = heart,
            onTogglePlay = onTogglePlay,
            onNext = onNext,
            onPrevious = onPrevious,
            onShuffle = onShuffle,
            onHeart = onHeart,
        )
        Text(
            heartCaption(heart),
            color = ZentaTokens.Dim,
            fontFamily = Selawik,
            fontSize = 12.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 1.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (error != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    error,
                    color = ZentaTokens.Dim,
                    fontFamily = Selawik,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(accent)
                        .clickable { onRetry() }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .semantics { contentDescription = "Retry playback" },
                ) {
                    Text(
                        "retry",
                        color = Color.Black,
                        fontFamily = Selawik,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                    )
                }
            }
        }
        NpPillRow(panel, accent, repeatMode, onPanel, onRepeat)
        Box(Modifier.weight(1f)) {
            NpPanel(
                panel, track, tracks, accent, hearts, currentTrack, playing,
                lyrics, elapsedSeconds, onJumpTrack,
            )
        }
    }
}

@Composable
private fun NpProgress(
    track: Track,
    accent: Color,
    elapsedSeconds: Float,
    durationSeconds: Float,
    onSeek: (Float) -> Unit,
) {
    val fraction = (elapsedSeconds / durationSeconds.coerceAtLeast(1f)).coerceIn(0f, 1f)
    Column(Modifier.padding(top = 13.dp)) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(28.dp)
                .pointerInput(durationSeconds) {
                    detectTapGestures { offset ->
                        onSeek((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                    }
                }
                .semantics { contentDescription = "Seek" },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.20f)),
            )
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
            Box(
                Modifier
                    .offset(x = (maxWidth * fraction) - 8.dp)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(4.dp, Color.White.copy(alpha = 0.14f), CircleShape),
            )
        }
        Row(Modifier.fillMaxWidth()) {
            Text(
                ZentaFormat.formatDuration(elapsedSeconds.toInt()),
                color = ZentaTokens.Dim,
                fontFamily = Selawik,
                fontSize = 12.5.sp,
                modifier = Modifier.weight(1f),
            )
            Text(
                ZentaFormat.formatDuration(durationSeconds.toInt()),
                color = ZentaTokens.Dim,
                fontFamily = Selawik,
                fontSize = 12.5.sp,
            )
        }
    }
}

@Composable
private fun TransportRow(
    accent: Color,
    playing: Boolean,
    shuffle: Boolean,
    heart: HeartState,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onShuffle: () -> Unit,
    onHeart: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 11.dp, bottom = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TransportButton("Heart rating: ${heart.name.lowercase()}. Tap to change.", onHeart) {
            HeartIcon(heart)
        }
        TransportButton("Previous track", onPrevious) { SkipIcon(previous = true) }
        Box(
            Modifier
                .size(74.dp)
                .clip(CircleShape)
                .background(accent)
                .clickable { onTogglePlay() }
                .semantics { contentDescription = if (playing) "Pause" else "Play" },
            contentAlignment = Alignment.Center,
        ) {
            PlayPauseIcon(playing, Color.Black, 34.dp)
        }
        TransportButton("Next track", onNext) { SkipIcon(previous = false) }
        TransportButton("Shuffle", onShuffle) {
            Box(contentAlignment = Alignment.Center) {
                ShuffleIcon(if (shuffle) accent else ZentaTokens.Ink)
                if (shuffle) {
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .offset(y = 10.dp)
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(accent),
                    )
                }
            }
        }
    }
}

@Composable
private fun TransportButton(
    description: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier
            .size(54.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.07f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), CircleShape)
            .clickable { onClick() }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
fun PlayPauseIcon(playing: Boolean, color: Color, size: androidx.compose.ui.unit.Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        if (playing) {
            val barWidth = w * 0.17f
            val gap = w * 0.14f
            val left = (w - barWidth * 2 - gap) / 2f
            drawRect(color, Offset(left, h * 0.16f), androidx.compose.ui.geometry.Size(barWidth, h * 0.68f))
            drawRect(color, Offset(left + barWidth + gap, h * 0.16f), androidx.compose.ui.geometry.Size(barWidth, h * 0.68f))
        } else {
            val path = Path().apply {
                moveTo(w * 0.30f, h * 0.16f)
                lineTo(w * 0.82f, h * 0.50f)
                lineTo(w * 0.30f, h * 0.84f)
                close()
            }
            drawPath(path, color)
        }
    }
}

@Composable
private fun SkipIcon(previous: Boolean) {
    Canvas(Modifier.size(30.dp)) {
        val w = size.width
        val h = size.height
        if (previous) {
            drawRect(Color.White, Offset(w * 0.16f, h * 0.16f), androidx.compose.ui.geometry.Size(w * 0.11f, h * 0.68f))
            val path = Path().apply {
                moveTo(w * 0.84f, h * 0.16f)
                lineTo(w * 0.84f, h * 0.84f)
                lineTo(w * 0.36f, h * 0.50f)
                close()
            }
            drawPath(path, Color.White)
        } else {
            drawRect(Color.White, Offset(w * 0.73f, h * 0.16f), androidx.compose.ui.geometry.Size(w * 0.11f, h * 0.68f))
            val path = Path().apply {
                moveTo(w * 0.16f, h * 0.16f)
                lineTo(w * 0.16f, h * 0.84f)
                lineTo(w * 0.64f, h * 0.50f)
                close()
            }
            drawPath(path, Color.White)
        }
    }
}

@Composable
private fun ShuffleIcon(color: Color) {
    Canvas(Modifier.size(27.dp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.08f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(color, Offset(w * x1, h * y1), Offset(w * x2, h * y2), strokeWidth = stroke.width, cap = StrokeCap.Round)
        }
        line(0.08f, 0.28f, 0.26f, 0.28f)
        line(0.26f, 0.28f, 0.68f, 0.72f)
        line(0.68f, 0.72f, 0.88f, 0.72f)
        line(0.08f, 0.72f, 0.26f, 0.72f)
        line(0.26f, 0.72f, 0.42f, 0.56f)
        line(0.58f, 0.44f, 0.68f, 0.28f)
        line(0.68f, 0.28f, 0.88f, 0.28f)
        line(0.78f, 0.16f, 0.90f, 0.28f)
        line(0.78f, 0.40f, 0.90f, 0.28f)
        line(0.78f, 0.60f, 0.90f, 0.72f)
        line(0.78f, 0.84f, 0.90f, 0.72f)
    }
}

@Composable
private fun HeartIcon(state: HeartState) {
    Canvas(Modifier.size(30.dp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.50f, h * 0.88f)
            cubicTo(w * 0.18f, h * 0.66f, w * 0.06f, h * 0.48f, w * 0.10f, h * 0.32f)
            cubicTo(w * 0.14f, h * 0.16f, w * 0.34f, h * 0.12f, w * 0.50f, h * 0.30f)
            cubicTo(w * 0.66f, h * 0.12f, w * 0.86f, h * 0.16f, w * 0.90f, h * 0.32f)
            cubicTo(w * 0.94f, h * 0.48f, w * 0.82f, h * 0.66f, w * 0.50f, h * 0.88f)
            close()
        }
        when (state) {
            HeartState.Love -> {
                drawPath(path, ZentaTokens.Magenta)
                drawPath(path, ZentaTokens.Magenta, style = Stroke(width = w * 0.06f, join = StrokeJoin.Round))
            }
            HeartState.Broken -> {
                drawPath(path, Color.White.copy(alpha = 0.25f))
                drawPath(path, Color.White.copy(alpha = 0.40f), style = Stroke(width = w * 0.06f, join = StrokeJoin.Round))
                val crack = Path().apply {
                    moveTo(w * 0.50f, h * 0.24f)
                    lineTo(w * 0.44f, h * 0.42f)
                    lineTo(w * 0.54f, h * 0.52f)
                    lineTo(w * 0.46f, h * 0.68f)
                    lineTo(w * 0.52f, h * 0.80f)
                }
                drawPath(crack, Color.Black, style = Stroke(width = w * 0.07f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            HeartState.Neutral -> {
                drawPath(path, Color.White, style = Stroke(width = w * 0.06f, join = StrokeJoin.Round))
            }
        }
    }
}

@Composable
private fun NpPillRow(
    panel: String,
    accent: Color,
    repeatMode: Int,
    onPanel: (String) -> Unit,
    onRepeat: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        listOf("lyrics", "queue", "mixview", "artist").forEach { name ->
            val selected = name == panel
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(if (selected) accent else Color.Transparent)
                    .clickable { onPanel(name) }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    name,
                    color = if (selected) Color.Black else ZentaTokens.Faint,
                    fontFamily = Selawik,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Light,
                    fontSize = 18.sp,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        // Repeat sits at the end of the pill row; the circular
        // transport above keeps its approved five-button layout.
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(
                    if (repeatMode != 0) accent.copy(alpha = 0.18f)
                    else Color.Transparent,
                )
                .clickable { onRepeat() }
                .semantics {
                    // Player constants: OFF 0, ONE 1, ALL 2.
                    contentDescription = when (repeatMode) {
                        2 -> "Repeat all. Tap for repeat one."
                        1 -> "Repeat one. Tap to turn repeat off."
                        else -> "Repeat off. Tap for repeat all."
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (repeatMode == 1) "↻¹" else "↻",
                color = if (repeatMode != 0) accent else ZentaTokens.Faint,
                fontFamily = Selawik,
                fontSize = 20.sp,
            )
        }
    }
    Spacer(Modifier.height(2.dp))
}
