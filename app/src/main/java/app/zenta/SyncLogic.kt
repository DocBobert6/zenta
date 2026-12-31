package app.zenta

// Pure account-sync, lyrics and shell logic for Build 5. No Android,
// no network, no credentials: merge rules, the complete-response
// rule, the pending-vote queue, timed-lyrics selection and the
// immersive shell rules are unit-testable with fixtures only.

/** One heart vote waiting for writeback (Build 6 executes these). */
data class PendingVote(
    val videoId: String,
    val state: HeartState,
    /** Account the vote belongs to; null means made while signed out. */
    val accountKey: String?,
    val queuedAtMs: Long,
)

object PendingVotes {
    /**
     * Queue a vote, replacing any earlier vote for the same song.
     * A neutral vote for a song with nothing queued is still kept:
     * it may need to undo a like that exists on the account.
     */
    fun enqueue(queue: List<PendingVote>, vote: PendingVote): List<PendingVote> =
        queue.filterNot { it.videoId == vote.videoId } + vote

    /**
     * Votes eligible to sync for [accountKey]: votes made signed out
     * (guest votes, imported on first sign-in) and votes made under
     * this same account. Another account's votes never sync here.
     */
    fun eligible(queue: List<PendingVote>, accountKey: String?): List<PendingVote> =
        if (accountKey == null) {
            emptyList()
        } else {
            queue.filter { it.accountKey == null || it.accountKey == accountKey }
        }

    /** Claim guest votes for the account that just signed in. */
    fun claimGuestVotes(
        queue: List<PendingVote>,
        accountKey: String,
    ): List<PendingVote> = queue.map {
        if (it.accountKey == null) it.copy(accountKey = accountKey) else it
    }

    /**
     * Drop queued votes the account already agrees with after a
     * complete liked-songs sync: a Love vote for a song in the
     * synced hearts is already true on the account. Broken and
     * neutral votes stay queued; liked sync cannot prove them.
     */
    fun pruneSatisfied(
        queue: List<PendingVote>,
        syncedLovedIds: Set<String>,
    ): List<PendingVote> = queue.filterNot {
        it.state == HeartState.Love && it.videoId in syncedLovedIds
    }
}

/** How a library section fetch failed, safe to show plainly. */
enum class SyncFailureClass {
    /** YouTube answered with an HTTP error status. */
    Http,

    /** HTTP 401 or 403: the session was refused for this surface. */
    AuthRefused,

    /** HTTP 429, or a 403 rate-limit answer. */
    RateLimited,

    /** No usable network answer at all. */
    Transport,

    /** The account session changed under the request. */
    SessionChanged,

    /** The answer arrived but could not be read as a library page. */
    Parse,

    /** The answer carried no library shelves at all. */
    EmptyResponse,

    /** Anything else; the class name is kept for diagnostics. */
    Unknown,
}

/**
 * One section failure reduced to its class and HTTP status.
 * Never carries a cookie, a credential, a signed URL or a
 * server message body.
 */
data class SyncFailure(
    val failureClass: SyncFailureClass,
    val httpCode: Int? = null,
    val detail: String? = null,
) {
    fun describe(): String = when (failureClass) {
        SyncFailureClass.Http -> "http ${httpCode ?: "?"}"
        SyncFailureClass.AuthRefused ->
            "session refused (http ${httpCode ?: "?"})"
        SyncFailureClass.RateLimited -> "rate limited (http ${httpCode ?: 429})"
        SyncFailureClass.Transport -> "network error"
        SyncFailureClass.SessionChanged -> "session changed mid-sync"
        SyncFailureClass.Parse ->
            "unreadable response" + (detail?.let { " ($it)" } ?: "")
        SyncFailureClass.EmptyResponse -> "empty response (no library shelves)"
        SyncFailureClass.Unknown ->
            "unknown error" + (detail?.let { " ($it)" } ?: "")
    }
}

/** A paginated library fetch and whether it reached the end. */
data class LibraryFetch(
    val items: List<CatalogItem>,
    val complete: Boolean,
    val failure: SyncFailure? = null,
)

/** One library section outcome, for the per-section sync report. */
data class SectionSyncOutcome(
    val section: String,
    val itemCount: Int,
    val complete: Boolean,
    val failure: SyncFailure? = null,
) {
    fun describe(): String =
        if (complete) {
            "$section $itemCount"
        } else {
            "$section failed: ${failure?.describe() ?: "incomplete"}"
        }
}

object SyncLogic {

    /**
     * The library surfaces sync reads, section name to browse id.
     * Matched to Metrolist's complete-library set: liked songs,
     * library artists, liked albums, liked playlists and uploaded
     * songs, all read signed-in with no extra params.
     */
    val librarySurfaces: List<Pair<String, String>> = listOf(
        "hearts" to "FEmusic_liked_videos",
        "artists" to "FEmusic_library_corpus_artists",
        "albums" to "FEmusic_liked_albums",
        "playlists" to "FEmusic_liked_playlists",
        "songs" to "FEmusic_library_privately_owned_tracks",
    )

    /**
     * Classify a sync exception by HTTP status when there is one,
     * otherwise by exception class name. Pure and fixture-tested;
     * the caller passes names and codes only, never messages that
     * could carry credentials or signed URLs. A request-body
     * transformation failure (the alpha.7 root cause: no JSON
     * content negotiation on the authenticated client) classifies
     * as Parse with its class name kept, so it can never again
     * hide as a silent generic failure.
     */
    fun classifyFailure(
        exceptionClassName: String?,
        httpCode: Int?,
    ): SyncFailure {
        if (httpCode != null) {
            return SyncFailure(
                failureClass = when (httpCode) {
                    401, 403 -> SyncFailureClass.AuthRefused
                    429 -> SyncFailureClass.RateLimited
                    else -> SyncFailureClass.Http
                },
                httpCode = httpCode,
            )
        }
        val name = exceptionClassName.orEmpty()
        return when {
            name.contains("Cancellation") ->
                SyncFailure(SyncFailureClass.SessionChanged)
            name.contains("Serialization") || name.contains("Json") ||
                name.contains("Transformation") ||
                name.contains("NoTransformation") ->
                SyncFailure(SyncFailureClass.Parse, detail = name)
            name.contains("IOException") || name.contains("Socket") ||
                name.contains("Timeout") || name.contains("Connect") ||
                name.contains("UnknownHost") ->
                SyncFailure(SyncFailureClass.Transport)
            else -> SyncFailure(
                SyncFailureClass.Unknown,
                detail = name.ifBlank { null },
            )
        }
    }

    /**
     * Per-section sync report, partial success included: every
     * section names its count or its failure class, so one bad
     * surface never reads as a silent all-or-nothing failure.
     */
    fun syncReport(outcomes: List<SectionSyncOutcome>): String =
        outcomes.joinToString(" · ") { it.describe() }

    /**
     * The complete-response rule (Metrolist lesson): only a fetch
     * that paginated to the end may replace a saved snapshot. An
     * incomplete fetch keeps the previous snapshot untouched, so a
     * dropped connection can never shrink the saved library.
     */
    fun replaceSnapshot(
        previous: List<CatalogItem>,
        fetch: LibraryFetch,
    ): List<CatalogItem> = if (fetch.complete) fetch.items else previous

    /**
     * Merge synced library items with local adds. Synced order is
     * kept, local-only items survive at the front (newest local
     * first, as collection already shows them), duplicates by
     * kind and id collapse to the synced copy, which carries the
     * fresher metadata. Nothing local is lost to a sync.
     */
    fun mergeCollection(
        local: List<CatalogItem>,
        synced: List<CatalogItem>,
    ): List<CatalogItem> {
        val syncedKeys = synced.map { it.key }.toSet()
        val localOnly = local.filterNot { it.key in syncedKeys }
        val seen = mutableSetOf<String>()
        val dedupedSynced = synced.filter { seen.add(it.key) }
        return localOnly + dedupedSynced
    }

    /** Hearts shown in collection: local hearts union synced hearts. */
    fun mergedHearts(
        local: Map<String, HeartState>,
        syncedLovedIds: Set<String>,
    ): Map<String, HeartState> {
        val merged = local.toMutableMap()
        syncedLovedIds.forEach { id ->
            if (merged[id] == null) merged[id] = HeartState.Love
        }
        return merged
    }

    /**
     * Honest stale label for the synced library. Signed out says
     * so; never synced says so; otherwise the age of the snapshot.
     */
    fun staleLabel(
        signedIn: Boolean,
        lastSyncMs: Long,
        nowMs: Long,
        syncing: Boolean,
        failed: Boolean,
    ): String = when {
        !signedIn -> "signed out — showing what is on this device"
        syncing -> "syncing your library…"
        failed && lastSyncMs == 0L -> "library sync failed — tap retry"
        failed -> "sync failed — showing library from ${age(lastSyncMs, nowMs)} · tap retry"
        lastSyncMs == 0L -> "signed in — library not synced yet"
        else -> "library synced ${age(lastSyncMs, nowMs)}"
    }

    private fun age(thenMs: Long, nowMs: Long): String {
        val minutes = ((nowMs - thenMs) / 60_000L).coerceAtLeast(0L)
        return when {
            minutes < 1L -> "just now"
            minutes < 60L -> "${minutes}m ago"
            minutes < 60L * 24L -> "${minutes / 60L}h ago"
            else -> "${minutes / (60L * 24L)}d ago"
        }
    }

    private val PlayCountText = Regex(
        """^[\d][\d.,]*\s*[kmb]?\s+(plays|views|monthly audience|subscribers|listeners)$""",
        RegexOption.IGNORE_CASE,
    )
    private val TypeLabelText = Regex(
        """^(song|video|album|artist|playlist|episode|podcast|single|ep)$""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * True when a metadata fragment is a play count or a type label,
     * never an artist. InnerTubeX v0.14.0 falls back to the first
     * unlinked metadata text as the artist, so a row whose byline
     * carries only a count arrives with an artist like 600k plays;
     * the mini-player then showed the count instead of the artist.
     */
    fun isNotAnArtist(text: String): Boolean {
        val trimmed = text.trim()
        return trimmed.isEmpty() ||
            PlayCountText.matches(trimmed) ||
            TypeLabelText.matches(trimmed)
    }

    /** First real artist name from candidates, or empty. */
    fun pickArtist(candidates: List<String>): String =
        candidates.firstOrNull { !isNotAnArtist(it) }?.trim().orEmpty()

    /**
     * Accent default for Build 5: signature for new installs, an
     * existing stored choice respected exactly as stored.
     */
    fun accentModeDefault(stored: String?): String =
        if (stored == "adaptive" || stored == "signature") stored else "signature"

    /**
     * Song-tap rule: tapping a song pops the mini-player, never the
     * full now-playing card. The pinned quickplay tile and the
     * quickplay now-playing tile are the exception and open full.
     */
    fun opensFullNowPlaying(fromPinnedTile: Boolean): Boolean = fromPinnedTile

    /** Mini-player sits lower now the nav bar is hidden. */
    fun miniPlayerBottomPaddingDp(immersive: Boolean): Int =
        if (immersive) 10 else 18
}

// --- Timed lyrics ----------------------------------------------------

data class TimedLine(val text: String, val startMs: Long, val endMs: Long)

enum class LyricsSource { YouTubeMusicTimed, LrclibSynced, YouTubeMusicPlain, None }

data class LyricsResult(
    val source: LyricsSource,
    val timed: List<TimedLine> = emptyList(),
    val plain: List<String> = emptyList(),
) {
    val isTimed: Boolean get() = timed.isNotEmpty()
    val lines: List<String>
        get() = if (isTimed) timed.map { it.text } else plain

    fun sourceLabel(): String = when (source) {
        LyricsSource.YouTubeMusicTimed -> "timed lyrics · youtube music"
        LyricsSource.LrclibSynced -> "timed lyrics · lrclib"
        LyricsSource.YouTubeMusicPlain -> "plain lyrics · youtube music — not timed"
        LyricsSource.None -> "no lyrics for this one"
    }
}

object LyricsLogic {
    /**
     * Index of the lit line at [positionMs]: the last line whose
     * start has passed. Before the first line nothing is lit (-1).
     * [offsetMs] shifts timestamps; Build 5 applies no offset
     * because both sources stamp from the track start, and the
     * parameter exists so a future calibration is one value.
     */
    fun litIndex(lines: List<TimedLine>, positionMs: Long, offsetMs: Long = 0L): Int {
        val at = positionMs - offsetMs
        var lit = -1
        for ((index, line) in lines.withIndex()) {
            if (line.startMs <= at) lit = index else break
        }
        return lit
    }

    private val LrcStamp = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

    /** Parse LRC synced lyrics into timed lines, sorted by start. */
    fun parseLrc(lrc: String): List<TimedLine> {
        val raw = mutableListOf<Pair<Long, String>>()
        lrc.lines().forEach { line ->
            val stamps = LrcStamp.findAll(line).toList()
            if (stamps.isEmpty()) return@forEach
            val text = line.substring(stamps.last().range.last + 1).trim()
            stamps.forEach { stamp ->
                val minutes = stamp.groupValues[1].toLong()
                val seconds = stamp.groupValues[2].toLong()
                val fraction = stamp.groupValues[3]
                val millis = when (fraction.length) {
                    0 -> 0L
                    1 -> fraction.toLong() * 100
                    2 -> fraction.toLong() * 10
                    else -> fraction.take(3).toLong()
                }
                raw.add((minutes * 60 + seconds) * 1000 + millis to text)
            }
        }
        val sorted = raw.sortedBy { it.first }
        return sorted.mapIndexed { index, (start, text) ->
            val end = sorted.getOrNull(index + 1)?.first ?: (start + 4_000L)
            TimedLine(text.ifBlank { "♪" }, start, end)
        }
    }

    /**
     * LRCLIB match guard: the returned record must be the same
     * recording — duration within two seconds when both are known,
     * and the artist must overlap. A wrong-recording match is
     * worse than plain lyrics.
     */
    fun lrclibAcceptable(
        wantedArtist: String,
        wantedDurationSeconds: Int,
        recordArtist: String,
        recordDurationSeconds: Int,
    ): Boolean {
        if (wantedDurationSeconds > 0 && recordDurationSeconds > 0 &&
            kotlin.math.abs(wantedDurationSeconds - recordDurationSeconds) > 2
        ) {
            return false
        }
        val wanted = wantedArtist.lowercase().trim()
        val record = recordArtist.lowercase().trim()
        if (wanted.isEmpty() || record.isEmpty()) return true
        return record.contains(wanted) || wanted.contains(record) ||
            wanted.split(Regex("""[^a-z0-9]+""")).any {
                it.length > 2 && record.contains(it)
            }
    }
}
