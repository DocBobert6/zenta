package app.zenta.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.extractor.DefaultExtractorsFactory
import java.io.IOException

/**
 * Media source factory for resolved streams. HLS items go through
 * HlsMediaSource; direct audio through ProgressiveMediaSource over
 * the bounded playback cache. Streams whose client requires bounded
 * range requests are read in capped chunks, because those CDNs
 * reject an unbounded first request part-way through.
 */
class ZentaMediaSourceFactory : MediaSource.Factory {

    private var loadErrorHandlingPolicy: LoadErrorHandlingPolicy? = null

    override fun setDrmSessionManagerProvider(
        drmSessionManagerProvider: DrmSessionManagerProvider,
    ): MediaSource.Factory = this

    override fun setLoadErrorHandlingPolicy(
        loadErrorHandlingPolicy: LoadErrorHandlingPolicy,
    ): MediaSource.Factory {
        this.loadErrorHandlingPolicy = loadErrorHandlingPolicy
        return this
    }

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val stream = PlaybackEngine.streamFor(mediaItem.mediaId)
        val mime = mediaItem.localConfiguration?.mimeType
        val isHls = stream?.isHls == true ||
            mime?.contains("mpegurl", ignoreCase = true) == true
        return if (isHls) {
            HlsMediaSource.Factory(resolvingFactory())
                .apply {
                    loadErrorHandlingPolicy?.let { setLoadErrorHandlingPolicy(it) }
                }
                .createMediaSource(mediaItem)
        } else {
            ProgressiveMediaSource.Factory(
                dataSourceFactory(stream),
                DefaultExtractorsFactory(),
            ).apply {
                loadErrorHandlingPolicy?.let { setLoadErrorHandlingPolicy(it) }
            }.createMediaSource(mediaItem)
        }
    }

    override fun getSupportedTypes(): IntArray =
        intArrayOf(C.CONTENT_TYPE_OTHER, C.CONTENT_TYPE_HLS)

    private fun dataSourceFactory(stream: ResolvedStream?): DataSource.Factory {
        val cacheFactory = CacheDataSource.Factory()
            .setCache(PlaybackEngine.cache())
            .setUpstreamDataSourceFactory(resolvingFactory())
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        return if (stream?.requireBoundedRange == true) {
            ChunkingDataSource.Factory(
                cacheFactory,
                stream.rangeChunkSizeBytes.coerceIn(64 * 1024L, 4 * 1024 * 1024L),
            )
        } else {
            cacheFactory
        }
    }

    /**
     * Rewrites placeholder URIs (and expired stream URLs) to a freshly
     * extracted stream with its headers, on the loader thread. Real
     * segment and media URLs pass through untouched apart from the
     * client headers those CDNs expect.
     */
    private fun resolvingFactory(): DataSource.Factory {
        val upstream = OkHttpDataSource.Factory(PlaybackEngine.okHttp)
        return ResolvingDataSource.Factory(upstream) { dataSpec ->
            resolve(dataSpec)
        }
    }

    private fun resolve(dataSpec: DataSpec): DataSpec {
        val uri = dataSpec.uri
        val videoId = videoIdOf(dataSpec)
        if (uri.host == "zenta.invalid") {
            val stream = extractOrThrow(videoId)
            return dataSpec.buildUpon()
                .setUri(stream.url)
                .setHttpRequestHeaders(stream.headers)
                .build()
        }
        val stream = videoId?.let { PlaybackEngine.streamFor(it) }
        if (stream != null && uri.toString() == stream.url) {
            if (stream.isExpired(System.currentTimeMillis())) {
                val renewed = extractOrThrow(stream.videoId)
                return dataSpec.buildUpon()
                    .setUri(renewed.url)
                    .setHttpRequestHeaders(renewed.headers)
                    .build()
            }
            return dataSpec.buildUpon()
                .setHttpRequestHeaders(stream.headers)
                .build()
        }
        if (uri.host?.endsWith("googlevideo.com") == true && stream != null) {
            return dataSpec.buildUpon()
                .setHttpRequestHeaders(stream.headers)
                .build()
        }
        return dataSpec
    }

    private fun videoIdOf(dataSpec: DataSpec): String? {
        val key = dataSpec.key
        if (!key.isNullOrBlank()) return key.substringBefore('|')
        return dataSpec.uri.lastPathSegment
    }

    private fun extractOrThrow(videoId: String?): ResolvedStream {
        if (videoId.isNullOrBlank()) throw IOException("missing video id")
        return try {
            PlaybackEngine.resolveStreamBlocking(videoId)
        } catch (failure: StreamFailure) {
            throw IOException(failure.message, failure)
        }
    }
}

/**
 * Caps every upstream open to [chunkSizeBytes] and reopens at the next
 * offset as the reader advances, for clients whose streams must be
 * fetched in bounded ranges.
 */
class ChunkingDataSource(
    private val upstreamFactory: DataSource.Factory,
    private val chunkSizeBytes: Long,
) : DataSource {

    class Factory(
        private val upstreamFactory: DataSource.Factory,
        private val chunkSizeBytes: Long,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            ChunkingDataSource(upstreamFactory, chunkSizeBytes)
    }

    private var upstream: DataSource? = null
    private var spec: DataSpec? = null
    private var bytesRead: Long = 0L
    private var chunkRemaining: Long = 0L
    private var totalLength: Long = C.LENGTH_UNSET.toLong()
    private var transferListener: TransferListener? = null

    override fun addTransferListener(transferListener: TransferListener) {
        this.transferListener = transferListener
    }

    override fun open(dataSpec: DataSpec): Long {
        spec = dataSpec
        bytesRead = 0L
        totalLength = dataSpec.length
        openChunk(dataSpec.position)
        return totalLength
    }

    private fun openChunk(position: Long) {
        val base = checkNotNull(spec)
        val remainingTotal = if (totalLength == C.LENGTH_UNSET.toLong()) {
            C.LENGTH_UNSET.toLong()
        } else {
            totalLength - bytesRead
        }
        val chunkLength = if (remainingTotal == C.LENGTH_UNSET.toLong()) {
            chunkSizeBytes
        } else {
            minOf(chunkSizeBytes, remainingTotal)
        }
        val chunkSpec = base.buildUpon()
            .setPosition(position)
            .setLength(chunkLength)
            .build()
        val source = upstreamFactory.createDataSource()
        transferListener?.let { source.addTransferListener(it) }
        val opened = source.open(chunkSpec)
        upstream = source
        chunkRemaining = if (opened == C.LENGTH_UNSET.toLong()) {
            chunkLength
        } else {
            minOf(opened, chunkLength)
        }
        if (totalLength == C.LENGTH_UNSET.toLong() && opened != C.LENGTH_UNSET.toLong() &&
            opened < chunkLength
        ) {
            // The upstream answered with the whole remainder.
            totalLength = bytesRead + opened
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (chunkRemaining <= 0L) {
            if (totalLength != C.LENGTH_UNSET.toLong() && bytesRead >= totalLength) {
                return C.RESULT_END_OF_INPUT
            }
            val base = checkNotNull(spec)
            upstream?.close()
            openChunk(base.position + bytesRead)
            if (chunkRemaining <= 0L) return C.RESULT_END_OF_INPUT
        }
        val toRead = minOf(length.toLong(), chunkRemaining).toInt()
        val read = checkNotNull(upstream).read(buffer, offset, toRead)
        if (read == C.RESULT_END_OF_INPUT) {
            chunkRemaining = 0L
            return if (totalLength != C.LENGTH_UNSET.toLong() && bytesRead >= totalLength) {
                C.RESULT_END_OF_INPUT
            } else {
                read(buffer, offset, length)
            }
        }
        bytesRead += read
        chunkRemaining -= read
        return read
    }

    override fun getUri(): Uri? = upstream?.uri ?: spec?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        upstream?.responseHeaders ?: emptyMap()

    override fun close() {
        upstream?.close()
        upstream = null
        spec = null
    }
}
