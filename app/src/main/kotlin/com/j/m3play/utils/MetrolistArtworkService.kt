/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

package com.j.m3play.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Base64
import com.j.m3play.canvas.CanvasArtwork
import com.j.m3play.canvas.MonochromeAlbumCanvas
import com.j.m3play.canvas.MonochromeApiCanvas
import com.j.m3play.constants.AnimatedCoverResolution
import com.j.m3play.constants.ArtworkSource
import com.j.m3play.constants.YouTubeCanvasQuality
import com.j.m3play.innertube.YouTube
import com.j.m3play.innertube.models.YouTubeClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class ArtworkFetchConfig(
    val canvasEnabled: Boolean,
    val animatedCoversEnabled: Boolean,
    val disableOnMobileData: Boolean,
    val animatedCoverResolution: AnimatedCoverResolution,
    val sourceOrder: List<ArtworkSource>,
    val enabledSources: Set<ArtworkSource>,
    val youtubeCanvasQuality: YouTubeCanvasQuality,
) {
    val isAnyEnabled: Boolean
        get() = canvasEnabled || animatedCoversEnabled

    val cacheKey: String
        get() = listOf(
            canvasEnabled,
            animatedCoversEnabled,
            animatedCoverResolution.name,
            sourceOrder.joinToString(",") { it.name },
            enabledSources.sortedBy { it.ordinal }.joinToString(",") { it.name },
            youtubeCanvasQuality.name,
        ).joinToString("|")
}

data class AppleMusicArtistArtwork(
    val imageUrl: String?,
    val videoUrl: String?,
    val logoUrl: String?,
)

object MetrolistArtworkService {
    const val DEFAULT_SOURCE_ORDER = "YOUTUBE_VIDEO,SPOTIFY_CANVAS,APPLE_MUSIC"
    const val DEFAULT_SOURCES_ENABLED = "YOUTUBE_VIDEO,SPOTIFY_CANVAS,APPLE_MUSIC"

    private const val BROWSER_UA =
        "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .proxy(YouTube.proxy)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private data class CachedToken(val token: String, val expiresAtSec: Long)
    private data class CachedArtworkEntry(val artwork: CanvasArtwork?, val expiresAtMs: Long)
    private data class CachedArtistEntry(val artwork: AppleMusicArtistArtwork?, val expiresAtMs: Long)

    private val tokenMutex = Mutex()
    @Volatile
    private var appleTokenCache: CachedToken? = null

    private val trackCache = ConcurrentHashMap<String, CachedArtworkEntry>()
    private val artistCache = ConcurrentHashMap<String, CachedArtistEntry>()

    fun parseSourceOrder(csv: String): List<ArtworkSource> {
        val parsed = csv.split(",")
            .mapNotNull { name -> runCatching { ArtworkSource.valueOf(name.trim()) }.getOrNull() }
            .distinct()
        val missing = ArtworkSource.entries.filter { it !in parsed }
        return parsed + missing
    }

    fun serializeSourceOrder(order: List<ArtworkSource>): String =
        order.distinct().joinToString(",") { it.name }

    fun parseEnabledSources(csv: String): Set<ArtworkSource> {
        if (csv.isBlank()) return emptySet()
        return csv.split(",")
            .mapNotNull { name -> runCatching { ArtworkSource.valueOf(name.trim()) }.getOrNull() }
            .toSet()
    }

    fun serializeEnabledSources(enabled: Set<ArtworkSource>): String =
        ArtworkSource.entries.filter { it in enabled }.joinToString(",") { it.name }

    fun isOnMobileData(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return@runCatching false
        val network = cm.activeNetwork ?: return@runCatching false
        val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }.getOrDefault(false)

    suspend fun resolveTrackArtwork(
        context: Context,
        mediaId: String,
        songTitle: String,
        artistName: String,
        albumName: String?,
        preferTall: Boolean,
        config: ArtworkFetchConfig,
    ): CanvasArtwork? = withContext(Dispatchers.IO) {
        if (!config.isAnyEnabled || mediaId.isBlank()) return@withContext null
        if (config.disableOnMobileData && isOnMobileData(context)) return@withContext null

        val key = "$mediaId|$preferTall|${config.cacheKey}"
        val now = System.currentTimeMillis()
        trackCache[key]?.takeIf { it.expiresAtMs > now }?.let { return@withContext it.artwork }

        val cleanTitle = normalizeSongTitle(songTitle)
        val cleanArtist = normalizeArtistName(artistName)
        val cleanAlbum = albumName.orEmpty().trim()

        var resolved: CanvasArtwork? = null
        val orderedEnabled = config.sourceOrder.filter { it in config.enabledSources }

        for (source in orderedEnabled) {
            resolved = when (source) {
                ArtworkSource.YOUTUBE_VIDEO -> {
                    if (config.canvasEnabled) {
                        fetchYouTubeVideoCanvas(mediaId, config.youtubeCanvasQuality)
                    } else {
                        null
                    }
                }

                ArtworkSource.SPOTIFY_CANVAS -> {
                    fetchExistingMonochromeTrackCanvas(cleanTitle, cleanArtist, cleanAlbum)
                }

                ArtworkSource.APPLE_MUSIC -> {
                    fetchAppleMusicAnimatedCover(
                        song = cleanTitle,
                        artist = cleanArtist,
                        album = cleanAlbum,
                        preferTall = preferTall,
                        resolution = config.animatedCoverResolution,
                    ) ?: fetchExistingMonochromeAlbumCanvas(cleanAlbum, cleanArtist)
                }
            }
            if (resolved != null && (!resolved.animated.isNullOrBlank() || !resolved.videoUrl.isNullOrBlank())) {
                break
            }
        }

        if (resolved == null && config.canvasEnabled) {
            val allowMonochromeFallback =
                ArtworkSource.SPOTIFY_CANVAS in config.enabledSources ||
                    ArtworkSource.APPLE_MUSIC in config.enabledSources
            if (allowMonochromeFallback) {
                resolved = fetchExistingMonochromeAlbumCanvas(cleanAlbum, cleanArtist)
                    ?: fetchExistingMonochromeTrackCanvas(cleanTitle, cleanArtist, cleanAlbum)
            }
        }

        if (trackCache.size > 96) {
            trackCache.clear()
        }
        val ttlMs = if (resolved != null) 20 * 60_000L else 60_000L
        trackCache[key] = CachedArtworkEntry(resolved, now + ttlMs)
        resolved
    }

    suspend fun fetchAppleMusicArtistArtwork(
        context: Context,
        artistName: String,
        includeImage: Boolean,
        includeVideo: Boolean,
        videoResolution: AnimatedCoverResolution,
        disableOnMobileData: Boolean,
    ): AppleMusicArtistArtwork? = withContext(Dispatchers.IO) {
        val cleanName = artistName.trim()
        if (cleanName.isBlank() || (!includeImage && !includeVideo)) return@withContext null

        val effectiveVideo = includeVideo && !(disableOnMobileData && isOnMobileData(context))
        if (!includeImage && !effectiveVideo) return@withContext null

        val cacheKey = "${cleanName.lowercase()}|$includeImage|$effectiveVideo|${videoResolution.name}"
        val now = System.currentTimeMillis()
        artistCache[cacheKey]?.takeIf { it.expiresAtMs > now }?.let { return@withContext it.artwork }

        val result = runCatching {
            val artistId = searchAppleMusicArtistId(cleanName) ?: return@runCatching null
            val token = getAppleMusicDevToken() ?: return@runCatching null
            fetchAppleArtistAssets(
                artistId = artistId,
                token = token,
                includeImage = includeImage,
                includeVideo = effectiveVideo,
                videoResolution = videoResolution,
            )
        }.getOrNull()

        if (artistCache.size > 64) {
            artistCache.clear()
        }
        val ttlMs = if (result != null) 30 * 60_000L else 2 * 60_000L
        artistCache[cacheKey] = CachedArtistEntry(result, now + ttlMs)
        result
    }

    private suspend fun fetchExistingMonochromeAlbumCanvas(
        album: String,
        artist: String,
    ): CanvasArtwork? {
        if (album.isBlank()) return null
        return runCatching {
            MonochromeAlbumCanvas.getByAlbumArtist(album = album, artist = artist)
        }.getOrNull()?.takeIf { !it.animated.isNullOrBlank() || !it.videoUrl.isNullOrBlank() }
    }

    private suspend fun fetchExistingMonochromeTrackCanvas(
        song: String,
        artist: String,
        album: String,
    ): CanvasArtwork? {
        if (song.isBlank()) return null
        return runCatching {
            MonochromeApiCanvas.getBySongArtist(
                song = song,
                artist = artist,
                album = album.takeIf { it.isNotBlank() },
            )
        }.getOrNull()?.takeIf { !it.animated.isNullOrBlank() || !it.videoUrl.isNullOrBlank() }
    }

    private suspend fun fetchYouTubeVideoCanvas(
        videoId: String,
        quality: YouTubeCanvasQuality,
    ): CanvasArtwork? {
        if (videoId.isBlank()) return null
        val response = runCatching {
            YouTube.player(videoId = videoId, client = YouTubeClient.MOBILE).getOrNull()
        }.getOrNull()
            ?: runCatching {
                YTPlayerUtils.playerResponseForMetadata(videoId).getOrNull()
            }.getOrNull()
            ?: return null

        val formats = response.streamingData?.adaptiveFormats.orEmpty()
            .filter { format ->
                !format.isAudio &&
                    !format.url.isNullOrBlank() &&
                    format.mimeType.startsWith("video/", ignoreCase = true)
            }
        if (formats.isEmpty()) return null

        val preferredMp4 = formats.filter { it.mimeType.contains("mp4", ignoreCase = true) }
        val pool = if (preferredMp4.isNotEmpty()) preferredMp4 else formats

        val withinLimit = pool.filter { (it.height ?: Int.MAX_VALUE) <= quality.maxHeight }
        val chosen = if (withinLimit.isNotEmpty()) {
            withinLimit.maxWithOrNull(
                compareBy<com.j.m3play.innertube.models.response.PlayerResponse.StreamingData.Format> {
                    it.height ?: 0
                }.thenBy { it.bitrate }
            )
        } else {
            pool.minWithOrNull(
                compareBy<com.j.m3play.innertube.models.response.PlayerResponse.StreamingData.Format> {
                    it.height ?: Int.MAX_VALUE
                }.thenBy { it.bitrate }
            )
        } ?: return null

        val streamUrl = chosen.url?.takeIf { it.isNotBlank() } ?: return null
        return CanvasArtwork(
            name = response.videoDetails?.title,
            artist = response.videoDetails?.author,
            animated = streamUrl,
            videoUrl = streamUrl,
        )
    }

    private suspend fun fetchAppleMusicAnimatedCover(
        song: String,
        artist: String,
        album: String,
        preferTall: Boolean,
        resolution: AnimatedCoverResolution,
    ): CanvasArtwork? {
        if (song.isBlank() && album.isBlank()) return null
        val collectionId = searchAppleCollectionId(song, artist, album) ?: return null
        val token = getAppleMusicDevToken() ?: return null

        val url = "https://amp-api.music.apple.com/v1/catalog/us/albums/$collectionId"
            .toHttpUrl()
            .newBuilder()
            .addQueryParameter("art[url]", "f")
            .addQueryParameter("extend", "editorialArtwork,editorialVideo")
            .addQueryParameter("format[resources]", "map")
            .addQueryParameter("platform", "web")
            .build()

        val body = httpGetText(
            url = url.toString(),
            headers = mapOf(
                "Authorization" to "Bearer $token",
                "Origin" to "https://music.apple.com",
                "Accept" to "application/json",
            ),
            invalidateTokenOn401 = true,
        ) ?: return null

        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val attributes = (root["resources"] as? JsonObject)
            ?.get("albums")?.let { it as? JsonObject }
            ?.get(collectionId.toString())?.let { it as? JsonObject }
            ?.get("attributes")?.let { it as? JsonObject }
            ?: (root["data"] as? JsonArray)
                ?.firstOrNull()?.let { it as? JsonObject }
                ?.get("attributes")?.let { it as? JsonObject }
            ?: return null

        val ev = attributes["editorialVideo"] as? JsonObject ?: return null

        fun videoUrlFor(key: String): String? =
            (ev[key] as? JsonObject)?.get("video")?.let { it as? JsonPrimitive }?.content?.takeIf { it.isNotBlank() }

        val tallMaster = listOf("motionTallVideo3x4", "motionDetailTall").firstNotNullOfOrNull(::videoUrlFor)
        val squareMaster = listOf("motionSquareVideo1x1", "motionDetailSquare").firstNotNullOfOrNull(::videoUrlFor)
        val firstMaster = if (preferTall) {
            tallMaster ?: squareMaster ?: ev.keys.firstNotNullOfOrNull(::videoUrlFor)
        } else {
            squareMaster ?: tallMaster ?: ev.keys.firstNotNullOfOrNull(::videoUrlFor)
        } ?: return null

        val fallbackMaster = if (firstMaster == tallMaster) squareMaster else tallMaster
        val primaryResolved = resolveBestHlsVariant(firstMaster, resolution) ?: firstMaster
        val fallbackResolved = fallbackMaster?.let { resolveBestHlsVariant(it, resolution) ?: it }

        return CanvasArtwork(
            name = song,
            artist = artist,
            albumId = collectionId.toString(),
            albumName = album.takeIf { it.isNotBlank() },
            animated = primaryResolved,
            videoUrl = fallbackResolved ?: primaryResolved,
        )
    }

    private suspend fun searchAppleCollectionId(
        song: String,
        artist: String,
        album: String,
    ): Long? {
        val query = when {
            album.isNotBlank() && artist.isNotBlank() -> "$album $artist"
            song.isNotBlank() && artist.isNotBlank() -> "$song $artist"
            else -> song.ifBlank { album }
        }
        val entity = if (album.isNotBlank()) "album" else "song"
        val url = "https://itunes.apple.com/search"
            .toHttpUrl()
            .newBuilder()
            .addQueryParameter("term", query)
            .addQueryParameter("entity", entity)
            .addQueryParameter("country", "us")
            .addQueryParameter("limit", "10")
            .build()

        val body = httpGetText(url.toString()) ?: return null
        val results = runCatching {
            json.parseToJsonElement(body).jsonObject["results"]?.jsonArray
        }.getOrNull().orEmpty()

        val targetArtist = normalizeForMatch(artist)
        val targetAlbum = normalizeForMatch(album)
        val targetSong = normalizeForMatch(song)

        var bestId: Long? = null
        var bestScore = -1
        for (el in results) {
            val obj = el as? JsonObject ?: continue
            val cid = obj["collectionId"]?.jsonPrimitive?.content?.toLongOrNull() ?: continue
            val rArtist = normalizeForMatch(obj["artistName"]?.jsonPrimitive?.content.orEmpty())
            val rAlbum = normalizeForMatch(obj["collectionName"]?.jsonPrimitive?.content.orEmpty())
            val rTrack = normalizeForMatch(obj["trackName"]?.jsonPrimitive?.content.orEmpty())

            var score = 0
            if (targetArtist.isNotBlank() && (rArtist == targetArtist || rArtist.contains(targetArtist) || targetArtist.contains(rArtist))) {
                score += 4
            }
            if (targetAlbum.isNotBlank() && (rAlbum == targetAlbum || rAlbum.contains(targetAlbum) || targetAlbum.contains(rAlbum))) {
                score += 5
            }
            if (targetSong.isNotBlank() && (rTrack == targetSong || rTrack.contains(targetSong) || targetSong.contains(rTrack))) {
                score += 4
            }
            if (score > bestScore) {
                bestScore = score
                bestId = cid
            }
        }
        if (bestScore >= 4) return bestId

        if (entity == "album" && song.isNotBlank()) {
            return searchAppleCollectionId(song = song, artist = artist, album = "")
        }
        return bestId
    }

    private suspend fun searchAppleMusicArtistId(artistName: String): Long? {
        val url = "https://itunes.apple.com/search"
            .toHttpUrl()
            .newBuilder()
            .addQueryParameter("term", artistName)
            .addQueryParameter("entity", "musicArtist")
            .addQueryParameter("country", "us")
            .addQueryParameter("limit", "8")
            .build()

        val body = httpGetText(url.toString()) ?: return null
        val results = runCatching {
            json.parseToJsonElement(body).jsonObject["results"]?.jsonArray
        }.getOrNull().orEmpty()

        val target = normalizeForMatch(artistName)
        var bestId: Long? = null
        var bestScore = -1
        for (el in results) {
            val obj = el as? JsonObject ?: continue
            val aid = obj["artistId"]?.jsonPrimitive?.content?.toLongOrNull() ?: continue
            val candidate = normalizeForMatch(obj["artistName"]?.jsonPrimitive?.content.orEmpty())
            val score = when {
                candidate == target -> 10
                candidate.contains(target) || target.contains(candidate) -> 6
                else -> 0
            }
            if (score > bestScore) {
                bestScore = score
                bestId = aid
            }
        }
        return if (bestScore >= 6) bestId else null
    }

    private suspend fun fetchAppleArtistAssets(
        artistId: Long,
        token: String,
        includeImage: Boolean,
        includeVideo: Boolean,
        videoResolution: AnimatedCoverResolution,
    ): AppleMusicArtistArtwork? {
        val extendParams = listOfNotNull(
            "editorialArtwork".takeIf { includeImage || includeVideo },
            "editorialVideo".takeIf { includeVideo },
        )
        val builder = "https://amp-api.music.apple.com/v1/catalog/us/artists/$artistId"
            .toHttpUrl()
            .newBuilder()
            .addQueryParameter("art[url]", "c,f")
            .addQueryParameter("format[resources]", "map")
            .addQueryParameter("platform", "web")
        if (extendParams.isNotEmpty()) {
            builder.addQueryParameter("extend", extendParams.joinToString(","))
        }

        val body = httpGetText(
            url = builder.build().toString(),
            headers = mapOf(
                "Authorization" to "Bearer $token",
                "Origin" to "https://music.apple.com",
                "Accept" to "application/json",
            ),
            invalidateTokenOn401 = true,
        ) ?: return null

        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val attributes = (root["resources"] as? JsonObject)
            ?.get("artists")?.let { it as? JsonObject }
            ?.get(artistId.toString())?.let { it as? JsonObject }
            ?.get("attributes")?.let { it as? JsonObject }
            ?: (root["data"] as? JsonArray)
                ?.firstOrNull()?.let { it as? JsonObject }
                ?.get("attributes")?.let { it as? JsonObject }
            ?: return null

        val artworkObj = attributes["artwork"] as? JsonObject
        val imageUrl = if (includeImage) resolveAppleImageTemplate(artworkObj, maxDim = 1200, format = "jpg") else null

        val editorialArtwork = attributes["editorialArtwork"] as? JsonObject
        val logoObj = listOf(
            editorialArtwork?.get("musicContentColorLogoTrimmed") as? JsonObject,
            editorialArtwork?.get("musicContentColorLogo") as? JsonObject,
            editorialArtwork?.get("artistLogo") as? JsonObject,
            attributes["artistLogo"] as? JsonObject,
        ).firstOrNull { it != null }
        val logoUrl = if (includeImage || includeVideo) {
            resolveAppleImageTemplate(logoObj, maxDim = 1000, format = "png")
        } else {
            null
        }

        val editorialVideo = if (includeVideo) attributes["editorialVideo"] as? JsonObject else null
        val videoMaster = listOf(
            "motionArtistWide16x9",
            "motionArtistFullscreen16x9",
            "motionArtistSquare1x1",
        ).firstNotNullOfOrNull { key ->
            (editorialVideo?.get(key) as? JsonObject)
                ?.get("video")?.let { it as? JsonPrimitive }
                ?.content?.takeIf { it.isNotBlank() }
        }
        val videoUrl = videoMaster?.let { resolveBestHlsVariant(it, videoResolution) ?: it }

        return if (imageUrl != null || videoUrl != null || logoUrl != null) {
            AppleMusicArtistArtwork(imageUrl = imageUrl, videoUrl = videoUrl, logoUrl = logoUrl)
        } else {
            null
        }
    }

    private fun resolveAppleImageTemplate(
        artwork: JsonObject?,
        maxDim: Int,
        format: String,
    ): String? {
        if (artwork == null) return null
        val template = (artwork["url"] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() } ?: return null
        val width = (artwork["width"] as? JsonPrimitive)?.content?.toIntOrNull()?.coerceAtLeast(1) ?: maxDim
        val height = (artwork["height"] as? JsonPrimitive)?.content?.toIntOrNull()?.coerceAtLeast(1) ?: maxDim
        val targetW = width.coerceAtMost(maxDim)
        val targetH = ((height.toLong() * targetW) / width).toInt().coerceAtLeast(1)
        return template
            .replace("{w}", targetW.toString())
            .replace("{h}", targetH.toString())
            .replace("{c}", "bb")
            .replace("{f}", format)
            .takeIf { it.startsWith("https://") }
    }

    private suspend fun getAppleMusicDevToken(): String? {
        val nowSec = System.currentTimeMillis() / 1000L
        tokenMutex.withLock {
            appleTokenCache?.let { if (it.expiresAtSec - nowSec > 300L) return it.token }
        }

        val browseHtml = httpGetText(
            url = "https://music.apple.com/us/browse",
            headers = mapOf("Accept" to "text/html"),
        ) ?: return null

        val bundlePath = Regex("""/assets/index[^"'\s]*\.js""").find(browseHtml)?.value ?: return null
        val jsText = httpGetText("https://music.apple.com$bundlePath") ?: return null

        val jwtRegex = Regex("""eyJ[A-Za-z0-9_-]{20,}\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+""")
        val best = jwtRegex.findAll(jsText).mapNotNull { match ->
            val parts = match.value.split(".")
            if (parts.size < 2) return@mapNotNull null
            val payloadStr = runCatching {
                String(Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING))
            }.getOrNull() ?: return@mapNotNull null
            val payloadObj = runCatching { json.parseToJsonElement(payloadStr).jsonObject }.getOrNull()
                ?: return@mapNotNull null
            val iss = payloadObj["iss"]?.jsonPrimitive?.content
            val exp = payloadObj["exp"]?.jsonPrimitive?.content?.toLongOrNull() ?: return@mapNotNull null
            if (iss == "AMPWebPlay" && exp > nowSec + 300L) {
                CachedToken(match.value, exp)
            } else {
                null
            }
        }.maxByOrNull { it.expiresAtSec } ?: return null

        tokenMutex.withLock {
            appleTokenCache = best
        }
        return best.token
    }

    private suspend fun resolveBestHlsVariant(
        masterUrl: String,
        resolution: AnimatedCoverResolution,
    ): String? {
        if (!masterUrl.contains(".m3u8", ignoreCase = true)) return masterUrl
        val playlist = httpGetText(masterUrl) ?: return masterUrl
        if (!playlist.contains("#EXT-X-STREAM-INF")) return masterUrl

        val maxDim = resolution.maxDimension
        val resRegex = Regex("""RESOLUTION=(\d+)x(\d+)""")
        val bwRegex = Regex("""(?:#EXT-X-STREAM-INF:|,)BANDWIDTH=(\d+)""")

        var currentInfo: String? = null
        var bestVariant: String? = null
        var bestPixels = -1L
        var bestBandwidth = -1L
        var fallbackVariant: String? = null
        var fallbackPixels = Long.MAX_VALUE

        for (rawLine in playlist.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#EXT-X-STREAM-INF:")) {
                currentInfo = line
            } else if (!line.startsWith("#") && currentInfo != null) {
                val variantUrl = resolveRelativePlaylistUrl(masterUrl, line)
                val resMatch = resRegex.find(currentInfo)
                if (variantUrl != null && resMatch != null) {
                    val w = resMatch.groupValues[1].toIntOrNull() ?: 0
                    val h = resMatch.groupValues[2].toIntOrNull() ?: 0
                    val pixels = w.toLong() * h.toLong()
                    if (pixels > 0 && pixels < fallbackPixels) {
                        fallbackPixels = pixels
                        fallbackVariant = variantUrl
                    }
                    val bw = bwRegex.find(currentInfo)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                    if (minOf(w, h) <= maxDim && (pixels > bestPixels || (pixels == bestPixels && bw > bestBandwidth))) {
                        bestVariant = variantUrl
                        bestPixels = pixels
                        bestBandwidth = bw
                    }
                }
                currentInfo = null
            }
        }

        return bestVariant ?: fallbackVariant ?: masterUrl
    }

    private fun resolveRelativePlaylistUrl(masterUrl: String, variant: String): String? {
        if (variant.startsWith("https://") || variant.startsWith("http://")) return variant
        return runCatching {
            masterUrl.toHttpUrl().resolve(variant)?.toString()
        }.getOrNull()
    }

    private suspend fun httpGetText(
        url: String,
        headers: Map<String, String> = emptyMap(),
        invalidateTokenOn401: Boolean = false,
    ): String? {
        return try {
            val reqBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", BROWSER_UA)
            headers.forEach { (k, v) -> reqBuilder.header(k, v) }
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 401 && invalidateTokenOn401) {
                    tokenMutex.withLock { appleTokenCache = null }
                }
                if (!resp.isSuccessful) return null
                resp.body?.string()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun normalizeSongTitle(raw: String): String =
        raw.replace(Regex("""\s*\[[^]]*]"""), "")
            .replace(Regex("""\s*\((?:feat\.?|ft\.?|featuring|with)\b[^)]*\)""", RegexOption.IGNORE_CASE), "")
            .replace(
                Regex(
                    """\s*\((?:official\s*)?(?:music\s*)?(?:video|mv|lyrics?|audio|visualizer|live|remaster(?:ed)?|version|edit|mix|remix)[^)]*\)""",
                    RegexOption.IGNORE_CASE,
                ),
                "",
            )
            .replace(
                Regex(
                    """\s*-\s*(?:official\s*)?(?:music\s*)?(?:video|mv|lyrics?|audio|visualizer|live|remaster(?:ed)?|version|edit|mix|remix)\b.*$""",
                    RegexOption.IGNORE_CASE,
                ),
                "",
            )
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('-')
            .trim()

    private fun normalizeArtistName(raw: String): String =
        raw.split(
            Regex("""(?:\s*,\s*|\s*&\s*|\s+×\s+|\s+x\s+|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b|\bwith\b)""", RegexOption.IGNORE_CASE),
            limit = 2,
        ).firstOrNull().orEmpty().replace(Regex("""\s+"""), " ").trim()

    private fun normalizeForMatch(raw: String): String =
        raw.lowercase().replace(Regex("""[^\p{L}\p{N}]+"""), " ").trim()
}
