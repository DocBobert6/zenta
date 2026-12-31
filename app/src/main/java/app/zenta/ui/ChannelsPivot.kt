package app.zenta.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.zenta.CatalogItem
import app.zenta.ItemKind
import app.zenta.LibraryState

/**
 * Channels keeps its structure and says plainly what is not built
 * yet: Smart DJ and mixes arrive in the quickplay-and-channels
 * phase. Pinned playlists are real and live here already.
 */
@androidx.compose.runtime.Composable
fun ChannelsPivot(
    accent: Color,
    library: LibraryState,
    onOpenItem: (CatalogItem, List<CatalogItem>) -> Unit,
    onTogglePin: (CatalogItem) -> Unit,
    onToggleCollected: (CatalogItem) -> Unit,
) {
    val pinnedPlaylists = library.pins.filter { it.kind == ItemKind.Playlist }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            SectionLabel("smart dj")
            EmptyState(
                "smart dj is on its way",
                "seed a station from an artist, album or song and let it " +
                    "run — hearts in, broken hearts out. that arrives in " +
                    "a later build; nothing here pretends otherwise.",
                accent,
            )
            SectionLabel("mixes & radio")
            EmptyState(
                "no mixes yet",
                "daily mixes and stations need your listening history " +
                    "first. play some music and they will have something " +
                    "to work with when they land.",
                accent,
            )
            SectionLabel("podcasts")
            EmptyState(
                "podcasts are coming",
                "browse, subscribe and pick up where you left off — " +
                    "in the channels build, not this one.",
                accent,
            )
            SectionLabel("your channels")
            if (pinnedPlaylists.isEmpty()) {
                EmptyState(
                    "no channels yet",
                    "pin a playlist and it becomes a channel here, " +
                        "ready whenever you are.",
                    accent,
                )
            }
        }
        items(pinnedPlaylists, key = { "channel-${it.id}" }) { playlist ->
            CatalogRow(
                item = playlist,
                accent = accent,
                pinned = true,
                collected = library.isCollected(playlist),
                onClick = { onOpenItem(playlist, emptyList()) },
                onTogglePin = { onTogglePin(playlist) },
                onToggleCollected = { onToggleCollected(playlist) },
            )
        }
        item { Spacer(Modifier.height(150.dp)) }
    }
}
