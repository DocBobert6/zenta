package app.zenta.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zenta.CatalogItem
import app.zenta.ItemKind
import app.zenta.LibraryState
import app.zenta.Pagination
import app.zenta.SearchGate
import app.zenta.groupCatalogItems
import app.zenta.toTrack
import app.zenta.playback.CatalogError
import app.zenta.playback.CatalogFailure
import app.zenta.playback.CatalogSection
import app.zenta.playback.PageCursor
import app.zenta.playback.PlaybackEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface SourceState {
    data object Loading : SourceState
    data class Ready(val sections: List<CatalogSection>) : SourceState
    data class Failed(val message: String) : SourceState
}

private fun failureMessage(failure: CatalogFailure): String = when (failure.error) {
    CatalogError.RateLimited ->
        "youtube is rate limiting right now — pausing a moment, then try again"
    CatalogError.Http ->
        "youtube answered with an error (http ${failure.httpCode ?: "?"}) — try again"
    CatalogError.Transport ->
        "no connection to youtube — check the network and try again"
}

/**
 * Discover: real anonymous search with debounced suggestions, real
 * new releases and charts from browse, and real mood links. Every
 * source fails honestly on its own; a failed search keeps the
 * content already on screen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiscoverPivot(
    accent: Color,
    library: LibraryState,
    onOpenItem: (CatalogItem, List<CatalogItem>) -> Unit,
    onTogglePin: (CatalogItem) -> Unit,
    onToggleCollected: (CatalogItem) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val gate = remember { SearchGate() }
    var query by remember { mutableStateOf("") }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<CatalogItem>?>(null) }
    var resultsQuery by remember { mutableStateOf("") }
    var resultsCursor by remember { mutableStateOf<PageCursor?>(null) }
    var loadingMore by remember { mutableStateOf(false) }
    var home by remember { mutableStateOf<SourceState>(SourceState.Loading) }
    var charts by remember { mutableStateOf<SourceState>(SourceState.Loading) }
    var moods by remember { mutableStateOf<SourceState>(SourceState.Loading) }
    var moodPage by remember { mutableStateOf<Pair<String, List<CatalogSection>>?>(null) }
    var moodError by remember { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }
    val networkOff = System.getProperty("zenta.disableNetwork") == "true"

    fun runSearch(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || networkOff) return
        val seq = gate.tryAcquire(System.currentTimeMillis(), suggestion = false)
        if (seq == null) {
            searchError = "pausing a moment — too many requests just now"
            return
        }
        searching = true
        suggestions = emptyList()
        scope.launch {
            try {
                val outcome = withContext(Dispatchers.IO) {
                    PlaybackEngine.catalogRepository().search(trimmed)
                }
                gate.complete(System.currentTimeMillis(), null, false)
                if (gate.isLatest(seq)) {
                    results = outcome.items
                    resultsQuery = trimmed
                    resultsCursor = outcome.continuation
                    searchError = null
                }
            } catch (failure: CatalogFailure) {
                gate.complete(
                    System.currentTimeMillis(),
                    failure.httpCode,
                    failure.error == CatalogError.Transport,
                )
                // Failed search retains the content already shown.
                if (gate.isLatest(seq)) searchError = failureMessage(failure)
            } finally {
                if (gate.isLatest(seq)) searching = false
            }
        }
    }

    // Suggestions: debounced, at most one per 300 ms through the
    // gate, latest query wins because the effect restarts per key.
    LaunchedEffect(query) {
        val trimmed = query.trim()
        if (trimmed.length < 2 || networkOff || trimmed == resultsQuery) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(300)
        val seq = gate.tryAcquire(System.currentTimeMillis(), suggestion = true)
            ?: return@LaunchedEffect
        try {
            val found = withContext(Dispatchers.IO) {
                PlaybackEngine.catalogRepository().suggestions(trimmed)
            }
            gate.complete(System.currentTimeMillis(), null, false)
            if (gate.isLatest(seq)) suggestions = found
        } catch (failure: CatalogFailure) {
            gate.complete(
                System.currentTimeMillis(),
                failure.httpCode,
                failure.error == CatalogError.Transport,
            )
            if (gate.isLatest(seq)) suggestions = emptyList()
        }
    }

    // Browse sources load once, each failing on its own.
    LaunchedEffect(Unit) {
        if (networkOff) {
            home = SourceState.Failed("browse is off in this test frame")
            charts = SourceState.Failed("browse is off in this test frame")
            moods = SourceState.Failed("browse is off in this test frame")
            return@LaunchedEffect
        }
        launch {
            home = try {
                SourceState.Ready(
                    withContext(Dispatchers.IO) {
                        PlaybackEngine.catalogRepository().homeSections()
                    },
                )
            } catch (failure: CatalogFailure) {
                SourceState.Failed(failureMessage(failure))
            }
        }
        launch {
            charts = try {
                SourceState.Ready(
                    withContext(Dispatchers.IO) {
                        PlaybackEngine.catalogRepository().chartsSections()
                    },
                )
            } catch (failure: CatalogFailure) {
                SourceState.Failed(failureMessage(failure))
            }
        }
        launch {
            moods = try {
                SourceState.Ready(
                    withContext(Dispatchers.IO) {
                        PlaybackEngine.catalogRepository().moodSections()
                    },
                )
            } catch (failure: CatalogFailure) {
                SourceState.Failed(failureMessage(failure))
            }
        }
    }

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
            // A real text field in the acrylic pill: first tap raises
            // the keyboard and suggestions follow as you type.
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.075f))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                    .clickable { focusRequester.requestFocus() }
                    .padding(horizontal = 19.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("⌕", color = ZentaTokens.Dim, fontSize = 20.sp)
                Spacer(Modifier.width(11.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            "search artists, songs, albums",
                            color = ZentaTokens.Faint,
                            fontFamily = Selawik,
                            fontWeight = FontWeight.Normal,
                            fontSize = 21.sp,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = ZentaTokens.Ink,
                            fontFamily = Selawik,
                            fontWeight = FontWeight.Normal,
                            fontSize = 21.sp,
                        ),
                        cursorBrush = SolidColor(accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = { runSearch(query) },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester),
                    )
                }
                if (query.isNotEmpty()) {
                    Text(
                        "×",
                        color = ZentaTokens.Dim,
                        fontFamily = Selawik,
                        fontSize = 22.sp,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                query = ""
                                suggestions = emptyList()
                                results = null
                                searchError = null
                            }
                            .padding(horizontal = 8.dp),
                    )
                }
            }
            if (searching) {
                Text(
                    "searching…",
                    color = accent,
                    fontFamily = Selawik,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
            if (searchError != null) {
                Text(
                    searchError ?: "",
                    color = ZentaTokens.Dim,
                    fontFamily = Selawik,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }

        items(suggestions) { suggestion ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .clickable {
                        query = suggestion
                        runSearch(suggestion)
                    }
                    .padding(vertical = 11.dp, horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("⌕", color = accent, fontSize = 16.sp)
                Spacer(Modifier.width(12.dp))
                Text(
                    suggestion,
                    color = ZentaTokens.Ink,
                    fontFamily = Selawik,
                    fontSize = 18.sp,
                )
            }
        }

        val currentResults = results
        if (currentResults != null) {
            item {
                SectionLabel("results for “$resultsQuery”")
                if (currentResults.isEmpty()) {
                    EmptyState(
                        "nothing found",
                        "no songs, artists, albums or playlists matched " +
                            "“$resultsQuery”. try another spelling.",
                        accent,
                    )
                }
            }
            groupCatalogItems(currentResults).forEach { (kind, group) ->
                item(key = "group-$kind") {
                    SectionLabel(
                        when (kind) {
                            ItemKind.Song -> "songs"
                            ItemKind.Artist -> "artists"
                            ItemKind.Album -> "albums"
                            ItemKind.Playlist -> "playlists"
                            ItemKind.Browse -> "more"
                        },
                    )
                }
                items(group, key = { "result-${it.key}-${group.indexOf(it)}" }) { item ->
                    CatalogRow(
                        item = item,
                        accent = accent,
                        pinned = library.isPinned(item),
                        collected = library.isCollected(item),
                        loved = library.hearts[item.id] ==
                            app.zenta.HeartState.Love,
                        onClick = {
                            onOpenItem(
                                item,
                                if (kind == ItemKind.Song) {
                                    group.filter { it.kind == ItemKind.Song }
                                } else {
                                    emptyList()
                                },
                            )
                        },
                        onTogglePin = { onTogglePin(item) },
                        onToggleCollected = { onToggleCollected(item) },
                    )
                }
            }
            if (resultsCursor != null) {
                item {
                    Spacer(Modifier.height(16.dp))
                    ActionPill(
                        label = if (loadingMore) "loading…" else "more results",
                        active = false,
                        accent = accent,
                        description = "Load more search results",
                    ) {
                        val cursor = resultsCursor ?: return@ActionPill
                        if (loadingMore) return@ActionPill
                        loadingMore = true
                        scope.launch {
                            try {
                                val outcome = withContext(Dispatchers.IO) {
                                    PlaybackEngine.catalogRepository().moreSearch(cursor)
                                }
                                results = Pagination.appendOccurrences(
                                    results ?: emptyList(),
                                    outcome.items,
                                )
                                resultsCursor = outcome.continuation?.takeIf {
                                    Pagination.nextCursor(
                                        cursor.token,
                                        it.token,
                                    ) != null
                                }
                            } catch (failure: CatalogFailure) {
                                searchError = failureMessage(failure)
                            } finally {
                                loadingMore = false
                            }
                        }
                    }
                }
            }
        } else {
            item {
                DiscoverBrowse(
                    accent = accent,
                    library = library,
                    home = home,
                    charts = charts,
                    moods = moods,
                    moodPage = moodPage,
                    moodError = moodError,
                    onMood = { link ->
                        moodError = null
                        scope.launch {
                            try {
                                val sections = withContext(Dispatchers.IO) {
                                    PlaybackEngine.catalogRepository().browseLink(link)
                                }
                                moodPage = link.title to sections
                            } catch (failure: CatalogFailure) {
                                moodError = failureMessage(failure)
                            }
                        }
                    },
                    onOpenItem = onOpenItem,
                    onTogglePin = onTogglePin,
                    onToggleCollected = onToggleCollected,
                )
            }
        }
        item { Spacer(Modifier.height(150.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiscoverBrowse(
    accent: Color,
    library: LibraryState,
    home: SourceState,
    charts: SourceState,
    moods: SourceState,
    moodPage: Pair<String, List<CatalogSection>>?,
    moodError: String?,
    onMood: (CatalogItem) -> Unit,
    onOpenItem: (CatalogItem, List<CatalogItem>) -> Unit,
    onTogglePin: (CatalogItem) -> Unit,
    onToggleCollected: (CatalogItem) -> Unit,
) {
    Column {
        SectionLabel("moods & genres")
        when (moods) {
            SourceState.Loading -> SourceNote("loading moods…", accent)
            is SourceState.Failed -> SourceNote(
                "moods unavailable — ${moods.message}",
                accent,
            )
            is SourceState.Ready -> {
                val links = moods.sections.flatMap { it.items }
                    .filter { it.kind == ItemKind.Browse }
                    .take(12)
                if (links.isEmpty()) {
                    SourceNote("no moods came back just now", accent)
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        links.forEach { link ->
                            PillChip(
                                link.title,
                                moodPage?.first == link.title,
                                accent,
                            ) { onMood(link) }
                        }
                    }
                }
            }
        }
        if (moodError != null) SourceNote(moodError, accent)
        if (moodPage != null) {
            SectionLabel(moodPage.first)
            val items = moodPage.second.flatMap { it.items }
                .filter { it.kind != ItemKind.Browse }
                .take(12)
            if (items.isEmpty()) {
                SourceNote("nothing came back for that mood just now", accent)
            }
            items.forEach { item ->
                CatalogRow(
                    item = item,
                    accent = accent,
                    pinned = library.isPinned(item),
                    collected = library.isCollected(item),
                    onClick = {
                        onOpenItem(
                            item,
                            items.filter { it.kind == ItemKind.Song },
                        )
                    },
                    onTogglePin = { onTogglePin(item) },
                    onToggleCollected = { onToggleCollected(item) },
                )
            }
        }

        // New releases: the home section that actually says so.
        // The badge is truthful only because the data is.
        SectionLabel("new releases")
        when (home) {
            SourceState.Loading -> SourceNote("loading new releases…", accent)
            is SourceState.Failed -> SourceNote(
                "new releases unavailable — ${home.message}",
                accent,
            )
            is SourceState.Ready -> {
                val section = home.sections.firstOrNull { candidate ->
                    candidate.title?.contains("new") == true &&
                        candidate.items.isNotEmpty()
                }
                if (section == null) {
                    SourceNote(
                        "no new-release shelf came back just now — " +
                            "search still works above",
                        accent,
                    )
                } else {
                    val tiles = section.items
                        .filter { it.kind != ItemKind.Browse }
                        .take(4)
                    TileGrid(
                        tiles.map { item ->
                            { mod: Modifier ->
                                val track = item.toTrack()
                                SquareTile(
                                    track.art,
                                    track.pattern,
                                    track.glyph,
                                    item.title,
                                    item.subtitle,
                                    "● new",
                                    accent,
                                    mod,
                                    thumbnailUrl = item.thumbnailUrl,
                                ) { onOpenItem(item, emptyList()) }
                            }
                        },
                    )
                }
            }
        }

        SectionLabel("charts")
        when (charts) {
            SourceState.Loading -> SourceNote("loading charts…", accent)
            is SourceState.Failed -> SourceNote(
                "charts unavailable — ${charts.message}",
                accent,
            )
            is SourceState.Ready -> {
                val songs = charts.sections
                    .flatMap { it.items }
                    .filter { it.kind == ItemKind.Song }
                    .take(10)
                if (songs.isEmpty()) {
                    SourceNote(
                        "no chart songs came back just now — chart " +
                            "songs need a signed-in account, and the " +
                            "chart playlist did not answer either",
                        accent,
                    )
                } else {
                    val sourceTitle = charts.sections
                        .firstOrNull { section ->
                            section.items.any { it.kind == ItemKind.Song }
                        }?.title
                    if (!sourceTitle.isNullOrBlank()) {
                        SourceNote(sourceTitle, accent)
                    }
                }
                songs.forEachIndexed { index, item ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onOpenItem(item, songs) }
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${index + 1}",
                            color = accent,
                            fontFamily = Selawik,
                            fontWeight = FontWeight.Light,
                            fontSize = 30.sp,
                            modifier = Modifier.width(38.dp),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                item.title,
                                color = ZentaTokens.Ink,
                                fontFamily = Selawik,
                                fontWeight = FontWeight.Normal,
                                fontSize = 19.sp,
                                maxLines = 1,
                            )
                            Text(
                                item.subtitle,
                                color = ZentaTokens.Dim,
                                fontFamily = Selawik,
                                fontSize = 13.5.sp,
                                maxLines = 1,
                            )
                        }
                        ActionPill(
                            label = if (library.isPinned(item)) "pinned" else "pin",
                            active = library.isPinned(item),
                            accent = accent,
                            description = "Pin ${item.title} to quickplay",
                        ) { onTogglePin(item) }
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(ZentaTokens.Line),
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceNote(text: String, accent: Color) {
    Text(
        text,
        color = ZentaTokens.Dim,
        fontFamily = Selawik,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        modifier = Modifier.padding(vertical = 6.dp),
    )
}
