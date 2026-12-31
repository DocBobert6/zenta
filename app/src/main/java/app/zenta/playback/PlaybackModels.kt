package app.zenta.playback

// Playback value types and the pure recovery policy. No Android, no
// network and no InnerTubeX types cross this boundary, so the policy
// is unit-testable and the UI never sees a signed URL or a header.

/** A resolved, playable stream. The URL and headers stay inside the
 * playback package: diagnostics and logs only ever name the client
 * profile and the failure class. */
data class ResolvedStream(
    val videoId: String,
    val url: String,
    val headers: Map<String, String>,
    val mimeType: String?,
    val itag: Int,
    val clientName: String,
    val profileId: String,
    val expiresAtMs: Long?,
    val contentLengthBytes: Long?,
    val requireBoundedRange: Boolean,
    val rangeChunkSizeBytes: Long,
    val durationSeconds: Long?,
) {
    val isHls: Boolean
        get() = mimeType?.contains("mpegurl", ignoreCase = true) == true ||
            url.contains(".m3u8")

    val cacheKey: String get() = "$videoId|$itag"

    fun isExpired(nowMs: Long): Boolean =
        expiresAtMs != null && nowMs >= expiresAtMs - EXPIRY_MARGIN_MS

    override fun toString(): String =
        "ResolvedStream(profile=$profileId, itag=$itag, hls=$isHls)"

    private companion object {
        const val EXPIRY_MARGIN_MS = 60_000L
    }
}

/** Failure classes the recovery policy reasons about. */
enum class FailureClass {
    /** Stream URL rejected or expired (HTTP 403/410 and friends). */
    StreamRejected,

    /** No usable stream could be resolved at all. */
    NoStream,

    /** Network unreachable, timed out, or reset mid-stream. */
    Network,

    /** Cached bytes are corrupt or unreadable. */
    CorruptCache,

    /** Anything else the player reported. */
    Player,
}

enum class RecoveryAction { RenewStream, RetrySameStream, AutoSkip, Terminal }

/**
 * Bounded playback recovery, after the Metrolist discipline: a fixed
 * renewal budget per track, client profiles excluded after rejection,
 * network retries with backoff, auto-skip capped so a dead connection
 * cannot run through the whole queue, and a terminal state that keeps
 * a manual retry. Pure logic; the engine owns the side effects.
 */
object RecoveryPolicy {
    const val MAX_RENEWALS_PER_TRACK = 3
    const val MAX_NETWORK_RETRIES = 3
    const val MAX_CONSECUTIVE_AUTO_SKIPS = 2

    fun decide(
        failure: FailureClass,
        renewalsUsed: Int,
        networkRetriesUsed: Int,
        consecutiveAutoSkips: Int,
        hasNextTrack: Boolean,
    ): RecoveryAction = when (failure) {
        FailureClass.Network ->
            if (networkRetriesUsed < MAX_NETWORK_RETRIES) {
                RecoveryAction.RetrySameStream
            } else {
                skipOrTerminal(consecutiveAutoSkips, hasNextTrack)
            }
        FailureClass.StreamRejected,
        FailureClass.NoStream,
        FailureClass.CorruptCache,
        FailureClass.Player,
        ->
            if (renewalsUsed < MAX_RENEWALS_PER_TRACK) {
                RecoveryAction.RenewStream
            } else {
                skipOrTerminal(consecutiveAutoSkips, hasNextTrack)
            }
    }

    private fun skipOrTerminal(
        consecutiveAutoSkips: Int,
        hasNextTrack: Boolean,
    ): RecoveryAction =
        if (hasNextTrack && consecutiveAutoSkips < MAX_CONSECUTIVE_AUTO_SKIPS) {
            RecoveryAction.AutoSkip
        } else {
            RecoveryAction.Terminal
        }

    /** Backoff before attempt [attempt] (1-based): 1s, 3s, 8s, capped. */
    fun backoffMs(attempt: Int): Long = when {
        attempt <= 1 -> 1_000L
        attempt == 2 -> 3_000L
        else -> 8_000L
    }

    fun describe(failure: FailureClass): String = when (failure) {
        FailureClass.StreamRejected -> "stream rejected by the server"
        FailureClass.NoStream -> "no playable stream found"
        FailureClass.Network -> "network interrupted"
        FailureClass.CorruptCache -> "cached audio was corrupt"
        FailureClass.Player -> "player error"
    }
}

/** What the diagnostics screen may show: versions, client profile and
 * failure class only. Never tokens, cookies or signed URLs. */
data class DiagnosticsState(
    val engineVersion: String = "InnerTubeX v0.14.0 · Media3 1.11.2",
    val clientProfile: String = "—",
    val lastFailure: String = "none yet",
    val recoveryAttempts: Int = 0,
    val cacheBytes: Long = 0L,
    val cacheBoundBytes: Long = PlaybackCache.BOUND_BYTES,
)

object PlaybackCache {
    /** Size bound for the playback cache (whole songs, LRU-evicted). */
    const val BOUND_BYTES: Long = 256L * 1024L * 1024L

    /** Next-track pre-cache fetches at most this many leading bytes. */
    const val PRE_CACHE_BYTES: Long = 3L * 1024L * 1024L
}

/** Upscale a YouTube thumbnail URL to a size worth showing full-bleed. */
fun upscaleThumbnail(url: String?): String? {
    if (url.isNullOrBlank()) return null
    val sized = Regex("""=w\d+-h\d+""").replace(url, "=w1080-h1080")
    if (sized != url) return sized
    val square = Regex("""=s\d+""").replace(url, "=s1080")
    return square
}
