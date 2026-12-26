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

    @Volatile
    private var appContext: Context? = null

    private val _sources = MutableStateFlow<PlaylistSourceMap>(emptyMap())
    val sources: StateFlow<PlaylistSourceMap> = _sources.asStateFlow()

    fun init(context: Context) {
        if (appContext != null) return
        val ctx = context.applicationContext
        appContext = ctx
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val loaded = linkedMapOf<String, String>()
        prefs.all.forEach { (k, v) ->
            if (v is String) loaded[k] = v
        }
        if (loaded.isNotEmpty()) {
            _sources.value = loaded + _sources.value
        }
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

    fun resolve(playlist: Playlist, sourceMap: Map<String, String> = _sources.value): PlaylistSource {
        sourceMap[playlist.id]?.let { key ->
            PlaylistSource.fromKey(key)?.let { return it }
        }
        if (!playlist.playlist.browseId.isNullOrBlank()) {
            return PlaylistSource.YOUTUBE_MUSIC
        }
        val cover = (playlist.playlist.thumbnailUrl ?: playlist.thumbnails.firstOrNull()).orEmpty().lowercase()
        return when {
            "scdn.co" in cover || "spotifycdn" in cover || "spotify.com" in cover -> PlaylistSource.SPOTIFY
            "mzstatic.com" in cover || "apple.com" in cover -> PlaylistSource.APPLE_MUSIC
            "dzcdn.net" in cover || "deezer.com" in cover -> PlaylistSource.DEEZER
            "tidal.com" in cover -> PlaylistSource.TIDAL
            "media-amazon.com" in cover || "images-amazon.com" in cover || "amazon." in cover -> PlaylistSource.AMAZON_MUSIC
            else -> PlaylistSource.LOCAL
        }
    }
}
