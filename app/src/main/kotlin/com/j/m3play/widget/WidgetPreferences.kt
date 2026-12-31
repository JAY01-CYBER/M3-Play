/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.widget

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class WidgetType(
    val routeId: String,
    val title: String,
    val description: String,
    val sizeLabel: String,
) {
    MUSIC_PLAYER(
        routeId = "music",
        title = "Music player",
        description = "Full player card with artwork, progress bar and playback controls",
        sizeLabel = "4×2",
    ),
    MINI_PLAYER(
        routeId = "mini",
        title = "Mini player",
        description = "Compact floating pill bar with quick playback buttons",
        sizeLabel = "4×1",
    ),
    EXPRESSIVE_PLAYER(
        routeId = "expressive",
        title = "Expressive player",
        description = "Scalloped artwork with bold Material 3 Expressive controls",
        sizeLabel = "2×2",
    ),
    TURNTABLE(
        routeId = "turntable",
        title = "Turntable",
        description = "Circular vinyl disc artwork with playback and like controls",
        sizeLabel = "2×2",
    ),
    PLAYLISTS(
        routeId = "playlists",
        title = "Playlists",
        description = "One-tap playlist shortcuts with mini-player controls",
        sizeLabel = "4×3",
    );

    companion object {
        fun fromRoute(routeId: String): WidgetType =
            entries.firstOrNull { it.routeId.equals(routeId, ignoreCase = true) } ?: MUSIC_PLAYER
    }
}

enum class WidgetThemeMode(val label: String, val subtitle: String) {
    ARTWORK("Dynamic Artwork", "Matches colors extracted from the current album cover"),
    DYNAMIC("Material You", "Follows your device wallpaper & light/dark theme"),
    DARK("Dark Matte", "Deep charcoal card with crisp white controls"),
    LIGHT("Light Clean", "Soft bright card for light home screen setups"),
    AMOLED("AMOLED Black", "Pure pitch-black background for OLED screens"),
    GLASS("Frosted Glass", "Sleek translucent dark tint over your wallpaper"),
}

enum class WidgetArtworkShape(val label: String) {
    ROUNDED("Rounded"),
    COOKIE12("Scalloped Cookie"),
    CIRCLE("Circle"),
}

data class WidgetConfig(
    // Global visual styling
    val themeMode: WidgetThemeMode = WidgetThemeMode.ARTWORK,
    val backgroundOpacity: Float = 0.94f,
    val artworkShape: WidgetArtworkShape = WidgetArtworkShape.ROUNDED,
    // Music Player options
    val musicShowArtwork: Boolean = true,
    val musicShowArtist: Boolean = true,
    val musicShowProgress: Boolean = true,
    val musicShowSkipButtons: Boolean = true,
    val musicShowLikeButton: Boolean = true,
    // Mini Player options
    val miniShowArtwork: Boolean = true,
    val miniShowArtist: Boolean = true,
    val miniShowSkipButtons: Boolean = true,
    val miniShowLikeButton: Boolean = false,
    // Expressive Player options
    val expressiveShowTitle: Boolean = true,
    val expressiveShowSkipButtons: Boolean = true,
    val expressiveShowLikeButton: Boolean = true,
    val expressiveScallopedArt: Boolean = true,
    // Turntable options
    val turntableVinylGrooves: Boolean = true,
    val turntableShowTitle: Boolean = true,
    val turntableShowSkipButtons: Boolean = true,
    val turntableShowLikeButton: Boolean = true,
    // Playlists options
    val playlistsShowHeader: Boolean = true,
    val playlistsIncludeLiked: Boolean = true,
    val playlistsShowSongCount: Boolean = true,
)

object WidgetPreferences {
    private const val PREFS_NAME = "m3play_widget_studio_prefs"

    private val _config = MutableStateFlow(WidgetConfig())
    val config: StateFlow<WidgetConfig> = _config.asStateFlow()

    @Volatile
    private var loaded = false

    fun get(context: Context): WidgetConfig {
        if (!loaded) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            _config.value = readFromPrefs(prefs)
            loaded = true
        }
        return _config.value
    }

    fun update(context: Context, transform: (WidgetConfig) -> WidgetConfig) {
        val appCtx = context.applicationContext
        val current = get(appCtx)
        val updated = transform(current)
        _config.value = updated
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString("themeMode", updated.themeMode.name)
            .putFloat("backgroundOpacity", updated.backgroundOpacity.coerceIn(0.45f, 1f))
            .putString("artworkShape", updated.artworkShape.name)
            .putBoolean("musicShowArtwork", updated.musicShowArtwork)
            .putBoolean("musicShowArtist", updated.musicShowArtist)
            .putBoolean("musicShowProgress", updated.musicShowProgress)
            .putBoolean("musicShowSkipButtons", updated.musicShowSkipButtons)
            .putBoolean("musicShowLikeButton", updated.musicShowLikeButton)
            .putBoolean("miniShowArtwork", updated.miniShowArtwork)
            .putBoolean("miniShowArtist", updated.miniShowArtist)
            .putBoolean("miniShowSkipButtons", updated.miniShowSkipButtons)
            .putBoolean("miniShowLikeButton", updated.miniShowLikeButton)
            .putBoolean("expressiveShowTitle", updated.expressiveShowTitle)
            .putBoolean("expressiveShowSkipButtons", updated.expressiveShowSkipButtons)
            .putBoolean("expressiveShowLikeButton", updated.expressiveShowLikeButton)
            .putBoolean("expressiveScallopedArt", updated.expressiveScallopedArt)
            .putBoolean("turntableVinylGrooves", updated.turntableVinylGrooves)
            .putBoolean("turntableShowTitle", updated.turntableShowTitle)
            .putBoolean("turntableShowSkipButtons", updated.turntableShowSkipButtons)
            .putBoolean("turntableShowLikeButton", updated.turntableShowLikeButton)
            .putBoolean("playlistsShowHeader", updated.playlistsShowHeader)
            .putBoolean("playlistsIncludeLiked", updated.playlistsIncludeLiked)
            .putBoolean("playlistsShowSongCount", updated.playlistsShowSongCount)
            .apply()

        requestWidgetsRefresh(appCtx)
    }

    fun requestWidgetsRefresh(context: Context) {
        val intent = Intent(context.applicationContext, com.j.m3play.playback.MusicService::class.java).apply {
            action = M3PlayWidgetReceiver.ACTION_UPDATE_WIDGET
        }
        runCatching { context.applicationContext.startService(intent) }
    }

    private fun readFromPrefs(p: android.content.SharedPreferences): WidgetConfig {
        val theme = p.getString("themeMode", null)?.let { name ->
            WidgetThemeMode.entries.firstOrNull { it.name == name }
        } ?: WidgetThemeMode.ARTWORK
        val shape = p.getString("artworkShape", null)?.let { name ->
            WidgetArtworkShape.entries.firstOrNull { it.name == name }
        } ?: WidgetArtworkShape.ROUNDED
        return WidgetConfig(
            themeMode = theme,
            backgroundOpacity = p.getFloat("backgroundOpacity", 0.94f).coerceIn(0.45f, 1f),
            artworkShape = shape,
            musicShowArtwork = p.getBoolean("musicShowArtwork", true),
            musicShowArtist = p.getBoolean("musicShowArtist", true),
            musicShowProgress = p.getBoolean("musicShowProgress", true),
            musicShowSkipButtons = p.getBoolean("musicShowSkipButtons", true),
            musicShowLikeButton = p.getBoolean("musicShowLikeButton", true),
            miniShowArtwork = p.getBoolean("miniShowArtwork", true),
            miniShowArtist = p.getBoolean("miniShowArtist", true),
            miniShowSkipButtons = p.getBoolean("miniShowSkipButtons", true),
            miniShowLikeButton = p.getBoolean("miniShowLikeButton", false),
            expressiveShowTitle = p.getBoolean("expressiveShowTitle", true),
            expressiveShowSkipButtons = p.getBoolean("expressiveShowSkipButtons", true),
            expressiveShowLikeButton = p.getBoolean("expressiveShowLikeButton", true),
            expressiveScallopedArt = p.getBoolean("expressiveScallopedArt", true),
            turntableVinylGrooves = p.getBoolean("turntableVinylGrooves", true),
            turntableShowTitle = p.getBoolean("turntableShowTitle", true),
            turntableShowSkipButtons = p.getBoolean("turntableShowSkipButtons", true),
            turntableShowLikeButton = p.getBoolean("turntableShowLikeButton", true),
            playlistsShowHeader = p.getBoolean("playlistsShowHeader", true),
            playlistsIncludeLiked = p.getBoolean("playlistsIncludeLiked", true),
            playlistsShowSongCount = p.getBoolean("playlistsShowSongCount", true),
        )
    }
}
