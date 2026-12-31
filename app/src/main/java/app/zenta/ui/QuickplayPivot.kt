package app.zenta.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zenta.ArtPattern
import app.zenta.FakeData
import app.zenta.HeartState

@Composable
fun QuickplayPivot(
    accent: Color,
    tracks: List<app.zenta.Track>,
    currentTrack: Int,
    playing: Boolean,
    hearts: List<HeartState>,
    onSelectTrack: (Int) -> Unit,
    onOpenNowPlaying: () -> Unit,
) {
    val track = tracks[currentTrack]
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            SectionLabel("now playing")
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(172.dp)
                    .clip(RoundedCornerShape(ZentaTokens.TileRadius))
                    .clickable { onOpenNowPlaying() },
            ) {
                TrackArtwork(track, Modifier.fillMaxSize(), radius = 0.dp, glyphSize = 150)
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.35f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.46f),
                            ),
                        ),
                )
                Column(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(18.dp),
                ) {
                    Text(
                        if (playing) "▶ playing" else "❚❚ paused",
                        color = Color.White,
                        fontFamily = Selawik,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        letterSpacing = 1.7.sp,
                    )
                    Text(
                        track.title,
                        color = Color.White,
                        fontFamily = Selawik,
                        fontWeight = FontWeight.Normal,
                        fontSize = 27.sp,
                        lineHeight = 30.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        track.artist,
                        color = Color.White.copy(alpha = 0.88f),
                        fontFamily = Selawik,
                        fontSize = 14.sp,
                    )
                }
            }
            SectionLabel("pinned")
            TileGrid(
                listOf(
                    { mod ->
                        SquareTile(
                            tracks[0].art, tracks[0].pattern, "d",
                            "days n daze", "new single friday", "● live", false, accent, mod, thumbnailUrl = tracks[0].thumbnailUrl,
                        ) { onSelectTrack(0) }
                    },
                    { mod ->
                        SquareTile(
                            ZentaTokens.Magenta, ArtPattern.Ring, "dj",
                            "smart dj", "folk-punk seed · refreshed today", "● live", false, accent, mod, thumbnailUrl = tracks[2].thumbnailUrl,
                        ) { onSelectTrack(2) }
                    },
                    { mod ->
                        SquareTile(
                            tracks[3].art, tracks[3].pattern, "a",
                            "apes of the state", "pinned artist", "", false, accent, mod, thumbnailUrl = tracks[3].thumbnailUrl,
                        ) { onSelectTrack(3) }
                    },
                    { mod ->
                        SquareTile(
                            tracks[1].art, tracks[1].pattern, "t",
                            "the taxpayers", "new release", "● new", false, accent, mod, thumbnailUrl = tracks[1].thumbnailUrl,
                        ) { onSelectTrack(1) }
                    },
                ),
            )
            SectionLabel("history")
        }
        items(listOf(1 to "2h", 3 to "5h", 2 to "yesterday")) { entry ->
            TrackRow(
                tracks[entry.first],
                entry.second,
                hearts[entry.first] == HeartState.Love,
            ) {
                onSelectTrack(entry.first)
            }
        }
        item { SectionLabel("new for you") }
        items(listOf(4, 5)) { index ->
            TrackRow(tracks[index], "● new", false) { onSelectTrack(index) }
        }
        item { Spacer(Modifier.height(150.dp)) }
    }
}
