/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.widget

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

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
    ),
    RECOGNITION(
        routeId = "recognition",
        title = "Song recognition",
        description = "One-tap Shazam-style song identifier right on your home screen",
        sizeLabel = "2×2",
    );

    companion object {
        fun fromRoute(routeId: String): WidgetType =
            entries.firstOrNull { it.routeId.equals(routeId, ignoreCase = true) } ?: MUSIC_PLAYER
    }
}

enum class WidgetThemeMode(val label: String, val subtitle: String) {
    DYNAMIC("Match App Theme", "Matches your app's exact light/dark & dynamic album colors"),
    ARTWORK_LIGHT("Artwork Pastel", "Soft light pastel card tinted from album artwork"),
    ARTWORK("Artwork Dark", "Deep rich dark card tinted from album artwork"),
    CUSTOM("Custom Color", "Use your own picked accent color for this widget"),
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

data class WidgetStyle(
    val themeMode: WidgetThemeMode = WidgetThemeMode.DYNAMIC,
    val customColorArgb: Int = 0xFF6750A4.toInt(),
    val customDarkCard: Boolean = true,
    val backgroundOpacity: Float = 0.96f,
    val artworkShape: WidgetArtworkShape = WidgetArtworkShape.ROUNDED,
)

data class ResolvedWidgetPalette(
    val backgroundRgb: Int,
    val bgAlphaInt: Int,
    val cardRgb: Int,
    val cardAlphaInt: Int,
    val titleColor: Int,
    val subtitleColor: Int,
    val accentRgb: Int,
    val onAccentColor: Int,
    val buttonSurfaceRgb: Int,
    val buttonSurfaceAlphaInt: Int,
    val buttonIconColor: Int,
    val likeActiveColor: Int,
    val progressTrackColor: Int,
)

data class AppThemeColorsSnapshot(
    val bg: Int,
    val card: Int,
    val title: Int,
    val subtitle: Int,
    val accent: Int,
    val onAccent: Int,
    val isDark: Boolean,
)

data class WidgetConfig(
    val styles: Map<WidgetType, WidgetStyle> = WidgetType.entries.associateWith { WidgetStyle() },
    val musicShowArtwork: Boolean = true,
    val musicShowArtist: Boolean = true,
    val musicShowProgress: Boolean = true,
    val musicShowSkipButtons: Boolean = true,
    val musicShowLikeButton: Boolean = true,
    val miniShowArtwork: Boolean = true,
    val miniShowArtist: Boolean = true,
    val miniShowSkipButtons: Boolean = true,
    val miniShowLikeButton: Boolean = false,
    val expressiveShowTitle: Boolean = true,
    val expressiveShowSkipButtons: Boolean = true,
    val expressiveShowLikeButton: Boolean = true,
    val expressiveScallopedArt: Boolean = true,
    val turntableVinylGrooves: Boolean = true,
    val turntableShowTitle: Boolean = true,
    val turntableShowSkipButtons: Boolean = true,
    val turntableShowLikeButton: Boolean = true,
    val playlistsShowHeader: Boolean = true,
    val playlistsIncludeLiked: Boolean = true,
    val playlistsShowSongCount: Boolean = true,
    val recognitionShowSubtitle: Boolean = true,
) {
    fun styleFor(type: WidgetType): WidgetStyle = styles[type] ?: WidgetStyle()
}

val WIDGET_CUSTOM_COLOR_SWATCHES: List<Int> = listOf(
    0xFFE53935.toInt(), // Crimson Red
    0xFFEC407A.toInt(), // Rose Pink
    0xFF8E24AA.toInt(), // Royal Purple
    0xFF5E35B1.toInt(), // Deep Indigo
    0xFF1E88E5.toInt(), // Ocean Blue
    0xFF00ACC1.toInt(), // Cyan Teal
    0xFF00897B.toInt(), // Emerald
    0xFF43A047.toInt(), // Forest Green
    0xFFFDD835.toInt(), // Golden Amber
    0xFFFB8C00.toInt(), // Sunset Orange
    0xFF8D6E63.toInt(), // Warm Mocha
    0xFF546E7A.toInt(), // Slate Blue
)

object WidgetPreferences {
    private const val PREFS_NAME = "m3play_widget_studio_prefs"

    private val _config = MutableStateFlow(WidgetConfig())
    val config: StateFlow<WidgetConfig> = _config.asStateFlow()

    private val _appTheme = MutableStateFlow<AppThemeColorsSnapshot?>(null)
    val appTheme: StateFlow<AppThemeColorsSnapshot?> = _appTheme.asStateFlow()

    @Volatile
    private var loaded = false

    fun get(context: Context): WidgetConfig {
        if (!loaded) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            _config.value = readFromPrefs(prefs)
            _appTheme.value = readAppTheme(prefs)
            loaded = true
        }
        return _config.value
    }

    fun getAppTheme(context: Context): AppThemeColorsSnapshot? {
        get(context)
        return _appTheme.value
    }

    fun syncAppTheme(context: Context, snapshot: AppThemeColorsSnapshot) {
        val appCtx = context.applicationContext
        val prev = getAppTheme(appCtx)
        if (prev == snapshot) return
        _appTheme.value = snapshot
        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean("hasAppTheme", true)
            .putInt("appBg", snapshot.bg)
            .putInt("appCard", snapshot.card)
            .putInt("appTitle", snapshot.title)
            .putInt("appSub", snapshot.subtitle)
            .putInt("appAccent", snapshot.accent)
            .putInt("appOnAccent", snapshot.onAccent)
            .putBoolean("appIsDark", snapshot.isDark)
            .apply()
        M3PlayWidgetManager.triggerInstantRefresh()
    }

    fun updateStyle(context: Context, type: WidgetType, transform: (WidgetStyle) -> WidgetStyle) {
        update(context) { cfg ->
            val nextStyles = cfg.styles.toMutableMap()
            nextStyles[type] = transform(cfg.styleFor(type))
            cfg.copy(styles = nextStyles)
        }
    }

    fun applyStyleToAll(context: Context, style: WidgetStyle) {
        update(context) { cfg ->
            cfg.copy(styles = WidgetType.entries.associateWith { style })
        }
    }

    fun resetWidget(context: Context, type: WidgetType) {
        update(context) { cfg ->
            val nextStyles = cfg.styles.toMutableMap()
            nextStyles[type] = WidgetStyle()
            when (type) {
                WidgetType.MUSIC_PLAYER -> cfg.copy(
                    styles = nextStyles,
                    musicShowArtwork = true,
                    musicShowArtist = true,
                    musicShowProgress = true,
                    musicShowSkipButtons = true,
                    musicShowLikeButton = true,
                )
                WidgetType.MINI_PLAYER -> cfg.copy(
                    styles = nextStyles,
                    miniShowArtwork = true,
                    miniShowArtist = true,
                    miniShowSkipButtons = true,
                    miniShowLikeButton = false,
                )
                WidgetType.EXPRESSIVE_PLAYER -> cfg.copy(
                    styles = nextStyles,
                    expressiveShowTitle = true,
                    expressiveShowSkipButtons = true,
                    expressiveShowLikeButton = true,
                    expressiveScallopedArt = true,
                )
                WidgetType.TURNTABLE -> cfg.copy(
                    styles = nextStyles,
                    turntableVinylGrooves = true,
                    turntableShowTitle = true,
                    turntableShowSkipButtons = true,
                    turntableShowLikeButton = true,
                )
                WidgetType.PLAYLISTS -> cfg.copy(
                    styles = nextStyles,
                    playlistsShowHeader = true,
                    playlistsIncludeLiked = true,
                    playlistsShowSongCount = true,
                )
                WidgetType.RECOGNITION -> cfg.copy(
                    styles = nextStyles,
                    recognitionShowSubtitle = true,
                )
            }
        }
    }

    fun update(context: Context, transform: (WidgetConfig) -> WidgetConfig) {
        val appCtx = context.applicationContext
        val current = get(appCtx)
        val updated = transform(current)
        _config.value = updated
        val editor = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        WidgetType.entries.forEach { type ->
            val s = updated.styleFor(type)
            val p = "w_${type.routeId}_"
            editor.putString("${p}themeMode", s.themeMode.name)
            editor.putInt("${p}customColor", s.customColorArgb)
            editor.putBoolean("${p}customDark", s.customDarkCard)
            editor.putFloat("${p}opacity", s.backgroundOpacity.coerceIn(0.45f, 1f))
            editor.putString("${p}shape", s.artworkShape.name)
        }
        editor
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
            .putBoolean("recognitionShowSubtitle", updated.recognitionShowSubtitle)
            .apply()

        M3PlayWidgetManager.triggerInstantRefresh()
        val intent = Intent(appCtx, com.j.m3play.playback.MusicService::class.java).apply {
            action = M3PlayWidgetReceiver.ACTION_UPDATE_WIDGET
        }
        runCatching { appCtx.startService(intent) }
    }

    private fun readAppTheme(p: android.content.SharedPreferences): AppThemeColorsSnapshot? {
        if (!p.getBoolean("hasAppTheme", false)) return null
        return AppThemeColorsSnapshot(
            bg = p.getInt("appBg", 0xFFF3EDF7.toInt()),
            card = p.getInt("appCard", 0xFFE6E0E9.toInt()),
            title = p.getInt("appTitle", 0xFF1D1B20.toInt()),
            subtitle = p.getInt("appSub", 0xFF49454F.toInt()),
            accent = p.getInt("appAccent", 0xFF6750A4.toInt()),
            onAccent = p.getInt("appOnAccent", Color.WHITE),
            isDark = p.getBoolean("appIsDark", false),
        )
    }

    private fun readFromPrefs(p: android.content.SharedPreferences): WidgetConfig {
        val legacyTheme = p.getString("themeMode", null)?.let { name ->
            WidgetThemeMode.entries.firstOrNull { it.name == name }
        } ?: WidgetThemeMode.DYNAMIC
        val legacyOpacity = p.getFloat("backgroundOpacity", 0.96f).coerceIn(0.45f, 1f)
        val legacyShape = p.getString("artworkShape", null)?.let { name ->
            WidgetArtworkShape.entries.firstOrNull { it.name == name }
        } ?: WidgetArtworkShape.ROUNDED

        val styles = WidgetType.entries.associateWith { type ->
            val pref = "w_${type.routeId}_"
            val t = p.getString("${pref}themeMode", null)?.let { name ->
                WidgetThemeMode.entries.firstOrNull { it.name == name }
            } ?: legacyTheme
            val s = p.getString("${pref}shape", null)?.let { name ->
                WidgetArtworkShape.entries.firstOrNull { it.name == name }
            } ?: legacyShape
            WidgetStyle(
                themeMode = t,
                customColorArgb = p.getInt("${pref}customColor", 0xFF6750A4.toInt()),
                customDarkCard = p.getBoolean("${pref}customDark", true),
                backgroundOpacity = p.getFloat("${pref}opacity", legacyOpacity).coerceIn(0.45f, 1f),
                artworkShape = s,
            )
        }

        return WidgetConfig(
            styles = styles,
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
            recognitionShowSubtitle = p.getBoolean("recognitionShowSubtitle", true),
        )
    }
}

object WidgetColorResolver {
    fun extractSeed(palette: Palette?): Int? {
        return palette?.vibrantSwatch?.rgb
            ?: palette?.dominantSwatch?.rgb
            ?: palette?.darkVibrantSwatch?.rgb
            ?: palette?.mutedSwatch?.rgb
            ?: palette?.lightVibrantSwatch?.rgb
    }

    private fun buildTintedLight(seed: Int, opacityInt: Int): ResolvedWidgetPalette {
        val bg = ColorUtils.blendARGB(seed, Color.WHITE, 0.84f)
        val card = ColorUtils.blendARGB(seed, Color.WHITE, 0.72f)
        val accent = ColorUtils.blendARGB(seed, Color.BLACK, 0.36f)
        val onAccent = if (ColorUtils.calculateLuminance(accent) > 0.48) 0xFF181410.toInt() else Color.WHITE
        val title = ColorUtils.blendARGB(seed, Color.BLACK, 0.84f)
        val sub = ColorUtils.blendARGB(seed, Color.BLACK, 0.60f)
        val btnSurface = ColorUtils.blendARGB(seed, Color.BLACK, 0.40f)
        return ResolvedWidgetPalette(
            backgroundRgb = bg,
            bgAlphaInt = opacityInt,
            cardRgb = card,
            cardAlphaInt = opacityInt,
            titleColor = title,
            subtitleColor = sub,
            accentRgb = accent,
            onAccentColor = onAccent,
            buttonSurfaceRgb = btnSurface,
            buttonSurfaceAlphaInt = 28,
            buttonIconColor = title,
            likeActiveColor = 0xFFE91E63.toInt(),
            progressTrackColor = ColorUtils.setAlphaComponent(title, 46),
        )
    }

    private fun buildTintedDark(seed: Int, opacityInt: Int): ResolvedWidgetPalette {
        val bg = ColorUtils.blendARGB(seed, Color.BLACK, 0.64f)
        val card = ColorUtils.blendARGB(seed, Color.BLACK, 0.50f)
        val accent = ColorUtils.blendARGB(seed, Color.WHITE, 0.66f)
        val onAccent = if (ColorUtils.calculateLuminance(accent) > 0.45) ColorUtils.blendARGB(seed, Color.BLACK, 0.78f) else Color.WHITE
        return ResolvedWidgetPalette(
            backgroundRgb = bg,
            bgAlphaInt = opacityInt,
            cardRgb = card,
            cardAlphaInt = (opacityInt * 0.94f).roundToInt().coerceIn(115, 255),
            titleColor = Color.WHITE,
            subtitleColor = ColorUtils.setAlphaComponent(Color.WHITE, 205),
            accentRgb = accent,
            onAccentColor = onAccent,
            buttonSurfaceRgb = Color.WHITE,
            buttonSurfaceAlphaInt = 38,
            buttonIconColor = Color.WHITE,
            likeActiveColor = 0xFFFF5A79.toInt(),
            progressTrackColor = ColorUtils.setAlphaComponent(Color.WHITE, 64),
        )
    }

    fun resolve(
        context: Context,
        style: WidgetStyle,
        artworkSeed: Int?,
        appThemeOverride: AppThemeColorsSnapshot? = null,
    ): ResolvedWidgetPalette {
        val opacityInt = (style.backgroundOpacity.coerceIn(0.45f, 1f) * 255f).roundToInt()
        val fallbackSeed = 0xFF7B5728.toInt()

        return when (style.themeMode) {
            WidgetThemeMode.CUSTOM -> {
                if (style.customDarkCard) buildTintedDark(style.customColorArgb, opacityInt)
                else buildTintedLight(style.customColorArgb, opacityInt)
            }

            WidgetThemeMode.ARTWORK_LIGHT -> buildTintedLight(artworkSeed ?: fallbackSeed, opacityInt)

            WidgetThemeMode.ARTWORK -> buildTintedDark(artworkSeed ?: fallbackSeed, opacityInt)

            WidgetThemeMode.DYNAMIC -> {
                val synced = appThemeOverride ?: WidgetPreferences.getAppTheme(context)
                val isDark = synced?.isDark
                    ?: ((context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES)

                if (artworkSeed != null) {
                    if (isDark) buildTintedDark(artworkSeed, opacityInt)
                    else buildTintedLight(artworkSeed, opacityInt)
                } else if (synced != null) {
                    ResolvedWidgetPalette(
                        backgroundRgb = synced.bg,
                        bgAlphaInt = opacityInt,
                        cardRgb = synced.card,
                        cardAlphaInt = opacityInt,
                        titleColor = synced.title,
                        subtitleColor = synced.subtitle,
                        accentRgb = synced.accent,
                        onAccentColor = synced.onAccent,
                        buttonSurfaceRgb = synced.title,
                        buttonSurfaceAlphaInt = if (synced.isDark) 34 else 24,
                        buttonIconColor = synced.title,
                        likeActiveColor = if (synced.isDark) 0xFFFF5A79.toInt() else 0xFFE91E63.toInt(),
                        progressTrackColor = ColorUtils.setAlphaComponent(synced.title, 48),
                    )
                } else {
                    val dyn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        if (isDark) {
                            intArrayOf(
                                ContextCompat.getColor(context, android.R.color.system_neutral1_900),
                                ContextCompat.getColor(context, android.R.color.system_neutral1_800),
                                0xFFF3EFF6.toInt(),
                                0xFFC8C2CE.toInt(),
                                ContextCompat.getColor(context, android.R.color.system_accent1_200),
                                ContextCompat.getColor(context, android.R.color.system_accent1_800),
                            )
                        } else {
                            intArrayOf(
                                ContextCompat.getColor(context, android.R.color.system_neutral1_50),
                                ContextCompat.getColor(context, android.R.color.system_neutral1_100),
                                0xFF1D1B20.toInt(),
                                0xFF49454F.toInt(),
                                ContextCompat.getColor(context, android.R.color.system_accent1_600),
                                Color.WHITE,
                            )
                        }
                    } else {
                        if (isDark) {
                            intArrayOf(0xFF201E26.toInt(), 0xFF2E2B36.toInt(), Color.WHITE, 0xFFCAC4D0.toInt(), 0xFFD0BCFF.toInt(), 0xFF381E72.toInt())
                        } else {
                            intArrayOf(0xFFF4EFF8.toInt(), 0xFFE8E0EE.toInt(), 0xFF1D1B20.toInt(), 0xFF49454F.toInt(), 0xFF6750A4.toInt(), Color.WHITE)
                        }
                    }
                    ResolvedWidgetPalette(
                        backgroundRgb = dyn[0],
                        bgAlphaInt = opacityInt,
                        cardRgb = dyn[1],
                        cardAlphaInt = opacityInt,
                        titleColor = dyn[2],
                        subtitleColor = dyn[3],
                        accentRgb = dyn[4],
                        onAccentColor = dyn[5],
                        buttonSurfaceRgb = dyn[2],
                        buttonSurfaceAlphaInt = if (isDark) 34 else 24,
                        buttonIconColor = dyn[2],
                        likeActiveColor = if (isDark) 0xFFFF5A79.toInt() else 0xFFE91E63.toInt(),
                        progressTrackColor = ColorUtils.setAlphaComponent(dyn[2], 48),
                    )
                }
            }

            WidgetThemeMode.DARK -> ResolvedWidgetPalette(
                backgroundRgb = 0xFF1B1B20.toInt(),
                bgAlphaInt = opacityInt,
                cardRgb = 0xFF282830.toInt(),
                cardAlphaInt = opacityInt,
                titleColor = Color.WHITE,
                subtitleColor = 0xFFB8B8C2.toInt(),
                accentRgb = 0xFFEADDFF.toInt(),
                onAccentColor = 0xFF21005D.toInt(),
                buttonSurfaceRgb = Color.WHITE,
                buttonSurfaceAlphaInt = 30,
                buttonIconColor = Color.WHITE,
                likeActiveColor = 0xFFFF5A79.toInt(),
                progressTrackColor = ColorUtils.setAlphaComponent(Color.WHITE, 56),
            )

            WidgetThemeMode.LIGHT -> ResolvedWidgetPalette(
                backgroundRgb = 0xFFFAF7FC.toInt(),
                bgAlphaInt = opacityInt,
                cardRgb = 0xFFECE6F2.toInt(),
                cardAlphaInt = opacityInt,
                titleColor = 0xFF1C1B1F.toInt(),
                subtitleColor = 0xFF5A5563.toInt(),
                accentRgb = 0xFF2A2438.toInt(),
                onAccentColor = Color.WHITE,
                buttonSurfaceRgb = Color.BLACK,
                buttonSurfaceAlphaInt = 22,
                buttonIconColor = 0xFF1C1B1F.toInt(),
                likeActiveColor = 0xFFE53935.toInt(),
                progressTrackColor = ColorUtils.setAlphaComponent(0xFF1C1B1F.toInt(), 44),
            )

            WidgetThemeMode.AMOLED -> ResolvedWidgetPalette(
                backgroundRgb = Color.BLACK,
                bgAlphaInt = opacityInt,
                cardRgb = 0xFF141417.toInt(),
                cardAlphaInt = opacityInt,
                titleColor = Color.WHITE,
                subtitleColor = 0xFFA8A8B3.toInt(),
                accentRgb = Color.WHITE,
                onAccentColor = Color.BLACK,
                buttonSurfaceRgb = Color.WHITE,
                buttonSurfaceAlphaInt = 28,
                buttonIconColor = Color.WHITE,
                likeActiveColor = 0xFFFF4D6D.toInt(),
                progressTrackColor = ColorUtils.setAlphaComponent(Color.WHITE, 56),
            )

            WidgetThemeMode.GLASS -> {
                val tint = artworkSeed ?: 0xFF161822.toInt()
                val glassBg = ColorUtils.blendARGB(tint, Color.BLACK, 0.35f)
                val glassAlpha = (style.backgroundOpacity.coerceIn(0.45f, 0.88f) * 190f).roundToInt().coerceIn(95, 190)
                ResolvedWidgetPalette(
                    backgroundRgb = glassBg,
                    bgAlphaInt = glassAlpha,
                    cardRgb = Color.WHITE,
                    cardAlphaInt = 34,
                    titleColor = Color.WHITE,
                    subtitleColor = 0xDDF0F0F5.toInt(),
                    accentRgb = Color.WHITE,
                    onAccentColor = 0xFF141418.toInt(),
                    buttonSurfaceRgb = Color.WHITE,
                    buttonSurfaceAlphaInt = 44,
                    buttonIconColor = Color.WHITE,
                    likeActiveColor = 0xFFFF5A79.toInt(),
                    progressTrackColor = ColorUtils.setAlphaComponent(Color.WHITE, 72),
                )
            }
        }
    }
}
