package app.zenta.playback

import app.zenta.CatalogItem
import app.zenta.ItemKind
import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.InnerTubeHttpException
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.StreamResolveException
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.models.YouTubeClient
import com.metrolist.innertubex.pages.AlbumItem
import com.metrolist.innertubex.pages.ArtistItem
import com.metrolist.innertubex.pages.BrowseLink
import com.metrolist.innertubex.pages.PageContinuation
import com.metrolist.innertubex.pages.PlaylistItem
import com.metrolist.innertubex.pages.Section
import com.metrolist.innertubex.pages.SongItem
import com.metrolist.innertubex.pages.YTItem
import com.metrolist.innertubex.pages.albumPage
import com.metrolist.innertubex.pages.artistPage
import com.metrolist.innertubex.pages.browsePage
import com.metrolist.innertubex.pages.charts
import com.metrolist.innertubex.pages.home
import com.metrolist.innertubex.pages.lyricsForVideo
import com.metrolist.innertubex.pages.moodsAndGenres
import com.metrolist.innertubex.pages.moreItems
import com.metrolist.innertubex.pages.moreSearchResults
import com.metrolist.innertubex.pages.playlistPage
import com.metrolist.innertubex.pages.searchPage
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.statement.bodyAsText
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** How a catalogue request failed, safe to show. HTTP and transport
 * failures stay distinct, and rate limiting is named as itself. */
enum class CatalogError { RateLimited, Http, Transport }

class CatalogFailure(
    val error: CatalogError,
    val httpCode: Int? = null,
) : Exception(
    when (error) {
        CatalogError.RateLimited -> "rate limited"
        CatalogError.Http -> "http ${httpCode ?: ""}".trim()
        CatalogError.Transport -> "transport"
    },
)

/** An opaque next-page cursor. The token never reaches the UI text. */
data class PageCursor(val token: String, val visitorData: String? = null)

data class CatalogSection(
    val title: String?,
    val items: List<CatalogItem>,
    val continuation: PageCursor? = null,
)

data class SearchOutcome(
    val items: List<CatalogItem>,
    val continuation: PageCursor?,
)

data class ArtistOutcome(
    val item: CatalogItem,
    val description: String?,
    val subscriberText: String?,
    val sections: List<CatalogSection>,
)

data class AlbumOutcome(
    val item: CatalogItem,
    val type: String?,
    val description: String?,
    val songs: List<CatalogItem>,
    val sections: List<CatalogSection>,
    val songsContinuation: PageCursor?,
)

data class PlaylistOutcome(
    val item: CatalogItem,
    val description: String?,
    val countText: String?,
    val songs: List<CatalogItem>,
    val sections: List<CatalogSection>,
    val continuation: PageCursor?,
)

/**
 * The only place InnerTubeX is touched. Anonymous visitor session: no
 * sign-in, no cookie, no account state anywhere in this build.
 *
 * Catalogue surfaces are the pinned v0.14.0 page APIs as shipped:
 * searchPage, home, charts, moodsAndGenres, artistPage, albumPage,
 * playlistPage and their continuations, all anonymous. Search
 * suggestions have no parsed API in v0.14.0, so the raw
 * getSearchSuggestions response is parsed tolerantly here.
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

    // --- Catalogue ---------------------------------------------------

    private suspend fun <T> catalog(block: suspend () -> T): T = try {
        block()
    } catch (error: InnerTubeHttpException) {
        val code = error.status.value
        throw CatalogFailure(
            if (code == 429 || code == 403) {
                CatalogError.RateLimited
            } else {
                CatalogError.Http
            },
            code,
        )
    } catch (error: IOException) {
        throw CatalogFailure(CatalogError.Transport)
    } catch (error: Exception) {
        if (error is kotlinx.coroutines.CancellationException) throw error
        if (error is CatalogFailure) throw error
        throw CatalogFailure(CatalogError.Transport)
    }

    /** Grouped search: one unfiltered request, grouped by kind. */
    suspend fun search(query: String): SearchOutcome = catalog {
        val page = innerTube.searchPage(query)
        SearchOutcome(
            items = page.items.mapNotNull { it.toCatalogItem() },
            continuation = page.continuation?.toCursor(),
        )
    }

    suspend fun moreSearch(cursor: PageCursor): SearchOutcome = catalog {
        val page = innerTube.moreSearchResults(cursor.toContinuation())
        SearchOutcome(
            items = page.items.mapNotNull { it.toCatalogItem() },
            continuation = page.continuation?.toCursor(),
        )
    }

    /** Search suggestions, parsed from the raw v0.14.0 response. */
    suspend fun suggestions(query: String): List<String> = catalog {
        val response = innerTube.getSearchSuggestions(
            YouTubeClient.WEB_REMIX,
            query,
            setLogin = false,
        )
        parseSuggestions(response.bodyAsText())
    }

    suspend fun homeSections(): List<CatalogSection> = catalog {
        innerTube.home().sections.map { it.toCatalogSection() }
    }

    suspend fun chartsSections(): List<CatalogSection> = catalog {
        innerTube.charts().sections.map { it.toCatalogSection() }
    }

    suspend fun moodSections(): List<CatalogSection> = catalog {
        innerTube.moodsAndGenres().sections.map { it.toCatalogSection() }
    }

    /** Open a mood, genre or chip link as a browse page. */
    suspend fun browseLink(item: CatalogItem): List<CatalogSection> = catalog {
        innerTube.browsePage(item.id, item.params).sections
            .map { it.toCatalogSection() }
    }

    suspend fun artist(browseId: String): ArtistOutcome? = catalog {
        innerTube.artistPage(browseId)?.let { page ->
            ArtistOutcome(
                item = page.artist.toCatalogItem()
                    ?: CatalogItem(ItemKind.Artist, browseId, ""),
                description = page.description,
                subscriberText = page.subscriberCountText,
                sections = page.sections.map { it.toCatalogSection() },
            )
        }
    }

    suspend fun album(browseId: String): AlbumOutcome? = catalog {
        innerTube.albumPage(browseId)?.let { page ->
            AlbumOutcome(
                item = page.album.toCatalogItem()
                    ?: CatalogItem(ItemKind.Album, browseId, ""),
                type = page.type,
                description = page.description,
                songs = page.songs.mapNotNull { it.toCatalogItem() },
                sections = page.sections.map { it.toCatalogSection() },
                songsContinuation = page.songsContinuation?.toCursor(),
            )
        }
    }

    suspend fun playlist(playlistId: String): PlaylistOutcome? = catalog {
        innerTube.playlistPage(playlistId)?.let { page ->
            PlaylistOutcome(
                item = page.playlist.toCatalogItem()
                    ?: CatalogItem(ItemKind.Playlist, playlistId, ""),
                description = page.description,
                countText = page.countText,
                songs = page.items.items.mapNotNull { it.toCatalogItem() }
                    .filter { it.kind == ItemKind.Song },
                sections = page.sections.map { it.toCatalogSection() },
                continuation = page.items.continuation?.toCursor(),
            )
        }
    }

    suspend fun moreItems(cursor: PageCursor): SearchOutcome = catalog {
        val page = innerTube.moreItems(cursor.toContinuation())
        SearchOutcome(
            items = page.items.mapNotNull { it.toCatalogItem() },
            continuation = page.continuation?.toCursor(),
        )
    }

    private fun PageContinuation.toCursor(): PageCursor =
        PageCursor(token, visitorData)

    private fun PageCursor.toContinuation(): PageContinuation =
        PageContinuation(token, visitorData)

    private fun Section.toCatalogSection(): CatalogSection = CatalogSection(
        title = title?.lowercase(),
        items = items.mapNotNull { it.toCatalogItem() },
        continuation = continuation?.toCursor(),
    )

    private fun YTItem.toCatalogItem(): CatalogItem? = when (this) {
        is SongItem -> CatalogItem(
            kind = ItemKind.Song,
            id = id,
            title = title.lowercase(),
            subtitle = listOfNotNull(
                artists.firstOrNull()?.name?.lowercase(),
                album?.name?.lowercase(),
            ).joinToString(" · "),
            thumbnailUrl = upscaleThumbnail(thumbnail),
            durationSeconds = durationSeconds,
            artistId = artists.firstOrNull()?.id,
            albumId = album?.id,
            albumTitle = album?.name?.lowercase() ?: "",
            artistName = artists.firstOrNull()?.name?.lowercase() ?: "",
        )
        is ArtistItem -> CatalogItem(
            kind = ItemKind.Artist,
            id = id,
            title = title.lowercase(),
            subtitle = subtitle?.lowercase() ?: "artist",
            thumbnailUrl = upscaleThumbnail(thumbnail),
            artistName = title.lowercase(),
        )
        is AlbumItem -> CatalogItem(
            kind = ItemKind.Album,
            id = id,
            title = title.lowercase(),
            subtitle = listOfNotNull(
                artists.firstOrNull()?.name?.lowercase(),
                year?.toString(),
            ).joinToString(" · ").ifBlank { "album" },
            thumbnailUrl = upscaleThumbnail(thumbnail),
            artistId = artists.firstOrNull()?.id,
            albumId = id,
            albumTitle = title.lowercase(),
            artistName = artists.firstOrNull()?.name?.lowercase() ?: "",
            year = year?.toString() ?: "",
        )
        is PlaylistItem -> CatalogItem(
            kind = ItemKind.Playlist,
            id = playlistId,
            title = title.lowercase(),
            subtitle = (author?.name ?: subtitle)?.lowercase() ?: "playlist",
            thumbnailUrl = upscaleThumbnail(thumbnail),
            artistName = author?.name?.lowercase() ?: "",
        )
        is BrowseLink -> CatalogItem(
            kind = ItemKind.Browse,
            id = id,
            title = title.lowercase(),
            subtitle = "",
            thumbnailUrl = upscaleThumbnail(thumbnail),
            params = params,
        )
        else -> null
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

/**
 * Tolerant suggestion parsing: collect the text of every
 * searchSuggestionRenderer in the response, wherever it sits.
 * Rich suggestion rows are ignored; plain text suggestions are
 * what the search field needs.
 */
internal fun parseSuggestions(body: String): List<String> {
    val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
    val out = mutableListOf<String>()
    fun walk(element: Any?) {
        when (element) {
            is JSONObject -> {
                val renderer = element.optJSONObject("searchSuggestionRenderer")
                if (renderer != null) {
                    val runs = renderer.optJSONObject("suggestion")
                        ?.optJSONArray("runs")
                    if (runs != null) {
                        val text = buildString {
                            for (i in 0 until runs.length()) {
                                append(runs.optJSONObject(i)?.optString("text") ?: "")
                            }
                        }.trim()
                        if (text.isNotEmpty() && text !in out) out.add(text)
                    }
                }
                val keys = element.keys()
                while (keys.hasNext()) walk(element.opt(keys.next()))
            }
            is JSONArray -> {
                for (i in 0 until element.length()) walk(element.opt(i))
            }
        }
    }
    walk(root)
    return out.take(8)
}
