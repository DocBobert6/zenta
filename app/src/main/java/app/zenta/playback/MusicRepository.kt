package app.zenta.playback

import app.zenta.CatalogItem
import app.zenta.ItemKind
import app.zenta.LibraryFetch
import app.zenta.LyricsLogic
import app.zenta.LyricsResult
import app.zenta.LyricsSource
import app.zenta.SyncFailure
import app.zenta.SyncLogic
import app.zenta.TimedLine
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
import com.metrolist.innertubex.pages.syncedLyricsForVideo
import com.metrolist.innertubex.pages.moodsAndGenres
import com.metrolist.innertubex.pages.moreItems
import com.metrolist.innertubex.pages.moreSearchResults
import com.metrolist.innertubex.pages.playlistPage
import com.metrolist.innertubex.pages.searchPage
import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.statement.bodyAsText
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.serialization.json.Json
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
 * The only place InnerTubeX is touched. Anonymous until the user
 * signs in; then the session cookie (decrypted by AccountSync,
 * never logged here) is set on the InnerTube session and attached
 * by the library to login-supported requests only.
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
class MusicRepository(private val sharedHttp: OkHttpClient) {

    // JSON content negotiation must be installed on the client
    // handed to InnerTubeX, exactly as Metrolist installs it.
    // InnerTubeX adds its own only to its anonymous client; its
    // authenticated client inherits this client's plugins. Without
    // it (alpha.6 and alpha.7) every signed-in request failed at
    // request-body transformation before reaching the network:
    // account menu and all five library sections, immediately,
    // while anonymous catalogue and playback kept working.
    // explicitNulls off matches Metrolist, so null context fields
    // are omitted rather than sent.
    private val httpClient: HttpClient = HttpClient(OkHttp) {
        engine { preconfigured = sharedHttp }
        install(ContentNegotiation) {
            json(
                Json {
                    ignoreUnknownKeys = true
                    explicitNulls = false
                },
            )
        }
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

    /** Set or clear the account session. Cookie value never logged. */
    fun setSession(cookie: String?, visitorData: String?, dataSyncId: String?) {
        innerTube.replaceSession(
            cookie = cookie,
            visitorData = visitorData,
            dataSyncId = dataSyncId,
            authUser = "0",
            useLoginForBrowse = cookie != null,
        )
    }

    val signedIn: Boolean get() = innerTube.hasSapCookieAuth()

    data class AccountInfoOutcome(
        val name: String,
        val email: String?,
        val avatarUrl: String?,
    )

    /** Signed-in identity from the account menu, parsed tolerantly. */
    suspend fun accountInfo(): AccountInfoOutcome? = catalog {
        val body = innerTube.accountMenu(YouTubeClient.WEB_REMIX).bodyAsText()
        parseAccountInfo(body)
    }

    /**
     * One library surface, paginated to the end with continuations
     * (each keeping its visitor). Complete only when the list ends
     * without error; duplicates are preserved by occurrence.
     */
    suspend fun librarySection(browseId: String): LibraryFetch {
        val page = try {
            innerTube.browsePage(browseId, setLogin = true)
        } catch (error: Exception) {
            return LibraryFetch(
                emptyList(),
                complete = false,
                failure = syncFailureOf(error),
            )
        }
        val items = page.sections.flatMap { it.items }
            .mapNotNull { it.toCatalogItem() }
            .toMutableList()
        var continuation = page.sections.firstNotNullOfOrNull { it.continuation }
            ?: page.continuation
        val seenTokens = mutableSetOf<String>()
        var failure: SyncFailure? = null
        while (continuation != null) {
            if (!seenTokens.add(continuation.token)) break
            val next = try {
                innerTube.moreItems(continuation, setLogin = true)
            } catch (error: Exception) {
                failure = syncFailureOf(error)
                break
            }
            items += next.items.mapNotNull { it.toCatalogItem() }
            continuation = next.continuation
        }
        return LibraryFetch(items, complete = failure == null, failure = failure)
    }

    /**
     * Reduce a sync exception to its failure class. A library
     * session-change cancellation is reported as its own class
     * (the sync coroutine itself is still active); a real
     * cancellation of this coroutine is rethrown untouched.
     * Messages are never propagated: class names and HTTP codes
     * only, so no credential or signed URL can reach the UI.
     */
    private suspend fun syncFailureOf(error: Exception): SyncFailure {
        if (error is kotlinx.coroutines.CancellationException &&
            !currentCoroutineContext().isActive
        ) {
            throw error
        }
        val httpCode = (error as? InnerTubeHttpException)?.status?.value
        return SyncLogic.classifyFailure(
            exceptionClassName = error::class.simpleName,
            httpCode = httpCode,
        )
    }

    suspend fun homeSections(): List<CatalogSection> = catalog {
        innerTube.home().sections.map { it.toCatalogSection() }
    }

    /**
     * Charts. Root cause of the alpha.5 empty charts: the anonymous
     * FEmusic_charts page carries chart playlists, artists and
     * trending videos, but chart songs only for signed-in accounts
     * (ytmusicapi documents the same gate), so filtering sections
     * to songs came back empty while moods worked. Fix: browse
     * charts signed-in when a session exists, and otherwise follow
     * the first chart playlist on the page and present its songs,
     * labelled with that playlist title so the source stays honest.
     */
    suspend fun chartsSections(): List<CatalogSection> = catalog {
        val page = innerTube.browsePage(
            "FEmusic_charts",
            setLogin = signedIn,
        )
        val sections = page.sections.map { it.toCatalogSection() }
        val songs = sections.flatMap { it.items }
            .filter { it.kind == ItemKind.Song }
        if (songs.isNotEmpty()) return@catalog sections
        val chartPlaylist = sections.flatMap { it.items }
            .firstOrNull { it.kind == ItemKind.Playlist }
            ?: return@catalog sections
        val playlist = innerTube.playlistPage(
            chartPlaylist.id,
            setLogin = signedIn,
        ) ?: return@catalog sections
        val playlistSongs = playlist.items.items
            .mapNotNull { it.toCatalogItem() }
            .filter { it.kind == ItemKind.Song }
        if (playlistSongs.isEmpty()) {
            sections
        } else {
            listOf(
                CatalogSection(
                    title = chartPlaylist.title,
                    items = playlistSongs,
                ),
            ) + sections
        }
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
            subtitle = listOf(
                SyncLogic.pickArtist(artists.map { it.name }).lowercase(),
                album?.name?.lowercase().orEmpty(),
            ).filter { it.isNotBlank() }.joinToString(" · "),
            thumbnailUrl = upscaleThumbnail(thumbnail),
            durationSeconds = durationSeconds,
            artistId = artists.firstOrNull()?.id,
            albumId = album?.id,
            albumTitle = album?.name?.lowercase() ?: "",
            artistName = SyncLogic.pickArtist(artists.map { it.name }).lowercase(),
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

    /**
     * Lyrics, best first: YouTube Music timed lyrics (the iOS
     * client surface in InnerTubeX v0.14.0), LRCLIB synced LRC
     * matched by title, artist and duration, then plain YouTube
     * Music lyrics honestly labelled not timed. No source is an
     * honest empty state, never an error.
     */
    suspend fun lyrics(
        videoId: String,
        title: String,
        artist: String,
        album: String,
        durationSeconds: Int,
    ): LyricsResult {
        val timed = try {
            innerTube.syncedLyricsForVideo(videoId)?.lines
                ?.map { TimedLine(it.text, it.startMillis, it.endMillis) }
                ?.takeIf { it.isNotEmpty() }
        } catch (error: Exception) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            null
        }
        if (timed != null) {
            return LyricsResult(LyricsSource.YouTubeMusicTimed, timed = timed)
        }
        val lrclib = lrclibLyrics(title, artist, album, durationSeconds)
        if (lrclib != null) {
            return LyricsResult(LyricsSource.LrclibSynced, timed = lrclib)
        }
        val plain = try {
            innerTube.lyricsForVideo(videoId)?.text
                ?.lines()
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.takeIf { it.isNotEmpty() }
        } catch (error: Exception) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            null
        }
        return if (plain != null) {
            LyricsResult(LyricsSource.YouTubeMusicPlain, plain = plain)
        } else {
            LyricsResult(LyricsSource.None)
        }
    }

    private fun lrclibLyrics(
        title: String,
        artist: String,
        album: String,
        durationSeconds: Int,
    ): List<TimedLine>? {
        if (title.isBlank() || artist.isBlank()) return null
        val url = okhttp3.HttpUrl.Builder()
            .scheme("https")
            .host("lrclib.net")
            .addPathSegments("api/get")
            .addQueryParameter("track_name", title)
            .addQueryParameter("artist_name", artist)
            .apply {
                if (album.isNotBlank()) addQueryParameter("album_name", album)
                if (durationSeconds > 0) {
                    addQueryParameter("duration", durationSeconds.toString())
                }
            }
            .build()
        val request = okhttp3.Request.Builder()
            .url(url)
            .header(
                "User-Agent",
                "Zenta/0.1.0 (https://github.com/DocBobert6/zenta)",
            )
            .build()
        return try {
            sharedHttp.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val root = JSONObject(response.body?.string().orEmpty())
                val synced = root.optString("syncedLyrics")
                    .takeIf { it.isNotBlank() } ?: return null
                val acceptable = LyricsLogic.lrclibAcceptable(
                    wantedArtist = artist,
                    wantedDurationSeconds = durationSeconds,
                    recordArtist = root.optString("artistName"),
                    recordDurationSeconds = root.optInt("duration", 0),
                )
                if (!acceptable) return null
                LyricsLogic.parseLrc(synced).takeIf { it.isNotEmpty() }
            }
        } catch (error: Exception) {
            null
        }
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


/** Tolerant account-menu parse: name, email, handle, avatar. */
internal fun parseAccountInfo(
    body: String,
): MusicRepository.AccountInfoOutcome? {
    val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
    var header: JSONObject? = null
    fun walk(element: Any?) {
        if (header != null) return
        when (element) {
            is JSONObject -> {
                element.optJSONObject("activeAccountHeaderRenderer")
                    ?.let { header = it; return }
                val keys = element.keys()
                while (keys.hasNext()) walk(element.opt(keys.next()))
            }
            is JSONArray -> {
                for (i in 0 until element.length()) walk(element.opt(i))
            }
        }
    }
    walk(root)
    val found = header ?: return null
    fun runsText(key: String): String? {
        val runs = found.optJSONObject(key)?.optJSONArray("runs") ?: return null
        return buildString {
            for (i in 0 until runs.length()) {
                append(runs.optJSONObject(i)?.optString("text") ?: "")
            }
        }.trim().takeIf { it.isNotEmpty() }
    }
    val thumbnails = found.optJSONObject("accountPhoto")
        ?.optJSONArray("thumbnails")
    val avatar = thumbnails
        ?.optJSONObject(thumbnails.length() - 1)
        ?.optString("url")
        ?.takeIf { it.isNotBlank() }
    val name = runsText("accountName") ?: return null
    return MusicRepository.AccountInfoOutcome(
        name = name,
        email = runsText("email"),
        avatarUrl = avatar,
    )
}
