package app.zenta.playback

import app.zenta.Track
import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.StreamResolveException
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.pages.SearchFilter
import com.metrolist.innertubex.pages.SongItem
import com.metrolist.innertubex.pages.lyricsForVideo
import com.metrolist.innertubex.pages.searchPage
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * The only place InnerTubeX is touched. Anonymous visitor session: no
 * sign-in, no cookie, no account state anywhere in this build.
 *
 * Stream extraction is the library's own stack (client selection,
 * signature and n transforms, direct/HLS transport). SABR is declined
 * in the hints because this build has no SABR data source; the
 * extractor then only returns direct or HLS streams ExoPlayer can
 * play. The pinned v0.14.0 has no Android PO-token provider (that
 * arrived on main after the tag), so extraction relies on the client
 * profiles that need no token, with profile exclusion on rejection.
 */
class MusicRepository(sharedOkHttp: OkHttpClient) {

    private val httpClient: HttpClient = HttpClient(OkHttp) {
        engine { preconfigured = sharedOkHttp }
    }
    private val innerTube = InnerTube(httpClient = httpClient)
    private val configStore = RemotePlayerConfigStore(
        httpClient = httpClient,
        repository = PlayerConfigRepository.disabled(),
    )
    private val cipher = YouTubeCipherService(httpClient, configStore)
    private val extractor = InnerTubeExtractor(
        configParser = YtConfigParserImpl(
            httpClient = httpClient,
            innerTube = innerTube,
            remotePlayerConfigStore = configStore,
            cipherService = cipher,
        ),
        cipherService = cipher,
        innerTube = innerTube,
    )

    /**
     * Resolve a seed track to a real song by anonymous search. Prefers
     * a result whose artist matches the seed; falls back to the top
     * song result. Returns the seed unchanged when search finds
     * nothing, so the UI stays honest about what is not real yet.
     */
    suspend fun resolveSeed(seed: Track): Track {
        val query = "${seed.artist} ${seed.title}"
        val page = innerTube.searchPage(query, SearchFilter.SONGS)
        val songs = page.items.filterIsInstance<SongItem>()
        if (songs.isEmpty()) return seed
        val match = songs.firstOrNull { song ->
            song.artists.any { artist ->
                artist.name.equals(seed.artist, ignoreCase = true) ||
                    artist.name.contains(seed.artist, ignoreCase = true) ||
                    seed.artist.contains(artist.name, ignoreCase = true)
            }
        } ?: songs.first()
        return seed.copy(
            title = match.title.lowercase(),
            artist = match.artists.firstOrNull()?.name?.lowercase() ?: seed.artist,
            album = match.album?.name?.lowercase() ?: seed.album,
            durationSeconds = match.durationSeconds ?: seed.durationSeconds,
            videoId = match.id,
            thumbnailUrl = upscaleThumbnail(match.thumbnail),
        )
    }

    /**
     * Extract a playable stream, excluding client profiles that have
     * already been rejected for this track. Throws [StreamFailure]
     * with a failure class only; library messages and URLs never
     * propagate to the UI or logs.
     */
    suspend fun extractStream(
        videoId: String,
        excludedProfiles: Set<String>,
    ): ResolvedStream {
        val hints = ContentHints(wantVideo = false).withStreamCapabilities(
            allowHls = true,
            allowSabr = false,
            allowBoundedRange = true,
        )
        val stream = try {
            extractor.extract(
                videoId = videoId,
                hints = hints,
                excludedClients = excludedProfiles,
                audioQuality = AudioQuality.HIGH,
            )
        } catch (error: StreamResolveException) {
            throw StreamFailure(
                when (error.reason) {
                    StreamResolveException.Reason.NETWORK -> FailureClass.Network
                    else -> FailureClass.NoStream
                },
            )
        } catch (error: Exception) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            throw StreamFailure(FailureClass.Network)
        } ?: throw StreamFailure(FailureClass.NoStream)
        if (stream.sabrBootstrap != null || stream.audioUrl.isBlank()) {
            throw StreamFailure(FailureClass.NoStream)
        }
        return ResolvedStream(
            videoId = videoId,
            url = stream.audioUrl,
            headers = stream.headers,
            mimeType = stream.mimeType,
            itag = stream.itag,
            clientName = stream.clientName,
            profileId = stream.profileId,
            expiresAtMs = stream.expiresAt?.toEpochMilliseconds(),
            contentLengthBytes = stream.contentLengthBytes,
            requireBoundedRange = stream.requireBoundedRange || stream.useRangeChunks,
            rangeChunkSizeBytes = stream.rangeChunkSizeBytes,
            durationSeconds = stream.mediaMetadata?.durationSeconds,
        )
    }

    /** Plain lyrics for a song, or null when YouTube Music has none. */
    suspend fun lyrics(videoId: String): List<String>? = try {
        innerTube.lyricsForVideo(videoId)?.text
            ?.lines()
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.takeIf { it.isNotEmpty() }
    } catch (error: Exception) {
        if (error is kotlinx.coroutines.CancellationException) throw error
        null
    }

    companion object {
        /** One OkHttp client shared by InnerTubeX, ExoPlayer and Coil. */
        fun sharedOkHttp(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}

/** A stream failure reduced to its class, safe to show and log. */
class StreamFailure(val failure: FailureClass) :
    Exception(RecoveryPolicy.describe(failure))
