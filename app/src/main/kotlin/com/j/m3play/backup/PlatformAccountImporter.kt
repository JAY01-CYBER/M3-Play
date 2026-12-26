/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.backup

import com.j.m3play.spotify.SpotifyAuth
import kotlinx.coroutines.Dispatchers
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
import java.net.URLEncoder

enum class ImportPlatform(
    val displayName: String,
    val supportsAccount: Boolean,
    val linkPlaceholder: String,
) {
    SPOTIFY("Spotify", true, "https://open.spotify.com/playlist/..."),
    APPLE_MUSIC("Apple Music", true, "https://music.apple.com/..."),
    YOUTUBE_MUSIC("YouTube Music", false, "https://music.youtube.com/playlist?list=..."),
    DEEZER("Deezer", true, "https://www.deezer.com/playlist/..."),
    TIDAL("Tidal", true, "https://tidal.com/browse/playlist/..."),
    AMAZON_MUSIC("Amazon Music", true, "https://music.amazon.com/playlists/..."),
}

data class RemotePlaylistItem(
    val id: String,
    val name: String,
    val trackCount: Int = 0,
    val imageUrl: String? = null,
    val isLikedSongs: Boolean = false,
)

sealed interface PlatformSession {
    val platform: ImportPlatform
    val cookieDomainUrl: String

    data class Spotify(
        val spDc: String,
        val spKey: String = "",
        val accessToken: String = "",
    ) : PlatformSession {
        override val platform = ImportPlatform.SPOTIFY
        override val cookieDomainUrl = "https://open.spotify.com/"
    }

    data class AppleMusic(
        val userToken: String,
    ) : PlatformSession {
        override val platform = ImportPlatform.APPLE_MUSIC
        override val cookieDomainUrl = "https://music.apple.com"
    }

    data class Deezer(
        val arl: String,
    ) : PlatformSession {
        override val platform = ImportPlatform.DEEZER
        override val cookieDomainUrl = "https://www.deezer.com"
    }

    data class Tidal(
        val sessionId: String,
        val userId: String,
    ) : PlatformSession {
        override val platform = ImportPlatform.TIDAL
        override val cookieDomainUrl = "https://listen.tidal.com"
    }

    data class AmazonMusic(
        val cookies: String,
        val host: String,
    ) : PlatformSession {
        override val platform = ImportPlatform.AMAZON_MUSIC
        override val cookieDomainUrl = "https://$host"
    }
}

data class AmazonMarketplace(
    val label: String,
    val host: String,
)

object PlatformAccountImporter {
    private const val MAX_TRACKS = 2000
    private const val LIKED_ID = "__liked__"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    val amazonMarketplaces = listOf(
        AmazonMarketplace("India", "music.amazon.in"),
        AmazonMarketplace("United States", "music.amazon.com"),
        AmazonMarketplace("United Kingdom", "music.amazon.co.uk"),
        AmazonMarketplace("Canada", "music.amazon.ca"),
        AmazonMarketplace("Australia", "music.amazon.com.au"),
        AmazonMarketplace("Germany", "music.amazon.de"),
        AmazonMarketplace("France", "music.amazon.fr"),
        AmazonMarketplace("Italy", "music.amazon.it"),
        AmazonMarketplace("Spain", "music.amazon.es"),
        AmazonMarketplace("Japan", "music.amazon.co.jp"),
        AmazonMarketplace("Brazil", "music.amazon.com.br"),
        AmazonMarketplace("Mexico", "music.amazon.com.mx"),
        AmazonMarketplace("Netherlands", "music.amazon.nl"),
        AmazonMarketplace("Singapore", "music.amazon.sg"),
        AmazonMarketplace("United Arab Emirates", "music.amazon.ae"),
    )

    fun loginUrlFor(platform: ImportPlatform, amazonHost: String = "music.amazon.in"): String =
        when (platform) {
            ImportPlatform.SPOTIFY -> "https://accounts.spotify.com/en/login?continue=https%3A%2F%2Fopen.spotify.com%2F"
            ImportPlatform.APPLE_MUSIC -> "https://music.apple.com"
            ImportPlatform.DEEZER -> "https://www.deezer.com/"
            ImportPlatform.TIDAL -> "https://listen.tidal.com/login"
            ImportPlatform.AMAZON_MUSIC -> "https://$amazonHost"
            ImportPlatform.YOUTUBE_MUSIC -> "https://music.youtube.com"
        }

    fun cookieUrlsFor(platform: ImportPlatform, amazonHost: String = "music.amazon.in"): List<String> =
        when (platform) {
            ImportPlatform.SPOTIFY -> listOf(
                "https://open.spotify.com/",
                "https://open.spotify.com",
                "https://accounts.spotify.com",
                "https://spotify.com",
            )
            ImportPlatform.APPLE_MUSIC -> listOf("https://music.apple.com", "https://apple.com")
            ImportPlatform.DEEZER -> listOf("https://www.deezer.com", "https://deezer.com")
            ImportPlatform.TIDAL -> listOf("https://listen.tidal.com", "https://tidal.com")
            ImportPlatform.AMAZON_MUSIC -> listOf("https://$amazonHost")
            ImportPlatform.YOUTUBE_MUSIC -> listOf("https://music.youtube.com")
        }

    fun cookieUrlFor(platform: ImportPlatform, amazonHost: String = "music.amazon.in"): String =
        when (platform) {
            ImportPlatform.SPOTIFY -> "https://open.spotify.com/"
            ImportPlatform.APPLE_MUSIC -> "https://music.apple.com"
            ImportPlatform.DEEZER -> "https://www.deezer.com"
            ImportPlatform.TIDAL -> "https://listen.tidal.com"
            ImportPlatform.AMAZON_MUSIC -> "https://$amazonHost"
            ImportPlatform.YOUTUBE_MUSIC -> "https://music.youtube.com"
        }

    fun extractSessionFromCookies(
        platform: ImportPlatform,
        cookieHeader: String?,
        amazonHost: String = "music.amazon.in",
        allowLooseAmazon: Boolean = false,
    ): PlatformSession? {
        if (cookieHeader.isNullOrBlank()) return null
        return when (platform) {
            ImportPlatform.SPOTIFY -> {
                val spDc = cookieValue(cookieHeader, "sp_dc") ?: return null
                val spKey = cookieValue(cookieHeader, "sp_key").orEmpty()
                PlatformSession.Spotify(spDc = spDc, spKey = spKey)
            }
            ImportPlatform.APPLE_MUSIC -> {
                val token = cookieValue(cookieHeader, "media-user-token") ?: return null
                PlatformSession.AppleMusic(userToken = token)
            }
            ImportPlatform.DEEZER -> {
                val arl = cookieValue(cookieHeader, "arl") ?: return null
                PlatformSession.Deezer(arl = arl)
            }
            ImportPlatform.TIDAL -> {
                val sid = cookieValue(cookieHeader, "sid") ?: return null
                val uid = cookieValue(cookieHeader, "userId") ?: return null
                PlatformSession.Tidal(sessionId = sid, userId = uid)
            }
            ImportPlatform.AMAZON_MUSIC -> {
                val hasAuthCookie =
                    Regex("""(?:^|;\s*)(?:at-main|at-acb[a-z]{2}|x-main|x-acb[a-z]{2}|session-token)=""")
                        .containsMatchIn(cookieHeader)
                val hasLooseCookie =
                    allowLooseAmazon &&
                        (cookieHeader.contains("session-id=") || cookieHeader.contains("ubid-"))
                if (hasAuthCookie || hasLooseCookie) {
                    PlatformSession.AmazonMusic(cookies = cookieHeader, host = amazonHost)
                } else {
                    null
                }
            }
            ImportPlatform.YOUTUBE_MUSIC -> null
        }
    }

    private fun cookieValue(header: String?, name: String): String? {
        if (header.isNullOrBlank()) return null
        return header.split(';')
            .asSequence()
            .map { it.trim() }
            .firstOrNull { it.startsWith("$name=") }
            ?.substringAfter('=')
            ?.trim()
            ?.takeIf(String::isNotBlank)
    }

    suspend fun prepareSession(session: PlatformSession): PlatformSession = withContext(Dispatchers.IO) {
        when (session) {
            is PlatformSession.Spotify -> {
                val token = SpotifyAuth.fetchAccessToken(session.spDc, session.spKey).getOrThrow()
                session.copy(accessToken = token.accessToken)
            }
            else -> session
        }
    }

    suspend fun loadUserPlaylists(session: PlatformSession): List<RemotePlaylistItem> = withContext(Dispatchers.IO) {
        when (session) {
            is PlatformSession.Spotify -> loadSpotifyPlaylists(session)
            is PlatformSession.AppleMusic -> loadApplePlaylists(session)
            is PlatformSession.Deezer -> loadDeezerPlaylists(session)
            is PlatformSession.Tidal -> loadTidalPlaylists(session)
            is PlatformSession.AmazonMusic -> loadAmazonPlaylists(session)
        }
    }

    suspend fun loadPlaylistTracks(
        session: PlatformSession,
        playlist: RemotePlaylistItem,
        onProgress: (loaded: Int) -> Unit = {},
    ): ParsedExternalPlaylist = withContext(Dispatchers.IO) {
        when (session) {
            is PlatformSession.Spotify -> loadSpotifyTracks(session, playlist, onProgress)
            is PlatformSession.AppleMusic -> loadAppleTracks(session, playlist, onProgress)
            is PlatformSession.Deezer -> loadDeezerTracks(session, playlist, onProgress)
            is PlatformSession.Tidal -> loadTidalTracks(session, playlist, onProgress)
            is PlatformSession.AmazonMusic -> loadAmazonTracks(session, playlist, onProgress)
        }
    }

    // ------------------------------------------------------------------
    // Spotify Account Library
    // ------------------------------------------------------------------
    private suspend fun loadSpotifyPlaylists(session: PlatformSession.Spotify): List<RemotePlaylistItem> {
        val token = session.accessToken.ifBlank { SpotifyAuth.fetchAccessToken(session.spDc, session.spKey).getOrThrow().accessToken }
        val headers = mapOf("Authorization" to "Bearer $token", "Accept" to "application/json")
        val playlists = mutableListOf(
            RemotePlaylistItem(id = LIKED_ID, name = "Liked Songs", trackCount = 0, imageUrl = null, isLikedSongs = true),
        )
        var nextUrl: String? = "https://api.spotify.com/v1/me/playlists?limit=50"
        val visited = HashSet<String>()
        while (!nextUrl.isNullOrBlank() && playlists.size < 500 && visited.add(nextUrl)) {
            val root = json.parseToJsonElement(UnifiedPlaylistImporter.httpGetText(nextUrl, headers)).jsonObject
            val items = root["items"] as? JsonArray ?: break
            for (el in items) {
                val obj = el as? JsonObject ?: continue
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: continue
                val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank) ?: continue
                val count = (obj["tracks"] as? JsonObject)?.get("total")?.jsonPrimitive?.intOrNull ?: 0
                val img = (obj["images"] as? JsonArray)?.firstOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
                playlists += RemotePlaylistItem(id = id, name = name, trackCount = count, imageUrl = img)
            }
            nextUrl = root["next"]?.jsonPrimitive?.contentOrNull
        }
        return playlists
    }

    private suspend fun loadSpotifyTracks(
        session: PlatformSession.Spotify,
        playlist: RemotePlaylistItem,
        onProgress: (Int) -> Unit,
    ): ParsedExternalPlaylist {
        val token = session.accessToken.ifBlank { SpotifyAuth.fetchAccessToken(session.spDc, session.spKey).getOrThrow().accessToken }
        val headers = mapOf("Authorization" to "Bearer $token", "Accept" to "application/json")
        val tracks = mutableListOf<ImportTrackCandidate>()
        var nextUrl: String? =
            if (playlist.isLikedSongs) "https://api.spotify.com/v1/me/tracks?limit=50"
            else "https://api.spotify.com/v1/playlists/${playlist.id}/tracks?limit=100"
        val visited = HashSet<String>()

        while (!nextUrl.isNullOrBlank() && tracks.size < MAX_TRACKS && visited.add(nextUrl)) {
            val root = json.parseToJsonElement(UnifiedPlaylistImporter.httpGetText(nextUrl, headers)).jsonObject
            val items = root["items"] as? JsonArray ?: break
            for (el in items) {
                val tr = (el as? JsonObject)?.get("track") as? JsonObject ?: continue
                val title = tr["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank) ?: continue
                val artists =
                    (tr["artists"] as? JsonArray)
                        ?.mapNotNull { (it as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull?.trim() }
                        ?.joinToString(", ")
                        .orEmpty()
                val album = (tr["album"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull
                val dur = tr["duration_ms"]?.jsonPrimitive?.longOrNull?.let { (it / 1000L).toInt() }?.takeIf { it > 0 }
                tracks += ImportTrackCandidate(title = title, artist = artists, album = album, durationSeconds = dur)
            }
            onProgress(tracks.size)
            nextUrl = root["next"]?.jsonPrimitive?.contentOrNull
        }
        require(tracks.isNotEmpty()) { "No tracks found in \"${playlist.name}\"." }
        return ParsedExternalPlaylist(source = "Spotify", title = playlist.name, coverUrl = playlist.imageUrl, tracks = tracks)
    }

    // ------------------------------------------------------------------
    // Apple Music Account Library
    // ------------------------------------------------------------------
    private fun loadApplePlaylists(session: PlatformSession.AppleMusic): List<RemotePlaylistItem> {
        val devToken = UnifiedPlaylistImporter.fetchAppleDeveloperToken()
        val headers = mapOf(
            "Authorization" to "Bearer $devToken",
            "Music-User-Token" to session.userToken,
            "Origin" to "https://music.apple.com",
            "Referer" to "https://music.apple.com/",
        )
        val playlists = mutableListOf(
            RemotePlaylistItem(id = LIKED_ID, name = "Library Songs", trackCount = 0, imageUrl = null, isLikedSongs = true),
        )
        var nextUrl: String? = "https://api.music.apple.com/v1/me/library/playlists?limit=100"
        val visited = HashSet<String>()
        while (!nextUrl.isNullOrBlank() && playlists.size < 500) {
            val resolved = if (nextUrl.startsWith("/")) "https://api.music.apple.com$nextUrl" else nextUrl
            if (!visited.add(resolved)) break
            val root = json.parseToJsonElement(UnifiedPlaylistImporter.httpGetText(resolved, headers)).jsonObject
            val data = root["data"] as? JsonArray ?: break
            for (el in data) {
                val obj = el as? JsonObject ?: continue
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: continue
                val attrs = obj["attributes"] as? JsonObject ?: continue
                val name = attrs["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank) ?: continue
                val count = attrs["trackCount"]?.jsonPrimitive?.intOrNull ?: 0
                val img = (attrs["artwork"] as? JsonObject)?.get("url")?.jsonPrimitive?.contentOrNull
                    ?.replace("{w}", "300")?.replace("{h}", "300")
                playlists += RemotePlaylistItem(id = id, name = name, trackCount = count, imageUrl = img)
            }
            nextUrl = root["next"]?.jsonPrimitive?.contentOrNull
        }
        return playlists
    }

    private fun loadAppleTracks(
        session: PlatformSession.AppleMusic,
        playlist: RemotePlaylistItem,
        onProgress: (Int) -> Unit,
    ): ParsedExternalPlaylist {
        val devToken = UnifiedPlaylistImporter.fetchAppleDeveloperToken()
        val headers = mapOf(
            "Authorization" to "Bearer $devToken",
            "Music-User-Token" to session.userToken,
            "Origin" to "https://music.apple.com",
            "Referer" to "https://music.apple.com/",
        )
        val tracks = mutableListOf<ImportTrackCandidate>()
        var nextUrl: String? =
            if (playlist.isLikedSongs) "https://api.music.apple.com/v1/me/library/songs?limit=100"
            else "https://api.music.apple.com/v1/me/library/playlists/${playlist.id}/tracks?limit=100"
        val visited = HashSet<String>()

        while (!nextUrl.isNullOrBlank() && tracks.size < MAX_TRACKS) {
            val resolved = if (nextUrl.startsWith("/")) "https://api.music.apple.com$nextUrl" else nextUrl
            if (!visited.add(resolved)) break
            val root = json.parseToJsonElement(UnifiedPlaylistImporter.httpGetText(resolved, headers)).jsonObject
            val data = root["data"] as? JsonArray ?: break
            for (el in data) {
                val attrs = (el as? JsonObject)?.get("attributes") as? JsonObject ?: continue
                val title = attrs["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank) ?: continue
                val artist = attrs["artistName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val album = attrs["albumName"]?.jsonPrimitive?.contentOrNull?.trim()
                val dur = attrs["durationInMillis"]?.jsonPrimitive?.longOrNull?.let { (it / 1000L).toInt() }?.takeIf { it > 0 }
                tracks += ImportTrackCandidate(title = title, artist = artist, album = album, durationSeconds = dur)
            }
            onProgress(tracks.size)
            nextUrl = root["next"]?.jsonPrimitive?.contentOrNull
        }
        require(tracks.isNotEmpty()) { "No tracks found in \"${playlist.name}\"." }
        return ParsedExternalPlaylist(source = "Apple Music", title = playlist.name, coverUrl = playlist.imageUrl, tracks = tracks)
    }

    // ------------------------------------------------------------------
    // Deezer Account Library
    // ------------------------------------------------------------------
    private fun deezerWithToken(url: String, arl: String): String {
        val sep = if ('?' in url) '&' else '?'
        return "$url${sep}access_token=${URLEncoder.encode(arl, "UTF-8")}"
    }

    private fun loadDeezerPlaylists(session: PlatformSession.Deezer): List<RemotePlaylistItem> {
        val headers = mapOf("Cookie" to "arl=${session.arl}")
        val playlists = mutableListOf(
            RemotePlaylistItem(id = LIKED_ID, name = "Liked Songs", trackCount = 0, imageUrl = null, isLikedSongs = true),
        )
        var nextUrl: String? = "https://api.deezer.com/user/me/playlists"
        val visited = HashSet<String>()
        while (!nextUrl.isNullOrBlank() && playlists.size < 500) {
            val resolved = if (nextUrl.startsWith("/")) "https://api.deezer.com$nextUrl" else nextUrl
            if (!visited.add(resolved)) break
            val reqUrl = if ("access_token=" in resolved) resolved else deezerWithToken(resolved, session.arl)
            val root = json.parseToJsonElement(UnifiedPlaylistImporter.httpGetText(reqUrl, headers)).jsonObject
            if (root.containsKey("error")) throw IllegalStateException("Deezer session expired. Please sign in again.")
            val data = root["data"] as? JsonArray ?: break
            for (el in data) {
                val obj = el as? JsonObject ?: continue
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: continue
                val name = obj["title"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank) ?: continue
                val count = obj["nb_tracks"]?.jsonPrimitive?.intOrNull ?: 0
                val img = (obj["picture_medium"] ?: obj["picture"])?.jsonPrimitive?.contentOrNull
                playlists += RemotePlaylistItem(id = id, name = name, trackCount = count, imageUrl = img)
            }
            nextUrl = root["next"]?.jsonPrimitive?.contentOrNull
        }
        return playlists
    }

    private fun loadDeezerTracks(
        session: PlatformSession.Deezer,
        playlist: RemotePlaylistItem,
        onProgress: (Int) -> Unit,
    ): ParsedExternalPlaylist {
        val headers = mapOf("Cookie" to "arl=${session.arl}")
        val tracks = mutableListOf<ImportTrackCandidate>()
        var nextUrl: String? =
            if (playlist.isLikedSongs) "https://api.deezer.com/user/me/tracks"
            else "https://api.deezer.com/playlist/${playlist.id}/tracks"
        val visited = HashSet<String>()
        while (!nextUrl.isNullOrBlank() && tracks.size < MAX_TRACKS) {
            val resolved = if (nextUrl.startsWith("/")) "https://api.deezer.com$nextUrl" else nextUrl
            if (!visited.add(resolved)) break
            val reqUrl = if ("access_token=" in resolved) resolved else deezerWithToken(resolved, session.arl)
            val root = json.parseToJsonElement(UnifiedPlaylistImporter.httpGetText(reqUrl, headers)).jsonObject
            if (root.containsKey("error")) throw IllegalStateException("Could not load Deezer tracks.")
            val data = root["data"] as? JsonArray ?: break
            for (el in data) {
                val obj = el as? JsonObject ?: continue
                val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank) ?: continue
                val artist = (obj["artist"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val album = (obj["album"] as? JsonObject)?.get("title")?.jsonPrimitive?.contentOrNull
                val dur = obj["duration"]?.jsonPrimitive?.intOrNull?.takeIf { it > 0 }
                tracks += ImportTrackCandidate(title = title, artist = artist, album = album, durationSeconds = dur)
            }
            onProgress(tracks.size)
            nextUrl = root["next"]?.jsonPrimitive?.contentOrNull
        }
        require(tracks.isNotEmpty()) { "No tracks found in \"${playlist.name}\"." }
        return ParsedExternalPlaylist(source = "Deezer", title = playlist.name, coverUrl = playlist.imageUrl, tracks = tracks)
    }

    // ------------------------------------------------------------------
    // Tidal Account Library
    // ------------------------------------------------------------------
    private fun loadTidalPlaylists(session: PlatformSession.Tidal): List<RemotePlaylistItem> {
        val headers = mapOf("x-tidal-session-id" to session.sessionId)
        val playlists = mutableListOf(
            RemotePlaylistItem(id = LIKED_ID, name = "Liked Songs", trackCount = 0, imageUrl = null, isLikedSongs = true),
        )
        var offset = 0
        val limit = 50
        while (playlists.size < 500) {
            val url = "https://api.tidal.com/v1/users/${session.userId}/playlists?offset=$offset&limit=$limit"
            val root = json.parseToJsonElement(UnifiedPlaylistImporter.httpGetText(url, headers)).jsonObject
            if (root.containsKey("errorCode")) throw IllegalStateException("Tidal session expired. Please sign in again.")
            val items = root["items"] as? JsonArray ?: break
            if (items.isEmpty()) break
            for (el in items) {
                val obj = el as? JsonObject ?: continue
                val id = obj["uuid"]?.jsonPrimitive?.contentOrNull ?: continue
                val name = obj["title"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank) ?: continue
                val count = obj["numberOfTracks"]?.jsonPrimitive?.intOrNull ?: 0
                val rawImg = (obj["squareImage"] ?: obj["image"])?.jsonPrimitive?.contentOrNull
                val imgUrl = rawImg?.let {
                    if (it.startsWith("http")) it else "https://resources.tidal.com/images/${it.replace('-', '/')}/320x320.jpg"
                }
                playlists += RemotePlaylistItem(id = id, name = name, trackCount = count, imageUrl = imgUrl)
            }
            if (items.size < limit) break
            offset += limit
        }
        return playlists
    }

    private fun loadTidalTracks(
        session: PlatformSession.Tidal,
        playlist: RemotePlaylistItem,
        onProgress: (Int) -> Unit,
    ): ParsedExternalPlaylist {
        val headers = mapOf("x-tidal-session-id" to session.sessionId)
        val path =
            if (playlist.isLikedSongs) "users/${session.userId}/favorites/tracks"
            else "playlists/${playlist.id}/tracks"
        val tracks = mutableListOf<ImportTrackCandidate>()
        var offset = 0
        val limit = 50
        while (tracks.size < MAX_TRACKS) {
            val url = "https://api.tidal.com/v1/$path?offset=$offset&limit=$limit"
            val root = json.parseToJsonElement(UnifiedPlaylistImporter.httpGetText(url, headers)).jsonObject
            if (root.containsKey("errorCode")) throw IllegalStateException("Could not load Tidal tracks.")
            val items = root["items"] as? JsonArray ?: break
            if (items.isEmpty()) break
            for (el in items) {
                val outer = el as? JsonObject ?: continue
                val obj = outer["item"] as? JsonObject ?: outer
                val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank) ?: continue
                val artists =
                    (obj["artists"] as? JsonArray)
                        ?.mapNotNull { (it as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull?.trim() }
                        ?.joinToString(", ")
                        ?.takeIf(String::isNotBlank)
                        ?: (obj["artist"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
                val album = (obj["album"] as? JsonObject)?.get("title")?.jsonPrimitive?.contentOrNull
                val dur = obj["duration"]?.jsonPrimitive?.intOrNull?.takeIf { it > 0 }
                tracks += ImportTrackCandidate(title = title, artist = artists, album = album, durationSeconds = dur)
            }
            onProgress(tracks.size)
            if (items.size < limit) break
            offset += limit
        }
        require(tracks.isNotEmpty()) { "No tracks found in \"${playlist.name}\"." }
        return ParsedExternalPlaylist(source = "Tidal", title = playlist.name, coverUrl = playlist.imageUrl, tracks = tracks)
    }

    // ------------------------------------------------------------------
    // Amazon Music Account Library
    // ------------------------------------------------------------------
    private fun loadAmazonPlaylists(session: PlatformSession.AmazonMusic): List<RemotePlaylistItem> {
        val headers = mapOf("Cookie" to session.cookies, "Accept" to "application/json")
        val url = "https://${session.host}/api/library/playlists?adjustedTracks=true&maxResults=500&sortColumn=default&sortDirection=ASC"
        val root = json.parseToJsonElement(UnifiedPlaylistImporter.httpGetText(url, headers)).jsonObject
        val playlists = mutableListOf(
            RemotePlaylistItem(id = LIKED_ID, name = "Liked Songs", trackCount = 0, imageUrl = null, isLikedSongs = true),
        )
        val arr = root["playlists"] as? JsonArray ?: JsonArray(emptyList())
        for (el in arr) {
            val obj = el as? JsonObject ?: continue
            val id = obj["playlistId"]?.jsonPrimitive?.contentOrNull ?: continue
            val name = obj["title"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank) ?: continue
            val count = obj["trackCount"]?.jsonPrimitive?.intOrNull ?: 0
            val img = obj["imageUrl"]?.jsonPrimitive?.contentOrNull
            playlists += RemotePlaylistItem(id = id, name = name, trackCount = count, imageUrl = img)
        }
        return playlists
    }

    private fun loadAmazonTracks(
        session: PlatformSession.AmazonMusic,
        playlist: RemotePlaylistItem,
        onProgress: (Int) -> Unit,
    ): ParsedExternalPlaylist {
        val headers = mapOf("Cookie" to session.cookies, "Accept" to "application/json")
        val path =
            if (playlist.isLikedSongs) "tracks?maxResults=500&sortColumn=default&sortDirection=ASC"
            else "playlists/${playlist.id}/tracks?maxResults=500"
        val url = "https://${session.host}/api/library/$path"
        val root = json.parseToJsonElement(UnifiedPlaylistImporter.httpGetText(url, headers)).jsonObject
        val arr = root["tracks"] as? JsonArray ?: throw IllegalStateException("Could not load Amazon Music tracks.")
        val ratingSuffix = Regex("""\s*\[(Explicit|Clean)\]$""", RegexOption.IGNORE_CASE)
        val tracks = mutableListOf<ImportTrackCandidate>()
        for (el in arr) {
            val obj = el as? JsonObject ?: continue
            val rawTitle = (obj["title"] ?: obj["name"])?.jsonPrimitive?.contentOrNull?.trim() ?: continue
            val title = rawTitle.replace(ratingSuffix, "").trim()
            if (title.isBlank()) continue
            val artist = (obj["byArtist"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull
                ?: obj["artist"]?.jsonPrimitive?.contentOrNull
                ?: ""
            val album = (obj["inAlbum"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull
                ?: obj["albumName"]?.jsonPrimitive?.contentOrNull
                ?: obj["album"]?.jsonPrimitive?.contentOrNull
            val dur =
                (obj["durationSeconds"] as? JsonPrimitive)?.intOrNull
                    ?: (obj["durationMs"] as? JsonPrimitive)?.longOrNull?.let { (it / 1000L).toInt() }
            tracks += ImportTrackCandidate(title = title, artist = artist, album = album, durationSeconds = dur?.takeIf { it > 0 })
        }
        onProgress(tracks.size)
        require(tracks.isNotEmpty()) { "No tracks found in \"${playlist.name}\"." }
        return ParsedExternalPlaylist(source = "Amazon Music", title = playlist.name, coverUrl = playlist.imageUrl, tracks = tracks)
    }
}
