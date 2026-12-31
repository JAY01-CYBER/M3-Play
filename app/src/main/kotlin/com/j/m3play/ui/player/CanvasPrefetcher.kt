/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.ui.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import com.j.m3play.constants.AnimatedCoverResolution
import com.j.m3play.constants.AnimatedCoverResolutionKey
import com.j.m3play.constants.ArtworkSource
import com.j.m3play.constants.ArtworkSourcesEnabledKey
import com.j.m3play.constants.ArtworkSourcesOrderKey
import com.j.m3play.constants.DisableAnimatedArtworkOnMobileDataKey
import com.j.m3play.constants.EnableAnimatedCoversKey
import com.j.m3play.constants.M3PlayCanvasKey
import com.j.m3play.constants.YouTubeCanvasQuality
import com.j.m3play.constants.YouTubeCanvasQualityKey
import com.j.m3play.utils.ArtworkFetchConfig
import com.j.m3play.utils.MetrolistArtworkService
import com.j.m3play.utils.dataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import timber.log.Timber

data class PrefetchTrackHint(
    val mediaId: String,
    val title: String,
    val artist: String,
    val album: String = "",
)

object CanvasPrefetcher {
    private const val TAG = "CanvasPrefetcher"
    private const val MAX_CONCURRENT_LOOKUPS = 2
    private const val HANDLED_LIMIT = 96
    private const val WARMED_URL_LIMIT = 48
    private const val WARM_MAX_CLIP_BYTES = 8L * 1024L * 1024L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lookups = Semaphore(MAX_CONCURRENT_LOOKUPS)

    private val inFlight = HashSet<String>()
    private val handled = LinkedHashMap<String, Boolean>(HANDLED_LIMIT, 0.75f, true)
    private val warmed = LinkedHashMap<String, Boolean>(WARMED_URL_LIMIT, 0.75f, true)

    fun prefetchQueue(context: Context, tracks: List<PrefetchTrackHint>) {
        if (tracks.isEmpty()) return
        val appCtx = context.applicationContext
        scope.launch {
            val prefs = runCatching { appCtx.dataStore.data.first() }.getOrNull() ?: return@launch
            val canvasEnabled = prefs[M3PlayCanvasKey] ?: true
            val animatedCoversEnabled = prefs[EnableAnimatedCoversKey] ?: true
            if (!canvasEnabled && !animatedCoversEnabled) return@launch

            val disableOnMobile = prefs[DisableAnimatedArtworkOnMobileDataKey] ?: false
            if (disableOnMobile && MetrolistArtworkService.isOnMobileData(appCtx)) return@launch

            val orderCsv = prefs[ArtworkSourcesOrderKey] ?: MetrolistArtworkService.DEFAULT_SOURCE_ORDER
            val enabledCsv = prefs[ArtworkSourcesEnabledKey] ?: MetrolistArtworkService.DEFAULT_SOURCES_ENABLED
            val enabledSources = MetrolistArtworkService.parseEnabledSources(enabledCsv) - ArtworkSource.YOUTUBE_VIDEO
            if (enabledSources.isEmpty()) return@launch

            val resolutionName = prefs[AnimatedCoverResolutionKey]
            val resolution = AnimatedCoverResolution.entries.firstOrNull { it.name == resolutionName }
                ?: AnimatedCoverResolution.entries.first()
            val ytQualName = prefs[YouTubeCanvasQualityKey]
            val ytQuality = YouTubeCanvasQuality.entries.firstOrNull { it.name == ytQualName }
                ?: YouTubeCanvasQuality.entries.first()

            val config = ArtworkFetchConfig(
                canvasEnabled = canvasEnabled,
                animatedCoversEnabled = animatedCoversEnabled,
                disableOnMobileData = disableOnMobile,
                animatedCoverResolution = resolution,
                sourceOrder = MetrolistArtworkService.parseSourceOrder(orderCsv),
                enabledSources = enabledSources,
                youtubeCanvasQuality = ytQuality,
            )

            tracks.forEach { hint ->
                request(
                    context = appCtx,
                    mediaId = hint.mediaId,
                    songTitle = hint.title,
                    artistName = hint.artist,
                    albumName = hint.album,
                    config = config,
                )
            }
        }
    }

    fun request(
        context: Context,
        mediaId: String,
        songTitle: String,
        artistName: String,
        albumName: String,
        config: ArtworkFetchConfig,
    ) {
        if (mediaId.isBlank() || songTitle.isBlank() || artistName.isBlank()) return
        synchronized(this) {
            if (handled.containsKey(mediaId)) return
            if (!inFlight.add(mediaId)) return
        }

        val appContext = context.applicationContext
        scope.launch {
            try {
                lookups.withPermit {
                    if (config.disableOnMobileData && MetrolistArtworkService.isOnMobileData(appContext)) {
                        return@withPermit
                    }

                    val artwork = CanvasArtworkPlaybackCache.get(mediaId)
                        ?: MetrolistArtworkService.resolveTrackArtwork(
                            context = appContext,
                            mediaId = mediaId,
                            songTitle = songTitle,
                            artistName = artistName,
                            albumName = albumName.ifBlank { null },
                            preferTall = true,
                            config = config,
                        )

                    val url = artwork?.preferredAnimationUrl?.takeIf(String::isNotBlank) ?: return@withPermit
                    if (url.contains("googlevideo.com", ignoreCase = true)) return@withPermit

                    val probe = CanvasVerifier.probe(url)
                    if (probe.health == CanvasUrlHealth.UNPLAYABLE) {
                        CanvasArtworkPlaybackCache.remove(mediaId)
                        return@withPermit
                    }

                    CanvasArtworkPlaybackCache.put(mediaId, artwork)
                    markHandled(mediaId)

                    val clipBytes = probe.contentLengthBytes ?: CanvasVerifier.contentLength(url)
                    warmVideoCache(appContext, url, clipBytes)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag(TAG).d(e, "Canvas prefetch failed for %s", mediaId)
            } finally {
                synchronized(this@CanvasPrefetcher) { inFlight.remove(mediaId) }
            }
        }
    }

    fun warmUrl(context: Context, url: String, allowMetered: Boolean = true) {
        if (!url.startsWith("http", ignoreCase = true)) return
        if (url.contains(".m3u8", ignoreCase = true) || url.contains("googlevideo.com", ignoreCase = true)) return
        val appCtx = context.applicationContext
        scope.launch {
            try {
                if (!allowMetered && MetrolistArtworkService.isOnMobileData(appCtx)) return@launch
                val probe = CanvasVerifier.probe(url)
                if (probe.health == CanvasUrlHealth.UNPLAYABLE) return@launch
                val bytes = probe.contentLengthBytes ?: CanvasVerifier.contentLength(url)
                warmVideoCache(appCtx, url, bytes)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {}
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private suspend fun warmVideoCache(
        context: Context,
        url: String,
        contentLengthBytes: Long?,
    ) {
        if (!url.startsWith("http", ignoreCase = true)) return
        if (url.contains(".m3u8", ignoreCase = true) || url.contains("googlevideo.com", ignoreCase = true)) return
        val clipBytes = contentLengthBytes ?: return
        if (clipBytes <= 0L || clipBytes > WARM_MAX_CLIP_BYTES) return
        if (!tryMarkWarmed(url)) return

        try {
            val cache = CanvasCacheManager.getVideoCache(context)
            val dataSource = CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(CanvasCacheManager.getUpstreamDataSourceFactory(context))
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                .createDataSource()
            try {
                CacheWriter(
                    dataSource,
                    DataSpec(Uri.parse(url)),
                    ByteArray(CacheWriter.DEFAULT_BUFFER_SIZE_BYTES),
                    null,
                ).cache()
            } finally {
                runCatching { dataSource.close() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            synchronized(this) { warmed.remove(url) }
            Timber.tag(TAG).d(e, "Canvas warm failed for %s", url)
        }
    }

    @Synchronized
    private fun markHandled(mediaId: String) {
        handled[mediaId] = true
        trimLru(handled, HANDLED_LIMIT)
    }

    @Synchronized
    private fun tryMarkWarmed(url: String): Boolean {
        if (warmed.containsKey(url)) return false
        warmed[url] = true
        trimLru(warmed, WARMED_URL_LIMIT)
        return true
    }

    private fun <K> trimLru(map: LinkedHashMap<K, Boolean>, limit: Int) {
        while (map.size > limit) {
            val oldest = map.keys.firstOrNull() ?: break
            map.remove(oldest)
        }
    }

    @Synchronized
    fun reset() {
        handled.clear()
        warmed.clear()
        inFlight.clear()
    }
}
