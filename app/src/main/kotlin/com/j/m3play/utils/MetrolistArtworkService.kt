/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

package com.j.m3play.utils

import kotlinx.coroutines.withTimeoutOrNull

import kotlinx.coroutines.coroutineScope

import kotlinx.coroutines.async

import java.security.MessageDigest

import com.j.m3play.innertube.utils.parseCookieString

import kotlinx.serialization.json.contentOrNull

import kotlinx.serialization.json.JsonElement

import android.util.Log

import javax.crypto.spec.SecretKeySpec

import javax.crypto.Mac

import java.util.UUID

import java.util.Locale

import java.text.Normalizer

import okhttp3.RequestBody.Companion.toRequestBody

import okhttp3.MediaType.Companion.toMediaType

import kotlinx.serialization.json.put

import kotlinx.serialization.json.buildJsonObject

import kotlinx.serialization.json.buildJsonArray

import kotlinx.serialization.json.add

import com.j.m3play.spotify.Spotify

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
        var racedNonYouTube = false

        for (source in orderedEnabled) {
            resolved = when (source) {
                ArtworkSource.YOUTUBE_VIDEO -> {
                    if (config.canvasEnabled) {
                        fetchYouTubeVideoCanvas(mediaId, cleanTitle, cleanArtist, artistName, config.youtubeCanvasQuality)
                    } else {
                        null
                    }
                }

                ArtworkSource.SPOTIFY_CANVAS,
                ArtworkSource.APPLE_MUSIC -> {
                    if (racedNonYouTube) {
                        null
                    } else {
                        racedNonYouTube = true
                        com.j.m3play.ui.player.CanvasResolver.resolveNonYouTubeParallel(
                            context = context,
                            mediaId = mediaId,
                            cleanTitle = cleanTitle,
                            cleanArtist = cleanArtist,
                            rawArtist = artistName,
                            cleanAlbum = cleanAlbum,
                            preferTall = preferTall,
                            config = config,
                        )
                    }
                }
            }
            if (resolved != null && (!resolved.animated.isNullOrBlank() || !resolved.videoUrl.isNullOrBlank())) {
                break
            }
        }

        if (resolved == null && config.canvasEnabled && ArtworkSource.APPLE_MUSIC in config.enabledSources) {
            resolved = fetchExistingMonochromeAlbumCanvas(cleanAlbum, cleanArtist)
                ?: fetchExistingMonochromeTrackCanvas(cleanTitle, cleanArtist, cleanAlbum)
        }

        if (trackCache.size > 96) {
            trackCache.clear()
        }
        val ttlMs = if (resolved != null) 20 * 60_000L else 60_000L
        trackCache[key] = CachedArtworkEntry(resolved, now + ttlMs)
        resolved
    }

    /**
     * Resolves ONLY Apple Music animated album artwork (editorialVideo).
     * Searches both IN and US storefronts and checks top matching album/single
     * collectionIds so regional & album-attached animated covers always load.
     */
    suspend fun resolveAppleMusicAnimatedCoverOnly(
        mediaId: String,
        songTitle: String,
        artistName: String,
        albumName: String?,
        resolution: AnimatedCoverResolution,
        preferTall: Boolean = true,
    ): CanvasArtwork? = withContext(Dispatchers.IO) {
        val cleanTitle = normalizeSongTitle(songTitle)
        val cleanArtist = normalizeArtistName(artistName)
        val primaryArtist = cleanArtist.split(",", "&", "feat.", "ft.").firstOrNull()?.trim().orEmpty().ifBlank { cleanArtist }
        val cleanAlbum = albumName?.trim().orEmpty()
        val key = "am_only_v2|$mediaId|${cleanTitle.lowercase()}|${primaryArtist.lowercase()}|${cleanAlbum.lowercase()}|$preferTall|${resolution.name}"
        val now = System.currentTimeMillis()
        trackCache[key]?.takeIf { it.expiresAtMs > now }?.let { return@withContext it.artwork }

        val resolved = runCatching {
            val tokenDeferred = async { getAppleMusicDevToken() }
            val inCandidatesDeferred = async { searchAppleCollectionCandidates(cleanTitle, primaryArtist, cleanAlbum, "in") }
            val usCandidatesDeferred = async { searchAppleCollectionCandidates(cleanTitle, primaryArtist, cleanAlbum, "us") }

            val token = tokenDeferred.await() ?: return@runCatching null
            val candidates = LinkedHashMap<Long, String>()
            inCandidatesDeferred.await().forEach { id -> candidates.putIfAbsent(id, "in") }
            usCandidatesDeferred.await().forEach { id -> candidates.putIfAbsent(id, "us") }

            for ((collectionId, storefront) in candidates.entries.take(4)) {
                val found = fetchAppleEditorialVideoForCollection(
                    collectionId = collectionId,
                    storefront = storefront,
                    token = token,
                    song = cleanTitle,
                    artist = cleanArtist,
                    album = cleanAlbum,
                    preferTall = preferTall,
                    resolution = resolution,
                )
                if (found != null) return@runCatching found
            }
            null
        }.getOrNull()?.takeIf { !it.animated.isNullOrBlank() || !it.videoUrl.isNullOrBlank() }

        val ttlMs = if (resolved != null) 20 * 60_000L else 60_000L
        trackCache[key] = CachedArtworkEntry(resolved, now + ttlMs)
        resolved
    }

    private suspend fun searchAppleCollectionCandidates(
        song: String,
        artist: String,
        album: String,
        country: String,
    ): List<Long> {
        val query = listOf(song, artist).filter { it.isNotBlank() }.joinToString(" ").ifBlank { album }
        if (query.isBlank()) return emptyList()
        val url = "https://itunes.apple.com/search"
            .toHttpUrl()
            .newBuilder()
            .addQueryParameter("term", query)
            .addQueryParameter("entity", "song")
            .addQueryParameter("country", country)
            .addQueryParameter("limit", "10")
            .build()

        val body = httpGetText(url.toString()) ?: return emptyList()
        val results = runCatching {
            json.parseToJsonElement(body).jsonObject["results"]?.jsonArray
        }.getOrNull().orEmpty()

        val targetSong = normalizeForMatch(song)
        val targetArtist = normalizeForMatch(artist)
        val targetAlbum = normalizeForMatch(album)

        return results.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val colId = obj["collectionId"]?.jsonPrimitive?.content?.toLongOrNull() ?: return@mapNotNull null
            val trackName = normalizeForMatch(obj["trackName"]?.jsonPrimitive?.content.orEmpty())
            val artistCol = normalizeForMatch(obj["artistName"]?.jsonPrimitive?.content.orEmpty())
            val colName = normalizeForMatch(obj["collectionName"]?.jsonPrimitive?.content.orEmpty())
            var score = 0
            if (targetSong.isNotBlank() && (trackName == targetSong || trackName.contains(targetSong) || targetSong.contains(trackName))) score += 4
            if (targetArtist.isNotBlank() && (artistCol.contains(targetArtist) || targetArtist.contains(artistCol))) score += 4
            if (targetAlbum.isNotBlank() && (colName.contains(targetAlbum) || targetAlbum.contains(colName))) score += 2
            // Prefer full albums over "- Single" when both exist (Apple Music attaches motion covers to albums)
            if (!colName.contains("single")) score += 1
            if (score >= 4) colId to score else null
        }
            .sortedByDescending { it.second }
            .map { it.first }
            .distinct()
            .take(3)
    }

    private suspend fun fetchAppleEditorialVideoForCollection(
        collectionId: Long,
        storefront: String,
        token: String,
        song: String,
        artist: String,
        album: String,
        preferTall: Boolean,
        resolution: AnimatedCoverResolution,
    ): CanvasArtwork? {
        val url = "https://amp-api.music.apple.com/v1/catalog/$storefront/albums/$collectionId"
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

        return CanvasArtwork(
            name = song,
            artist = artist,
            albumId = collectionId.toString(),
            albumName = album.takeIf { it.isNotBlank() },
            animated = primaryResolved,
            videoUrl = fallbackMaster ?: primaryResolved,
        )
    }

    /**
     * Resolves animated Apple Music album video (editorialVideo) for AlbumScreen headers.
     * Searches both IN and US storefronts so regional and global albums work reliably.
     */
    suspend fun fetchAppleMusicAlbumVideo(
        context: Context,
        albumTitle: String,
        artistName: String,
        videoResolution: AnimatedCoverResolution,
        disableOnMobileData: Boolean,
    ): String? = withContext(Dispatchers.IO) {
        val cleanAlbum = normalizeSongTitle(albumTitle)
        if (cleanAlbum.isBlank()) return@withContext null
        if (disableOnMobileData && isOnMobileData(context)) return@withContext null

        val cleanArtist = normalizeArtistName(artistName)
        val primaryArtist = cleanArtist.split(",", "&", "feat.", "ft.").firstOrNull()?.trim().orEmpty().ifBlank { cleanArtist }
        val key = "am_album_vid_v2|${cleanAlbum.lowercase()}|${primaryArtist.lowercase()}|${videoResolution.name}"
        val now = System.currentTimeMillis()
        trackCache[key]?.takeIf { it.expiresAtMs > now }?.let { return@withContext it.artwork?.animated }

        val resolved = runCatching {
            val tokenDeferred = async { getAppleMusicDevToken() }
            val inCandidatesDeferred = async { searchAppleAlbumCollectionCandidates(cleanAlbum, primaryArtist, "in") }
            val usCandidatesDeferred = async { searchAppleAlbumCollectionCandidates(cleanAlbum, primaryArtist, "us") }

            val token = tokenDeferred.await() ?: return@runCatching null
            val candidates = LinkedHashMap<Long, String>()
            inCandidatesDeferred.await().forEach { id -> candidates.putIfAbsent(id, "in") }
            usCandidatesDeferred.await().forEach { id -> candidates.putIfAbsent(id, "us") }

            for ((collectionId, storefront) in candidates.entries.take(4)) {
                val found = fetchAppleEditorialVideoForCollection(
                    collectionId = collectionId,
                    storefront = storefront,
                    token = token,
                    song = cleanAlbum,
                    artist = cleanArtist,
                    album = cleanAlbum,
                    preferTall = false,
                    resolution = videoResolution,
                )
                if (found != null && !found.animated.isNullOrBlank()) {
                    return@runCatching found
                }
            }
            null
        }.getOrNull()

        val ttlMs = if (resolved != null) 20 * 60_000L else 60_000L
        trackCache[key] = CachedArtworkEntry(resolved, now + ttlMs)
        resolved?.animated
    }

    private suspend fun searchAppleAlbumCollectionCandidates(
        album: String,
        artist: String,
        country: String,
    ): List<Long> {
        val query = listOf(album, artist).filter { it.isNotBlank() }.joinToString(" ")
        if (query.isBlank()) return emptyList()
        val url = "https://itunes.apple.com/search"
            .toHttpUrl()
            .newBuilder()
            .addQueryParameter("term", query)
            .addQueryParameter("entity", "album")
            .addQueryParameter("country", country)
            .addQueryParameter("limit", "10")
            .build()

        val body = httpGetText(url.toString()) ?: return emptyList()
        val results = runCatching {
            json.parseToJsonElement(body).jsonObject["results"]?.jsonArray
        }.getOrNull().orEmpty()

        val targetAlbum = normalizeForMatch(album)
        val targetArtist = normalizeForMatch(artist)

        return results.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val colId = obj["collectionId"]?.jsonPrimitive?.content?.toLongOrNull() ?: return@mapNotNull null
            val colName = normalizeForMatch(obj["collectionName"]?.jsonPrimitive?.content.orEmpty())
            val artistCol = normalizeForMatch(obj["artistName"]?.jsonPrimitive?.content.orEmpty())
            var score = 0
            if (targetAlbum.isNotBlank() && (colName == targetAlbum || colName.contains(targetAlbum) || targetAlbum.contains(colName))) score += 5
            if (targetArtist.isNotBlank() && (artistCol.contains(targetArtist) || targetArtist.contains(artistCol))) score += 4
            if (!colName.contains("single")) score += 1
            if (score >= 4) colId to score else null
        }
            .sortedByDescending { it.second }
            .map { it.first }
            .distinct()
            .take(3)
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


    // ── Metrolist Direct Spotify Canvas Engine (logged-in + anonymous TOTP) ──
    private const val SPOTIFY_LOG_TAG = "SpotifyCanvas"
    private const val SPOTIFY_UA = "Mozilla/5.0 (X11; Linux x86_64; rv:153.0) Gecko/20100101 Firefox/153.0"
    private const val SPOTIFY_TOKEN_URL = "https://open.spotify.com/api/token"
    private const val SPOTIFY_CLIENT_TOKEN_URL = "https://clienttoken.spotify.com/v1/clienttoken"
    private const val SPOTIFY_PATHFINDER_URL = "https://api-partner.spotify.com/pathfinder/v2/query"
    private const val SPOTIFY_SEARCH_HASH = "12d940b3f7381506a82ff5382eb59b0ed65118656e6bcdfbe4cebc528f75d29d"
    private const val SPOTIFY_CANVAS_HASH = "575138ab27cd5c1b3e54da54d0a7cc8d85485402de26340c2145f0f6bb5e7a9f"
    private const val SPOTIFY_WEB_CLIENT_ID = "d8a5ed958d274c2e8ee717e6a4b0971d"
    private const val SPOTIFY_APP_VERSION = "1.2.96.390.gd46a85db"
    private const val SPOTIFY_TOTP_SECRET = ",7/*F(\"rLJ2oxaKL^f+E1xvP@N"
    private const val SPOTIFY_TOTP_VERSION = 61
    private const val SPOTIFY_NUANCE_GIST_URL = "https://api.github.com/gists/22ed9c6ba463899e933427f7de1f0eef"
    private const val SPOTIFY_SERVER_TIME_URL = "https://open.spotify.com/api/server-time"

    private data class SpotifyAnonSession(
        val accessToken: String,
        val accessExpiresAtMs: Long,
        val clientToken: String,
        val clientTokenFetchedAtMs: Long,
        val deviceId: String,
    )

    private val spotifyAuthMutex = Mutex()
    @Volatile
    private var spotifyAnonSession: SpotifyAnonSession? = null

    internal suspend fun fetchExistingSpotifyCanvas(
        title: String,
        artist: String,
        album: String,
        rawArtist: String = artist,
    ): CanvasArtwork? = fetchSpotifyCanvas(title, artist, album, rawArtist)

    internal suspend fun fetchExistingAppleAndMonochromeCanvas(
        song: String,
        artist: String,
        album: String,
        preferTall: Boolean,
        resolution: AnimatedCoverResolution,
    ): CanvasArtwork? =
        fetchAppleMusicAnimatedCover(
            song = song,
            artist = artist,
            album = album,
            preferTall = preferTall,
            resolution = resolution,
        )
            ?: fetchExistingMonochromeAlbumCanvas(album, artist)
            ?: fetchExistingMonochromeTrackCanvas(song, artist, album)

    private suspend fun fetchSpotifyCanvas(
        title: String,
        artist: String,
        album: String,
        rawArtist: String = artist,
    ): CanvasArtwork? {
        if (title.isBlank() || artist.isBlank()) return null
        val session = ensureSpotifyAuth(forceRefresh = false)
        if (session == null) {
            Log.d(SPOTIFY_LOG_TAG, "Auth failed for '$title' - '$artist'")
            return null
        }

        val queryText = "$title $artist".trim()
        val variables = buildJsonObject {
            put("query", queryText)
            put("limit", 10)
            put("offset", 0)
            put("numberOfTopResults", 10)
            put("includeArtistHasConcertsField", false)
            put("includeAudiobooks", true)
            put("includeAuthors", false)
            put("includePreReleases", true)
            put("includeAlbumPreReleases", false)
            put("includeEpisodeContentRatingsV2", true)
            put(
                "sectionFilters",
                buildJsonArray {
                    add("GENERIC")
                    add("VIDEO_CONTENT")
                },
            )
        }

        val searchRoot = spotifyPathfinderQuery(
            operation = "searchTopResultsList",
            hash = SPOTIFY_SEARCH_HASH,
            variables = variables,
            session = session,
        )
        if (searchRoot == null) {
            Log.d(SPOTIFY_LOG_TAG, "Pathfinder search returned null for query='$queryText'")
            return null
        }

        val searchV2 = (searchRoot["data"] as? JsonObject)
            ?.get("searchV2")?.let { it as? JsonObject }
        val topItems = searchV2
            ?.get("topResultsV2")?.let { it as? JsonObject }
            ?.get("itemsV2")?.let { it as? JsonArray }
            .orEmpty()
        val trackItems = searchV2
            ?.get("tracksV2")?.let { it as? JsonObject }
            ?.get("items")?.let { it as? JsonArray }
            .orEmpty()

        val candidates = ArrayList<JsonObject>(topItems.size + trackItems.size)
        for (el in topItems.take(10)) {
            val data = (el as? JsonObject)
                ?.get("item")?.let { it as? JsonObject }
                ?.get("data")?.let { it as? JsonObject }
                ?: continue
            if ((data["__typename"] as? JsonPrimitive)?.content == "Track") {
                candidates.add(data)
            }
        }
        for (el in trackItems.take(10)) {
            val data = (el as? JsonObject)
                ?.get("item")?.let { it as? JsonObject }
                ?.get("data")?.let { it as? JsonObject }
                ?: continue
            candidates.add(data)
        }

        Log.d(SPOTIFY_LOG_TAG, "Query='$queryText' -> ${candidates.size} track candidates")
        val attemptedIds = mutableSetOf<String>()
        val loggedInToken = Spotify.accessToken?.takeIf { it.isNotBlank() }

        for (candidateAlbum in listOf(album.takeIf { it.isNotBlank() }, null).distinct()) {
            for (track in candidates) {
                val trackId = (track["id"] as? JsonPrimitive)?.content
                    ?: (track["uri"] as? JsonPrimitive)?.content?.substringAfter("spotify:track:")
                    ?: continue
                if (!trackId.matches(Regex("[A-Za-z0-9]{22}"))) continue

                val foundTitle = (track["name"] as? JsonPrimitive)?.content
                val artistNames = (track["artists"] as? JsonObject)
                    ?.get("items")?.let { it as? JsonArray }
                    .orEmpty()
                    .mapNotNull { itemObj ->
                        (itemObj as? JsonObject)
                            ?.get("profile")?.let { it as? JsonObject }
                            ?.get("name")?.let { it as? JsonPrimitive }
                            ?.content
                    }
                val foundArtists = artistNames.joinToString(", ")
                val foundAlbum = (track["albumOfTrack"] as? JsonObject)
                    ?.get("name")?.let { it as? JsonPrimitive }
                    ?.content

                if (!matchesSpotifyTrack(
                        title = title,
                        artist = artist,
                        rawArtist = rawArtist,
                        album = candidateAlbum,
                        foundTitle = foundTitle,
                        foundArtist = foundArtists,
                        foundArtistNames = artistNames,
                        foundAlbum = foundAlbum,
                    )
                ) {
                    continue
                }
                if (!attemptedIds.add(trackId)) continue

                val directUrl = if (loggedInToken != null) {
                    fetchLoggedInSpotifyTrackCanvas(trackId, loggedInToken, session)
                } else {
                    null
                }
                val canvasUrl = directUrl ?: fetchPublicSpotifyCanvas(trackId)
                Log.d(
                    SPOTIFY_LOG_TAG,
                    "Matched id=$trackId ('$foundTitle' by '$foundArtists') -> ${if (canvasUrl != null) "CANVAS FOUND" else "NONE"}",
                )
                if (isTrustedSpotifyCanvasUrl(canvasUrl)) {
                    return CanvasArtwork(
                        name = foundTitle ?: title,
                        artist = foundArtists.ifBlank { artist },
                        albumName = foundAlbum ?: album.takeIf { it.isNotBlank() },
                        animated = canvasUrl,
                        videoUrl = canvasUrl,
                    )
                }
            }
        }
        Log.d(SPOTIFY_LOG_TAG, "No canvas found for '$title' - '$artist' (tried ${attemptedIds.size} matched IDs)")
        return null
    }

    private suspend fun fetchLoggedInSpotifyTrackCanvas(
        trackId: String,
        accessToken: String,
        session: SpotifyAnonSession,
    ): String? {
        val loggedSession = session.copy(accessToken = accessToken)
        // Do not retry logged-in canvas queries with an anonymous token on 401; fall through to public indexes.
        val resp = spotifyPathfinderQuery(
            operation = "canvas",
            hash = SPOTIFY_CANVAS_HASH,
            variables = buildJsonObject { put("trackUri", "spotify:track:$trackId") },
            session = loggedSession,
            allowRetry = false,
        ) ?: return null

        return (resp["data"] as? JsonObject)
            ?.get("trackUnion")?.let { it as? JsonObject }
            ?.get("canvas")?.let { it as? JsonObject }
            ?.get("url")?.let { it as? JsonPrimitive }
            ?.content
            ?.takeIf(::isTrustedSpotifyCanvasUrl)
    }

    private suspend fun fetchPublicSpotifyCanvas(trackId: String): String? {
        val spicyBody = httpGetText(
            url = "https://regional.canvasstore.slnode.spicylyrics.org/provider/canvaslist/$trackId",
            headers = mapOf("Accept" to "application/json"),
            userAgent = SPOTIFY_UA,
        )
        if (!spicyBody.isNullOrBlank()) {
            val url = runCatching {
                (json.parseToJsonElement(spicyBody) as? JsonObject)
                    ?.get("data")?.let { it as? JsonObject }
                    ?.get(trackId)?.let { it as? JsonObject }
                    ?.get("url")?.let { it as? JsonPrimitive }
                    ?.content
            }.getOrNull()
            if (isTrustedSpotifyCanvasUrl(url)) return url
        }

        val auraUrl = "https://canvas.auramusic.site/api/canvas"
            .toHttpUrl()
            .newBuilder()
            .addQueryParameter("trackId", trackId)
            .build()
            .toString()
        val auraBody = httpGetText(
            url = auraUrl,
            headers = mapOf("Accept" to "application/json"),
            userAgent = SPOTIFY_UA,
        )
        if (!auraBody.isNullOrBlank()) {
            val url = runCatching {
                (json.parseToJsonElement(auraBody) as? JsonObject)
                    ?.get("canvasUrl")?.let { it as? JsonPrimitive }
                    ?.content
            }.getOrNull()
            if (isTrustedSpotifyCanvasUrl(url)) return url
        }
        return null
    }

    private suspend fun ensureSpotifyAuth(forceRefresh: Boolean): SpotifyAnonSession? =
        spotifyAuthMutex.withLock {
            val now = System.currentTimeMillis()
            val existing = spotifyAnonSession
            if (
                !forceRefresh &&
                existing != null &&
                existing.accessExpiresAtMs - now > 60_000L &&
                now - existing.clientTokenFetchedAtMs < 30 * 60_000L
            ) {
                return@withLock existing
            }

            val deviceId = existing?.deviceId ?: UUID.randomUUID().toString()
            val (accessToken, expiresAtMs) = fetchSpotifyAnonAccessToken() ?: return@withLock null
            val clientToken = fetchSpotifyClientToken(deviceId) ?: return@withLock null

            val fresh = SpotifyAnonSession(
                accessToken = accessToken,
                accessExpiresAtMs = expiresAtMs,
                clientToken = clientToken,
                clientTokenFetchedAtMs = now,
                deviceId = deviceId,
            )
            spotifyAnonSession = fresh
            fresh
        }

    private suspend fun fetchSpotifyAnonAccessToken(): Pair<String, Long>? {
        val builtInCode = generateMetrolistSpotifyTotp(System.currentTimeMillis())
        fetchSpotifyTokenWithTotp(builtInCode, SPOTIFY_TOTP_VERSION)?.let { return it }

        val serverTimeSecForBuiltIn = httpGetText(SPOTIFY_SERVER_TIME_URL, userAgent = SPOTIFY_UA)?.let { st ->
            runCatching {
                json.parseToJsonElement(st).jsonObject["serverTime"]?.jsonPrimitive?.content?.toLongOrNull()
            }.getOrNull()
        }
        if (serverTimeSecForBuiltIn != null) {
            val serverBuiltInCode = generateMetrolistSpotifyTotp(serverTimeSecForBuiltIn * 1000L)
            fetchSpotifyTokenWithTotp(serverBuiltInCode, SPOTIFY_TOTP_VERSION)?.let { return it }
        }

        val gistToken = runCatching {
            val gistBody = httpGetText(SPOTIFY_NUANCE_GIST_URL, userAgent = SPOTIFY_UA) ?: return@runCatching null
            val files = (json.parseToJsonElement(gistBody).jsonObject["files"] as? JsonObject) ?: return@runCatching null
            val content = files.values.firstOrNull()?.jsonObject?.get("content")?.jsonPrimitive?.content ?: return@runCatching null
            val nuances = json.parseToJsonElement(content).jsonArray
            val latest = nuances.mapNotNull { it as? JsonObject }
                .maxByOrNull { it["v"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0 }
                ?: return@runCatching null
            val secret = latest["s"]?.jsonPrimitive?.content ?: return@runCatching null
            val ver = latest["v"]?.jsonPrimitive?.content?.toIntOrNull() ?: return@runCatching null
            val serverTimeSec = httpGetText(SPOTIFY_SERVER_TIME_URL, userAgent = SPOTIFY_UA)?.let { st ->
                runCatching {
                    json.parseToJsonElement(st).jsonObject["serverTime"]?.jsonPrimitive?.content?.toLongOrNull()
                }.getOrNull()
            } ?: (System.currentTimeMillis() / 1000L)
            val code = hotp(base32Decode(secret), serverTimeSec / 30L)
            fetchSpotifyTokenWithTotp(code, ver)
        }.getOrNull()

        return gistToken
    }

    private suspend fun fetchSpotifyTokenWithTotp(code: String, ver: Int): Pair<String, Long>? {
        val url = "$SPOTIFY_TOKEN_URL?reason=init&productType=web-player&totp=$code&totpServer=$code&totpVer=$ver"
        val body = httpGetText(
            url = url,
            headers = mapOf(
                "Accept" to "*/*",
                "Referer" to "https://open.spotify.com/",
            ),
            userAgent = SPOTIFY_UA,
        ) ?: return null
        val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val token = obj["accessToken"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: return null
        val expires = obj["accessTokenExpirationTimestampMs"]?.jsonPrimitive?.content?.toLongOrNull()
            ?: (System.currentTimeMillis() + 30 * 60_000L)
        return token to expires
    }

    private suspend fun fetchSpotifyClientToken(deviceId: String): String? {
        val payload = buildJsonObject {
            put(
                "client_data",
                buildJsonObject {
                    put("client_version", SPOTIFY_APP_VERSION)
                    put("client_id", SPOTIFY_WEB_CLIENT_ID)
                    put(
                        "js_sdk_data",
                        buildJsonObject {
                            put("device_brand", "unknown")
                            put("device_model", "unknown")
                            put("os", "android")
                            put("os_version", "unknown")
                            put("device_id", deviceId)
                            put("device_type", "computer")
                        },
                    )
                },
            )
        }
        val body = httpPostJson(
            url = SPOTIFY_CLIENT_TOKEN_URL,
            jsonBody = payload.toString(),
            headers = mapOf(
                "Accept" to "application/json",
                "Origin" to "https://open.spotify.com",
                "Referer" to "https://open.spotify.com/",
            ),
            userAgent = SPOTIFY_UA,
        ) ?: return null

        return runCatching {
            (json.parseToJsonElement(body) as? JsonObject)
                ?.get("granted_token")?.let { it as? JsonObject }
                ?.get("token")?.let { it as? JsonPrimitive }
                ?.content
                ?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private suspend fun spotifyPathfinderQuery(
        operation: String,
        hash: String,
        variables: JsonObject,
        session: SpotifyAnonSession,
        allowRetry: Boolean = true,
    ): JsonObject? {
        val payload = buildJsonObject {
            put("variables", variables)
            put("operationName", operation)
            put(
                "extensions",
                buildJsonObject {
                    put(
                        "persistedQuery",
                        buildJsonObject {
                            put("version", 1)
                            put("sha256Hash", hash)
                        },
                    )
                },
            )
        }

        val result = httpPostJsonWithStatus(
            url = SPOTIFY_PATHFINDER_URL,
            jsonBody = payload.toString(),
            headers = mapOf(
                "Authorization" to "Bearer ${session.accessToken}",
                "client-token" to session.clientToken,
                "app-platform" to "WebPlayer",
                "spotify-app-version" to SPOTIFY_APP_VERSION,
                "Accept" to "application/json",
                "Accept-Language" to "en",
                "Origin" to "https://open.spotify.com",
                "Referer" to "https://open.spotify.com/",
            ),
            userAgent = SPOTIFY_UA,
        ) ?: return null

        if (result.first == 401 && allowRetry) {
            val refreshed = ensureSpotifyAuth(forceRefresh = true) ?: return null
            return spotifyPathfinderQuery(operation, hash, variables, refreshed, allowRetry = false)
        }
        val text = result.second ?: return null
        return runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
    }

    private fun generateMetrolistSpotifyTotp(nowEpochMillis: Long): String {
        val transformed = SPOTIFY_TOTP_SECRET.mapIndexed { idx, ch -> ch.code xor (idx % 33 + 9) }
        val key = transformed.joinToString("").toByteArray(Charsets.UTF_8)
        return hotp(key, nowEpochMillis / 1000L / 30L)
    }

    private fun hotp(key: ByteArray, counter: Long): String {
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(key, "HmacSHA1"))
        val data = ByteArray(8)
        for (i in 0 until 8) {
            data[7 - i] = ((counter shr (8 * i)) and 0xFF).toByte()
        }
        val digest = mac.doFinal(data)
        val offset = digest[digest.size - 1].toInt() and 0x0F
        val binary = ((digest[offset].toInt() and 0x7F) shl 24) or
            ((digest[offset + 1].toInt() and 0xFF) shl 16) or
            ((digest[offset + 2].toInt() and 0xFF) shl 8) or
            (digest[offset + 3].toInt() and 0xFF)
        return (binary % 1_000_000).toString().padStart(6, '0')
    }

    private fun base32Decode(base32: String): ByteArray {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        var buffer = 0
        var bits = 0
        val output = ArrayList<Byte>()
        for (ch in base32.uppercase(Locale.ROOT)) {
            val value = alphabet.indexOf(ch)
            if (value < 0) continue
            buffer = (buffer shl 5) or value
            bits += 5
            if (bits >= 8) {
                bits -= 8
                output.add(((buffer shr bits) and 0xFF).toByte())
            }
        }
        return output.toByteArray()
    }

    private fun isTrustedSpotifyCanvasUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val parsed = runCatching { url.toHttpUrl() }.getOrNull() ?: return false
        return parsed.isHttps && (parsed.host == "scdn.co" || parsed.host.endsWith(".scdn.co"))
    }

    private fun stripSpotifyTitleNoise(raw: String): String =
        raw.replace(
            Regex(
                """\s*\((?:from|feat\.?|ft\.?|featuring|with|official\s*(?:music\s*)?(?:video|mv|audio|lyric(?:s)?|visualizer)|music\s*video|lyric(?:s)?(?:\s*video)?|audio|visualizer|full\s*(?:song|video)|original\s+motion\s+picture\s+soundtrack|ost)[^)]*\)""",
                RegexOption.IGNORE_CASE,
            ),
            "",
        )
            .replace(
                Regex(
                    """\s*\[(?:from|feat\.?|ft\.?|featuring|with|official|music\s*video|lyric(?:s)?|audio|visualizer|full\s*(?:song|video)|ost)[^]]*]""",
                    RegexOption.IGNORE_CASE,
                ),
                "",
            )
            .replace(
                Regex(
                    """\s*-\s*(?:from|official|music\s*video|lyric(?:s)?|audio|visualizer|full\s*(?:song|video)|original\s+motion\s+picture\s+soundtrack)\b.*$""",
                    RegexOption.IGNORE_CASE,
                ),
                "",
            )
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun matchesSpotifyTrack(
        title: String,
        artist: String,
        rawArtist: String,
        album: String?,
        foundTitle: String?,
        foundArtist: String?,
        foundArtistNames: List<String>,
        foundAlbum: String?,
    ): Boolean {
        fun words(value: String?): Set<String> =
            Normalizer.normalize(value.orEmpty(), Normalizer.Form.NFKD)
                .replace(Regex("\\p{M}+"), "")
                .lowercase(Locale.ROOT)
                .split(Regex("[^\\p{L}\\p{N}]+"))
                .filter { it.isNotBlank() && it !in setOf("feat", "ft", "featuring", "official", "video", "audio", "topic", "vevo") }
                .toSet()

        fun similarity(left: Set<String>, right: Set<String>): Double {
            if (left.isEmpty() || right.isEmpty()) return 0.0
            return left.intersect(right).size.toDouble() / maxOf(left.size, right.size)
        }

        val reqPrimaryArtist = words(artist)
        val reqAllArtist = words(rawArtist.substringBefore(" • "))
        val foundAllArtist = words(foundArtist)
        val foundArtistSets = foundArtistNames.map(::words).filter { it.isNotEmpty() }
        if (reqPrimaryArtist.isEmpty() && reqAllArtist.isEmpty()) return false

        val artistMatch =
            (reqPrimaryArtist.isNotEmpty() && foundArtistSets.any { it == reqPrimaryArtist }) ||
                (reqPrimaryArtist.isNotEmpty() && reqPrimaryArtist.intersect(foundAllArtist).size.toDouble() / reqPrimaryArtist.size >= 0.7) ||
                (reqAllArtist.isNotEmpty() && foundArtistSets.any { fSet -> reqAllArtist.containsAll(fSet) })

        if (!artistMatch) return false

        val reqTitleWords = words(stripSpotifyTitleNoise(title)).ifEmpty { words(title) }
        val foundTitleWords = words(stripSpotifyTitleNoise(foundTitle.orEmpty())).ifEmpty { words(foundTitle) }
        val titleSim = similarity(reqTitleWords, foundTitleWords)
        if (titleSim < 0.7) return false

        return album.isNullOrBlank() ||
            foundAlbum.isNullOrBlank() ||
            similarity(words(album), words(foundAlbum)) >= 0.45
    }

    private suspend fun httpPostJson(
        url: String,
        jsonBody: String,
        headers: Map<String, String> = emptyMap(),
        userAgent: String = BROWSER_UA,
    ): String? = httpPostJsonWithStatus(url, jsonBody, headers, userAgent)?.second

    private suspend fun httpPostJsonWithStatus(
        url: String,
        jsonBody: String,
        headers: Map<String, String> = emptyMap(),
        userAgent: String = BROWSER_UA,
    ): Pair<Int, String?>? {
        return try {
            val reqBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .post(jsonBody.toByteArray(Charsets.UTF_8).toRequestBody("application/json".toMediaType()))
            headers.forEach { (k, v) -> reqBuilder.header(k, v) }
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.d(SPOTIFY_LOG_TAG, "POST $url -> HTTP ${resp.code}")
                }
                resp.code to if (resp.isSuccessful) resp.body?.string() else null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(SPOTIFY_LOG_TAG, "POST failed for $url: ${e::class.simpleName}")
            null
        }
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

    // ── Metrolist-style YouTube Music Video Canvas (Logged-in + Guest, Counterpart + OMV Search, ATV skip) ──
    private const val YT_MUSIC_NEXT_URL = "https://music.youtube.com/youtubei/v1/next?prettyPrint=false"
    private const val YT_MUSIC_SEARCH_URL = "https://music.youtube.com/youtubei/v1/search?prettyPrint=false"
    private const val YT_MUSIC_VIDEO_FILTER_PARAMS = "EgWKAQIQAWoKEAkQChAFEAMQBA=="

    private suspend fun fetchYouTubeVideoCanvas(
        videoId: String,
        title: String,
        artist: String,
        rawArtist: String,
        quality: YouTubeCanvasQuality,
    ): CanvasArtwork? = withTimeoutOrNull(8_500L) {
        if (videoId.isBlank()) return@withTimeoutOrNull null

        coroutineScope {
            // Run authoritative /next counterpart lookup and OMV search in parallel so ATV tracks
            // never stall on sequential HTTP round-trips before resolving the music video stream.
            val counterpartDeferred = async { findYouTubeMusicVideoCounterpart(videoId) }
            val searchDeferred = async {
                searchOfficialYouTubeMusicVideos(
                    sourceVideoId = videoId,
                    title = title,
                    artist = artist,
                    rawArtist = rawArtist,
                )
            }

            val counterpart = counterpartDeferred.await()
            if (counterpart != null) {
                val targetId = if (counterpart.second) videoId else counterpart.first
                searchDeferred.cancel()
                val resolved = YTPlayerUtils.resolveVideoCanvasStream(
                    videoId = targetId,
                    maxHeight = quality.maxHeight,
                    skipAudioTrackOnly = true,
                )
                if (resolved != null) {
                    return@coroutineScope CanvasArtwork(
                        name = resolved.title ?: title.takeIf { it.isNotBlank() },
                        artist = resolved.author ?: artist.takeIf { it.isNotBlank() },
                        animated = resolved.streamUrl,
                        videoUrl = resolved.streamUrl,
                    )
                }
            }

            // No authoritative counterpart: try current videoId (succeeds immediately if already an OMV;
            // skips quickly if ATV), then consume the already-running OMV search candidates.
            val directVideo = YTPlayerUtils.resolveVideoCanvasStream(
                videoId = videoId,
                maxHeight = quality.maxHeight,
                skipAudioTrackOnly = true,
            )
            if (directVideo != null) {
                searchDeferred.cancel()
                return@coroutineScope CanvasArtwork(
                    name = directVideo.title ?: title.takeIf { it.isNotBlank() },
                    artist = directVideo.author ?: artist.takeIf { it.isNotBlank() },
                    animated = directVideo.streamUrl,
                    videoUrl = directVideo.streamUrl,
                )
            }

            val searchCandidates = runCatching { searchDeferred.await() }.getOrDefault(emptyList())
            for (candidateId in searchCandidates.take(2)) {
                val resolved = YTPlayerUtils.resolveVideoCanvasStream(
                    videoId = candidateId,
                    maxHeight = quality.maxHeight,
                    skipAudioTrackOnly = true,
                )
                if (resolved != null) {
                    return@coroutineScope CanvasArtwork(
                        name = resolved.title ?: title.takeIf { it.isNotBlank() },
                        artist = resolved.author ?: artist.takeIf { it.isNotBlank() },
                        animated = resolved.streamUrl,
                        videoUrl = resolved.streamUrl,
                    )
                }
            }
            null
        }
    }

    private fun buildYouTubeMusicWebHeaders(includeAuth: Boolean): Map<String, String> =
        buildMap {
            put("Accept", "application/json")
            put("Origin", YouTubeClient.ORIGIN_YOUTUBE_MUSIC)
            put("Referer", YouTubeClient.REFERER_YOUTUBE_MUSIC)
            YouTube.visitorData?.takeIf { it.isNotBlank() }?.let { put("X-Goog-Visitor-Id", it) }
            if (includeAuth) {
                val cookie = YouTube.cookie?.takeIf { it.isNotBlank() }
                if (cookie != null) {
                    put("Cookie", cookie)
                    val sapisid = parseCookieString(cookie)["SAPISID"]?.takeIf { it.isNotBlank() }
                    if (sapisid != null) {
                        val ts = System.currentTimeMillis() / 1000L
                        val input = "$ts $sapisid ${YouTubeClient.ORIGIN_YOUTUBE_MUSIC}"
                        val hash = MessageDigest.getInstance("SHA-1")
                            .digest(input.toByteArray(Charsets.UTF_8))
                            .joinToString("") { "%02x".format(it) }
                        put("Authorization", "SAPISIDHASH ${ts}_$hash")
                        put("X-Origin", YouTubeClient.ORIGIN_YOUTUBE_MUSIC)
                    }
                }
            }
        }

    private suspend fun findYouTubeMusicVideoCounterpart(sourceVideoId: String): Pair<String, Boolean>? {
        val hl = YouTube.locale.hl.ifBlank { "en" }
        val gl = YouTube.locale.gl.ifBlank { "US" }
        val payload = buildJsonObject {
            put(
                "context",
                buildJsonObject {
                    put(
                        "client",
                        buildJsonObject {
                            put("clientName", YouTubeClient.WEB_REMIX.clientName)
                            put("clientVersion", YouTubeClient.WEB_REMIX.clientVersion)
                            put("hl", hl)
                            put("gl", gl)
                        },
                    )
                },
            )
            put("videoId", sourceVideoId)
            put("playlistId", "RDAMVM$sourceVideoId")
            put("isAudioOnly", true)
            put("enablePersistentPlaylistPanel", true)
        }

        val body = httpPostJson(
            url = YT_MUSIC_NEXT_URL,
            jsonBody = payload.toString(),
            headers = buildYouTubeMusicWebHeaders(includeAuth = true),
            userAgent = YouTubeClient.WEB_REMIX.userAgent,
        ) ?: return null

        val root = runCatching { json.parseToJsonElement(body) }.getOrNull() ?: return null
        return extractCounterpartVideoId(root, sourceVideoId)
    }

    private fun extractCounterpartVideoId(root: JsonElement, sourceVideoId: String): Pair<String, Boolean>? {
        fun panelVideoId(holder: JsonObject?): String? =
            (holder?.get("playlistPanelVideoRenderer") as? JsonObject)
                ?.get("videoId")?.let { it as? JsonPrimitive }
                ?.contentOrNull
                ?.takeIf { it.isNotBlank() }

        fun findMusicVideoType(el: JsonElement?): String? = when (el) {
            is JsonObject -> {
                (el["musicVideoType"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: el.values.firstNotNullOfOrNull { findMusicVideoType(it) }
            }
            is JsonArray -> el.firstNotNullOfOrNull { findMusicVideoType(it) }
            else -> null
        }

        fun walk(el: JsonElement): Pair<String, Boolean>? {
            when (el) {
                is JsonObject -> {
                    val wrapper = el["playlistPanelVideoWrapperRenderer"] as? JsonObject
                    if (wrapper != null) {
                        val primaryHolder = wrapper["primaryRenderer"] as? JsonObject
                        val primaryId = panelVideoId(primaryHolder)
                        val counterparts = wrapper["counterpart"] as? JsonArray
                        if (primaryId != null && counterparts != null) {
                            for (entry in counterparts) {
                                val cp = entry as? JsonObject ?: continue
                                val cpHolder = cp["counterpartRenderer"] as? JsonObject
                                val cpId = panelVideoId(cpHolder) ?: continue
                                if (primaryId == sourceVideoId && cpId != sourceVideoId) {
                                    val targetType = findMusicVideoType(cpHolder)
                                    val isAtv = targetType?.equals("MUSIC_VIDEO_TYPE_ATV", ignoreCase = true) == true
                                    return cpId to isAtv
                                }
                                if (cpId == sourceVideoId && primaryId != sourceVideoId) {
                                    val targetType = findMusicVideoType(primaryHolder)
                                    val isAtv = targetType?.equals("MUSIC_VIDEO_TYPE_ATV", ignoreCase = true) == true
                                    return primaryId to isAtv
                                }
                            }
                        }
                    }
                    for (v in el.values) {
                        walk(v)?.let { return it }
                    }
                }
                is JsonArray -> {
                    for (item in el) {
                        walk(item)?.let { return it }
                    }
                }
                else -> Unit
            }
            return null
        }
        return walk(root)
    }

    private suspend fun searchOfficialYouTubeMusicVideos(
        sourceVideoId: String,
        title: String,
        artist: String,
        rawArtist: String,
    ): List<String> {
        if (title.isBlank() || artist.isBlank()) return emptyList()

        val hl = YouTube.locale.hl.ifBlank { "en" }
        val gl = YouTube.locale.gl.ifBlank { "US" }
        val cleanQueryTitle = stripSpotifyTitleNoise(title).ifBlank { title }
        val queries = listOf(
            "$cleanQueryTitle $artist official video",
            "$cleanQueryTitle $artist",
        ).distinct()

        val blockedNoise = Regex(
            """\b(?:lyric(?:s)?|lirik|terjemahan|audio\s*only|karaoke|instrumental|slowed|reverb|sped\s*up|nightcore|reaction|tutorial|cover|8d\s*audio|live\s+in|concert|whatsapp\s*status|mashup|lofi|lo-fi|shorts?)\b""",
            RegexOption.IGNORE_CASE,
        )
        val reqHasNoise = blockedNoise.containsMatchIn(title)

        fun normWords(s: String): Set<String> =
            Normalizer.normalize(s, Normalizer.Form.NFKD)
                .replace(Regex("\\p{M}+"), "")
                .lowercase(Locale.ROOT)
                .split(Regex("[^\\p{L}\\p{N}]+"))
                .filter {
                    it.isNotBlank() &&
                        it !in setOf("official", "music", "video", "mv", "full", "song", "hd", "4k", "feat", "ft", "vevo", "topic")
                }
                .toSet()

        fun parseDurationSec(sub: String): Int? {
            val m = Regex("""\b(\d{1,2}):(\d{2})(?::(\d{2}))?\b""").find(sub) ?: return null
            val g1 = m.groupValues[1].toIntOrNull() ?: return null
            val g2 = m.groupValues[2].toIntOrNull() ?: return null
            val g3 = m.groupValues[3].toIntOrNull()
            return if (g3 != null) g1 * 3600 + g2 * 60 + g3 else g1 * 60 + g2
        }

        val reqTitleWords = normWords(cleanQueryTitle).ifEmpty { normWords(title) }
        val reqArtistWords = normWords(artist).ifEmpty { normWords(rawArtist) }
        if (reqTitleWords.isEmpty() || reqArtistWords.isEmpty()) return emptyList()

        val scored = LinkedHashMap<String, Double>()

        for (query in queries) {
            val payload = buildJsonObject {
                put(
                    "context",
                    buildJsonObject {
                        put(
                            "client",
                            buildJsonObject {
                                put("clientName", YouTubeClient.WEB_REMIX.clientName)
                                put("clientVersion", YouTubeClient.WEB_REMIX.clientVersion)
                                put("hl", hl)
                                put("gl", gl)
                            },
                        )
                    },
                )
                put("query", query)
                put("params", YT_MUSIC_VIDEO_FILTER_PARAMS)
            }

            val body = httpPostJson(
                url = YT_MUSIC_SEARCH_URL,
                jsonBody = payload.toString(),
                headers = buildYouTubeMusicWebHeaders(includeAuth = false),
                userAgent = YouTubeClient.WEB_REMIX.userAgent,
            ) ?: continue

            val root = runCatching { json.parseToJsonElement(body) }.getOrNull() ?: continue
            val candidates = ArrayList<Triple<String, String, String>>()

            fun runsText(obj: JsonObject?): String =
                (obj?.get("runs") as? JsonArray)
                    .orEmpty()
                    .mapNotNull { (it as? JsonObject)?.get("text")?.let { t -> (t as? JsonPrimitive)?.contentOrNull } }
                    .joinToString("")
                    .trim()

            fun collect(el: JsonElement) {
                when (el) {
                    is JsonObject -> {
                        val renderer = el["musicResponsiveListItemRenderer"] as? JsonObject
                        if (renderer != null) {
                            val vid = (renderer["playlistItemData"] as? JsonObject)
                                ?.get("videoId")?.let { it as? JsonPrimitive }?.contentOrNull
                                ?: (renderer["overlay"] as? JsonObject)
                                    ?.get("musicItemThumbnailOverlayRenderer")?.let { it as? JsonObject }
                                    ?.get("content")?.let { it as? JsonObject }
                                    ?.get("musicPlayButtonRenderer")?.let { it as? JsonObject }
                                    ?.get("playNavigationEndpoint")?.let { it as? JsonObject }
                                    ?.get("watchEndpoint")?.let { it as? JsonObject }
                                    ?.get("videoId")?.let { it as? JsonPrimitive }?.contentOrNull
                            if (!vid.isNullOrBlank() && vid != sourceVideoId) {
                                val cols = renderer["flexColumns"] as? JsonArray
                                val col0 = (cols?.getOrNull(0) as? JsonObject)
                                    ?.get("musicResponsiveListItemFlexColumnRenderer")?.let { it as? JsonObject }
                                    ?.get("text") as? JsonObject
                                val col1 = (cols?.getOrNull(1) as? JsonObject)
                                    ?.get("musicResponsiveListItemFlexColumnRenderer")?.let { it as? JsonObject }
                                    ?.get("text") as? JsonObject
                                val foundTitle = runsText(col0)
                                val foundSub = runsText(col1)
                                if (foundTitle.isNotBlank()) {
                                    candidates.add(Triple(vid, foundTitle, foundSub))
                                }
                            }
                        }
                        el.values.forEach(::collect)
                    }
                    is JsonArray -> el.forEach(::collect)
                    else -> Unit
                }
            }
            collect(root)

            for ((vid, foundTitle, foundSub) in candidates.take(10)) {
                if (!reqHasNoise && blockedNoise.containsMatchIn(foundTitle)) continue
                val durSec = parseDurationSec(foundSub)
                if (durSec != null && (durSec < 60 || durSec > 720)) continue

                val fTitleWords = normWords(stripSpotifyTitleNoise(foundTitle)).ifEmpty { normWords(foundTitle) }
                val fCombinedArtist = normWords("$foundSub $foundTitle")
                val titleOverlap = reqTitleWords.intersect(fTitleWords).size.toDouble() / reqTitleWords.size
                val artistOverlap = reqArtistWords.intersect(fCombinedArtist).size.toDouble() / reqArtistWords.size
                if (titleOverlap < 0.7 || artistOverlap < 0.65) continue

                var score = titleOverlap * 2.0 + artistOverlap * 1.5
                if (Regex("""\bofficial\s*(?:music\s*)?video\b""", RegexOption.IGNORE_CASE).containsMatchIn(foundTitle)) {
                    score += 0.8
                }
                if (Regex("""\b\d+(?:\.\d+)?[MB]\s*views\b""", RegexOption.IGNORE_CASE).containsMatchIn(foundSub)) {
                    score += 0.5
                }
                val prev = scored[vid]
                if (prev == null || score > prev) {
                    scored[vid] = score
                }
            }

            if (scored.values.any { it >= 3.8 }) break
        }

        return scored.entries.sortedByDescending { it.value }.map { it.key }
    }

    private suspend fun fetchAppleMusicAnimatedCover(
        song: String,
        artist: String,
        album: String,
        preferTall: Boolean,
        resolution: AnimatedCoverResolution,
    ): CanvasArtwork? {
        if (song.isBlank() && album.isBlank()) return null
        val (collectionId, token) = coroutineScope {
            val idDeferred = async { searchAppleCollectionId(song, artist, album) }
            val tokenDeferred = async { getAppleMusicDevToken() }
            idDeferred.await() to tokenDeferred.await()
        }
        if (collectionId == null || token == null) return null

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
        val fallbackResolved = fallbackMaster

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
        userAgent: String = BROWSER_UA,
    ): String? {
        return try {
            val reqBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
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
        raw.substringBefore(" • ")
            .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""VEVO$""", RegexOption.IGNORE_CASE), "")
            .split(
                Regex("""(?:\s*,\s*|\s*&\s*|\s+×\s+|\s+x\s+|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b|\bwith\b)""", RegexOption.IGNORE_CASE),
                limit = 2,
            ).firstOrNull().orEmpty().replace(Regex("""\s+"""), " ").trim()

    private fun normalizeForMatch(raw: String): String =
        raw.lowercase().replace(Regex("""[^\p{L}\p{N}]+"""), " ").trim()
}
