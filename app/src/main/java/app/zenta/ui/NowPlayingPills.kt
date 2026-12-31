package app.zenta.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zenta.FakeData
import app.zenta.HeartState
import app.zenta.PlayerLogic
import app.zenta.Track

// The four now-playing panels behind the pills. Queue and artist use
// the real queue; lyrics are the song's real plain lyrics when
// YouTube Music has them. MixView deepens in the player-depth phase.
@Composable
fun NpPanel(
    panel: String,
    track: Track,
    tracks: List<Track>,
    accent: Color,
    hearts: List<HeartState>,
    currentTrack: Int,
    playing: Boolean,
    lyrics: List<String>?,
    progressFraction: Float,
    onJumpTrack: (Int) -> Unit,
) {
    when (panel) {
        "queue" -> QueuePanel(tracks, accent, hearts, currentTrack, playing, onJumpTrack)
        "mixview" -> MixViewPanel(track, tracks, accent, onJumpTrack)
        "artist" -> ArtistPanel(track, tracks, hearts, currentTrack, onJumpTrack)
        else -> LyricsPanel(track, accent, lyrics, progressFraction)
    }
}

@Composable
private fun LyricsPanel(
    track: Track,
    accent: Color,
    lyrics: List<String>?,
    progressFraction: Float,
) {
    val lines = lyrics ?: track.lyrics
    val litIndex = if (lyrics != null) {
        (progressFraction * lines.size).toInt().coerceIn(0, (lines.size - 1).coerceAtLeast(0))
    } else {
        track.litLyricIndex
    }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 15.dp, bottom = 34.dp),
    ) {
        lines.forEachIndexed { index, line ->
            Text(
                line,
                color = if (index == litIndex) accent else ZentaTokens.Faint,
                fontFamily = Selawik,
                fontWeight = FontWeight.Light,
                fontSize = 23.sp,
                lineHeight = 36.sp,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun QueuePanel(
    tracks: List<Track>,
    accent: Color,
    hearts: List<HeartState>,
    currentTrack: Int,
    playing: Boolean,
    onJumpTrack: (Int) -> Unit,
) {
    LazyColumn(
        Modifier
            .fillMaxSize()
            .padding(top = 15.dp, bottom = 34.dp),
    ) {
        item {
            Text(
                "now playing",
                color = accent,
                fontFamily = Selawik,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                letterSpacing = 1.3.sp,
                modifier = Modifier.padding(bottom = 6.dp),
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                    .background(accent.copy(alpha = 0.14f)),
            ) {
                TrackRow(
                    tracks[currentTrack],
                    if (playing) "● playing" else "❚❚ paused",
                    hearts[currentTrack] == HeartState.Love,
                ) { onJumpTrack(currentTrack) }
            }
            Text(
                "up next",
                color = ZentaTokens.Dim,
                fontFamily = Selawik,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                letterSpacing = 1.3.sp,
                modifier = Modifier.padding(top = 22.dp, bottom = 6.dp),
            )
        }
        items(PlayerLogic.queueOrder(currentTrack, tracks.size)) { index ->
            val queued = tracks[index]
            TrackRow(
                queued,
                FakeData.formatDuration(queued.durationSeconds),
                hearts[index] == HeartState.Love,
            ) { onJumpTrack(index) }
        }
    }
}

@Composable
private fun MixViewPanel(
    track: Track,
    tracks: List<Track>,
    accent: Color,
    onJumpTrack: (Int) -> Unit,
) {
    val others = FakeData.relatedArtists.filter { it != track.artist }.take(5)
    val positions = listOf(
        0.50f to 0.14f,
        0.86f to 0.38f,
        0.74f to 0.82f,
        0.26f to 0.82f,
        0.14f to 0.38f,
    )
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 15.dp, bottom = 34.dp),
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(238.dp),
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(size.width * 0.5f, size.height * 0.5f)
                positions.forEach { pos ->
                    drawLine(
                        Color.White.copy(alpha = 0.28f),
                        center,
                        Offset(size.width * pos.first, size.height * pos.second),
                        strokeWidth = 1f,
                    )
                }
            }
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(106.dp)
                    .clip(CircleShape)
                    .background(accent)
                    .padding(13.dp)
                    .semantics { contentDescription = "MixView centre: ${track.artist}" },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    track.artist,
                    color = Color.Black,
                    fontFamily = Selawik,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    lineHeight = 18.sp,
                    textAlign = TextAlign.Center,
                )
            }
            others.forEachIndexed { index, artist ->
                val pos = positions[index]
                val target = tracks.indexOfFirst { it.artist == artist }
                Box(
                    Modifier
                        .offset(
                            x = (maxWidth * pos.first) - 70.dp,
                            y = (238.dp * pos.second) - 21.dp,
                        )
                        .widthIn(max = 140.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.075f))
                        .border(1.dp, Color.White.copy(alpha = 0.13f), CircleShape)
                        .clickable(enabled = target >= 0) { if (target >= 0) onJumpTrack(target) }
                        .padding(horizontal = 15.dp, vertical = 9.dp)
                        .semantics { contentDescription = "Related artist: $artist" },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            artist,
                            color = ZentaTokens.Ink,
                            fontFamily = Selawik,
                            fontWeight = FontWeight.Normal,
                            fontSize = 15.sp,
                            lineHeight = 18.sp,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            "related",
                            color = ZentaTokens.Dim,
                            fontFamily = Selawik,
                            fontSize = 11.5.sp,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "tap a related artist to move the web there",
            color = ZentaTokens.Faint,
            fontFamily = Selawik,
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun ArtistPanel(
    track: Track,
    tracks: List<Track>,
    hearts: List<HeartState>,
    currentTrack: Int,
    onJumpTrack: (Int) -> Unit,
) {
    val more = tracks.indices.filter {
        tracks[it].artist == track.artist && it != currentTrack
    }
    val related = listOf("mischief brew", "apes of the state", "days n daze", "the taxpayers")
        .filter { it != track.artist }
        .take(2)
    LazyColumn(
        Modifier
            .fillMaxSize()
            .padding(top = 15.dp, bottom = 34.dp),
    ) {
        item {
            Text(
                track.bio,
                color = Color.White.copy(alpha = 0.90f),
                fontFamily = Selawik,
                fontWeight = FontWeight.Light,
                fontSize = 16.5.sp,
                lineHeight = 28.sp,
            )
            Text(
                "more from ${track.artist}",
                color = ZentaTokens.Dim,
                fontFamily = Selawik,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                letterSpacing = 1.3.sp,
                modifier = Modifier.padding(top = 26.dp, bottom = 6.dp),
            )
            if (more.isEmpty()) {
                Text(
                    "no other tracks in the queue yet",
                    color = ZentaTokens.Faint,
                    fontFamily = Selawik,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
        }
        items(more) { index ->
            val other = tracks[index]
            TrackRow(
                other,
                FakeData.formatDuration(other.durationSeconds),
                hearts[index] == HeartState.Love,
            ) { onJumpTrack(index) }
        }
        item {
            Text(
                "related artists",
                color = ZentaTokens.Dim,
                fontFamily = Selawik,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                letterSpacing = 1.3.sp,
                modifier = Modifier.padding(top = 26.dp, bottom = 6.dp),
            )
            related.forEach { artist ->
                val target = tracks.indexOfFirst { it.artist == artist }
                val genre = if (artist == "mischief brew") "anarcho-folk" else "folk punk"
                PlainRow(artist, genre, "") { if (target >= 0) onJumpTrack(target) }
            }
        }
    }
}
