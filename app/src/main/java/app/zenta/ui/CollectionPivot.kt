package app.zenta.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zenta.FakeData
import app.zenta.HeartState
import kotlinx.coroutines.launch

private val SubPivots = listOf("artists", "albums", "songs", "playlists", "genres")

@Composable
fun CollectionPivot(
    accent: Color,
    tracks: List<app.zenta.Track>,
    hearts: List<HeartState>,
    onSelectTrack: (Int) -> Unit,
) {
    var sub by remember { mutableStateOf("artists") }
    var showAlphabet by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // Item index of each letter header in the artists list: the header
    // row and one artist row per artist, in order.
    val letterIndex = remember {
        FakeData.artists.mapIndexed { i, artist -> artist.letter to i * 2 }.toMap()
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            item {
                Row(
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(top = 4.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SubPivots.forEach { name ->
                        val selected = name == sub
                        Box(
                            Modifier
                                .clip(CircleShape)
                                .background(if (selected) accent else Color.Transparent)
                                .clickable { sub = name }
                                .padding(horizontal = 17.dp, vertical = 7.dp),
                        ) {
                            Text(
                                name,
                                color = if (selected) Color.Black else ZentaTokens.Faint,
                                fontFamily = Selawik,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                fontSize = 21.sp,
                            )
                        }
                    }
                }
            }
            when (sub) {
                "artists" -> {
                    FakeData.artists.forEach { artist ->
                        item(key = "letter-${artist.letter}") {
                            Text(
                                artist.letter,
                                color = accent,
                                fontFamily = Selawik,
                                fontWeight = FontWeight.Light,
                                fontSize = 44.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { showAlphabet = true }
                                    .padding(top = 22.dp, bottom = 2.dp, end = 16.dp),
                            )
                        }
                        item(key = "artist-${artist.name}") {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onSelectTrack(artist.trackIndex) }
                                    .padding(vertical = 10.dp),
                            ) {
                                Text(
                                    artist.name,
                                    color = ZentaTokens.Ink,
                                    fontFamily = Selawik,
                                    fontWeight = FontWeight.Normal,
                                    fontSize = 30.sp,
                                    lineHeight = 34.sp,
                                )
                                Text(
                                    artist.meta,
                                    color = ZentaTokens.Dim,
                                    fontFamily = Selawik,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                    item { SectionLabel("hearts") }
                    items(
                        tracks.indices.filter { hearts[it] == HeartState.Love },
                    ) { index ->
                        TrackRow(tracks[index], "", true) { onSelectTrack(index) }
                    }
                }
                "albums" -> {
                    item {
                        Spacer(Modifier.height(14.dp))
                        TileGrid(
                            tracks.mapIndexed { index, track ->
                                { mod: Modifier ->
                                    SquareTile(
                                        track.art, track.pattern, track.glyph,
                                        track.artist, "${track.album} · ${track.year}",
                                        "", false, accent, mod,
                                        thumbnailUrl = track.thumbnailUrl,
                                    ) { onSelectTrack(index) }
                                }
                            },
                        )
                    }
                }
                "songs" -> {
                    item { SectionLabel("all songs") }
                    items(tracks.indices.toList()) { index ->
                        val track = tracks[index]
                        TrackRow(
                            track,
                            FakeData.formatDuration(track.durationSeconds),
                            hearts[index] == HeartState.Love,
                        ) { onSelectTrack(index) }
                    }
                }
                "playlists" -> {
                    item { SectionLabel("your playlists") }
                    item {
                        PlainRow("kentucky singalong", "64 songs · updated today", "♥") { onSelectTrack(0) }
                        PlainRow("work drive", "31 songs", "") { onSelectTrack(1) }
                        PlainRow("porch at dusk", "48 songs", "") { onSelectTrack(3) }
                        PlainRow("smart dj — mischief brew seed", "endless · saveable", "● live") { onSelectTrack(2) }
                    }
                }
                else -> {
                    item { SectionLabel("genres") }
                    items(FakeData.genres.indices.toList()) { index ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onSelectTrack(index % tracks.size) }
                                .padding(vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                FakeData.genres[index],
                                color = ZentaTokens.Ink,
                                fontFamily = Selawik,
                                fontWeight = FontWeight.Light,
                                fontSize = 34.sp,
                                modifier = Modifier.weight(1f),
                            )
                            Text("›", color = accent, fontFamily = Selawik, fontSize = 34.sp)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(150.dp)) }
        }

        if (showAlphabet) {
            AlphabetJump(
                accent = accent,
                available = letterIndex.keys,
                onPick = { letter ->
                    showAlphabet = false
                    val target = letterIndex[letter]
                    if (target != null) {
                        // +1 for the sub-pivot header item.
                        scope.launch { listState.animateScrollToItem(target + 1) }
                    }
                },
                onDismiss = { showAlphabet = false },
            )
        }
    }
}

// Alphabet jump grid: tap a letter header in the artists list, pick a
// letter, land there. Letters with no artists stay dim.
@Composable
private fun AlphabetJump(
    accent: Color,
    available: Set<String>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.82f))
            .clickable { onDismiss() }
            .padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .clip(RoundedCornerShape(ZentaTokens.CardRadius))
                .background(ZentaTokens.Acrylic)
                .border(1.dp, ZentaTokens.AcrylicBorder, RoundedCornerShape(ZentaTokens.CardRadius))
                .clickable(enabled = false) {}
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ('a'..'z').chunked(5).forEach { rowLetters ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    rowLetters.forEach { letter ->
                        val key = letter.toString()
                        val enabled = key in available
                        Box(
                            Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (enabled) accent.copy(alpha = 0.18f) else Color.Transparent,
                                )
                                .clickable(enabled = enabled) { onPick(key) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                key,
                                color = if (enabled) accent else ZentaTokens.Faint.copy(alpha = 0.45f),
                                fontFamily = Selawik,
                                fontWeight = FontWeight.Light,
                                fontSize = 30.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}
