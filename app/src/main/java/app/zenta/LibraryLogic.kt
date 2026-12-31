package app.zenta

import java.net.URLDecoder
import java.net.URLEncoder

// Local user library: pins, collection, hearts, history and play
// counts. Pure logic, no Android and no network, so pin, pagination
// and search-gate rules are unit-testable. Persistence is the
// existing SharedPreferences store (see LibraryStore): the data is
// small, single-user and local-only in this build, so Room and its
// migration surface wait for library sync in the account phase.

enum class ItemKind { Song, Artist, Album, Playlist, Browse }

/** One real catalogue item the user can play, open, pin or collect. */
data class CatalogItem(
    val kind: ItemKind,
    val id: String,
    val title: String,
    val subtitle: String = "",
    val thumbnailUrl: String? = null,
    val durationSeconds: Int? = null,
    val artistId: String? = null,
    val albumId: String? = null,
    val albumTitle: String = "",
    val artistName: String = "",
    val year: String = "",
    val params: String? = null,
    val addedAtMs: Long = 0L,
) {
    val key: String get() = "${kind.name}:$id"
}

data class HistoryEntry(
    val item: CatalogItem,
    val playedAtMs: Long,
)

data class LibraryState(
    val pins: List<CatalogItem> = emptyList(),
    val collection: List<CatalogItem> = emptyList(),
    val hearts: Map<String, HeartState> = emptyMap(),
    val history: List<HistoryEntry> = emptyList(),
    val totalPlays: Int = 0,
    val artistPlays: Map<String, Int> = emptyMap(),
) {
    fun isPinned(item: CatalogItem): Boolean = pins.any { it.key == item.key }
    fun isCollected(item: CatalogItem): Boolean =
        collection.any { it.key == item.key }

    fun collected(kind: ItemKind): List<CatalogItem> =
        collection.filter { it.kind == kind }

    val lovedCount: Int get() = hearts.values.count { it == HeartState.Love }
}

object LibraryLogic {
    const val HISTORY_CAP = 100

    fun togglePin(state: LibraryState, item: CatalogItem, nowMs: Long): LibraryState =
        if (state.isPinned(item)) {
            state.copy(pins = state.pins.filterNot { it.key == item.key })
        } else {
            state.copy(pins = listOf(item.copy(addedAtMs = nowMs)) + state.pins)
        }

    fun toggleCollected(
        state: LibraryState,
        item: CatalogItem,
        nowMs: Long,
    ): LibraryState =
        if (state.isCollected(item)) {
            state.copy(collection = state.collection.filterNot { it.key == item.key })
        } else {
            state.copy(
                collection = listOf(item.copy(addedAtMs = nowMs)) + state.collection,
            )
        }

    /** Add without toggling; loving a song also collects it. */
    fun ensureCollected(
        state: LibraryState,
        item: CatalogItem,
        nowMs: Long,
    ): LibraryState =
        if (state.isCollected(item)) {
            state
        } else {
            state.copy(
                collection = listOf(item.copy(addedAtMs = nowMs)) + state.collection,
            )
        }

    fun cycleHeart(
        state: LibraryState,
        song: CatalogItem,
        nowMs: Long,
    ): LibraryState {
        val next = (state.hearts[song.id] ?: HeartState.Neutral).next()
        val hearts = state.hearts.toMutableMap()
        if (next == HeartState.Neutral) hearts.remove(song.id) else hearts[song.id] = next
        val withHeart = state.copy(hearts = hearts)
        return if (next == HeartState.Love) {
            ensureCollected(withHeart, song, nowMs)
        } else {
            withHeart
        }
    }

    fun recordPlay(
        state: LibraryState,
        song: CatalogItem,
        nowMs: Long,
    ): LibraryState {
        val artist = song.artistName.ifBlank { song.subtitle }
        val counts = state.artistPlays.toMutableMap()
        if (artist.isNotBlank()) counts[artist] = (counts[artist] ?: 0) + 1
        return state.copy(
            history = (listOf(HistoryEntry(song, nowMs)) + state.history)
                .take(HISTORY_CAP),
            totalPlays = state.totalPlays + 1,
            artistPlays = counts,
        )
    }

    // --- Codec: one item per line, URL-encoded fields. ---------------

    fun encodeItem(item: CatalogItem): String = listOf(
        item.kind.name,
        item.id,
        item.title,
        item.subtitle,
        item.thumbnailUrl ?: "",
        item.durationSeconds?.toString() ?: "",
        item.artistId ?: "",
        item.albumId ?: "",
        item.albumTitle,
        item.artistName,
        item.year,
        item.params ?: "",
        item.addedAtMs.toString(),
    ).joinToString("\t") { URLEncoder.encode(it, "UTF-8") }

    fun decodeItem(line: String): CatalogItem? {
        val fields = line.split("\t").map {
            runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
        }
        if (fields.size < 13) return null
        val kind = runCatching { ItemKind.valueOf(fields[0]) }.getOrNull()
            ?: return null
        if (fields[1].isBlank()) return null
        return CatalogItem(
            kind = kind,
            id = fields[1],
            title = fields[2],
            subtitle = fields[3],
            thumbnailUrl = fields[4].ifBlank { null },
            durationSeconds = fields[5].toIntOrNull(),
            artistId = fields[6].ifBlank { null },
            albumId = fields[7].ifBlank { null },
            albumTitle = fields[8],
            artistName = fields[9],
            year = fields[10],
            params = fields[11].ifBlank { null },
            addedAtMs = fields[12].toLongOrNull() ?: 0L,
        )
    }

    fun encodeItems(items: List<CatalogItem>): String =
        items.joinToString("\n") { encodeItem(it) }

    fun decodeItems(text: String?): List<CatalogItem> =
        text.orEmpty().lines().mapNotNull { decodeItem(it) }

    fun encodeHistory(history: List<HistoryEntry>): String =
        history.joinToString("\n") { "${it.playedAtMs}\t${encodeItem(it.item)}" }

    fun decodeHistory(text: String?): List<HistoryEntry> =
        text.orEmpty().lines().mapNotNull { line ->
            val tab = line.indexOf('\t')
            if (tab <= 0) return@mapNotNull null
            val at = line.substring(0, tab).toLongOrNull() ?: return@mapNotNull null
            val item = decodeItem(line.substring(tab + 1)) ?: return@mapNotNull null
            HistoryEntry(item, at)
        }

    fun encodeHearts(hearts: Map<String, HeartState>): String =
        hearts.entries.joinToString("\n") {
            "${URLEncoder.encode(it.key, "UTF-8")}\t${it.value.name}"
        }

    fun decodeHearts(text: String?): Map<String, HeartState> =
        text.orEmpty().lines().mapNotNull { line ->
            val parts = line.split("\t")
            if (parts.size != 2) return@mapNotNull null
            val id = runCatching { URLDecoder.decode(parts[0], "UTF-8") }
                .getOrDefault(parts[0])
            val state = runCatching { HeartState.valueOf(parts[1]) }.getOrNull()
                ?: return@mapNotNull null
            id to state
        }.toMap()

    fun encodeCounts(counts: Map<String, Int>): String =
        counts.entries.joinToString("\n") {
            "${URLEncoder.encode(it.key, "UTF-8")}\t${it.value}"
        }

    fun decodeCounts(text: String?): Map<String, Int> =
        text.orEmpty().lines().mapNotNull { line ->
            val parts = line.split("\t")
            if (parts.size != 2) return@mapNotNull null
            val name = runCatching { URLDecoder.decode(parts[0], "UTF-8") }
                .getOrDefault(parts[0])
            val count = parts[1].toIntOrNull() ?: return@mapNotNull null
            name to count
        }.toMap()
}

/**
 * Pagination merge that preserves duplicates by occurrence: a song
 * appearing twice in a playlist stays twice. A repeated continuation
 * token ends the list instead of looping.
 */
object Pagination {
    fun <T> appendOccurrences(existing: List<T>, next: List<T>): List<T> =
        existing + next

    fun nextCursor(previousToken: String?, newToken: String?): String? =
        if (newToken.isNullOrBlank() || newToken == previousToken) null else newToken
}

/** Group mixed catalogue items for search results, order preserved. */
fun groupCatalogItems(
    items: List<CatalogItem>,
): Map<ItemKind, List<CatalogItem>> =
    listOf(ItemKind.Song, ItemKind.Artist, ItemKind.Album, ItemKind.Playlist)
        .associateWith { kind -> items.filter { it.kind == kind } }
        .filterValues { it.isNotEmpty() }

/**
 * Search and suggestion rate discipline, after Metrolist: suggestions
 * at most one request per 300 ms, at most two requests in flight,
 * latest query wins, and HTTP 429 or 403 pauses requests with
 * growing backoff. Transport failures back off briefly; other HTTP
 * errors do not pause. Pure and clock-injected for tests.
 */
class SearchGate {
    private var lastSuggestionMs: Long = Long.MIN_VALUE / 2
    private var inFlight: Int = 0
    private var sequence: Int = 0
    private var pausedUntilMs: Long = 0L
    private var rateLimitStrikes: Int = 0

    val isPaused: Boolean get() = pausedUntilMs > 0L

    fun pauseRemainingMs(nowMs: Long): Long =
        (pausedUntilMs - nowMs).coerceAtLeast(0L)

    /** Returns a sequence number when the request may start, else null. */
    fun tryAcquire(nowMs: Long, suggestion: Boolean): Int? {
        if (nowMs < pausedUntilMs) return null
        if (inFlight >= MAX_IN_FLIGHT) return null
        if (suggestion && nowMs - lastSuggestionMs < SUGGESTION_MIN_INTERVAL_MS) {
            return null
        }
        if (suggestion) lastSuggestionMs = nowMs
        inFlight++
        sequence++
        return sequence
    }

    fun isLatest(seq: Int): Boolean = seq == sequence

    fun complete(nowMs: Long, httpCode: Int?, transportFailure: Boolean) {
        inFlight = (inFlight - 1).coerceAtLeast(0)
        when {
            httpCode == 429 || httpCode == 403 -> {
                rateLimitStrikes++
                pausedUntilMs = nowMs + backoffMs(rateLimitStrikes)
            }
            transportFailure -> {
                pausedUntilMs = nowMs + TRANSPORT_PAUSE_MS
            }
            else -> {
                rateLimitStrikes = 0
                pausedUntilMs = 0L
            }
        }
    }

    companion object {
        const val SUGGESTION_MIN_INTERVAL_MS = 300L
        const val MAX_IN_FLIGHT = 2
        const val TRANSPORT_PAUSE_MS = 2_000L

        fun backoffMs(strikes: Int): Long = when {
            strikes <= 1 -> 5_000L
            strikes == 2 -> 15_000L
            else -> 60_000L
        }
    }
}
