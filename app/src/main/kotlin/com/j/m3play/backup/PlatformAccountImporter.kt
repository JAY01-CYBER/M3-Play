/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.backup

import java.util.concurrent.ConcurrentHashMap

import com.j.m3play.spotify.Spotify
import com.j.m3play.spotify.SpotifyAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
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

@Serializable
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

@Serializable
data class ConnectedPlatformAccount(
    val id: String,
    val platform: ImportPlatform,
    val displayName: String,
    val subtitle: String? = null,
    val avatarUrl: String? = null,
    val spDc: String? = null,
    val spKey: String? = null,
    val appleUserToken: String? = null,
    val deezerArl: String? = null,
    val tidalSessionId: String? = null,
    val tidalUserId: String? = null,
    val amazonCookies: String? = null,
    val amazonHost: String? = null,
    val importedPlaylistIds: Set<String> = emptySet(),
    val addedAt: Long = System.currentTimeMillis(),
) {
    val cookieDomainUrl: String
        get() =
            when (platform) {
                ImportPlatform.AMAZON_MUSIC -> "https://${amazonHost ?: "music.amazon.in"}"
                else -> PlatformAccountImporter.cookieUrlFor(platform)
            }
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

    data class Spotify(val spDc: String, val spKey: String = "") : PlatformSession {
        override val platform = ImportPlatform.SPOTIFY
        override val cookieDomainUrl = "https://open.spotify.com/"
    }

    data class AppleMusic(val userToken: String) : PlatformSession {
        override val platform = ImportPlatform.APPLE_MUSIC
        override val cookieDomainUrl = "https://music.apple.com"
    }

    data class Deezer(val arl: String) : PlatformSession {
        override val platform = ImportPlatform.DEEZER
        override val cookieDomainUrl = "https://www.deezer.com"
    }

    data class Tidal(val sessionId: String, val userId: String) : PlatformSession {
        override val platform = ImportPlatform.TIDAL
        override val cookieDomainUrl = "https://listen.tidal.com"
    }

    data class AmazonMusic(val cookies: String, val host: String) : PlatformSession {
        override val platform = ImportPlatform.AMAZON_MUSIC
        override val cookieDomainUrl = "https://$host"
    }
}

data class AmazonMarketplace(val label: String, val host: String)

object PlatformAccountImporter {
    private const val MAX_TRACKS = 2000
    private const val LIKED_ID = "__liked__"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val spotifyMutex = Mutex()
    private val spotifyTokenCache = ConcurrentHashMap<String, Pair<String, Long>>()

    private suspend fun getSpotifyToken(spDc: String, spKey: String): String {
        val now = System.currentTimeMillis()
        spotifyTokenCache[spDc]?.let { (tok, exp) ->
            if (now < exp && tok.isNotBlank()) return tok
        }
        val fetched = SpotifyAuth.fetchAccessToken(spDc, spKey).getOrThrow().accessToken
        spotifyTokenCache[spDc] = fetched to (now + 45L * 60L * 1000L)
        return fetched
    }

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
                val hasAuth =
                    Regex("""(?:^|;\s*)(?:at-main|at-acb[a-z]{2}|x-main|x-acb[a-z]{2}|session-token)=""")
                        .containsMatchIn(cookieHeader)
                val hasLoose =
                    allowLooseAmazon &&
                        (cookieHeader.contains("session-id=") || cookieHeader.contains("ubid-"))
                if (hasAuth || hasLoose) PlatformSession.AmazonMusic(cookies = cookieHeader, host = amazonHost) else null
            }
            ImportPlatform.YOUTUBE_MUSIC -> null
        }
    }

    private fun cookieValue(header: String?, name: String): String? =
        header
            ?.split(';')
            ?.asSequence()
            ?.map { it.trim() }
            ?.firstOrNull { it.startsWith("$name=") }
            ?.substringAfter('=')
            ?.trim()
            ?.takeIf(String::isNotBlank)

    suspend fun resolveAccountProfile(session: PlatformSession): ConnectedPlatformAccount =
        withContext(Dispatchers.IO) {
            when (session) {
                is PlatformSession.Spotify -> resolveSpotifyProfile(session)
                is PlatformSession.AppleMusic -> resolveAppleProfile(session)
                is PlatformSession.Deezer -> resolveDeezerProfile(session)
                is PlatformSession.Tidal -> resolveTidalProfile(session)
                is PlatformSession.AmazonMusic -> resolveAmazonProfile(session)
            }
        }

    private suspend fun resolveSpotifyProfile(session: PlatformSession.Spotify): ConnectedPlatformAccount {
        val accessToken = getSpotifyToken(session.spDc, session.spKey)
        val user =
            spotifyMutex.withLock {
                Spotify.accessToken = accessToken
                Spotify.me().getOrNull()
            }
        val uid = user?.id?.takeIf(String::isNotBlank) ?: session.spDc.hashCode().toUInt().toString(16)
        val display = user?.displayName?.takeIf(String::isNotBlank) ?: user?.id?.takeIf(String::isNotBlank) ?: "Spotify Account"
        val handle = user?.id?.takeIf { it.isNotBlank() && !it.equals(display, ignoreCase = true) }?.let { "@$it" }
        val avatar = user?.images?.firstOrNull()?.url?.takeIf(String::isNotBlank)
        return ConnectedPlatformAccount(
            id = "spotify:$uid",
            platform = ImportPlatform.SPOTIFY,
            displayName = display,
            subtitle = handle ?: "Spotify",
            avatarUrl = avatar,
            spDc = session.spDc,
            spKey = session.spKey,
        )
    }

    private fun resolveAppleProfile(session: PlatformSession.AppleMusic): ConnectedPlatformAccount {
        val devToken = UnifiedPlaylistImporter.fetchAppleDeveloperToken()
        val headers = mapOf(
            "Authorization" to "Bearer $devToken",
            "Music-User-Token" to session.userToken,
            "Origin" to "https://music.apple.com",
            "Referer" to "https://music.apple.com/",
        )
        var displayName: String? = null
        var subtitle: String? = null
        var avatarUrl: String? = null
        var profileId: String? = null

        runCatching {
            val body = UnifiedPlaylistImporter.httpGetText("https://api.music.apple.com/v1/me/social/profiles", headers)
            val obj = (json.parseToJsonElement(body).jsonObject["data"] as? JsonArray)?.firstOrNull()?.jsonObject
            profileId = obj?.get("id")?.jsonPrimitive?.contentOrNull
            val attrs = obj?.get("attributes")?.jsonObject
            displayName = attrs?.get("name")?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank)
            subtitle = attrs?.get("handle")?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank)
                ?.let { if (it.startsWith("@")) it else "@$it" }
            avatarUrl = (attrs?.get("artwork") as? JsonObject)?.get("url")?.jsonPrimitive?.contentOrNull
                ?.replace("{w}", "200")?.replace("{h}", "200")
        }

        val storefrontName = runCatching {
            val body = UnifiedPlaylistImporter.httpGetText("https://api.music.apple.com/v1/me/storefront", headers)
            val attrs = (json.parseToJsonElement(body).jsonObject["data"] as? JsonArray)
                ?.firstOrNull()?.jsonObject?.get("attributes")?.jsonObject
            attrs?.get("name")?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank)
        }.getOrNull()

        if (displayName.isNullOrBlank()) {
            runCatching {
                val body = UnifiedPlaylistImporter.httpGetText("https://api.music.apple.com/v1/me/library/playlists?limit=5", headers)
                val arr = json.parseToJsonElement(body).jsonObject["data"] as? JsonArray
                displayName = arr?.firstNotNullOfOrNull { el ->
                    (el as? JsonObject)?.get("attributes")?.jsonObject
                        ?.get("curatorName")?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank)
                }
            }
        }

        val finalName = displayName ?: storefrontName?.let { "Apple Music ($it)" } ?: "Apple Music Account"
        val uid = profileId ?: session.userToken.hashCode().toUInt().toString(16)
        return ConnectedPlatformAccount(
            id = "apple:$uid",
            platform = ImportPlatform.APPLE_MUSIC,
            displayName = finalName,
            subtitle = subtitle ?: storefrontName ?: "Apple Music",
            avatarUrl = avatarUrl,
            appleUserToken = session.userToken,
        )
    }

    private fun resolveDeezerProfile(session: PlatformSession.Deezer): ConnectedPlatformAccount {
        val headers = mapOf("Cookie" to "arl=${session.arl}")
        val url = deezerWithToken("https://api.deezer.com/user/me", session.arl)
        val root = runCatching { json.parseToJsonElement(UnifiedPlaylistImporter.httpGetText(url, headers)).jsonObject }.getOrNull()
        val uid = root?.get("id")?.jsonPrimitive?.contentOrNull ?: session.arl.hashCode().toUInt().toString(16)
        val name = root?.get("name")?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank) ?: "Deezer Account"
        val avatar = (root?.get("picture_medium") ?: root?.get("picture"))?.jsonPrimitive?.contentOrNull
        return ConnectedPlatformAccount(
            id = "deezer:$uid",
            platform = ImportPlatform.DEEZER,
            displayName = name,
            subtitle = "Deezer",
            avatarUrl = avatar,
            deezerArl = session.arl,
        )
    }

    private fun resolveTidalProfile(session: PlatformSession.Tidal): ConnectedPlatformAccount {
        val headers = mapOf("x-tidal-session-id" to session.sessionId)
        val root = runCatching {
            json.parseToJsonElement(
                UnifiedPlaylistImporter.httpGetText("https://api.tidal.com/v1/users/${session.userId}", headers),
            ).jsonObject
        }.getOrNull()
        val first = root?.get("firstName")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val last = root?.get("lastName")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val fullName = listOf(first, last).filter(String::isNotBlank).joinToString(" ").takeIf(String::isNotBlank)
        val username = root?.get("username")?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotBlank)
        val display = fullName ?: username ?: "Tidal Account"
        val rawPic = root?.get("picture")?.jsonPrimitive?.contentOrNull
        val avatar = rawPic?.let {
            if (it.startsWith("http")) it else "https://resources.tidal.com/images/${it.replace('-', '/')}/320x320.jpg"
        }
        return ConnectedPlatformAccount(
            id = "tidal:${session.userId}",
            platform = ImportPlatform.TIDAL,
            displayName = display,
            subtitle = username?.takeIf { it != display } ?: "Tidal",
            avatarUrl = avatar,
            tidalSessionId = session.sessionId,
            tidalUserId = session.userId,
        )
    }

    private fun resolveAmazonProfile(session: PlatformSession.AmazonMusic): ConnectedPlatformAccount {
        val regionLabel = amazonMarketplaces.firstOrNull { it.host.equals(session.host, ignoreCase = true) }?.label ?: session.host
        val uid = "${session.host}:${session.cookies.hashCode().toUInt().toString(16)}"
        return ConnectedPlatformAccount(
            id = "amazon:$uid",
            platform = ImportPlatform.AMAZON_MUSIC,
            displayName = "Amazon Music ($regionLabel)",
            subtitle = session.host,
            amazonCookies = session.cookies,
            amazonHost = session.host,
        )
    }

    suspend fun loadUserPlaylists(account: ConnectedPlatformAccount): List<RemotePlaylistItem> =
        withContext(Dispatchers.IO) {
            when (account.platform) {
                ImportPlatform.SPOTIFY -> loadSpotifyPlaylists(account)
                ImportPlatform.APPLE_MUSIC -> loadApplePlaylists(account)
                ImportPlatform.DEEZER -> loadDeezerPlaylists(account)
                ImportPlatform.TIDAL -> loadTidalPlaylists(account)
                ImportPlatform.AMAZON_MUSIC -> loadAmazonPlaylists(account)
                ImportPlatform.YOUTUBE_MUSIC -> emptyList()
            }
        }

    suspend fun loadPlaylistTracks(
        account: ConnectedPlatformAccount,
        playlist: RemotePlaylistItem,
        onProgress: (loaded: Int) -> Unit = {},
    ): ParsedExternalPlaylist =
        withContext(Dispatchers.IO) {
            when (account.platform) {
                ImportPlatform.SPOTIFY -> loadSpotifyTracks(account, playlist, onProgress)
                ImportPlatform.APPLE_MUSIC -> loadAppleTracks(account, playlist, onProgress)
                ImportPlatform.DEEZER -> loadDeezerTracks(account, playlist, onProgress)
                ImportPlatform.TIDAL -> loadTidalTracks(account, playlist, onProgress)
                ImportPlatform.AMAZON_MUSIC -> loadAmazonTracks(account, playlist, onProgress)
                ImportPlatform.YOUTUBE_MUSIC -> throw IllegalStateException("Unsupported account platform")
            }
        }

    private suspend fun loadSpotifyPlaylists(account: ConnectedPlatformAccount): List<RemotePlaylistItem> {
        val spDc = account.spDc?.takeIf(String::isNotBlank) ?: error("Spotify session missing. Sign in again.")
        val accessToken = getSpotifyToken(spDc, account.spKey.orEmpty())
        return spotifyMutex.withLock {
            Spotify.accessToken = accessToken
            val playlists = mutableListOf(
                RemotePlaylistItem(id = LIKED_ID, name = "Liked Songs", trackCount = 0, imageUrl = null, isLikedSongs = true),
            )
            var offset = 0
            val limit = 50
            val seen = HashSet<String>()
            while (playlists.size < 500) {
                val page = Spotify.myPlaylists(limit = limit, offset = offset).getOrThrow()
                if (page.items.isEmpty()) break
                for (pl in page.items) {
                    val id = pl.id.ifBlank { continue }
                    if (!seen.add(id)) continue
                    playlists += RemotePlaylistItem(
                        id = id,
                        name = pl.name.ifBlank { "Spotify Playlist" },
                        trackCount = pl.tracks?.total ?: 0,
                        imageUrl = pl.images.firstOrNull()?.url?.takeIf(String::isNotBlank),
                    )
                }
                offset += page.items.size
                if (offset >= page.total || page.items.size < limit) break
            }
            playlists
        }
    }

    private suspend fun loadSpotifyTracks(
        account: ConnectedPlatformAccount,
        playlist: RemotePlaylistItem,
        onProgress: (Int) -> Unit,
    ): ParsedExternalPlaylist {
        val spDc = account.spDc?.takeIf(String::isNotBlank) ?: error("Spotify session missing. Sign in again.")
        val accessToken = getSpotifyToken(spDc, account.spKey.orEmpty())
        val tracks = spotifyMutex.withLock {
            Spotify.accessToken = accessToken
            val collected = mutableListOf<ImportTrackCandidate>()
            if (playlist.isLikedSongs) {
                var offset = 0
                while (collected.size < MAX_TRACKS) {
                    val page = Spotify.likedSongs(limit = 50, offset = offset).getOrThrow()
                    if (page.items.isEmpty()) break
                    for (saved in page.items) {
                        val tr = saved.track
                        if (tr.name.isBlank()) continue
                        collected += ImportTrackCandidate(
                            title = tr.name,
                            artist = tr.artists.mapNotNull { it.name.takeIf(String::isNotBlank) }.joinToString(", "),
                            album = tr.album?.name,
                            durationSeconds = (tr.durationMs / 1000).takeIf { it > 0 },
                        )
                    }
                    onProgress(collected.size)
                    offset += page.items.size
                    if (offset >= page.total || page.items.size < 50) break
                }
            } else {
                var offset = 0
                while (collected.size < MAX_TRACKS) {
                    val page = Spotify.playlistTracks(playlistId = playlist.id, limit = 100, offset = offset).getOrThrow()
                    if (page.items.isEmpty()) break
                    for (item in page.items) {
                        val tr = item.track ?: continue
                        if (tr.name.isBlank()) continue
                        collected += ImportTrackCandidate(
                            title = tr.name,
                            artist = tr.artists.mapNotNull { it.name.takeIf(String::isNotBlank) }.joinToString(", "),
                            album = tr.album?.name,
                            durationSeconds = (tr.durationMs / 1000).takeIf { it > 0 },
                        )
                    }
                    onProgress(collected.size)
                    offset += page.items.size
                    if (offset >= page.total || page.items.size < 100) break
                }
            }
            collected
        }
        require(tracks.isNotEmpty()) { "No tracks found in \"${playlist.name}\"." }
        return ParsedExternalPlaylist(source = "Spotify", title = playlist.name, coverUrl = playlist.imageUrl, tracks = tracks)
    }

    private fun loadApplePlaylists(account: ConnectedPlatformAccount): List<RemotePlaylistItem> {
        val userToken = account.appleUserToken?.takeIf(String::isNotBlank) ?: error("Apple Music session missing.")
        val devToken = UnifiedPlaylistImporter.fetchAppleDeveloperToken()
        val headers = mapOf(
            "Authorization" to "Bearer $devToken",
            "Music-User-Token" to userToken,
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
        account: ConnectedPlatformAccount,
        playlist: RemotePlaylistItem,
        onProgress: (Int) -> Unit,
    ): ParsedExternalPlaylist {
        val userToken = account.appleUserToken?.takeIf(String::isNotBlank) ?: error("Apple Music session missing.")
        val devToken = UnifiedPlaylistImporter.fetchAppleDeveloperToken()
        val headers = mapOf(
            "Authorization" to "Bearer $devToken",
            "Music-User-Token" to userToken,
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

    private fun deezerWithToken(url: String, arl: String): String {
        val sep = if ('?' in url) '&' else '?'
        return "$url${sep}access_token=${URLEncoder.encode(arl, "UTF-8")}"
    }

    private fun loadDeezerPlaylists(account: ConnectedPlatformAccount): List<RemotePlaylistItem> {
        val arl = account.deezerArl?.takeIf(String::isNotBlank) ?: error("Deezer session missing.")
        val headers = mapOf("Cookie" to "arl=$arl")
        val playlists = mutableListOf(
            RemotePlaylistItem(id = LIKED_ID, name = "Liked Songs", trackCount = 0, imageUrl = null, isLikedSongs = true),
        )
        var nextUrl: String? = "https://api.deezer.com/user/me/playlists"
        val visited = HashSet<String>()
        while (!nextUrl.isNullOrBlank() && playlists.size < 500) {
            val resolved = if (nextUrl.startsWith("/")) "https://api.deezer.com$nextUrl" else nextUrl
            if (!visited.add(resolved)) break
            val reqUrl = if ("access_token=" in resolved) resolved else deezerWithToken(resolved, arl)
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
        account: ConnectedPlatformAccount,
        playlist: RemotePlaylistItem,
        onProgress: (Int) -> Unit,
    ): ParsedExternalPlaylist {
        val arl = account.deezerArl?.takeIf(String::isNotBlank) ?: error("Deezer session missing.")
        val headers = mapOf("Cookie" to "arl=$arl")
        val tracks = mutableListOf<ImportTrackCandidate>()
        var nextUrl: String? =
            if (playlist.isLikedSongs) "https://api.deezer.com/user/me/tracks"
            else "https://api.deezer.com/playlist/${playlist.id}/tracks"
        val visited = HashSet<String>()
        while (!nextUrl.isNullOrBlank() && tracks.size < MAX_TRACKS) {
            val resolved = if (nextUrl.startsWith("/")) "https://api.deezer.com$nextUrl" else nextUrl
            if (!visited.add(resolved)) break
            val reqUrl = if ("access_token=" in resolved) resolved else deezerWithToken(resolved, arl)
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

    private fun loadTidalPlaylists(account: ConnectedPlatformAccount): List<RemotePlaylistItem> {
        val sid = account.tidalSessionId?.takeIf(String::isNotBlank) ?: error("Tidal session missing.")
        val uid = account.tidalUserId?.takeIf(String::isNotBlank) ?: error("Tidal user ID missing.")
        val headers = mapOf("x-tidal-session-id" to sid)
        val playlists = mutableListOf(
            RemotePlaylistItem(id = LIKED_ID, name = "Liked Songs", trackCount = 0, imageUrl = null, isLikedSongs = true),
        )
        var offset = 0
        while (playlists.size < 500) {
            val url = "https://api.tidal.com/v1/users/$uid/playlists?offset=$offset&limit=50"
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
            if (items.size < 50) break
            offset += 50
        }
        return playlists
    }

    private fun loadTidalTracks(
        account: ConnectedPlatformAccount,
        playlist: RemotePlaylistItem,
        onProgress: (Int) -> Unit,
    ): ParsedExternalPlaylist {
        val sid = account.tidalSessionId?.takeIf(String::isNotBlank) ?: error("Tidal session missing.")
        val uid = account.tidalUserId?.takeIf(String::isNotBlank) ?: error("Tidal user ID missing.")
        val headers = mapOf("x-tidal-session-id" to sid)
        val path = if (playlist.isLikedSongs) "users/$uid/favorites/tracks" else "playlists/${playlist.id}/tracks"
        val tracks = mutableListOf<ImportTrackCandidate>()
        var offset = 0
        while (tracks.size < MAX_TRACKS) {
            val url = "https://api.tidal.com/v1/$path?offset=$offset&limit=50"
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
            if (items.size < 50) break
            offset += 50
        }
        require(tracks.isNotEmpty()) { "No tracks found in \"${playlist.name}\"." }
        return ParsedExternalPlaylist(source = "Tidal", title = playlist.name, coverUrl = playlist.imageUrl, tracks = tracks)
    }

    private fun loadAmazonPlaylists(account: ConnectedPlatformAccount): List<RemotePlaylistItem> {
        val cookies = account.amazonCookies?.takeIf(String::isNotBlank) ?: error("Amazon Music session missing.")
        val host = account.amazonHost?.takeIf(String::isNotBlank) ?: "music.amazon.in"
        val headers = mapOf("Cookie" to cookies, "Accept" to "application/json")
        val url = "https://$host/api/library/playlists?adjustedTracks=true&maxResults=500&sortColumn=default&sortDirection=ASC"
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
        account: ConnectedPlatformAccount,
        playlist: RemotePlaylistItem,
        onProgress: (Int) -> Unit,
    ): ParsedExternalPlaylist {
        val cookies = account.amazonCookies?.takeIf(String::isNotBlank) ?: error("Amazon Music session missing.")
        val host = account.amazonHost?.takeIf(String::isNotBlank) ?: "music.amazon.in"
        val headers = mapOf("Cookie" to cookies, "Accept" to "application/json")
        val path =
            if (playlist.isLikedSongs) "tracks?maxResults=500&sortColumn=default&sortDirection=ASC"
            else "playlists/${playlist.id}/tracks?maxResults=500"
        val url = "https://$host/api/library/$path"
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
