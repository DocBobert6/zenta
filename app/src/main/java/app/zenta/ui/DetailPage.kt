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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zenta.CatalogItem
import app.zenta.HeartState
import app.zenta.ItemKind
import app.zenta.LibraryState
import app.zenta.Pagination
import app.zenta.playback.CatalogError
import app.zenta.playback.CatalogFailure
import app.zenta.playback.CatalogSection
import app.zenta.playback.PageCursor
import app.zenta.playback.PlaybackEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class DetailData(
    val item: CatalogItem,
    val description: String?,
    val meta: String?,
    val songs: List<CatalogItem>,
    val sections: List<CatalogSection>,
    val continuation: PageCursor?,
)

/**
 * Artist, album and playlist pages over the panorama. Real anonymous
 * browse data; play queues the whole tracklist, pin and add work
 * here as everywhere.
 */
@Composable
fun DetailOverlay(
    item: CatalogItem,
    accent: Color,
    library: LibraryState,
    onClose: () -> Unit,
    onOpenItem: (CatalogItem, List<CatalogItem>) -> Unit,
    onPlaySongs: (List<CatalogItem>, Int) -> Unit,
    onTogglePin: (CatalogItem) -> Unit,
    onToggleCollected: (CatalogItem) -> Unit,
) {
    var data by remember(item.key) { mutableStateOf<DetailData?>(null) }
    var error by remember(item.key) { mutableStateOf<String?>(null) }
    var loadingMore by remember(item.key) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(item.key) {
        if (System.getProperty("zenta.disableNetwork") == "true") {
            error = "this page needs the network"
            return@LaunchedEffect
        }
        try {
            val repository = PlaybackEngine.catalogRepository()
            data = withContext(Dispatchers.IO) {
                when (item.kind) {
                    ItemKind.Artist -> repository.artist(item.id)?.let { page ->
                        val topSongs = page.sections
                            .firstOrNull { section ->
                                section.items.any { it.kind == ItemKind.Song }
                            }?.items?.filter { it.kind == ItemKind.Song }
                            ?: emptyList()
                        DetailData(
                            item = page.item,
                            description = page.description,
                            meta = page.subscriberText?.lowercase(),
                            songs = topSongs,
                            sections = page.sections,
                            continuation = null,
                        )
                    }
                    ItemKind.Album -> repository.album(item.id)?.let { page ->
                        DetailData(
                            item = page.item,
                            description = page.description,
                            meta = listOfNotNull(
                                page.type?.lowercase(),
                                page.item.year.ifBlank { null },
                            ).joinToString(" · ").ifBlank { null },
                            songs = page.songs,
                            sections = page.sections,
                            continuation = page.songsContinuation,
                        )
                    }
                    ItemKind.Playlist -> repository.playlist(item.id)?.let { page ->
                        DetailData(
                            item = page.item,
                            description = page.description,
                            meta = page.countText?.lowercase(),
                            songs = page.songs,
                            sections = page.sections,
                            continuation = page.continuation,
                        )
                    }
                    else -> null
                }
            }
            if (data == null) {
                error = "that page did not come back — try again in a moment"
            }
        } catch (failure: CatalogFailure) {
            error = when (failure.error) {
                CatalogError.RateLimited ->
                    "youtube is rate limiting right now — pausing a moment"
                CatalogError.Http ->
                    "youtube answered with an error (http ${failure.httpCode ?: "?"})"
                CatalogError.Transport ->
                    "no connection to youtube — check the network"
            }
        }
    }

    val shown = data?.item ?: item
    Box(
        Modifier
            .fillMaxSize()
            .background(ZentaTokens.Canvas),
    ) {
        LazyColumn(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 22.dp),
        ) {
            item {
                Spacer(Modifier.height(58.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(230.dp)
                        .clip(RoundedCornerShape(ZentaTokens.CardRadius)),
                ) {
                    CatalogArtwork(
                        shown,
                        Modifier.fillMaxSize(),
                        radius = 0.dp,
                        glyphSize = 190,
                    )
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.35f to Color.Transparent,
                                    1f to Color.Black.copy(alpha = 0.55f),
                                ),
                            ),
                    )
                    Column(
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(20.dp),
                    ) {
                        Text(
                            when (shown.kind) {
                                ItemKind.Artist -> "artist"
                                ItemKind.Album -> "album"
                                ItemKind.Playlist -> "playlist"
                                else -> ""
                            },
                            color = accent,
                            fontFamily = Selawik,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            letterSpacing = 1.7.sp,
                        )
                        Text(
                            shown.title,
                            color = Color.White,
                            fontFamily = Selawik,
                            fontWeight = FontWeight.Light,
                            fontSize = 38.sp,
                            lineHeight = 40.sp,
                        )
                        Text(
                            listOf(shown.subtitle, data?.meta ?: "")
                                .filter { it.isNotBlank() }
                                .joinToString(" · "),
                            color = Color.White.copy(alpha = 0.88f),
                            fontFamily = Selawik,
                            fontSize = 14.sp,
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    val songs = data?.songs ?: emptyList()
                    if (songs.isNotEmpty()) {
                        ActionPill(
                            label = "▶ play",
                            active = true,
                            accent = accent,
                            description = "Play ${shown.title}",
                        ) { onPlaySongs(songs, 0) }
                    }
                    ActionPill(
                        label = if (library.isPinned(shown)) "pinned" else "pin",
                        active = library.isPinned(shown),
                        accent = accent,
                        description = "Pin ${shown.title} to quickplay",
                    ) { onTogglePin(shown) }
                    ActionPill(
                        label = if (library.isCollected(shown)) {
                            "in collection"
                        } else {
                            "add to collection"
                        },
                        active = library.isCollected(shown),
                        accent = accent,
                        description = "Add ${shown.title} to collection",
                    ) { onToggleCollected(shown) }
                }
                val description = data?.description
                if (!description.isNullOrBlank()) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        description,
                        color = ZentaTokens.Dim,
                        fontFamily = Selawik,
                        fontSize = 14.5.sp,
                        lineHeight = 22.sp,
                    )
                }
                if (data == null && error == null) {
                    Spacer(Modifier.height(22.dp))
                    Text(
                        "loading…",
                        color = accent,
                        fontFamily = Selawik,
                        fontSize = 15.sp,
                    )
                }
                if (error != null) {
                    EmptyState("not just now", error ?: "", accent)
                }
            }

            val current = data
            if (current != null) {
                if (current.songs.isNotEmpty()) {
                    item {
                        SectionLabel(
                            when (shown.kind) {
                                ItemKind.Artist -> "top songs"
                                ItemKind.Album -> "tracklist"
                                else -> "songs"
                            },
                        )
                    }
                    items(
                        current.songs.withIndex().toList(),
                        key = { "song-${it.index}-${it.value.id}" },
                    ) { entry ->
                        CatalogRow(
                            item = entry.value,
                            accent = accent,
                            pinned = library.isPinned(entry.value),
                            collected = library.isCollected(entry.value),
                            loved = library.hearts[entry.value.id] ==
                                HeartState.Love,
                            onClick = {
                                onPlaySongs(current.songs, entry.index)
                            },
                            onTogglePin = { onTogglePin(entry.value) },
                            onToggleCollected = {
                                onToggleCollected(entry.value)
                            },
                        )
                    }
                    if (current.continuation != null) {
                        item {
                            Spacer(Modifier.height(16.dp))
                            ActionPill(
                                label = if (loadingMore) {
                                    "loading…"
                                } else {
                                    "more songs"
                                },
                                active = false,
                                accent = accent,
                                description = "Load more songs",
                            ) {
                                val cursor = current.continuation
                                    ?: return@ActionPill
                                if (loadingMore) return@ActionPill
                                loadingMore = true
                                scope.launch {
                                    try {
                                        val outcome = withContext(Dispatchers.IO) {
                                            PlaybackEngine.catalogRepository()
                                                .moreItems(cursor)
                                        }
                                        val moreSongs = outcome.items
                                            .filter { it.kind == ItemKind.Song }
                                        data = current.copy(
                                            songs = Pagination
                                                .appendOccurrences(
                                                    current.songs,
                                                    moreSongs,
                                                ),
                                            continuation = outcome.continuation
                                                ?.takeIf {
                                                    Pagination.nextCursor(
                                                        cursor.token,
                                                        it.token,
                                                    ) != null
                                                },
                                        )
                                    } catch (failure: CatalogFailure) {
                                        error = "more songs did not load — " +
                                            "what is here still plays"
                                    } finally {
                                        loadingMore = false
                                    }
                                }
                            }
                        }
                    }
                }
                current.sections.forEach { section ->
                    val sectionItems = section.items
                        .filter { it.kind != ItemKind.Browse }
                    // The top-songs shelf already shows above.
                    val isTopSongs = shown.kind == ItemKind.Artist &&
                        sectionItems.isNotEmpty() &&
                        sectionItems.all { it.kind == ItemKind.Song } &&
                        sectionItems.firstOrNull()?.id ==
                        current.songs.firstOrNull()?.id
                    if (sectionItems.isNotEmpty() && !isTopSongs) {
                        item(key = "section-${section.title}") {
                            SectionLabel(section.title ?: "more")
                        }
                        items(
                            sectionItems.withIndex().toList(),
                            key = { "sec-${section.title}-${it.index}-${it.value.key}" },
                        ) { entry ->
                            CatalogRow(
                                item = entry.value,
                                accent = accent,
                                pinned = library.isPinned(entry.value),
                                collected = library.isCollected(entry.value),
                                loved = library.hearts[entry.value.id] ==
                                    HeartState.Love,
                                onClick = {
                                    onOpenItem(
                                        entry.value,
                                        sectionItems.filter {
                                            it.kind == ItemKind.Song
                                        },
                                    )
                                },
                                onTogglePin = { onTogglePin(entry.value) },
                                onToggleCollected = {
                                    onToggleCollected(entry.value)
                                },
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(150.dp)) }
        }

        Box(
            Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(16.dp)
                .size(46.dp)
                .clip(CircleShape)
                .background(Color(0x6B0C0C0E))
                .border(1.dp, Color.White.copy(alpha = 0.20f), CircleShape)
                .clickable { onClose() }
                .semantics { contentDescription = "Close page" },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "×",
                color = ZentaTokens.Ink,
                fontFamily = Selawik,
                fontWeight = FontWeight.Light,
                fontSize = 24.sp,
            )
        }
        Spacer(Modifier.width(0.dp))
    }
}
