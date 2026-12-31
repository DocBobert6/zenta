package app.zenta.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zenta.ArtPattern
import app.zenta.FakeData

@Composable
fun ChannelsPivot(
    accent: Color,
    tracks: List<app.zenta.Track>,
    onSelectTrack: (Int) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            SectionLabel("smart dj")
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(172.dp)
                    .clip(RoundedCornerShape(ZentaTokens.TileRadius))
                    .clickable { onSelectTrack(0) },
            ) {
                Artwork(ZentaTokens.Magenta, ArtPattern.Ring, "dj", Modifier.fillMaxSize(), glyphSize = 130)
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
                        "● live",
                        color = Color.White,
                        fontFamily = Selawik,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        letterSpacing = 1.7.sp,
                    )
                    Text(
                        "smart dj",
                        color = Color.White,
                        fontFamily = Selawik,
                        fontWeight = FontWeight.Normal,
                        fontSize = 27.sp,
                    )
                    Text(
                        "seeded by days n daze · hearts in, broken hearts out",
                        color = Color.White.copy(alpha = 0.88f),
                        fontFamily = Selawik,
                        fontSize = 14.sp,
                    )
                }
            }
            SectionLabel("mixes & radio")
            TileGrid(
                listOf(
                    { mod ->
                        SquareTile(
                            tracks[1].art, ArtPattern.Bars, "01",
                            "daily mix 01", "your folk-punk core", "daily", true, accent, mod, thumbnailUrl = tracks[1].thumbnailUrl,
                        ) { onSelectTrack(1) }
                    },
                    { mod ->
                        SquareTile(
                            tracks[0].art, ArtPattern.Stripes, "fp",
                            "folk punk radio", "always on", "● live", false, accent, mod, thumbnailUrl = tracks[0].thumbnailUrl,
                        ) { onSelectTrack(0) }
                    },
                    { mod ->
                        SquareTile(
                            tracks[4].art, ArtPattern.Dots, "tg",
                            "thrashgrass station", "banjos at full speed", "", false, accent, mod, thumbnailUrl = tracks[4].thumbnailUrl,
                        ) { onSelectTrack(4) }
                    },
                    { mod ->
                        SquareTile(
                            tracks[5].art, ArtPattern.Split, "ln",
                            "late night acoustic", "one guitar, low light", "", false, accent, mod, thumbnailUrl = tracks[5].thumbnailUrl,
                        ) { onSelectTrack(5) }
                    },
                ),
            )
            SectionLabel("podcasts")
            PlainRow("the folk punk files", "ep. 42 — washboard economics", "38 min") { onSelectTrack(2) }
            PlainRow("songs that raised us", "the taxpayers, track by track", "51 min") { onSelectTrack(1) }
            PlainRow("basement tapes", "apes of the state on tour", "44 min") { onSelectTrack(3) }
            SectionLabel("your channels")
            PlainRow("kentucky singalong", "curated by you · 64 songs", "● live") { onSelectTrack(0) }
            PlainRow("work drive", "curated by you · 31 songs", "") { onSelectTrack(4) }
            PlainRow("porch at dusk", "curated by you · 48 songs", "● new") { onSelectTrack(5) }
            Spacer(Modifier.height(150.dp))
        }
    }
}
