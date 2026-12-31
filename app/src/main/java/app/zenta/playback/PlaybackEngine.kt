package app.zenta.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheException
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.database.StandaloneDatabaseProvider
import app.zenta.FakeData
import app.zenta.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException

data class EngineState(
    val queue: List<Track> = FakeData.tracks,
    val currentIndex: Int = 0,
    val isPlaying: Boolean = false,
    val buffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val resolving: Boolean = false,
    val error: String? = null,
    val diagnostics: DiagnosticsState = DiagnosticsState(),
) {
    val currentTrack: Track get() = queue[currentIndex.coerceIn(0, queue.lastIndex)]
}

/**
 * Single-process playback engine: owns the queue, the resolved-stream
 * store, bounded recovery and next-track pre-cache. The service owns
 * the ExoPlayer and session; the UI observes [state] and sends
 * transport through a MediaController. Signed URLs and headers never
 * leave this package.
 */
object PlaybackEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow(EngineState())
    val state: StateFlow<EngineState> = _state.asStateFlow()

    lateinit var okHttp: OkHttpClient
        private set
    private lateinit var repository: MusicRepository
    private lateinit var cache: SimpleCache
    private var appContext: Context? = null
    private var player: Player? = null

    private val streams = mutableMapOf<String, ResolvedStream>()
    private val excludedProfiles = mutableMapOf<String, MutableSet<String>>()
    private val renewalsUsed = mutableMapOf<String, Int>()
    private var networkRetriesUsed = 0
    private var consecutiveAutoSkips = 0
    private var recoveryJob: Job? = null
    private var preCacheJob: Job? = null
    private var seedsJob: Job? = null
    private var lyricsCache = mutableMapOf<String, List<String>>()

    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        okHttp = MusicRepository.sharedOkHttp()
        repository = MusicRepository(okHttp)
        // Playback cache: whole songs, size-bounded, LRU-evicted.
        // Media3 publishes only spans it read successfully and locks
        // spans a reader is using (leases), so clearing or evicting
        // cannot delete bytes under the player. Temp files live in
        // their own directory, separate from visible cache entries.
        val cacheDir = File(context.cacheDir, "playback-cache")
        val tempDir = File(context.cacheDir, "playback-temp")
        tempDir.mkdirs()
        cache = SimpleCache(
            cacheDir,
            LeastRecentlyUsedCacheEvictor(PlaybackCache.BOUND_BYTES),
            StandaloneDatabaseProvider(context),
        )
        restoreResolvedSeeds()
        startPositionTicker()
        refreshCacheSize()
    }

    fun attachPlayer(newPlayer: Player) {
        player = newPlayer
        newPlayer.addListener(playerListener)
    }

    fun detachPlayer(oldPlayer: Player) {
        oldPlayer.removeListener(playerListener)
        if (player === oldPlayer) player = null
    }

    fun cache(): SimpleCache = cache

    fun streamFor(videoId: String): ResolvedStream? = streams[videoId]

    // --- Seed resolution -------------------------------------------------

    /** Resolve every seed track to a real song, in the background. */
    fun ensureSeedsResolved() {
        // Unit tests set this so CI never makes live YouTube calls.
        if (System.getProperty("zenta.disableNetwork") == "true") return
        if (seedsJob?.isActive == true) return
        if (_state.value.queue.all { it.isReal }) return
        seedsJob = scope.launch {
            _state.update { it.copy(resolving = true) }
            val resolved = _state.value.queue.map { track ->
                if (track.isReal) {
                    track
                } else {
                    try {
                        withContext(Dispatchers.IO) { repository.resolveSeed(track) }
                    } catch (error: Exception) {
                        if (error is kotlinx.coroutines.CancellationException) throw error
                        track
                    }
                }
            }
            _state.update { it.copy(queue = resolved, resolving = false) }
            persistResolvedSeeds(resolved)
        }
    }

    private fun restoreResolvedSeeds() {
        val prefs = appContext?.getSharedPreferences("zenta-seeds", Context.MODE_PRIVATE)
            ?: return
        val restored = FakeData.tracks.mapIndexed { index, seed ->
            val videoId = prefs.getString("seed-$index-videoId", null) ?: return@mapIndexed seed
            seed.copy(
                title = prefs.getString("seed-$index-title", seed.title) ?: seed.title,
                artist = prefs.getString("seed-$index-artist", seed.artist) ?: seed.artist,
                album = prefs.getString("seed-$index-album", seed.album) ?: seed.album,
                durationSeconds = prefs.getInt("seed-$index-duration", seed.durationSeconds),
                videoId = videoId,
                thumbnailUrl = prefs.getString("seed-$index-thumb", null),
            )
        }
        _state.update { it.copy(queue = restored) }
    }

    private fun persistResolvedSeeds(tracks: List<Track>) {
        val prefs = appContext?.getSharedPreferences("zenta-seeds", Context.MODE_PRIVATE)
            ?: return
        val editor = prefs.edit()
        tracks.forEachIndexed { index, track ->
            val videoId = track.videoId ?: return@forEachIndexed
            editor.putString("seed-$index-videoId", videoId)
            editor.putString("seed-$index-title", track.title)
            editor.putString("seed-$index-artist", track.artist)
            editor.putString("seed-$index-album", track.album)
            editor.putInt("seed-$index-duration", track.durationSeconds)
            editor.putString("seed-$index-thumb", track.thumbnailUrl)
        }
        editor.apply()
    }

    // --- Queue and transport ---------------------------------------------

    /** Play the queue from [index], resolving the track first if needed. */
    fun playQueue(index: Int) {
        recoveryJob?.cancel()
        consecutiveAutoSkips = 0
        networkRetriesUsed = 0
        scope.launch {
            _state.update { it.copy(currentIndex = index, error = null, buffering = true) }
            val track = ensureTrackReal(index) ?: run {
                _state.update {
                    it.copy(
                        buffering = false,
                        error = "could not find that song — check the connection and retry",
                    )
                }
                return@launch
            }
            renewalsUsed.remove(track.videoId)
            excludedProfiles.remove(track.videoId)
            val stream = try {
                resolveStream(track.videoId!!)
            } catch (failure: StreamFailure) {
                onTerminalFailure(failure.failure)
                return@launch
            }
            val activePlayer = player ?: return@launch
            val items = _state.value.queue.map { item -> mediaItemFor(item) }
            activePlayer.setMediaItems(items, index, 0L)
            activePlayer.prepare()
            activePlayer.play()
            noteStream(stream)
            preCacheNext()
        }
    }

    fun retryCurrent() {
        val index = _state.value.currentIndex
        val videoId = _state.value.currentTrack.videoId
        if (videoId != null) {
            renewalsUsed.remove(videoId)
            excludedProfiles.remove(videoId)
            streams.remove(videoId)
        }
        playQueue(index)
    }

    private suspend fun ensureTrackReal(index: Int): Track? {
        val track = _state.value.queue[index]
        if (track.isReal) return track
        val resolved = try {
            withContext(Dispatchers.IO) { repository.resolveSeed(track) }
        } catch (error: Exception) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            track
        }
        if (!resolved.isReal) return null
        _state.update { state ->
            state.copy(queue = state.queue.mapIndexed { i, t -> if (i == index) resolved else t })
        }
        persistResolvedSeeds(_state.value.queue)
        return resolved
    }

    private suspend fun resolveStream(videoId: String): ResolvedStream {
        val cached = streams[videoId]
        if (cached != null && !cached.isExpired(System.currentTimeMillis())) return cached
        val stream = withContext(Dispatchers.IO) {
            repository.extractStream(videoId, excludedProfiles[videoId] ?: emptySet())
        }
        streams[videoId] = stream
        return stream
    }

    /** Blocking resolve for the data-source resolver (loader thread). */
    fun resolveStreamBlocking(videoId: String): ResolvedStream {
        val cached = streams[videoId]
        if (cached != null && !cached.isExpired(System.currentTimeMillis())) return cached
        val stream = runBlocking(Dispatchers.IO) {
            repository.extractStream(videoId, excludedProfiles[videoId] ?: emptySet())
        }
        streams[videoId] = stream
        scope.launch { noteStream(stream) }
        return stream
    }

    fun mediaItemFor(track: Track): MediaItem {
        val videoId = track.videoId ?: "seed-${track.title.hashCode()}"
        val stream = track.videoId?.let { streams[it] }
        val builder = MediaItem.Builder()
            .setMediaId(videoId)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .setArtworkUri(track.thumbnailUrl?.let { Uri.parse(it) })
                    .build(),
            )
        if (stream != null && !stream.isExpired(System.currentTimeMillis())) {
            builder.setUri(stream.url)
                .setMimeType(stream.mimeType)
                .setCustomCacheKey(stream.cacheKey)
        } else {
            // Placeholder: the data-source resolver rewrites this to a
            // freshly extracted stream when the item is reached.
            builder.setUri("https://zenta.invalid/track/$videoId")
                .setCustomCacheKey(videoId)
        }
        return builder.build()
    }

    // --- Lyrics ------------------------------------------------------------

    suspend fun lyricsFor(track: Track): List<String>? {
        val videoId = track.videoId ?: return null
        lyricsCache[videoId]?.let { return it }
        val lines = withContext(Dispatchers.IO) { repository.lyrics(videoId) }
        if (lines != null) lyricsCache[videoId] = lines
        return lines
    }

    // --- Recovery ----------------------------------------------------------

    private val playerListener = object : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
            handlePlayerError(error)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val activePlayer = player ?: return
            val index = activePlayer.currentMediaItemIndex
            if (index in _state.value.queue.indices) {
                _state.update { it.copy(currentIndex = index, error = null) }
            }
            mediaItem?.mediaId?.let { videoId -> streams[videoId]?.let { noteStream(it) } }
            preCacheNext()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _state.update {
                it.copy(buffering = playbackState == Player.STATE_BUFFERING)
            }
            if (playbackState == Player.STATE_READY) {
                consecutiveAutoSkips = 0
                networkRetriesUsed = 0
                refreshCacheSize()
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _state.update { it.copy(shuffle = shuffleModeEnabled) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _state.update { it.copy(repeatMode = repeatMode) }
        }
    }

    private fun classify(error: PlaybackException): FailureClass {
        var cause: Throwable? = error
        while (cause != null) {
            when (cause) {
                is HttpDataSource.InvalidResponseCodeException ->
                    return if (cause.responseCode in setOf(403, 404, 410)) {
                        FailureClass.StreamRejected
                    } else {
                        FailureClass.Network
                    }
                is CacheException -> return FailureClass.CorruptCache
                is StreamFailure -> return cause.failure
                is IOException -> return FailureClass.Network
            }
            cause = cause.cause
        }
        return FailureClass.Player
    }

    private fun handlePlayerError(error: PlaybackException) {
        val activePlayer = player ?: return
        val track = _state.value.currentTrack
        val videoId = track.videoId ?: return
        val failure = classify(error)
        val positionMs = activePlayer.currentPosition.coerceAtLeast(0L)
        val renewals = renewalsUsed[videoId] ?: 0
        val hasNext = _state.value.currentIndex < _state.value.queue.lastIndex ||
            activePlayer.repeatMode == Player.REPEAT_MODE_ALL
        val action = RecoveryPolicy.decide(
            failure = failure,
            renewalsUsed = renewals,
            networkRetriesUsed = networkRetriesUsed,
            consecutiveAutoSkips = consecutiveAutoSkips,
            hasNextTrack = hasNext,
        )
        _state.update {
            it.copy(
                diagnostics = it.diagnostics.copy(
                    lastFailure = RecoveryPolicy.describe(failure),
                    recoveryAttempts = it.diagnostics.recoveryAttempts + 1,
                ),
            )
        }
        recoveryJob?.cancel()
        recoveryJob = scope.launch {
            when (action) {
                RecoveryAction.RetrySameStream -> {
                    networkRetriesUsed++
                    delay(RecoveryPolicy.backoffMs(networkRetriesUsed))
                    activePlayer.prepare()
                    activePlayer.play()
                }
                RecoveryAction.RenewStream -> {
                    renewalsUsed[videoId] = renewals + 1
                    // Exclude the rejected client profile for this track
                    // and drop corrupt cache before re-extracting.
                    streams[videoId]?.let { rejected ->
                        excludedProfiles.getOrPut(videoId) { mutableSetOf() }
                            .add(rejected.profileId)
                        if (failure == FailureClass.CorruptCache) {
                            withContext(Dispatchers.IO) {
                                runCatching { cache.removeResource(rejected.cacheKey) }
                            }
                        }
                    }
                    streams.remove(videoId)
                    delay(RecoveryPolicy.backoffMs(renewals + 1))
                    val stream = try {
                        resolveStream(videoId)
                    } catch (streamFailure: StreamFailure) {
                        handleRenewalFailure(streamFailure.failure)
                        return@launch
                    }
                    val index = _state.value.currentIndex
                    activePlayer.replaceMediaItem(index, mediaItemFor(track))
                    activePlayer.seekTo(index, positionMs)
                    activePlayer.prepare()
                    activePlayer.play()
                    noteStream(stream)
                }
                RecoveryAction.AutoSkip -> {
                    consecutiveAutoSkips++
                    if (activePlayer.hasNextMediaItem()) {
                        activePlayer.seekToNextMediaItem()
                        activePlayer.prepare()
                        activePlayer.play()
                    } else {
                        onTerminalFailure(failure)
                    }
                }
                RecoveryAction.Terminal -> onTerminalFailure(failure)
            }
        }
    }

    private fun handleRenewalFailure(failure: FailureClass) {
        val activePlayer = player ?: return
        val hasNext = activePlayer.hasNextMediaItem()
        if (hasNext && consecutiveAutoSkips < RecoveryPolicy.MAX_CONSECUTIVE_AUTO_SKIPS) {
            consecutiveAutoSkips++
            activePlayer.seekToNextMediaItem()
            activePlayer.prepare()
            activePlayer.play()
        } else {
            onTerminalFailure(failure)
        }
    }

    private fun onTerminalFailure(failure: FailureClass) {
        player?.pause()
        _state.update {
            it.copy(
                buffering = false,
                isPlaying = false,
                error = "playback stopped: ${RecoveryPolicy.describe(failure)}. " +
                    "tap retry to try again.",
                diagnostics = it.diagnostics.copy(
                    lastFailure = RecoveryPolicy.describe(failure),
                ),
            )
        }
    }

    // --- Pre-cache -----------------------------------------------------------

    /**
     * Pre-resolve the next track and fetch its leading bytes into the
     * playback cache, bounded by [PlaybackCache.PRE_CACHE_BYTES], so
     * the transition starts instantly and survives a network drop.
     */
    private fun preCacheNext() {
        preCacheJob?.cancel()
        val activePlayer = player ?: return
        val nextIndex = activePlayer.nextMediaItemIndex
        if (nextIndex == C.INDEX_UNSET) return
        val nextTrack = _state.value.queue.getOrNull(nextIndex) ?: return
        val videoId = nextTrack.videoId ?: return
        preCacheJob = scope.launch(Dispatchers.IO) {
            val stream = try {
                resolveStream(videoId)
            } catch (failure: StreamFailure) {
                return@launch
            }
            withContext(Dispatchers.Main) {
                // Swap the placeholder for the resolved item so the
                // transition needs no extraction at all.
                if (player?.currentMediaItemIndex != nextIndex) {
                    player?.replaceMediaItem(nextIndex, mediaItemFor(nextTrack))
                }
                noteStream(stream)
            }
            if (stream.isHls) return@launch
            val dataSpec = DataSpec.Builder()
                .setUri(stream.url)
                .setKey(stream.cacheKey)
                .setPosition(0L)
                .setLength(
                    minOf(
                        PlaybackCache.PRE_CACHE_BYTES,
                        stream.contentLengthBytes ?: PlaybackCache.PRE_CACHE_BYTES,
                    ),
                )
                .setHttpRequestHeaders(stream.headers)
                .build()
            val cacheDataSource = CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(
                    androidx.media3.datasource.okhttp.OkHttpDataSource.Factory(okHttp),
                )
                .createDataSourceForDownloading()
            runCatching {
                CacheWriter(cacheDataSource, dataSpec, ByteArray(128 * 1024), null).cache()
            }
            refreshCacheSize()
        }
    }

    // --- Bookkeeping ---------------------------------------------------------

    private fun noteStream(stream: ResolvedStream) {
        _state.update {
            it.copy(diagnostics = it.diagnostics.copy(clientProfile = stream.profileId))
        }
    }

    private fun refreshCacheSize() {
        scope.launch(Dispatchers.IO) {
            val bytes = runCatching { cache.cacheSpace }.getOrDefault(0L)
            _state.update {
                it.copy(diagnostics = it.diagnostics.copy(cacheBytes = bytes))
            }
        }
    }

    private fun startPositionTicker() {
        scope.launch {
            while (true) {
                delay(500)
                val activePlayer = player ?: continue
                val position = activePlayer.currentPosition.coerceAtLeast(0L)
                val duration = activePlayer.duration
                    .takeIf { it != C.TIME_UNSET && it > 0 }
                    ?: (_state.value.currentTrack.durationSeconds * 1000L)
                if (position != _state.value.positionMs ||
                    duration != _state.value.durationMs
                ) {
                    _state.update { it.copy(positionMs = position, durationMs = duration) }
                }
            }
        }
    }
}
