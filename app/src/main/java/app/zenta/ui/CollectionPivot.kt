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
import app.zenta.CatalogItem
import app.zenta.HeartState
import app.zenta.ItemKind
import app.zenta.LibraryState
import app.zenta.toTrack
import kotlinx.coroutines.launch

private val SubPivots = listOf("artists", "albums", "songs", "playlists", "hearts", "genres")

/**
 * Collection: local adds merged with the synced YouTube Music
 * library. Local-only items survive every sync; empty shelves
 * say whether that is signed-out or signed-in-and-empty.
 */
@Composable
fun CollectionPivot(
    accent: Color,
    library: LibraryState,
    account: app.zenta.account.AccountState,
    onSyncRetry: () -> Unit,
    onOpenItem: (CatalogItem, List<CatalogItem>) -> Unit,
    onTogglePin: (CatalogItem) -> Unit,
    onToggleCollected: (CatalogItem) -> Unit,
) {
    var sub by remember { mutableStateOf("artists") }
    var showAlphabet by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val mergedHearts = app.zenta.SyncLogic.mergedHearts(
        library.hearts,
        account.lovedIds,
    )
    val artists = app.zenta.SyncLogic.mergeCollection(
        library.collected(ItemKind.Artist),
        account.artists,
    ).sortedBy { it.title.lowercase() }
    val albums = app.zenta.SyncLogic.mergeCollection(
        library.collected(ItemKind.Album),
        account.albums,
    )
    val songs = app.zenta.SyncLogic.mergeCollection(
        library.collected(ItemKind.Song),
        account.hearts + account.songs,
    )
    val playlists = app.zenta.SyncLogic.mergeCollection(
        library.collected(ItemKind.Playlist),
        account.playlists,
    )
    val heartSongs = songs.filter { mergedHearts[it.id] == HeartState.Love }
    val letterIndex = remember(artists) {
        val map = mutableMapOf<String, Int>()
        var index = 0
        var lastLetter = ""
        artists.forEach { artist ->
            val letter = artist.title.trim().firstOrNull()
                ?.lowercase() ?: "#"
            if (letter != lastLetter) {
                map[letter] = index
                lastLetter = letter
                index++
            }
            index++
        }
        map
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            item {
                Text(
                    app.zenta.SyncLogic.staleLabel(
                        signedIn = account.signedIn,
                        lastSyncMs = account.lastSyncMs,
                        nowMs = System.currentTimeMillis(),
                        syncing = account.syncing,
                        failed = account.syncFailed,
                    ),
                    color = if (account.syncFailed) accent else ZentaTokens.Dim,
                    fontFamily = Selawik,
                    fontSize = 13.5.sp,
                    modifier = Modifier
                        .clickable(enabled = account.syncFailed) { onSyncRetry() }
                        .padding(bottom = 8.dp),
                )
            }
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
                                fontWeight = if (selected) {
                                    FontWeight.SemiBold
                                } else {
                                    FontWeight.Normal
                                },
                                fontSize = 21.sp,
                            )
                        }
                    }
                }
            }
            when (sub) {
                "artists" -> {
                    if (artists.isEmpty()) {
                        item {
                            EmptyState(
                                "no artists yet",
                                if (account.signedIn) {
                                    "your youtube music library has no " +
                                        "artists yet, and none are added here."
                                } else {
                                    "sign in from people to sync your " +
                                        "library, or add an artist from discover."
                                },
                                accent,
                            )
                        }
                    }
                    var lastLetter = ""
                    artists.forEach { artist ->
                        val letter = artist.title.trim().firstOrNull()
                            ?.lowercase() ?: "#"
                        if (letter != lastLetter) {
                            lastLetter = letter
                            item(key = "letter-$letter") {
                                Text(
                                    letter,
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
                        }
                        item(key = "artist-${artist.id}") {
                            CatalogRow(
                                item = artist,
                                accent = accent,
                                pinned = library.isPinned(artist),
                                collected = true,
                                onClick = { onOpenItem(artist, emptyList()) },
                                onTogglePin = { onTogglePin(artist) },
                                onToggleCollected = {
                                    onToggleCollected(artist)
                                },
                            )
                        }
                    }
                    val loved = heartSongs
                    if (loved.isNotEmpty()) {
                        item { SectionLabel("hearts") }
                        items(loved, key = { "heart-${it.id}" }) { song ->
                            CatalogRow(
                                item = song,
                                accent = accent,
                                pinned = library.isPinned(song),
                                collected = true,
                                loved = true,
                                onClick = { onOpenItem(song, loved) },
                                onTogglePin = { onTogglePin(song) },
                                onToggleCollected = { onToggleCollected(song) },
                            )
                        }
                    }
                }
                "albums" -> {
                    if (albums.isEmpty()) {
                        item {
                            EmptyState(
                                "no albums yet",
                                "add an album from discover and its cover " +
                                    "will sit here with the rest of your shelf.",
                                accent,
                            )
                        }
                    } else {
                        item {
                            Spacer(Modifier.height(14.dp))
                            TileGrid(
                                albums.map { album ->
                                    { mod: Modifier ->
                                        val tileTrack = album.toTrack()
                                        SquareTile(
                                            tileTrack.art,
                                            tileTrack.pattern,
                                            tileTrack.glyph,
                                            album.title,
                                            album.subtitle,
                                            "",
                                            accent,
                                            mod,
                                            thumbnailUrl = album.thumbnailUrl,
                                        ) { onOpenItem(album, emptyList()) }
                                    }
                                },
                            )
                        }
                    }
                }
                "songs" -> {
                    item { SectionLabel("all songs") }
                    if (songs.isEmpty()) {
                        item {
                            EmptyState(
                                "no songs yet",
                                "add a song from search, or love one while " +
                                    "it plays, and it will be kept here.",
                                accent,
                            )
                        }
                    }
                    items(songs, key = { "song-${it.id}" }) { song ->
                        CatalogRow(
                            item = song,
                            accent = accent,
                            pinned = library.isPinned(song),
                            collected = true,
                            loved = mergedHearts[song.id] == HeartState.Love,
                            onClick = { onOpenItem(song, songs) },
                            onTogglePin = { onTogglePin(song) },
                            onToggleCollected = { onToggleCollected(song) },
                        )
                    }
                }
                "playlists" -> {
                    item { SectionLabel("your playlists") }
                    if (playlists.isEmpty()) {
                        item {
                            EmptyState(
                                "no playlists yet",
                                "add a playlist from discover and it will " +
                                    "wait for you here.",
                                accent,
                            )
                        }
                    }
                    items(playlists, key = { "playlist-${it.id}" }) { playlist ->
                        CatalogRow(
                            item = playlist,
                            accent = accent,
                            pinned = library.isPinned(playlist),
                            collected = true,
                            onClick = { onOpenItem(playlist, emptyList()) },
                            onTogglePin = { onTogglePin(playlist) },
                            onToggleCollected = {
                                onToggleCollected(playlist)
                            },
                        )
                    }
                }
                "hearts" -> {
                    item { SectionLabel("hearts") }
                    if (heartSongs.isEmpty()) {
                        item {
                            EmptyState(
                                "no hearts yet",
                                if (account.signedIn) {
                                    "songs you love here or like on " +
                                        "youtube music will gather here."
                                } else {
                                    "love a song while it plays, or " +
                                        "sign in to sync your liked songs."
                                },
                                accent,
                            )
                        }
                    }
                    items(heartSongs, key = { "hearts-${it.id}" }) { song ->
                        CatalogRow(
                            item = song,
                            accent = accent,
                            pinned = library.isPinned(song),
                            collected = true,
                            loved = true,
                            onClick = { onOpenItem(song, heartSongs) },
                            onTogglePin = { onTogglePin(song) },
                            onToggleCollected = { onToggleCollected(song) },
                        )
                    }
                }
                else -> {
                    item {
                        EmptyState(
                            "genres come with your library",
                            "there is nothing to sort by genre yet. once " +
                                "your collection grows, genres will gather " +
                                "here on their own.",
                            accent,
                        )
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
