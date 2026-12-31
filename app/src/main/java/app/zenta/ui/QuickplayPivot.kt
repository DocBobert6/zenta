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
import androidx.compose.foundation.lazy.items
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
import app.zenta.CatalogItem
import app.zenta.HeartState
import app.zenta.LibraryState
import app.zenta.Track
import app.zenta.ZentaFormat
import app.zenta.toTrack

/**
 * Quickplay: what is playing, what the user pinned, and what they
 * actually played. Nothing here is sample content.
 */
@Composable
fun QuickplayPivot(
    accent: Color,
    track: Track?,
    playing: Boolean,
    library: LibraryState,
    onOpenItem: (CatalogItem, List<CatalogItem>) -> Unit,
    onOpenPinned: (CatalogItem) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onTogglePin: (CatalogItem) -> Unit,
    onToggleCollected: (CatalogItem) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            if (track != null) {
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
                            color = accent,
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
            } else {
                EmptyState(
                    "your music starts in discover",
                    "zenta ships with no music of its own. swipe to discover, " +
                        "search for a song you love, and pin it — it will live " +
                        "right here.",
                    accent,
                )
            }
            SectionLabel("pinned")
            if (library.pins.isEmpty()) {
                EmptyState(
                    "nothing pinned yet",
                    "pin a song, artist, album or playlist from anywhere " +
                        "and it stays here, one tap away.",
                    accent,
                )
            } else {
                TileGrid(
                    library.pins.take(8).map { item ->
                        { mod: Modifier ->
                            val tileTrack = item.toTrack()
                            SquareTile(
                                tileTrack.art,
                                tileTrack.pattern,
                                tileTrack.glyph,
                                item.title,
                                item.subtitle,
                                "",
                                accent,
                                mod,
                                thumbnailUrl = item.thumbnailUrl,
                            ) { onOpenPinned(item) }
                        }
                    },
                )
            }
            SectionLabel("history")
            if (library.history.isEmpty()) {
                EmptyState(
                    "nothing played yet",
                    "songs you play will gather here, most recent first.",
                    accent,
                )
            }
        }
        items(
            library.history.take(20).withIndex().toList(),
            key = { "history-${it.index}-${it.value.item.id}" },
        ) { entry ->
            CatalogRow(
                item = entry.value.item,
                accent = accent,
                pinned = library.isPinned(entry.value.item),
                collected = library.isCollected(entry.value.item),
                loved = library.hearts[entry.value.item.id] == HeartState.Love,
                side = ZentaFormat.relativeTime(
                    entry.value.playedAtMs,
                    System.currentTimeMillis(),
                ),
                onClick = {
                    onOpenItem(
                        entry.value.item,
                        library.history.map { it.item },
                    )
                },
                onTogglePin = { onTogglePin(entry.value.item) },
                onToggleCollected = { onToggleCollected(entry.value.item) },
            )
        }
        item { Spacer(Modifier.height(150.dp)) }
    }
}
