package app.zenta.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zenta.FakeData

@Composable
fun PeoplePivot(
    accent: Color,
    accentMode: String,
    tracks: List<app.zenta.Track>,
    currentTrack: Int,
    onAccentMode: (String) -> Unit,
    onOpenDiagnostics: () -> Unit,
) {
    val track = tracks[currentTrack]
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            SectionLabel("music card")
            MusicCard(accent, track.title, track.artist)
            SectionLabel("top artists")
            TopArtistBar("days n daze", "1,204 plays", 1.00f, accent)
            TopArtistBar("the taxpayers", "986 plays", 0.82f, accent)
            TopArtistBar("apes of the state", "743 plays", 0.62f, accent)
            TopArtistBar("mischief brew", "611 plays", 0.51f, accent)
            SectionLabel("power-listener achievements")
            TileGrid(
                listOf(
                    { mod -> AchievementTile("1,000", "days n daze", "plays and counting", mod) },
                    { mod -> AchievementTile("30", "day streak", "never missed a day", mod) },
                    { mod -> AchievementTile("386", "heart given", "tri-state, used honestly", mod) },
                    { mod -> AchievementTile("5", "smart djs", "seeded & saved", mod) },
                ),
            )
            SectionLabel("accent")
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                PillChip("adaptive", accentMode == "adaptive", accent) { onAccentMode("adaptive") }
                PillChip("signature", accentMode == "signature", ZentaTokens.Magenta) {
                    onAccentMode("signature")
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "adaptive draws the accent from the artwork playing now; signature magenta " +
                    "stays the identity — hearts, live pins, your music card. signature locks " +
                    "every accent to signature magenta, 2009-style — the geometry stays modern either way.",
                color = ZentaTokens.Dim,
                fontFamily = Selawik,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
            SectionLabel("playback")
            DiagnosticsEntryRow(accent, onOpenDiagnostics)
            Spacer(Modifier.height(150.dp))
        }
    }
}

@Composable
private fun MusicCard(accent: Color, nowTitle: String, nowArtist: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZentaTokens.CardRadius))
            .background(
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.085f),
                        Color.White.copy(alpha = 0.025f),
                    ),
                ),
            )
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(ZentaTokens.CardRadius))
            .padding(23.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(74.dp)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "r",
                    color = Color.Black,
                    fontFamily = Selawik,
                    fontWeight = FontWeight.Light,
                    fontSize = 38.sp,
                )
            }
            Spacer(Modifier.width(18.dp))
            Column {
                Text(
                    "robert",
                    color = ZentaTokens.Ink,
                    fontFamily = Selawik,
                    fontWeight = FontWeight.Light,
                    fontSize = 36.sp,
                    lineHeight = 38.sp,
                )
                Text(
                    "● listening now · $nowTitle — $nowArtist",
                    color = ZentaTokens.Dim,
                    fontFamily = Selawik,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
            }
        }
        Spacer(Modifier.height(22.dp))
        Row(Modifier.fillMaxWidth()) {
            StatBlock("12,408", "plays", Modifier.weight(1f))
            StatBlock("386", "hearts", Modifier.weight(1f))
            StatBlock("7", "achievements", Modifier.weight(1f))
        }
    }
}

@Composable
private fun StatBlock(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(
            value,
            color = ZentaTokens.Ink,
            fontFamily = Selawik,
            fontWeight = FontWeight.Light,
            fontSize = 28.sp,
        )
        Text(
            label,
            color = ZentaTokens.Dim,
            fontFamily = Selawik,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            letterSpacing = 1.2.sp,
        )
    }
}

@Composable
private fun TopArtistBar(name: String, plays: String, fraction: Float, accent: Color) {
    Column(Modifier.padding(vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(
                name,
                color = ZentaTokens.Ink,
                fontFamily = Selawik,
                fontWeight = FontWeight.Normal,
                fontSize = 19.sp,
                modifier = Modifier.weight(1f),
            )
            Text(
                plays,
                color = ZentaTokens.Faint,
                fontFamily = Selawik,
                fontSize = 13.sp,
            )
        }
        Spacer(Modifier.height(7.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.10f)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
        }
    }
}

@Composable
private fun AchievementTile(big: String, title: String, sub: String, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(ZentaTokens.TileRadius))
            .background(Color.White.copy(alpha = 0.05f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(ZentaTokens.TileRadius))
            .clickable {}
            .padding(18.dp),
    ) {
        Text(
            big,
            color = ZentaTokens.Magenta,
            fontFamily = Selawik,
            fontWeight = FontWeight.Light,
            fontSize = 40.sp,
            lineHeight = 42.sp,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            title,
            color = ZentaTokens.Ink,
            fontFamily = Selawik,
            fontWeight = FontWeight.Normal,
            fontSize = 19.sp,
        )
        Text(
            sub,
            color = ZentaTokens.Dim,
            fontFamily = Selawik,
            fontSize = 13.sp,
        )
    }
}
