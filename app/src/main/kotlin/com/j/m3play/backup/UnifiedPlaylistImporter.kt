/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.backup

import kotlinx.coroutines.withTimeoutOrNull

import java.util.concurrent.ConcurrentHashMap

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.j.m3play.db.MusicDatabase
import com.j.m3play.db.entities.ArtistEntity
import com.j.m3play.db.entities.PlaylistEntity
import com.j.m3play.db.entities.PlaylistSongMap
import com.j.m3play.db.entities.SongArtistMap
import com.j.m3play.db.entities.SongEntity
import com.j.m3play.innertube.YouTube
import com.j.m3play.innertube.models.SongItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.jsoup.Jsoup
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDateTime
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

data class ImportTrackCandidate(
    val title: String,
    val artist: String = "",
    val album: String? = null,
    val durationSeconds: Int? = null,
    val videoId: String? = null,
)

data class ParsedExternalPlaylist(
    val source: String,
    val title: String,
    val coverUrl: String? = null,
    val browseId: String? = null,
    val directSongs: List<SongItem> = emptyList(),
    val tracks: List<ImportTrackCandidate> = emptyList(),
)

data class PlaylistImportSummary(
    val source: String,
    val playlistName: String,
    val totalTracks: Int,
    val matchedTracks: Int,
    val unmatchedSample: List<String> = emptyList(),
)

object UnifiedPlaylistImporter {
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    private const val MAX_HTTP_BYTES = 8 * 1024 * 1024
    private const val MAX_FILE_BYTES = 16 * 1024 * 1024
    private const val MAX_TRACKS = 2000

    private val YOUTUBE_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
    private val YOUTUBE_URL_ID_REGEX =
        Regex("""(?:youtube\.com/watch\?[^#\s]*v=|youtu\.be/|music\.youtube\.com/watch\?[^#\s]*v=)([A-Za-z0-9_-]{11})""")
    private val YOUTUBE_LIST_REGEX =
        Regex("""[?&]list=([A-Za-z0-9_-]+)""")
    private val YOUTUBE_BARE_LIST_REGEX =
        Regex("""^(?:(?:VL)?(?:PL|UU|LL|FL|WL|HL|RD|TL)|OLAK5uy_)[A-Za-z0-9_-]{8,}$""", RegexOption.IGNORE_CASE)

    private val SPOTIFY_PLAYLIST_REGEX = Regex("""spotify\.com/(?:[a-zA-Z0-9_-]+/)?playlist/([a-zA-Z0-9]+)""")
    private val SPOTIFY_ALBUM_REGEX = Regex("""spotify\.com/(?:[a-zA-Z0-9_-]+/)?album/([a-zA-Z0-9]+)""")
    private val SPOTIFY_URI_REGEX = Regex("""spotify:(playlist|album):([a-zA-Z0-9]+)""")
    private val SPOTIFY_SHORT_REGEX = Regex("""https?://spotify\.link/[A-Za-z0-9]+""", RegexOption.IGNORE_CASE)

    private val APPLE_PLAYLIST_REGEX =
        Regex("""music\.apple\.com(?:/([a-z]{2}))?/playlist/(?:[^/]+/)?(pl\.[a-zA-Z0-9_-]+)""", RegexOption.IGNORE_CASE)
    private val APPLE_ALBUM_REGEX =
        Regex("""music\.apple\.com(?:/([a-z]{2}))?/album/(?:[^/]+/)?(\d+)""", RegexOption.IGNORE_CASE)
    private val APPLE_BARE_PL_REGEX = Regex("""^(pl\.[a-zA-Z0-9_-]+)$""", RegexOption.IGNORE_CASE)

    private val DEEZER_PLAYLIST_REGEX = Regex("""deezer\.com(?:/[a-z]{2})?/playlist/(\d+)""", RegexOption.IGNORE_CASE)
    private val DEEZER_ALBUM_REGEX = Regex("""deezer\.com(?:/[a-z]{2})?/album/(\d+)""", RegexOption.IGNORE_CASE)

    private val TIDAL_PLAYLIST_REGEX = Regex("""tidal\.com(?:/browse)?/playlist/([a-f0-9-]+)""", RegexOption.IGNORE_CASE)
    private val TIDAL_ALBUM_REGEX = Regex("""tidal\.com(?:/browse)?/album/(\d+)""", RegexOption.IGNORE_CASE)
    private val TIDAL_TRACK_REGEX = Regex("""tidal\.com(?:/browse)?/track/(\d+)""", RegexOption.IGNORE_CASE)

    private val AMAZON_URL_REGEX =
        Regex("""https?://(music\.amazon\.[a-z.]+)/(?:[^/]+/)?(user-playlists|userplaylists|playlists|albums)/([A-Z0-9]{10,}|[a-f0-9-]+)""", RegexOption.IGNORE_CASE)
    private val AMAZON_ASIN_REGEX = Regex("""^B0[A-Z0-9]{8}$""")

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun importFromLink(
        database: MusicDatabase,
        rawInput: String,
        customName: String?,
        onProgress: (step: String, percent: Int, indeterminate: Boolean) -> Unit,
    ): PlaylistImportSummary = withContext(Dispatchers.IO) {
        val input = rawInput.trim()
        require(input.isNotBlank()) { "Please paste a playlist or album link." }

        onProgress("Fetching playlist metadata...", 8, true)
        val parsed = fetchExternalPlaylist(input, onProgress)
        val finalTitle = customName?.trim()?.takeIf(String::isNotBlank) ?: parsed.title.ifBlank { "Imported playlist" }
        resolveAndSave(database, parsed.copy(title = finalTitle), onProgress)
    }

    suspend fun importFromFile(
        context: Context,
        database: MusicDatabase,
        uri: Uri,
        onProgress: (step: String, percent: Int, indeterminate: Boolean) -> Unit,
    ): PlaylistImportSummary = withContext(Dispatchers.IO) {
        onProgress("Reading playlist file...", 10, true)
        val fileName = resolveDisplayName(context, uri)
        val defaultTitle = fileName?.substringBeforeLast('.')?.trim()?.takeIf(String::isNotBlank) ?: "Imported playlist"
        val content = readTextFromUri(context, uri)
        val parsed = parseTextContent(content, defaultTitle, fileName)
        require(parsed.tracks.isNotEmpty()) { "No tracks were recognized in this file." }
        resolveAndSave(database, parsed, onProgress)
    }

    suspend fun importParsedPlaylists(
        database: MusicDatabase,
        playlists: List<ParsedExternalPlaylist>,
        onProgress: (step: String, percent: Int, indeterminate: Boolean) -> Unit,
    ): PlaylistImportSummary = withContext(Dispatchers.IO) {
        require(playlists.isNotEmpty()) { "No playlists selected." }
        if (playlists.size == 1) {
            return@withContext resolveAndSave(database, playlists.first(), onProgress)
        }

        var totalTracks = 0
        var totalMatched = 0
        val unmatched = mutableListOf<String>()
        val importedNames = mutableListOf<String>()
        val totalPlaylists = playlists.size

        playlists.forEachIndexed { idx, parsed ->
            val basePct = (idx * 100) / totalPlaylists
            val spanPct = 100 / totalPlaylists
            val summary =
                resolveAndSave(database, parsed) { step, innerPct, ind ->
                    val scaled = (basePct + (innerPct * spanPct) / 100).coerceIn(0, 99)
                    onProgress("[${idx + 1}/$totalPlaylists] ${parsed.title}: $step", scaled, ind)
                }
            totalTracks += summary.totalTracks
            totalMatched += summary.matchedTracks
            unmatched += summary.unmatchedSample
            importedNames += summary.playlistName
        }

        onProgress("Import complete", 100, false)
        PlaylistImportSummary(
            source = playlists.first().source,
            playlistName = "${importedNames.size} playlists (${importedNames.take(3).joinToString(", ")}" +
                if (importedNames.size > 3) "…)" else ")",
            totalTracks = totalTracks,
            matchedTracks = totalMatched,
            unmatchedSample = unmatched.take(15),
        )
    }

    suspend fun importFromText(
        database: MusicDatabase,
        rawText: String,
        customName: String?,
        onProgress: (step: String, percent: Int, indeterminate: Boolean) -> Unit,
    ): PlaylistImportSummary = withContext(Dispatchers.IO) {
        val text = rawText.trim()
        require(text.isNotBlank()) { "Please paste at least one track." }
        onProgress("Parsing track list...", 10, true)
        val defaultTitle = customName?.trim()?.takeIf(String::isNotBlank) ?: "Imported playlist"
        val parsed = parseTextContent(text, defaultTitle, null)
        require(parsed.tracks.isNotEmpty()) { "No tracks were recognized in the pasted text." }
        val finalTitle = customName?.trim()?.takeIf(String::isNotBlank) ?: parsed.title
        resolveAndSave(database, parsed.copy(title = finalTitle), onProgress)
    }

    // ------------------------------------------------------------------
    // Platform routing
    // ------------------------------------------------------------------
    private suspend fun fetchExternalPlaylist(
        rawInput: String,
        onProgress: (step: String, percent: Int, indeterminate: Boolean) -> Unit,
    ): ParsedExternalPlaylist {
        var input = rawInput.trim()

        // Resolve common short share links (spotify.link, deezer.page.link, link.tospotify, etc.)
        if (
            SPOTIFY_SHORT_REGEX.containsMatchIn(input) ||
            input.contains("deezer.page.link", ignoreCase = true) ||
            input.contains("link.deezer.com", ignoreCase = true) ||
            input.contains("amzn.", ignoreCase = true)
        ) {
            onProgress("Resolving short link...", 10, true)
            resolveRedirectUrl(input)?.let { input = it }
        }

        // 1. YouTube / YouTube Music
        val ytListId =
            YOUTUBE_LIST_REGEX.find(input)?.groupValues?.get(1)
                ?: YOUTUBE_BARE_LIST_REGEX.find(input)?.value
        if (ytListId != null && (input.contains("youtube.", ignoreCase = true) || input.contains("youtu.be", ignoreCase = true) || YOUTUBE_BARE_LIST_REGEX.matches(input))) {
            return fetchYouTubePlaylist(ytListId, onProgress)
        }

        // 2. Spotify
        val spotifyTarget = parseSpotifyTarget(input)
        if (spotifyTarget != null) {
            return fetchSpotify(spotifyTarget.first, spotifyTarget.second, onProgress)
        }

        // 3. Apple Music
        val appleTarget = parseAppleTarget(input)
        if (appleTarget != null) {
            return fetchAppleMusic(appleTarget.first, appleTarget.second, appleTarget.third, onProgress)
        }

        // 4. Deezer
        DEEZER_PLAYLIST_REGEX.find(input)?.groupValues?.get(1)?.let { id ->
            return fetchDeezer("playlist", id, onProgress)
        }
        DEEZER_ALBUM_REGEX.find(input)?.groupValues?.get(1)?.let { id ->
            return fetchDeezer("album", id, onProgress)
        }

        // 5. Tidal
        TIDAL_PLAYLIST_REGEX.find(input)?.groupValues?.get(1)?.let { id ->
            return fetchTidal("playlists", id, isAlbum = false, onProgress = onProgress)
        }
        TIDAL_ALBUM_REGEX.find(input)?.groupValues?.get(1)?.let { id ->
            return fetchTidal("albums", id, isAlbum = true, onProgress = onProgress)
        }
        TIDAL_TRACK_REGEX.find(input)?.groupValues?.get(1)?.let { id ->
            return fetchTidal("tracks", id, isAlbum = false, onProgress = onProgress)
        }

        // 6. Amazon Music
        AMAZON_URL_REGEX.find(input)?.let { m ->
            val host = m.groupValues[1]
            val kind = m.groupValues[2].lowercase()
            val id = m.groupValues[3]
            return fetchAmazonMusic(host, id, isAlbum = kind == "albums", onProgress = onProgress)
        }
        if (AMAZON_ASIN_REGEX.matches(input)) {
            return fetchAmazonMusic("music.amazon.com", input, isAlbum = true, onProgress = onProgress)
        }

        throw IllegalArgumentException(
            "Unsupported link. Supported: Spotify, Apple Music, YouTube Music, Deezer, Tidal, and Amazon Music.",
        )
    }

    // ------------------------------------------------------------------
    // 1. YouTube / YouTube Music
    // ------------------------------------------------------------------
    private suspend fun fetchYouTubePlaylist(
        rawId: String,
        onProgress: (step: String, percent: Int, indeterminate: Boolean) -> Unit,
    ): ParsedExternalPlaylist {
        val cleanId = rawId.removePrefix("VL")
        onProgress("Loading YouTube Music playlist...", 20, true)
        val page = YouTube.playlist(cleanId).getOrThrow()
        val songs = LinkedHashMap<String, SongItem>()
        page.songs.forEach { songs[it.id] = it }

        var continuation = page.songsContinuation ?: page.continuation
        var pagesFetched = 0
        while (!continuation.isNullOrBlank() && songs.size < MAX_TRACKS && pagesFetched < 30) {
            onProgress("Loading tracks (${songs.size} loaded)...", 35, true)
            val next = YouTube.playlistContinuation(continuation).getOrNull() ?: break
            next.songs.forEach { songs[it.id] = it }
            continuation = next.continuation
            pagesFetched++
        }

        require(songs.isNotEmpty()) { "No playable tracks found in this YouTube playlist." }
        return ParsedExternalPlaylist(
            source = "YouTube Music",
            title = page.playlist.title.ifBlank { "YouTube Playlist" },
            coverUrl = page.playlist.thumbnail,
            browseId = cleanId,
            directSongs = songs.values.toList(),
        )
    }

    // ------------------------------------------------------------------
    // 2. Spotify (Embed __NEXT_DATA__ + Web API pagination for >100 tracks)
    // ------------------------------------------------------------------
    private fun parseSpotifyTarget(input: String): Pair<String, String>? {
        SPOTIFY_PLAYLIST_REGEX.find(input)?.groupValues?.get(1)?.let { return "playlist" to it }
        SPOTIFY_ALBUM_REGEX.find(input)?.groupValues?.get(1)?.let { return "album" to it }
        SPOTIFY_URI_REGEX.find(input)?.let { return it.groupValues[1] to it.groupValues[2] }
        return null
    }

    private fun fetchSpotify(
        type: String,
        id: String,
        onProgress: (step: String, percent: Int, indeterminate: Boolean) -> Unit,
    ): ParsedExternalPlaylist {
        onProgress("Fetching Spotify $type...", 18, true)
        val embedHtml =
            httpGetText(
                "https://open.spotify.com/embed/$type/$id",
                headers = mapOf("Accept" to "text/html"),
            )
        val nextData =
            Regex("""<script id="__NEXT_DATA__"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
                .find(embedHtml)
                ?.groupValues
                ?.get(1)
                ?: throw IllegalStateException("Could not read Spotify embed data. Make sure the playlist is public.")

        val state =
            json.parseToJsonElement(nextData)
                .jsonObject["props"]?.jsonObject
                ?.get("pageProps")?.jsonObject
                ?.get("state")?.jsonObject
                ?: throw IllegalStateException("Spotify metadata not found.")

        val entity =
            state["data"]?.jsonObject?.get("entity")?.jsonObject
                ?: throw IllegalStateException("Spotify entity metadata missing.")

        val title =
            (entity["name"] ?: entity["title"])?.jsonPrimitive?.contentOrNull?.trim()
                ?.takeIf(String::isNotBlank)
                ?: if (type == "album") "Spotify Album" else "Spotify Playlist"
        val coverUrl =
            entity["coverArt"]?.jsonObject
                ?.get("sources")?.jsonArray
                ?.firstOrNull()?.jsonObject
                ?.get("url")?.jsonPrimitive?.contentOrNull
        val albumName = title.takeIf { type == "album" }

        val tracks = mutableListOf<ImportTrackCandidate>()
        val trackList = entity["trackList"] as? JsonArray ?: JsonArray(emptyList())
        for (el in trackList) {
            val obj = el as? JsonObject ?: continue
            val tTitle = obj["title"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank) ?: continue
            val tArtist = obj["subtitle"]?.jsonPrimitive?.contentOrNull?.replace('\u00A0', ' ')?.trim().orEmpty()
            val durSec = obj["duration"]?.jsonPrimitive?.longOrNull?.let { (it / 1000L).toInt() }?.takeIf { it > 0 }
            tracks += ImportTrackCandidate(title = tTitle, artist = tArtist, album = albumName, durationSeconds = durSec)
        }

        // Paginate beyond 100 tracks if Spotify embed exposed a guest access token
        if (type == "playlist" && trackList.size >= 100) {
            val accessToken =
                state["settings"]?.jsonObject
                    ?.get("session")?.jsonObject
                    ?.get("accessToken")?.jsonPrimitive?.contentOrNull
            if (!accessToken.isNullOrBlank()) {
                var offset = trackList.size
                while (tracks.size < MAX_TRACKS) {
                    onProgress("Loading Spotify tracks (${tracks.size} loaded)...", 28, true)
                    val pageBody =
                        runCatching {
                            httpGetText(
                                "https://api.spotify.com/v1/playlists/$id/tracks?offset=$offset&limit=100",
                                headers = mapOf(
                                    "Authorization" to "Bearer $accessToken",
                                    "Origin" to "https://open.spotify.com",
                                    "Referer" to "https://open.spotify.com/",
                                ),
                            )
                        }.getOrNull() ?: break
                    val pageObj = runCatching { json.parseToJsonElement(pageBody).jsonObject }.getOrNull() ?: break
                    val items = pageObj["items"] as? JsonArray ?: break
                    if (items.isEmpty()) break
                    for (item in items) {
                        val tr = (item as? JsonObject)?.get("track") as? JsonObject ?: continue
                        val tTitle = tr["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank) ?: continue
                        val tArtist =
                            (tr["artists"] as? JsonArray)
                                ?.mapNotNull { (it as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull?.trim() }
                                ?.joinToString(", ")
                                .orEmpty()
                        val tAlbum = (tr["album"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull
                        val durSec = tr["duration_ms"]?.jsonPrimitive?.longOrNull?.let { (it / 1000L).toInt() }?.takeIf { it > 0 }
                        tracks += ImportTrackCandidate(title = tTitle, artist = tArtist, album = tAlbum, durationSeconds = durSec)
                    }
                    if (pageObj["next"]?.jsonPrimitive?.contentOrNull.isNullOrBlank()) break
                    offset += items.size
                }
            }
        }

        require(tracks.isNotEmpty()) { "No tracks found in this Spotify $type." }
        return ParsedExternalPlaylist(source = "Spotify", title = title, coverUrl = coverUrl, tracks = tracks.take(MAX_TRACKS))
    }

    // ------------------------------------------------------------------
    // 3. Apple Music (Catalog API with web developer JWT)
    // ------------------------------------------------------------------
    private fun parseAppleTarget(input: String): Triple<String, String, Boolean>? {
        APPLE_PLAYLIST_REGEX.find(input)?.let { m ->
            val sf = m.groupValues[1].ifBlank { "us" }.lowercase()
            return Triple(sf, m.groupValues[2], false)
        }
        APPLE_ALBUM_REGEX.find(input)?.let { m ->
            val sf = m.groupValues[1].ifBlank { "us" }.lowercase()
            return Triple(sf, m.groupValues[2], true)
        }
        APPLE_BARE_PL_REGEX.find(input)?.let { m ->
            return Triple("us", m.groupValues[1], false)
        }
        return null
    }


    @Volatile private var cachedAppleJwt: String? = null
    @Volatile private var cachedAppleJwtExpiryMs: Long = 0L
    private val trackMatchCache = ConcurrentHashMap<String, SongItem>()

    internal fun fetchAppleDeveloperToken(): String {
        val now = System.currentTimeMillis()
        val cached = cachedAppleJwt
        if (cached != null && now < cachedAppleJwtExpiryMs) return cached
        val browseHtml = httpGetText("https://music.apple.com/browse")
        val bundlePath =
            Regex("""/assets/index[^"'\s]*\.js""").find(browseHtml)?.value
                ?: throw IllegalStateException("Could not initialize Apple Music catalog token.")
        val jsBundle = httpGetText("https://music.apple.com$bundlePath")
        val jwt =
            Regex("""eyJ[A-Za-z0-9_-]{20,}\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+""").find(jsBundle)?.value
                ?: throw IllegalStateException("Apple Music developer token not found.")
        cachedAppleJwt = jwt
        cachedAppleJwtExpiryMs = now + 6L * 60L * 60L * 1000L
        return jwt
    }

    private fun fetchAppleMusic(
        storefront: String,
        id: String,
        isAlbum: Boolean,
        onProgress: (step: String, percent: Int, indeterminate: Boolean) -> Unit,
    ): ParsedExternalPlaylist {
        onProgress("Connecting to Apple Music...", 15, true)
        val jwt = fetchAppleDeveloperToken()

        val headers = mapOf(
            "Authorization" to "Bearer $jwt",
            "Origin" to "https://music.apple.com",
            "Referer" to "https://music.apple.com/",
        )

        onProgress("Loading Apple Music ${if (isAlbum) "album" else "playlist"}...", 22, true)
        val metaUrl =
            if (isAlbum) "https://api.music.apple.com/v1/catalog/$storefront/albums/$id"
            else "https://api.music.apple.com/v1/catalog/$storefront/playlists/$id"
        val metaObj = json.parseToJsonElement(httpGetText(metaUrl, headers)).jsonObject
        val itemObj = (metaObj["data"] as? JsonArray)?.firstOrNull()?.jsonObject
            ?: throw IllegalStateException("Apple Music item not found or private.")
        val attrs = itemObj["attributes"]?.jsonObject
        val title = attrs?.get("name")?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank)
            ?: if (isAlbum) "Apple Music Album" else "Apple Music Playlist"
        val coverUrl =
            attrs?.get("artwork")?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
                ?.replace("{w}", "600")?.replace("{h}", "600")

        val tracks = mutableListOf<ImportTrackCandidate>()
        fun collectTrackArray(arr: JsonArray?) {
            if (arr == null) return
            for (el in arr) {
                val tAttrs = (el as? JsonObject)?.get("attributes")?.jsonObject ?: continue
                val tTitle = tAttrs["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank) ?: continue
                val tArtist = tAttrs["artistName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val tAlbum = tAttrs["albumName"]?.jsonPrimitive?.contentOrNull?.trim()
                val durSec = tAttrs["durationInMillis"]?.jsonPrimitive?.longOrNull?.let { (it / 1000L).toInt() }?.takeIf { it > 0 }
                tracks += ImportTrackCandidate(title = tTitle, artist = tArtist, album = tAlbum, durationSeconds = durSec)
            }
        }

        val initialTracksObj = itemObj["relationships"]?.jsonObject?.get("tracks")?.jsonObject
        collectTrackArray(initialTracksObj?.get("data") as? JsonArray)
        var nextPath = initialTracksObj?.get("next")?.jsonPrimitive?.contentOrNull

        if (tracks.isEmpty() && !isAlbum) {
            nextPath = "/v1/catalog/$storefront/playlists/$id/tracks?limit=100"
        }

        val visited = HashSet<String>()
        while (!nextPath.isNullOrBlank() && tracks.size < MAX_TRACKS) {
            val nextUrl = if (nextPath.startsWith("/")) "https://api.music.apple.com$nextPath" else nextPath
            if (!visited.add(nextUrl)) break
            onProgress("Loading Apple Music tracks (${tracks.size} loaded)...", 30, true)
            val pageObj = json.parseToJsonElement(httpGetText(nextUrl, headers)).jsonObject
            collectTrackArray(pageObj["data"] as? JsonArray)
            nextPath = pageObj["next"]?.jsonPrimitive?.contentOrNull
        }

        require(tracks.isNotEmpty()) { "No tracks found in this Apple Music link." }
        return ParsedExternalPlaylist(source = "Apple Music", title = title, coverUrl = coverUrl, tracks = tracks.take(MAX_TRACKS))
    }

    // ------------------------------------------------------------------
    // 4. Deezer (Public API)
    // ------------------------------------------------------------------
    private fun fetchDeezer(
        kind: String,
        id: String,
        onProgress: (step: String, percent: Int, indeterminate: Boolean) -> Unit,
    ): ParsedExternalPlaylist {
        onProgress("Fetching Deezer $kind...", 18, true)
        val rootObj = json.parseToJsonElement(httpGetText("https://api.deezer.com/$kind/$id")).jsonObject
        if (rootObj["error"] != null) {
            throw IllegalStateException("Deezer $kind not found or private.")
        }
        val title = rootObj["title"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank)
            ?: "Deezer ${kind.replaceFirstChar(Char::uppercase)}"
        val coverUrl =
            (rootObj["picture_xl"] ?: rootObj["cover_xl"] ?: rootObj["picture_big"] ?: rootObj["cover_big"])
                ?.jsonPrimitive?.contentOrNull
        val albumFallback = title.takeIf { kind == "album" }

        val tracks = mutableListOf<ImportTrackCandidate>()
        fun collect(arr: JsonArray?) {
            if (arr == null) return
            for (el in arr) {
                val obj = el as? JsonObject ?: continue
                val tTitle = obj["title"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank) ?: continue
                val tArtist = (obj["artist"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val tAlbum = (obj["album"] as? JsonObject)?.get("title")?.jsonPrimitive?.contentOrNull ?: albumFallback
                val durSec = obj["duration"]?.jsonPrimitive?.intOrNull?.takeIf { it > 0 }
                tracks += ImportTrackCandidate(title = tTitle, artist = tArtist, album = tAlbum, durationSeconds = durSec)
            }
        }

        val tracksObj = rootObj["tracks"]?.jsonObject
        collect(tracksObj?.get("data") as? JsonArray)
        var nextUrl = tracksObj?.get("next")?.jsonPrimitive?.contentOrNull

        val visited = HashSet<String>()
        while (!nextUrl.isNullOrBlank() && tracks.size < MAX_TRACKS) {
            val resolved = if (nextUrl.startsWith("/")) "https://api.deezer.com$nextUrl" else nextUrl
            if (!resolved.startsWith("https://api.deezer.com/") || !visited.add(resolved)) break
            onProgress("Loading Deezer tracks (${tracks.size} loaded)...", 28, true)
            val pageObj = json.parseToJsonElement(httpGetText(resolved)).jsonObject
            collect(pageObj["data"] as? JsonArray)
            nextUrl = pageObj["next"]?.jsonPrimitive?.contentOrNull
        }

        require(tracks.isNotEmpty()) { "No tracks found in this Deezer $kind." }
        return ParsedExternalPlaylist(source = "Deezer", title = title, coverUrl = coverUrl, tracks = tracks.take(MAX_TRACKS))
    }

    // ------------------------------------------------------------------
    // 5. Tidal (Embed HTML: tidalMediaSessionMetadata + __NEXT_DATA__ fallback)
    // ------------------------------------------------------------------
    private fun fetchTidal(
        segment: String,
        id: String,
        isAlbum: Boolean,
        onProgress: (step: String, percent: Int, indeterminate: Boolean) -> Unit,
    ): ParsedExternalPlaylist {
        onProgress("Fetching Tidal embed...", 18, true)
        val html = httpGetText("https://embed.tidal.com/$segment/$id")
        val doc = Jsoup.parse(html)
        val title =
            doc.selectFirst("h1")?.text()?.trim()?.takeIf(String::isNotBlank)
                ?: doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim()?.takeIf(String::isNotBlank)
                ?: doc.title().trim().takeIf(String::isNotBlank)
                ?: "Tidal Playlist"
        val coverUrl = doc.selectFirst("meta[property=og:image]")?.attr("content")?.trim()?.takeIf { it.startsWith("http") }

        val tracks = mutableListOf<ImportTrackCandidate>()

        // Modern embed: window.tidalMediaSessionMetadata
        val metaObj = extractJsObject(html, Regex("""window\.tidalMediaSessionMetadata\s*=\s*"""))
        if (metaObj != null) {
            val orderedIds =
                doc.select("media-item-list list-item")
                    .mapNotNull { it.attr("product-id").takeIf(String::isNotBlank) }
                    .ifEmpty { metaObj.keys.toList() }
            for (tid in orderedIds) {
                val item = metaObj[tid] as? JsonObject ?: continue
                val tTitle = item["title"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank) ?: continue
                val tArtist =
                    when (val a = item["artist"] ?: item["artists"]) {
                        is JsonPrimitive -> a.contentOrNull.orEmpty()
                        is JsonArray -> a.mapNotNull { el ->
                            when (el) {
                                is JsonPrimitive -> el.contentOrNull
                                is JsonObject -> el["name"]?.jsonPrimitive?.contentOrNull
                                else -> null
                            }
                        }.joinToString(", ")
                        else -> ""
                    }
                val tAlbum = item["album"]?.jsonPrimitive?.contentOrNull ?: title.takeIf { isAlbum }
                tracks += ImportTrackCandidate(title = tTitle, artist = tArtist, album = tAlbum)
            }
        }

        // Legacy embed fallback: __NEXT_DATA__
        if (tracks.isEmpty()) {
            val nextJson = Regex("""<script id="__NEXT_DATA__"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
                .find(html)?.groupValues?.get(1)
            if (!nextJson.isNullOrBlank()) {
                runCatching {
                    val rootEl = json.parseToJsonElement(nextJson)
                    collectGenericJsonTracks(rootEl, tracks)
                }
            }
        }

        require(tracks.isNotEmpty()) { "No tracks found in this Tidal link." }
        return ParsedExternalPlaylist(source = "Tidal", title = title, coverUrl = coverUrl, tracks = tracks.take(MAX_TRACKS))
    }

    // ------------------------------------------------------------------
    // 6. Amazon Music (Embed HTML)
    // ------------------------------------------------------------------
    private fun fetchAmazonMusic(
        host: String,
        id: String,
        isAlbum: Boolean,
        onProgress: (step: String, percent: Int, indeterminate: Boolean) -> Unit,
    ): ParsedExternalPlaylist {
        onProgress("Fetching Amazon Music embed...", 18, true)
        val html = httpGetText("https://$host/embed/$id")
        val doc = Jsoup.parse(html)
        val title =
            doc.selectFirst("#contentTitle")?.text()?.trim()?.takeIf(String::isNotBlank)
                ?: doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim()?.takeIf(String::isNotBlank)
                ?: if (isAlbum) "Amazon Music Album" else "Amazon Music Playlist"
        val coverUrl =
            doc.selectFirst("img[alt='Cover Art']")?.attr("src")?.trim()?.takeIf { it.startsWith("http") }

        val ratingSuffix = Regex("""\s*\[(Explicit|Clean)\]$""", RegexOption.IGNORE_CASE)
        val tracks = mutableListOf<ImportTrackCandidate>()
        for (li in doc.select("li.trackItem")) {
            val rawTitle = li.selectFirst(".trackListTitle a")?.text()?.trim() ?: continue
            val cleanTitle = rawTitle.replace(ratingSuffix, "").trim()
            if (cleanTitle.isBlank()) continue
            val artist = li.selectFirst(".trackListArtist a")?.text()?.trim().orEmpty()
            tracks += ImportTrackCandidate(
                title = cleanTitle,
                artist = artist,
                album = title.takeIf { isAlbum },
            )
        }

        require(tracks.isNotEmpty()) { "No tracks found in this Amazon Music link." }
        return ParsedExternalPlaylist(source = "Amazon Music", title = title, coverUrl = coverUrl, tracks = tracks.take(MAX_TRACKS))
    }

    // ------------------------------------------------------------------
    // File & Text parsers (CSV, TSV, M3U/M3U8, JSON, Plain Text)
    // ------------------------------------------------------------------
    private fun parseTextContent(
        raw: String,
        defaultTitle: String,
        fileName: String?,
    ): ParsedExternalPlaylist {
        val text = raw.removePrefix("\uFEFF").trim()
        val ext = fileName?.substringAfterLast('.', "")?.lowercase().orEmpty()

        // 1. JSON
        if (ext == "json" || text.startsWith("{") || text.startsWith("[")) {
            val parsedJson = runCatching { parseJsonPlaylist(text, defaultTitle) }.getOrNull()
            if (parsedJson != null && parsedJson.tracks.isNotEmpty()) return parsedJson
        }

        // 2. M3U / M3U8
        if (ext == "m3u" || ext == "m3u8" || text.startsWith("#EXTM3U", ignoreCase = true) || text.contains("#EXTINF:")) {
            val parsedM3u = parseM3uPlaylist(text, defaultTitle)
            if (parsedM3u.tracks.isNotEmpty()) return parsedM3u
        }

        // 3. CSV / TSV
        val lines = text.lines().map { it.trimEnd('\r') }.filter { it.isNotBlank() }
        if (lines.isNotEmpty()) {
            val firstLine = lines.first()
            val delimiter =
                when {
                    ext == "tsv" -> '\t'
                    ext == "csv" -> ','
                    firstLine.count { it == '\t' } >= 1 -> '\t'
                    looksLikeCsvHeader(firstLine) -> if (firstLine.count { it == ';' } > firstLine.count { it == ',' }) ';' else ','
                    else -> null
                }
            if (delimiter != null) {
                val csvTracks = parseDelimitedTracks(lines, delimiter)
                if (csvTracks.isNotEmpty()) {
                    val src = if (delimiter == '\t') "TSV file" else "CSV file"
                    return ParsedExternalPlaylist(source = src, title = defaultTitle, tracks = csvTracks.take(MAX_TRACKS))
                }
            }
        }

        // 4. Plain text lines ("Artist - Title", "Title by Artist", or YouTube URLs)
        val plainTracks = mutableListOf<ImportTrackCandidate>()
        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isBlank() || trimmed.startsWith("#")) continue
            val ytId = YOUTUBE_URL_ID_REGEX.find(trimmed)?.groupValues?.get(1)
                ?: trimmed.takeIf { YOUTUBE_ID_REGEX.matches(it) }
            if (ytId != null) {
                plainTracks += ImportTrackCandidate(title = ytId, videoId = ytId)
                continue
            }
            val cleaned = trimmed.replace(Regex("""^\d+[.)]\s+"""), "")
            val dashParts = cleaned.split(Regex("""\s+[-–—]\s+"""), limit = 2)
            if (dashParts.size == 2) {
                plainTracks += ImportTrackCandidate(title = dashParts[1].trim(), artist = dashParts[0].trim())
            } else {
                val byParts = cleaned.split(Regex("""\s+by\s+""", RegexOption.IGNORE_CASE), limit = 2)
                if (byParts.size == 2) {
                    plainTracks += ImportTrackCandidate(title = byParts[0].trim(), artist = byParts[1].trim())
                } else {
                    plainTracks += ImportTrackCandidate(title = cleaned)
                }
            }
        }
        return ParsedExternalPlaylist(source = "Text list", title = defaultTitle, tracks = plainTracks.take(MAX_TRACKS))
    }

    private fun parseM3uPlaylist(text: String, defaultTitle: String): ParsedExternalPlaylist {
        var playlistTitle = defaultTitle
        val tracks = mutableListOf<ImportTrackCandidate>()
        var pendingExtInf: Pair<Int?, String>? = null

        for (rawLine in text.lines()) {
            val line = rawLine.trim()
            if (line.isBlank()) continue
            if (line.startsWith("#PLAYLIST:", ignoreCase = true)) {
                line.substringAfter(':').trim().takeIf(String::isNotBlank)?.let { playlistTitle = it }
                continue
            }
            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                val payload = line.substringAfter(':')
                val dur = payload.substringBefore(',').trim().toIntOrNull()?.takeIf { it > 0 }
                val label = payload.substringAfter(',', "").trim()
                pendingExtInf = dur to label
                continue
            }
            if (line.startsWith("#")) continue

            val ytId = YOUTUBE_URL_ID_REGEX.find(line)?.groupValues?.get(1)
            val extInf = pendingExtInf
            pendingExtInf = null

            if (extInf != null && extInf.second.isNotBlank()) {
                val parts = extInf.second.split(Regex("""\s+[-–—]\s+"""), limit = 2)
                val (artist, title) = if (parts.size == 2) parts[0].trim() to parts[1].trim() else "" to extInf.second
                tracks += ImportTrackCandidate(title = title, artist = artist, durationSeconds = extInf.first, videoId = ytId)
            } else if (ytId != null) {
                tracks += ImportTrackCandidate(title = ytId, videoId = ytId)
            } else {
                val baseName = line.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.').trim()
                if (baseName.isNotBlank()) {
                    val parts = baseName.split(Regex("""\s+[-–—]\s+"""), limit = 2)
                    val (artist, title) = if (parts.size == 2) parts[0].trim() to parts[1].trim() else "" to baseName
                    tracks += ImportTrackCandidate(title = title, artist = artist)
                }
            }
        }

        // Flush trailing #EXTINF if file had no path lines
        pendingExtInf?.let { (dur, label) ->
            if (label.isNotBlank()) {
                val parts = label.split(Regex("""\s+[-–—]\s+"""), limit = 2)
                val (artist, title) = if (parts.size == 2) parts[0].trim() to parts[1].trim() else "" to label
                tracks += ImportTrackCandidate(title = title, artist = artist, durationSeconds = dur)
            }
        }

        return ParsedExternalPlaylist(source = "M3U file", title = playlistTitle, tracks = tracks.take(MAX_TRACKS))
    }

    private fun parseJsonPlaylist(text: String, defaultTitle: String): ParsedExternalPlaylist {
        val rootEl = json.parseToJsonElement(text)
        var title = defaultTitle
        if (rootEl is JsonObject) {
            (rootEl["name"] ?: rootEl["title"])?.jsonPrimitive?.contentOrNull?.trim()
                ?.takeIf(String::isNotBlank)?.let { title = it }
        }
        val tracks = mutableListOf<ImportTrackCandidate>()
        collectGenericJsonTracks(rootEl, tracks)
        return ParsedExternalPlaylist(source = "JSON file", title = title, tracks = tracks.take(MAX_TRACKS))
    }

    private fun collectGenericJsonTracks(el: kotlinx.serialization.json.JsonElement, out: MutableList<ImportTrackCandidate>) {
        when (el) {
            is JsonArray -> el.forEach { collectGenericJsonTracks(it, out) }
            is JsonObject -> {
                val trackList = (el["tracks"] ?: el["songs"] ?: el["items"] ?: el["trackList"]) as? JsonArray
                if (trackList != null) {
                    collectGenericJsonTracks(trackList, out)
                    return
                }
                val tTitle = (el["title"] ?: el["trackName"] ?: el["track_name"] ?: el["song"] ?: el["name"])
                    ?.jsonPrimitive?.contentOrNull?.trim()
                val rawArtist =
                    when (val a = el["artist"] ?: el["artistName"] ?: el["artist_name"] ?: el["artists"] ?: el["subtitle"]) {
                        is JsonPrimitive -> a.contentOrNull.orEmpty()
                        is JsonArray -> a.mapNotNull { child ->
                            when (child) {
                                is JsonPrimitive -> child.contentOrNull
                                is JsonObject -> child["name"]?.jsonPrimitive?.contentOrNull
                                else -> null
                            }
                        }.joinToString(", ")
                        is JsonObject -> a["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        else -> ""
                    }
                val vid = (el["videoId"] ?: el["youtubeId"] ?: el["id"])?.jsonPrimitive?.contentOrNull
                    ?.takeIf { YOUTUBE_ID_REGEX.matches(it) }
                val dur =
                    el["durationSeconds"]?.jsonPrimitive?.intOrNull
                        ?: el["duration_ms"]?.jsonPrimitive?.longOrNull?.let { (it / 1000L).toInt() }
                        ?: el["duration"]?.jsonPrimitive?.intOrNull
                if (!tTitle.isNullOrBlank() && (rawArtist.isNotBlank() || vid != null)) {
                    out += ImportTrackCandidate(title = tTitle, artist = rawArtist.trim(), durationSeconds = dur, videoId = vid)
                } else {
                    for (child in el.values) {
                        if (child is JsonArray || child is JsonObject) collectGenericJsonTracks(child, out)
                    }
                }
            }
            else -> Unit
        }
    }

    private fun looksLikeCsvHeader(line: String): Boolean {
        val lower = line.lowercase()
        return (lower.contains("title") || lower.contains("track") || lower.contains("song")) &&
            (lower.contains(",") || lower.contains(";"))
    }

    private fun parseDelimitedTracks(lines: List<String>, delimiter: Char): List<ImportTrackCandidate> {
        val firstCells = splitDelimitedLine(lines.first(), delimiter)
        val normHeaders = firstCells.map { it.lowercase().replace(Regex("[^a-z0-9]"), "") }

        val titleIdx = normHeaders.indexOfFirst { it in setOf("trackname", "title", "song", "songname", "track", "name") }
        val artistIdx = normHeaders.indexOfFirst { it in setOf("artistnames", "artistname", "artist", "artists", "author", "channel") }
        val albumIdx = normHeaders.indexOfFirst { it in setOf("albumname", "album") }
        val durMsIdx = normHeaders.indexOfFirst { it in setOf("durationms", "trackdurationms") }
        val durIdx = normHeaders.indexOfFirst { it in setOf("duration", "durationsec", "durationseconds", "length") }
        val vidIdx = normHeaders.indexOfFirst { it in setOf("videoid", "youtubeid", "ytid", "id") }

        val hasHeader = titleIdx >= 0 || artistIdx >= 0 || vidIdx >= 0
        val startIdx = if (hasHeader) 1 else 0
        val resolvedTitleIdx = if (titleIdx >= 0) titleIdx else 0
        val resolvedArtistIdx = if (artistIdx >= 0) artistIdx else if (firstCells.size >= 2) 1 else -1

        val out = mutableListOf<ImportTrackCandidate>()
        for (i in startIdx until lines.size) {
            val cells = splitDelimitedLine(lines[i], delimiter)
            if (cells.isEmpty()) continue
            val tTitle = cells.getOrNull(resolvedTitleIdx)?.trim().orEmpty()
            val tArtist = if (resolvedArtistIdx >= 0) cells.getOrNull(resolvedArtistIdx)?.trim().orEmpty() else ""
            val tAlbum = if (albumIdx >= 0) cells.getOrNull(albumIdx)?.trim()?.takeIf(String::isNotBlank) else null
            val vid = if (vidIdx >= 0) cells.getOrNull(vidIdx)?.trim()?.takeIf { YOUTUBE_ID_REGEX.matches(it) } else null
            val durSec =
                when {
                    durMsIdx >= 0 -> cells.getOrNull(durMsIdx)?.trim()?.toLongOrNull()?.let { (it / 1000L).toInt() }?.takeIf { it > 0 }
                    durIdx >= 0 -> cells.getOrNull(durIdx)?.trim()?.let(::parseDurationText)
                    else -> null
                }
            if (tTitle.isNotBlank() || vid != null) {
                out += ImportTrackCandidate(
                    title = tTitle.ifBlank { vid.orEmpty() },
                    artist = tArtist.replace(';', ','),
                    album = tAlbum,
                    durationSeconds = durSec,
                    videoId = vid,
                )
            }
        }
        return out
    }

    private fun splitDelimitedLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == delimiter && !inQuotes -> {
                    result += sb.toString()
                    sb.clear()
                }
                else -> sb.append(c)
            }
            i++
        }
        result += sb.toString()
        return result
    }

    // ------------------------------------------------------------------
    // Smart YouTube Music matching & saving to MusicDatabase
    // ------------------------------------------------------------------
    private suspend fun resolveAndSave(
        database: MusicDatabase,
        parsed: ParsedExternalPlaylist,
        onProgress: (step: String, percent: Int, indeterminate: Boolean) -> Unit,
    ): PlaylistImportSummary {
        val resolvedSongs: List<SongItem>
        val unmatched = mutableListOf<String>()
        val totalCount: Int

        if (parsed.directSongs.isNotEmpty()) {
            resolvedSongs = parsed.directSongs
            totalCount = parsed.directSongs.size
        } else {
            val tracks = parsed.tracks
            totalCount = tracks.size
            val semaphore = Semaphore(10)
            val done = AtomicInteger(0)

            val matchedPairs: List<Pair<ImportTrackCandidate, SongItem?>> = coroutineScope {
                tracks.map { track ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            val match = matchTrackOnYouTube(track)
                            val count = done.incrementAndGet()
                            val pct = 30 + ((count.toFloat() / totalCount.coerceAtLeast(1)) * 60f).toInt()
                            onProgress("Matching songs ($count / $totalCount)...", pct.coerceIn(30, 90), false)
                            track to match
                        }
                    }
                }.awaitAll()
            }

            val found = mutableListOf<SongItem>()
            for ((track, song) in matchedPairs) {
                if (song != null) {
                    found += song
                } else {
                    unmatched += if (track.artist.isNotBlank()) "${track.artist} - ${track.title}" else track.title
                }
            }
            resolvedSongs = found
        }

        require(resolvedSongs.isNotEmpty()) {
            "Could not match any tracks on YouTube Music."
        }

        onProgress("Saving \"${parsed.title}\" to library...", 94, true)
        val now = LocalDateTime.now()
        val playlistId = PlaylistEntity.generatePlaylistId()
        val cover = parsed.coverUrl ?: resolvedSongs.firstOrNull()?.thumbnail

        database.withTransaction {
            val playlistEntity = PlaylistEntity(
                id = playlistId,
                name = parsed.title,
                browseId = null, // Keep imported copy local & editable without browseId collisions
                createdAt = now,
                lastUpdateTime = now,
                isEditable = true,
                bookmarkedAt = now,
                thumbnailUrl = cover,
            )
            insert(playlistEntity)

            resolvedSongs.forEachIndexed { idx, songItem ->
                val existing = getSongByIdBlocking(songItem.id)
                if (existing == null) {
                    insert(
                        SongEntity(
                            id = songItem.id,
                            title = songItem.title.ifBlank { songItem.id },
                            duration = songItem.duration ?: -1,
                            thumbnailUrl = songItem.thumbnail.takeIf(String::isNotBlank),
                            albumId = null,
                            albumName = songItem.album?.name,
                            explicit = songItem.explicit,
                            dateDownload = null,
                            isLocal = false,
                        ),
                    )
                }

                if (songItem.artists.isNotEmpty() && songArtistMap(songItem.id).isEmpty()) {
                    val linked = HashSet<String>()
                    songItem.artists.forEachIndexed { aIdx, artist ->
                        val cleanName = artist.name.trim()
                        if (cleanName.isBlank()) return@forEachIndexed
                        val existingArtist =
                            artist.id?.takeIf { it.startsWith("UC") }?.let(::getArtistById)
                                ?: artistByName(cleanName)
                        val artistId =
                            if (existingArtist != null) {
                                existingArtist.id
                            } else {
                                val newId = artist.id?.takeIf { it.startsWith("UC") } ?: ArtistEntity.generateArtistId()
                                insert(
                                    ArtistEntity(
                                        id = newId,
                                        name = cleanName,
                                        channelId = newId.takeIf { it.startsWith("UC") },
                                    ),
                                )
                                newId
                            }
                        if (linked.add(artistId)) {
                            runCatching { insert(SongArtistMap(songId = songItem.id, artistId = artistId, position = aIdx)) }
                        }
                    }
                }

                runCatching {
                    insert(
                        PlaylistSongMap(
                            playlistId = playlistId,
                            songId = songItem.id,
                            position = idx,
                        ),
                    )
                }
            }
        }
        PlaylistSourceStore.record(playlistId, parsed.source)

        onProgress("Import complete", 100, false)
        return PlaylistImportSummary(
            source = parsed.source,
            playlistName = parsed.title,
            totalTracks = totalCount,
            matchedTracks = resolvedSongs.size,
            unmatchedSample = unmatched.take(15),
        )
    }

    private suspend fun matchTrackOnYouTube(track: ImportTrackCandidate): SongItem? {
        if (!track.videoId.isNullOrBlank() && YOUTUBE_ID_REGEX.matches(track.videoId)) {
            return SongItem(
                id = track.videoId,
                title = track.title.ifBlank { track.videoId },
                artists = track.artist.takeIf(String::isNotBlank)
                    ?.split(",")
                    ?.map { com.j.m3play.innertube.models.Artist(it.trim(), null) }
                    .orEmpty(),
                duration = track.durationSeconds,
                thumbnail = "https://i.ytimg.com/vi/${track.videoId}/hqdefault.jpg",
            )
        }

        val cacheKey = "${normalizeForMatch(track.title)}|${normalizeForMatch(track.artist)}"
        if (cacheKey.length > 1) {
            trackMatchCache[cacheKey]?.let { return it }
        }

        val query = listOf(track.title, track.artist).filter(String::isNotBlank).joinToString(" ").trim()
        if (query.isBlank()) return null

        val songResults =
            withTimeoutOrNull(8_000L) {
                YouTube.search(query, YouTube.SearchFilter.FILTER_SONG)
                    .getOrNull()
                    ?.items
                    ?.filterIsInstance<SongItem>()
            }.orEmpty()

        val candidates =
            if (songResults.isNotEmpty()) songResults
            else {
                withTimeoutOrNull(8_000L) {
                    YouTube.search(query, YouTube.SearchFilter.FILTER_VIDEO)
                        .getOrNull()
                        ?.items
                        ?.filterIsInstance<SongItem>()
                }.orEmpty()
            }

        if (candidates.isEmpty()) return null
        val best = candidates.maxByOrNull { scoreCandidate(track, it) } ?: candidates.first()
        if (cacheKey.length > 1) {
            if (trackMatchCache.size > 4000) trackMatchCache.clear()
            trackMatchCache[cacheKey] = best
        }
        return best
    }

    private fun scoreCandidate(track: ImportTrackCandidate, item: SongItem): Int {
        var score = 0
        val wantTitle = normalizeForMatch(track.title)
        val gotTitle = normalizeForMatch(item.title)
        if (wantTitle.isNotBlank() && gotTitle.isNotBlank()) {
            when {
                gotTitle == wantTitle -> score += 60
                gotTitle.contains(wantTitle) || wantTitle.contains(gotTitle) -> score += 40
                else -> {
                    val wantWords = wantTitle.split(' ').filter { it.length > 1 }.toSet()
                    val gotWords = gotTitle.split(' ').filter { it.length > 1 }.toSet()
                    if (wantWords.isNotEmpty()) {
                        score += (wantWords.intersect(gotWords).size * 30) / wantWords.size
                    }
                }
            }
        }

        val wantArtist = normalizeForMatch(track.artist)
        val gotArtist = normalizeForMatch(item.artists.joinToString(" ") { it.name })
        if (wantArtist.isNotBlank() && gotArtist.isNotBlank()) {
            when {
                gotArtist == wantArtist -> score += 40
                gotArtist.contains(wantArtist) || wantArtist.contains(gotArtist) -> score += 28
                else -> {
                    val wantWords = wantArtist.split(' ').filter { it.length > 1 }.toSet()
                    val gotWords = gotArtist.split(' ').filter { it.length > 1 }.toSet()
                    if (wantWords.isNotEmpty()) {
                        score += (wantWords.intersect(gotWords).size * 24) / wantWords.size
                    }
                }
            }
        }

        val itemDuration = item.duration
        if (track.durationSeconds != null && itemDuration != null && itemDuration > 0) {
            val diff = abs(track.durationSeconds - itemDuration)
            when {
                diff <= 3 -> score += 20
                diff <= 8 -> score += 10
                diff > 45 -> score -= 15
            }
        }
        return score
    }

    private fun normalizeForMatch(text: String): String =
        text.lowercase()
            .replace(Regex("""\([^)]*\)"""), " ")
            .replace(Regex("""\[[^\]]*]"""), " ")
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    // ------------------------------------------------------------------
    // HTTP & IO helpers
    // ------------------------------------------------------------------
    internal fun httpGetText(urlStr: String, headers: Map<String, String> = emptyMap()): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("User-Agent", USER_AGENT)
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("Server returned HTTP $code for $urlStr")
            }
            conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > MAX_HTTP_BYTES) throw IllegalStateException("Response exceeded size limit.")
                    out.write(buf, 0, n)
                }
                out.toString(Charsets.UTF_8.name())
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun resolveRedirectUrl(urlStr: String): String? = runCatching {
        var current = urlStr
        repeat(5) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("User-Agent", USER_AGENT)
            }
            val code = conn.responseCode
            val loc = conn.getHeaderField("Location")
            conn.disconnect()
            if (code in 300..399 && !loc.isNullOrBlank()) {
                current = URL(URL(current), loc).toString()
            } else {
                return@runCatching current
            }
        }
        current
    }.getOrNull()

    private fun extractJsObject(html: String, prefix: Regex): JsonObject? {
        val m = prefix.find(html) ?: return null
        val start = m.range.last + 1
        if (html.getOrNull(start) != '{') return null
        var depth = 0
        var quoted = false
        var escaped = false
        for (idx in start until html.length) {
            val ch = html[idx]
            if (quoted) {
                when {
                    escaped -> escaped = false
                    ch == '\\' -> escaped = true
                    ch == '"' -> quoted = false
                }
            } else {
                when (ch) {
                    '"' -> quoted = true
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) {
                            return runCatching {
                                json.parseToJsonElement(html.substring(start, idx + 1)).jsonObject
                            }.getOrNull()
                        }
                    }
                }
            }
        }
        return null
    }

    private fun readTextFromUri(context: Context, uri: Uri): String {
        context.applicationContext.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                total += n
                if (total > MAX_FILE_BYTES) throw IllegalStateException("Selected file is too large.")
                out.write(buf, 0, n)
            }
            return out.toString(Charsets.UTF_8.name())
        } ?: throw IllegalStateException("Could not open selected file.")
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.applicationContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun parseDurationText(text: String): Int? {
        val parts = text.trim().split(':').mapNotNull { it.trim().toIntOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> text.trim().toIntOrNull()?.takeIf { it > 0 }
        }
    }
}
