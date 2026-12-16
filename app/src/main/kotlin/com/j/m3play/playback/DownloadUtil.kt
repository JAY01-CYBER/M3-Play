/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

/*
 * ╭────────────────────────────────────────────╮
 * │            M3Play Core Engine              │
 * │--------------------------------------------│
 * │  Handles playback, audio pipeline & logic  │
 * │                                            │
 * │  Signature: M3PLAY::CORE::ENGINE::V1       │
 * ╰────────────────────────────────────────────╯
 */

package com.j.m3play.playback

import android.content.Context
import android.media.MediaCodecList
import android.net.ConnectivityManager
import android.net.Uri
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.database.DatabaseProvider
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import com.j.m3play.constants.AudioQuality
import com.j.m3play.constants.AudioQualityKey
import com.j.m3play.constants.NetworkMeteredKey
import com.j.m3play.constants.PlayerStreamClient
import com.j.m3play.constants.PlayerStreamClientKey
import com.j.m3play.db.MusicDatabase
import com.j.m3play.db.entities.FormatEntity
import com.j.m3play.db.entities.SongEntity
import com.j.m3play.di.DownloadCache
import com.j.m3play.di.PlayerCache
import com.j.m3play.innertube.YouTube
import com.j.m3play.utils.StreamClientUtils
import com.j.m3play.utils.YTPlayerUtils
import com.j.m3play.utils.dataStore
import com.j.m3play.utils.enumPreference
import com.j.m3play.utils.get
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DownloadUtil
@Inject
constructor(
    @ApplicationContext context: Context,
    val database: MusicDatabase,
    val databaseProvider: DatabaseProvider,
    @DownloadCache val downloadCache: Cache,
    @PlayerCache val playerCache: Cache,
) {
    private val connectivityManager = context.getSystemService<ConnectivityManager>()!!
    private val audioQuality by enumPreference(context, AudioQualityKey, AudioQuality.AUTO)
    private val preferredStreamClient by enumPreference(context, PlayerStreamClientKey, PlayerStreamClient.ANDROID_VR)
    private val songUrlCache = ConcurrentHashMap<String, Pair<String, Long>>()
    private val avoidStreamCodecs: Set<String> by lazy {
        if (deviceSupportsMimeType("audio/opus")) emptySet() else setOf("opus")
    }
    private val mediaOkHttpClient: OkHttpClient by lazy {
        val dispatcher = Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 16
        }
        OkHttpClient
            .Builder()
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .proxy(YouTube.streamProxy)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val request = chain.request()
                val host = request.url.host
                val isYouTubeMediaHost =
                    host.endsWith("googlevideo.com") ||
                        host.endsWith("googleusercontent.com") ||
                        host.endsWith("youtube.com") ||
                        host.endsWith("youtube-nocookie.com") ||
                        host.endsWith("ytimg.com")

                if (!isYouTubeMediaHost) return@addInterceptor chain.proceed(request)

                val clientParam = request.url.queryParameter("c")?.trim().orEmpty()

                val userAgent = StreamClientUtils.resolveUserAgent(clientParam)
                val originReferer = StreamClientUtils.resolveOriginReferer(clientParam)

                val builder = request.newBuilder().header("User-Agent", userAgent)
                originReferer.origin?.let { builder.header("Origin", it) }
                originReferer.referer?.let { builder.header("Referer", it) }

                chain.proceed(builder.build())
            }.build()
    }

    val downloads = MutableStateFlow>(emptyMap())

    private val chunkedUpstreamFactory = DataSource.Factory {
        ChunkedRangeDataSource(OkHttpDataSource.Factory(mediaOkHttpClient).createDataSource())
    }

    private val dataSourceFactory =
        ResolvingDataSource.Factory(
            CacheDataSource
                .Factory()
                .setCache(playerCache)
                .setUpstreamDataSourceFactory(chunkedUpstreamFactory),
        ) { dataSpec ->
            val mediaId = dataSpec.key ?: error("No media id")
            val length = if (dataSpec.length >= 0) dataSpec.length else 1
            if (playerCache.isCached(mediaId, dataSpec.position, length)) {
                return@Factory dataSpec
            }
            songUrlCache[mediaId]?.takeIf { it.second > System.currentTimeMillis() }?.let {
                return@Factory dataSpec.withUri(it.first.toUri())
            }
            val playbackData = runBlocking(Dispatchers.IO) {
                val networkMeteredPref = context.dataStore.get(NetworkMeteredKey, true)
                YTPlayerUtils.playerResponseForPlayback(
                    mediaId,
                    audioQuality = audioQuality,
                    preferredStreamClient = preferredStreamClient,
                    connectivityManager = connectivityManager,
                    networkMetered = networkMeteredPref,
                    avoidCodecs = avoidStreamCodecs,
                )
            }.getOrThrow()
            val format = playbackData.format
            val mimeParts = format.mimeType.split(";", limit = 2)
            val parsedMimeType = mimeParts.firstOrNull()?.trim().orEmpty()
            val parsedCodecs = mimeParts.getOrNull(1)
                ?.substringAfter("codecs=", missingDelimiterValue = "")
                ?.trim()
                ?.removeSurrounding("\"")
                .orEmpty()

            database.query {
                upsert(
                    FormatEntity(
                        id = mediaId,
                        itag = format.itag,
                        mimeType = parsedMimeType,
                        codecs = parsedCodecs,
                        bitrate = format.bitrate,
                        sampleRate = format.audioSampleRate,
                        contentLength = format.contentLength ?: -1L,
                        loudnessDb = playbackData.audioConfig?.loudnessDb,
                        perceptualLoudnessDb = playbackData.audioConfig?.perceptualLoudnessDb,
                        playbackUrl = playbackData.playbackTracking?.videostatsPlaybackUrl?.baseUrl
                    ),
                )

                val now = LocalDateTime.now()
                val existing = getSongByIdBlocking(mediaId)?.song

                val updatedSong = if (existing != null) {
                    if (existing.dateDownload == null) existing.copy(dateDownload = now) else existing
                } else {
                    SongEntity(
                        id = mediaId,
                        title = playbackData.videoDetails?.title ?: "Unknown",
                        duration = playbackData.videoDetails?.lengthSeconds?.toIntOrNull() ?: 0,
                        thumbnailUrl = playbackData.videoDetails?.thumbnail?.thumbnails?.lastOrNull()?.url,
                        dateDownload = now
                    )
                }

                upsert(updatedSong)
            }

            val streamUrl = playbackData.streamUrl

            songUrlCache[mediaId] = streamUrl to (System.currentTimeMillis() + (playbackData.streamExpiresInSeconds * 1000L))
            dataSpec.withUri(streamUrl.toUri())
        }

    val downloadNotificationHelper =
        DownloadNotificationHelper(context, ExoDownloadService.CHANNEL_ID)

    val downloadManager: DownloadManager =
        DownloadManager(
            context,
            databaseProvider,
            downloadCache,
            dataSourceFactory,
            Executor(Runnable::run)
        ).apply {
            maxParallelDownloads = 5
            addListener(
                object : DownloadManager.Listener {
                    override fun onDownloadChanged(
                        downloadManager: DownloadManager,
                        download: Download,
                        finalException: Exception?,
                    ) {
                        downloads.update { map ->
                            map.toMutableMap().apply {
                                set(download.request.id, download)
                            }
                        }
                    }
                }
            )
        }

    init {
        CoroutineScope(Dispatchers.IO).launch {
            val result = mutableMapOf<String, Download>()
            val cursor = downloadManager.downloadIndex.getDownloads()
            while (cursor.moveToNext()) {
                result[cursor.download.request.id] = cursor.download
            }
            downloads.value = result
        }
    }

    fun getDownload(songId: String): Flow<Download?> = downloads.map { it[songId] }

    private fun deviceSupportsMimeType(mimeType: String): Boolean {
        return runCatching {
            val codecList = MediaCodecList(MediaCodecList.ALL_CODECS)
            codecList.codecInfos.any { info ->
                !info.isEncoder && info.supportedTypes.any { it.equals(mimeType, ignoreCase = true) }
            }
        }.getOrDefault(false)
    }

    /**
     * Splits unbounded googlevideo.com downloads into 1 MB bounded HTTP Range chunks
     * so YouTube CDN serves at full line speed instead of playback-rate throttling.
     */
    private class ChunkedRangeDataSource(
        private val upstream: DataSource,
    ) : BaseDataSource(/* isNetwork = */ true) {
        companion object {
            private const val CHUNK_SIZE_BYTES = 1024L * 1024L // 1 MB per HTTP Range request
        }

        private var currentDataSpec: DataSpec? = null
        private var passthrough = false
        private var opened = false
        private var upstreamOpened = false
        private var currentPosition = 0L
        private var knownTotalLength: Long? = null
        private var currentChunkExpectedLength = 0L
        private var currentChunkBytesRead = 0L

        override fun open(dataSpec: DataSpec): Long {
            currentDataSpec = dataSpec
            val isGoogleVideo = dataSpec.uri.host?.endsWith("googlevideo.com", ignoreCase = true) == true
            if (!isGoogleVideo || dataSpec.length != C.LENGTH_UNSET) {
                passthrough = true
                val len = upstream.open(dataSpec)
                upstreamOpened = true
                opened = true
                return len
            }

            passthrough = false
            currentPosition = dataSpec.position
            knownTotalLength = dataSpec.uri.getQueryParameter("clen")?.toLongOrNull()?.takeIf { it > 0L }
            transferInitializing(dataSpec)
            val hasFirstChunk = openNextChunk()
            opened = true
            transferStarted(dataSpec)
            if (!hasFirstChunk) return 0L
            val total = knownTotalLength
            return if (total != null && total >= dataSpec.position) total - dataSpec.position else C.LENGTH_UNSET
        }

        private fun openNextChunk(): Boolean {
            if (upstreamOpened) {
                runCatching { upstream.close() }
                upstreamOpened = false
            }
            val baseSpec = currentDataSpec ?: return false
            val total = knownTotalLength
            if (total != null && currentPosition >= total) return false

            val chunkLen = if (total != null) {
                minOf(CHUNK_SIZE_BYTES, total - currentPosition)
            } else {
                CHUNK_SIZE_BYTES
            }
            if (chunkLen <= 0L) return false

            val chunkSpec = baseSpec.buildUpon()
                .setPosition(currentPosition)
                .setLength(chunkLen)
                .build()
            val openedLen = upstream.open(chunkSpec)
            upstreamOpened = true
            currentChunkExpectedLength = if (openedLen != C.LENGTH_UNSET) openedLen else chunkLen
            currentChunkBytesRead = 0L

            if (knownTotalLength == null) {
                val contentRange = upstream.responseHeaders.entries
                    .firstOrNull { it.key.equals("Content-Range", ignoreCase = true) }
                    ?.value
                    ?.firstOrNull()
                val parsedTotal = contentRange?.substringAfterLast('/')?.trim()?.toLongOrNull()
                if (parsedTotal != null && parsedTotal > 0L) {
                    knownTotalLength = parsedTotal
                }
            }
            return true
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            if (passthrough) return upstream.read(buffer, offset, length)

            while (true) {
                if (!upstreamOpened) {
                    if (!openNextChunk()) return C.RESULT_END_OF_INPUT
                }
                val read = upstream.read(buffer, offset, length)
                if (read > 0) {
                    currentPosition += read
                    currentChunkBytesRead += read
                    bytesTransferred(read)
                    return read
                }

                val wasShortChunk = currentChunkBytesRead < currentChunkExpectedLength
                runCatching { upstream.close() }
                upstreamOpened = false
                val total = knownTotalLength
                if (wasShortChunk || (total != null && currentPosition >= total)) {
                    return C.RESULT_END_OF_INPUT
                }
            }
        }

        override fun getUri(): Uri? = upstream.uri ?: currentDataSpec?.uri

        override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

        override fun close() {
            currentDataSpec = null
            if (upstreamOpened) {
                upstreamOpened = false
                runCatching { upstream.close() }
            }
            if (opened) {
                opened = false
                if (!passthrough) {
                    transferEnded()
                }
            }
        }
    }
}
