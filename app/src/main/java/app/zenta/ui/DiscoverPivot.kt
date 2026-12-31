package app.zenta.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zenta.FakeData

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiscoverPivot(
    accent: Color,
    tracks: List<app.zenta.Track>,
    onSelectTrack: (Int) -> Unit,
) {
    var selectedMood by remember { mutableStateOf(0) }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Text(
                "search · explore · charts",
                color = ZentaTokens.Dim,
                fontFamily = Selawik,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                letterSpacing = 1.3.sp,
                modifier = Modifier.padding(top = 6.dp, bottom = 16.dp),
            )
            // Acrylic pill search, visual only in the shell build.
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.075f))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                    .clickable {}
                    .padding(horizontal = 19.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("⌕", color = ZentaTokens.Dim, fontSize = 20.sp)
                Spacer(Modifier.width(11.dp))
                Text(
                    "search artists, songs, albums",
                    color = ZentaTokens.Faint,
                    fontFamily = Selawik,
                    fontWeight = FontWeight.Normal,
                    fontSize = 21.sp,
                )
            }
            Spacer(Modifier.height(20.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                FakeData.moods.forEachIndexed { index, mood ->
                    PillChip(mood, index == selectedMood, accent) { selectedMood = index }
                }
            }
            SectionLabel("new releases")
            TileGrid(
                listOf(
                    { mod ->
                        SquareTile(
                            tracks[4].art, tracks[4].pattern, "d",
                            "days n daze", "crustfall — remaster", "● new", false, accent, mod, thumbnailUrl = tracks[4].thumbnailUrl,
                        ) { onSelectTrack(4) }
                    },
                    { mod ->
                        SquareTile(
                            tracks[3].art, tracks[3].pattern, "a",
                            "apes of the state", "live at the depot", "● new", false, accent, mod, thumbnailUrl = tracks[3].thumbnailUrl,
                        ) { onSelectTrack(3) }
                    },
                    { mod ->
                        SquareTile(
                            tracks[2].art, tracks[2].pattern, "m",
                            "mischief brew", "reissue", "", false, accent, mod, thumbnailUrl = tracks[2].thumbnailUrl,
                        ) { onSelectTrack(2) }
                    },
                    { mod ->
                        SquareTile(
                            tracks[5].art, tracks[5].pattern, "t",
                            "the taxpayers", "deluxe edition", "", false, accent, mod, thumbnailUrl = tracks[5].thumbnailUrl,
                        ) { onSelectTrack(5) }
                    },
                ),
            )
            SectionLabel("charts")
        }
        items(listOf(0, 1, 3, 2, 4).withIndex().toList()) { entry ->
            val track = tracks[entry.value]
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onSelectTrack(entry.value) }
                    .padding(vertical = 12.dp, horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${entry.index + 1}",
                    color = accent,
                    fontFamily = Selawik,
                    fontWeight = FontWeight.Light,
                    fontSize = 30.sp,
                    modifier = Modifier.width(38.dp),
                )
                androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                    Text(
                        track.title,
                        color = ZentaTokens.Ink,
                        fontFamily = Selawik,
                        fontWeight = FontWeight.Normal,
                        fontSize = 19.sp,
                        maxLines = 1,
                    )
                    Text(
                        track.artist,
                        color = ZentaTokens.Dim,
                        fontFamily = Selawik,
                        fontSize = 13.5.sp,
                    )
                }
                Text(
                    FakeData.formatDuration(track.durationSeconds),
                    color = ZentaTokens.Faint,
                    fontFamily = Selawik,
                    fontSize = 13.sp,
                )
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(ZentaTokens.Line))
        }
        item { Spacer(Modifier.height(150.dp)) }
    }
}
