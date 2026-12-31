/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.backup

import android.content.Context
import com.j.m3play.R
import com.j.m3play.db.entities.Playlist
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

enum class PlaylistSource(
    val key: String,
    val label: String,
    val iconRes: Int,
) {
    SPOTIFY("spotify", "Spotify", R.drawable.ic_platform_spotify),
    APPLE_MUSIC("apple_music", "Apple Music", R.drawable.ic_platform_apple_music),
    DEEZER("deezer", "Deezer", R.drawable.ic_platform_deezer),
    TIDAL("tidal", "Tidal", R.drawable.ic_platform_tidal),
    AMAZON_MUSIC("amazon_music", "Amazon Music", R.drawable.ic_platform_amazon_music),
    YOUTUBE_MUSIC("youtube_music", "YouTube Music", R.drawable.ic_platform_youtube_music),
    LOCAL("local", "Local playlists", R.drawable.library_music);

    companion object {
        fun fromKey(key: String?): PlaylistSource? = entries.firstOrNull { it.key == key }

        fun fromLabel(sourceName: String?): PlaylistSource {
            val lower = sourceName.orEmpty().lowercase()
            return when {
                "spotify" in lower -> SPOTIFY
                "apple" in lower -> APPLE_MUSIC
                "deezer" in lower -> DEEZER
                "tidal" in lower -> TIDAL
                "amazon" in lower -> AMAZON_MUSIC
                "youtube" in lower -> YOUTUBE_MUSIC
                else -> LOCAL
            }
        }
    }
}

typealias PlaylistSourceMap = Map<String, String>

object PlaylistSourceStore {
    private const val PREFS_NAME = "m3play_playlist_sources_v1"
    private const val ACCOUNTS_PREFS_NAME = "m3play_platform_accounts_v1"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var likedSongsPlatforms: Set<PlaylistSource> = emptySet()

    private val _sources = MutableStateFlow<PlaylistSourceMap>(emptyMap())
    val sources: StateFlow<PlaylistSourceMap> = _sources.asStateFlow()

    fun init(context: Context) {
        val ctx = context.applicationContext
        val firstInit = appContext == null
        appContext = ctx
        refreshLikedPlatforms(ctx)
        if (!firstInit) return
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val loaded = linkedMapOf<String, String>()
        prefs.all.forEach { (k, v) ->
            if (v is String) loaded[k] = v
        }
        if (loaded.isNotEmpty()) {
            _sources.value = loaded + _sources.value
        }
    }

    private fun refreshLikedPlatforms(ctx: Context) {
        val raw = ctx.getSharedPreferences(ACCOUNTS_PREFS_NAME, Context.MODE_PRIVATE).getString("accounts_json", null)
        if (raw.isNullOrBlank()) return
        val found = linkedSetOf<PlaylistSource>()
        runCatching {
            val arr = json.parseToJsonElement(raw) as? JsonArray ?: return@runCatching
            for (el in arr) {
                val obj = el as? JsonObject ?: continue
                val platName = obj["platform"]?.jsonPrimitive?.contentOrNull ?: continue
                val imported = obj["importedPlaylistIds"] as? JsonArray ?: continue
                val hasLiked = imported.any { it.jsonPrimitive.contentOrNull == "__liked__" }
                if (hasLiked) {
                    found += PlaylistSource.fromLabel(platName)
                }
            }
        }
        likedSongsPlatforms = found
    }

    fun record(playlistId: String, sourceLabel: String) {
        val key = PlaylistSource.fromLabel(sourceLabel).key
        _sources.value = _sources.value + (playlistId to key)
        appContext
            ?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.putString(playlistId, key)
            ?.apply()
    }

    fun resolve(playlist: Playlist, sourceMap: PlaylistSourceMap = _sources.value): PlaylistSource {
        sourceMap[playlist.id]?.let { key ->
            PlaylistSource.fromKey(key)?.let { return it }
        }
        if (!playlist.playlist.browseId.isNullOrBlank()) {
            return PlaylistSource.YOUTUBE_MUSIC
        }
        val cover = (playlist.playlist.thumbnailUrl ?: playlist.thumbnails.firstOrNull()).orEmpty().lowercase()
        when {
            "scdn.co" in cover || "spotifycdn" in cover || "spotify.com" in cover -> return PlaylistSource.SPOTIFY
            "mzstatic.com" in cover || "apple.com" in cover -> return PlaylistSource.APPLE_MUSIC
            "dzcdn.net" in cover || "deezer.com" in cover -> return PlaylistSource.DEEZER
            "tidal.com" in cover -> return PlaylistSource.TIDAL
            "media-amazon.com" in cover || "images-amazon.com" in cover || "amazon." in cover -> return PlaylistSource.AMAZON_MUSIC
        }
        val title = playlist.playlist.name.trim()
        if (title.equals("Liked Songs", ignoreCase = true) && likedSongsPlatforms.isNotEmpty()) {
            return if (PlaylistSource.SPOTIFY in likedSongsPlatforms) PlaylistSource.SPOTIFY else likedSongsPlatforms.first()
        }
        if (title.equals("Library Songs", ignoreCase = true) && PlaylistSource.APPLE_MUSIC in likedSongsPlatforms) {
            return PlaylistSource.APPLE_MUSIC
        }
        return PlaylistSource.LOCAL
    }
}
