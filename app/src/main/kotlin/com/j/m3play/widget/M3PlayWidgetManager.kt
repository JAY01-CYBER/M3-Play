/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath
import androidx.palette.graphics.Palette
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import com.j.m3play.MainActivity
import com.j.m3play.R
import com.j.m3play.db.MusicDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

private data class ResolvedWidgetPalette(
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
)

private data class PlaylistCardShortcut(
    val targetType: String,
    val playlistId: String,
    val title: String,
    val subtitle: String,
    val artworkUrl: String?,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Singleton
class M3PlayWidgetManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
) {
    private val imageLoader by lazy {
        ImageLoader.Builder(context).crossfade(false).build()
    }

    private var cachedArtworkUri: String? = null
    private var cachedRawArt: Bitmap? = null
    private var cachedPalette: Palette? = null
    private var cachedRoundedArt: Bitmap? = null
    private var cachedCookieArt: Bitmap? = null
    private var cachedCircleArt: Bitmap? = null
    private var cachedVinylArt: Bitmap? = null

    private val playlistThumbCache = LinkedHashMap<String, Bitmap>()

    suspend fun updateWidget(
        title: String,
        artist: String,
        artworkUri: String?,
        isPlaying: Boolean,
        isLiked: Boolean = false,
        positionMs: Long = 0L,
        durationMs: Long = 0L,
    ) {
        val appWidgetManager = AppWidgetManager.getInstance(context) ?: return

        val musicIds = appWidgetManager.getAppWidgetIds(ComponentName(context, M3MusicWidgetReceiver::class.java))
        val miniIds = appWidgetManager.getAppWidgetIds(ComponentName(context, M3PlayWidgetReceiver::class.java))
        val expressiveIds = appWidgetManager.getAppWidgetIds(ComponentName(context, M3ExpressiveWidgetReceiver::class.java))
        val turntableIds = appWidgetManager.getAppWidgetIds(ComponentName(context, M3VinylWidgetReceiver::class.java))
        val playlistIds = appWidgetManager.getAppWidgetIds(ComponentName(context, M3PlaylistWidgetReceiver::class.java))

        if (musicIds.isEmpty() && miniIds.isEmpty() && expressiveIds.isEmpty() && turntableIds.isEmpty() && playlistIds.isEmpty()) {
            return
        }

        val config = WidgetPreferences.get(context)

        val rawArt: Bitmap?
        if (artworkUri != null && artworkUri == cachedArtworkUri && cachedRawArt != null) {
            rawArt = cachedRawArt
        } else {
            rawArt = artworkUri?.let { loadBitmap(it, 280) }
            cachedArtworkUri = artworkUri
            cachedRawArt = rawArt
            cachedRoundedArt = null
            cachedCookieArt = null
            cachedCircleArt = null
            cachedVinylArt = null
            cachedPalette = if (rawArt != null) {
                withContext(Dispatchers.Default) {
                    runCatching { Palette.from(rawArt).generate() }.getOrNull()
                }
            } else null
        }

        val colors = resolvePalette(config, cachedPalette)
        val shapedArt = rawArt?.let { bitmapForShape(it, config.artworkShape) }
        val progressScaled = if (durationMs > 0L) {
            ((positionMs.coerceIn(0L, durationMs).toFloat() / durationMs.toFloat()) * 1000f).roundToInt().coerceIn(0, 1000)
        } else 0

        if (musicIds.isNotEmpty()) {
            val views = buildMusicPlayerViews(config, colors, title, artist, shapedArt, isPlaying, isLiked, progressScaled)
            musicIds.forEach { appWidgetManager.updateAppWidget(it, views) }
        }

        if (miniIds.isNotEmpty()) {
            val views = buildMiniPlayerViews(config, colors, title, artist, shapedArt, isPlaying, isLiked)
            miniIds.forEach { appWidgetManager.updateAppWidget(it, views) }
        }

        if (expressiveIds.isNotEmpty()) {
            val expArt = rawArt?.let {
                if (config.expressiveScallopedArt) getCookie12Bitmap(it) else bitmapForShape(it, config.artworkShape)
            }
            val views = buildExpressiveViews(config, colors, title, expArt, isPlaying, isLiked)
            expressiveIds.forEach { appWidgetManager.updateAppWidget(it, views) }
        }

        if (turntableIds.isNotEmpty()) {
            val discArt = rawArt?.let {
                if (config.turntableVinylGrooves) getVinylDiscBitmap(it) else getCircularBitmap(it)
            }
            val views = buildTurntableViews(config, colors, title, discArt, isPlaying, isLiked)
            turntableIds.forEach { appWidgetManager.updateAppWidget(it, views) }
        }

        if (playlistIds.isNotEmpty()) {
            val shortcuts = loadPlaylistShortcuts(config)
            val views = buildPlaylistViews(config, colors, title, artist, shapedArt, isPlaying, shortcuts)
            playlistIds.forEach { appWidgetManager.updateAppWidget(it, views) }
        }
    }

    private fun buildMusicPlayerViews(
        config: WidgetConfig,
        c: ResolvedWidgetPalette,
        title: String,
        artist: String,
        art: Bitmap?,
        isPlaying: Boolean,
        isLiked: Boolean,
        progress: Int,
    ): RemoteViews {
        val v = RemoteViews(context.packageName, R.layout.widget_m3_music)
        applyTint(v, R.id.wm_music_bg, c.backgroundRgb, c.bgAlphaInt)

        v.setViewVisibility(R.id.wm_music_art, if (config.musicShowArtwork) View.VISIBLE else View.GONE)
        if (config.musicShowArtwork) {
            if (art != null) v.setImageViewBitmap(R.id.wm_music_art, art)
            else v.setImageViewResource(R.id.wm_music_art, R.drawable.default_album_art)
        }

        v.setTextViewText(R.id.wm_music_title, title)
        v.setTextColor(R.id.wm_music_title, c.titleColor)

        v.setViewVisibility(R.id.wm_music_artist, if (config.musicShowArtist) View.VISIBLE else View.GONE)
        v.setTextViewText(R.id.wm_music_artist, artist)
        v.setTextColor(R.id.wm_music_artist, c.subtitleColor)

        v.setViewVisibility(R.id.wm_music_progress, if (config.musicShowProgress) View.VISIBLE else View.GONE)
        if (config.musicShowProgress) {
            v.setProgressBar(R.id.wm_music_progress, 1000, progress, false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                v.setColorStateList(R.id.wm_music_progress, "setProgressTintList", ColorStateList.valueOf(c.accentRgb))
            }
        }

        v.setViewVisibility(R.id.wm_music_like_btn, if (config.musicShowLikeButton) View.VISIBLE else View.GONE)
        applyTint(v, R.id.wm_music_like_bg, c.buttonSurfaceRgb, c.buttonSurfaceAlphaInt)
        v.setImageViewResource(R.id.wm_music_like_icon, if (isLiked) R.drawable.favorite else R.drawable.ic_widget_heart_outline_nav)
        applyTint(v, R.id.wm_music_like_icon, if (isLiked) c.likeActiveColor else c.buttonIconColor, 255)

        val skipVis = if (config.musicShowSkipButtons) View.VISIBLE else View.GONE
        v.setViewVisibility(R.id.wm_music_prev_btn, skipVis)
        v.setViewVisibility(R.id.wm_music_next_btn, skipVis)
        applyTint(v, R.id.wm_music_prev_bg, c.buttonSurfaceRgb, c.buttonSurfaceAlphaInt)
        applyTint(v, R.id.wm_music_prev_icon, c.buttonIconColor, 255)
        applyTint(v, R.id.wm_music_next_bg, c.buttonSurfaceRgb, c.buttonSurfaceAlphaInt)
        applyTint(v, R.id.wm_music_next_icon, c.buttonIconColor, 255)

        applyTint(v, R.id.wm_music_play_bg, c.accentRgb, 255)
        v.setImageViewResource(R.id.wm_music_play_icon, if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play)
        applyTint(v, R.id.wm_music_play_icon, c.onAccentColor, 255)

        v.setOnClickPendingIntent(R.id.wm_music_root, getOpenAppIntent())
        v.setOnClickPendingIntent(R.id.wm_music_play_btn, getActionIntent(M3MusicWidgetReceiver::class.java, M3PlayWidgetReceiver.ACTION_PLAY_PAUSE))
        v.setOnClickPendingIntent(R.id.wm_music_prev_btn, getActionIntent(M3MusicWidgetReceiver::class.java, M3PlayWidgetReceiver.ACTION_PREVIOUS))
        v.setOnClickPendingIntent(R.id.wm_music_next_btn, getActionIntent(M3MusicWidgetReceiver::class.java, M3PlayWidgetReceiver.ACTION_NEXT))
        v.setOnClickPendingIntent(R.id.wm_music_like_btn, getActionIntent(M3MusicWidgetReceiver::class.java, M3PlayWidgetReceiver.ACTION_LIKE))
        return v
    }

    private fun buildMiniPlayerViews(
        config: WidgetConfig,
        c: ResolvedWidgetPalette,
        title: String,
        artist: String,
        art: Bitmap?,
        isPlaying: Boolean,
        isLiked: Boolean,
    ): RemoteViews {
        val v = RemoteViews(context.packageName, R.layout.widget_m3_mini)
        applyTint(v, R.id.wm_mini_bg, c.backgroundRgb, c.bgAlphaInt)

        v.setViewVisibility(R.id.wm_mini_art, if (config.miniShowArtwork) View.VISIBLE else View.GONE)
        if (config.miniShowArtwork) {
            if (art != null) v.setImageViewBitmap(R.id.wm_mini_art, art)
            else v.setImageViewResource(R.id.wm_mini_art, R.drawable.default_album_art)
        }

        v.setTextViewText(R.id.wm_mini_title, title)
        v.setTextColor(R.id.wm_mini_title, c.titleColor)

        v.setViewVisibility(R.id.wm_mini_artist, if (config.miniShowArtist) View.VISIBLE else View.GONE)
        v.setTextViewText(R.id.wm_mini_artist, artist)
        v.setTextColor(R.id.wm_mini_artist, c.subtitleColor)

        v.setViewVisibility(R.id.wm_mini_like_btn, if (config.miniShowLikeButton) View.VISIBLE else View.GONE)
        v.setImageViewResource(R.id.wm_mini_like_icon, if (isLiked) R.drawable.favorite else R.drawable.ic_widget_heart_outline_nav)
        applyTint(v, R.id.wm_mini_like_icon, if (isLiked) c.likeActiveColor else c.buttonIconColor, 255)

        val skipVis = if (config.miniShowSkipButtons) View.VISIBLE else View.GONE
        v.setViewVisibility(R.id.wm_mini_prev_btn, skipVis)
        v.setViewVisibility(R.id.wm_mini_next_btn, skipVis)
        applyTint(v, R.id.wm_mini_prev_icon, c.buttonIconColor, 255)
        applyTint(v, R.id.wm_mini_next_icon, c.buttonIconColor, 255)

        applyTint(v, R.id.wm_mini_play_bg, c.accentRgb, 255)
        v.setImageViewResource(R.id.wm_mini_play_icon, if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play)
        applyTint(v, R.id.wm_mini_play_icon, c.onAccentColor, 255)

        v.setOnClickPendingIntent(R.id.wm_mini_root, getOpenAppIntent())
        v.setOnClickPendingIntent(R.id.wm_mini_play_btn, getActionIntent(M3PlayWidgetReceiver::class.java, M3PlayWidgetReceiver.ACTION_PLAY_PAUSE))
        v.setOnClickPendingIntent(R.id.wm_mini_prev_btn, getActionIntent(M3PlayWidgetReceiver::class.java, M3PlayWidgetReceiver.ACTION_PREVIOUS))
        v.setOnClickPendingIntent(R.id.wm_mini_next_btn, getActionIntent(M3PlayWidgetReceiver::class.java, M3PlayWidgetReceiver.ACTION_NEXT))
        v.setOnClickPendingIntent(R.id.wm_mini_like_btn, getActionIntent(M3PlayWidgetReceiver::class.java, M3PlayWidgetReceiver.ACTION_LIKE))
        return v
    }

    private fun buildExpressiveViews(
        config: WidgetConfig,
        c: ResolvedWidgetPalette,
        title: String,
        art: Bitmap?,
        isPlaying: Boolean,
        isLiked: Boolean,
    ): RemoteViews {
        val v = RemoteViews(context.packageName, R.layout.widget_m3_expressive)
        applyTint(v, R.id.wm_exp_bg, c.backgroundRgb, c.bgAlphaInt)

        if (art != null) v.setImageViewBitmap(R.id.wm_exp_art, art)
        else v.setImageViewResource(R.id.wm_exp_art, R.drawable.default_album_art)

        v.setViewVisibility(R.id.wm_exp_title, if (config.expressiveShowTitle) View.VISIBLE else View.GONE)
        v.setTextViewText(R.id.wm_exp_title, title)
        v.setTextColor(R.id.wm_exp_title, c.titleColor)

        v.setViewVisibility(R.id.wm_exp_like_btn, if (config.expressiveShowLikeButton) View.VISIBLE else View.GONE)
        applyTint(v, R.id.wm_exp_like_bg, c.buttonSurfaceRgb, c.buttonSurfaceAlphaInt)
        v.setImageViewResource(R.id.wm_exp_like_icon, if (isLiked) R.drawable.favorite else R.drawable.ic_widget_heart_outline_nav)
        applyTint(v, R.id.wm_exp_like_icon, if (isLiked) c.likeActiveColor else c.buttonIconColor, 255)

        val skipVis = if (config.expressiveShowSkipButtons) View.VISIBLE else View.GONE
        v.setViewVisibility(R.id.wm_exp_prev_btn, skipVis)
        v.setViewVisibility(R.id.wm_exp_next_btn, skipVis)
        applyTint(v, R.id.wm_exp_prev_bg, c.buttonSurfaceRgb, c.buttonSurfaceAlphaInt)
        applyTint(v, R.id.wm_exp_prev_icon, c.buttonIconColor, 255)
        applyTint(v, R.id.wm_exp_next_bg, c.buttonSurfaceRgb, c.buttonSurfaceAlphaInt)
        applyTint(v, R.id.wm_exp_next_icon, c.buttonIconColor, 255)

        applyTint(v, R.id.wm_exp_play_bg, c.accentRgb, 255)
        v.setImageViewResource(R.id.wm_exp_play_icon, if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play)
        applyTint(v, R.id.wm_exp_play_icon, c.onAccentColor, 255)

        v.setOnClickPendingIntent(R.id.wm_exp_root, getOpenAppIntent())
        v.setOnClickPendingIntent(R.id.wm_exp_play_btn, getActionIntent(M3ExpressiveWidgetReceiver::class.java, M3PlayWidgetReceiver.ACTION_PLAY_PAUSE))
        v.setOnClickPendingIntent(R.id.wm_exp_prev_btn, getActionIntent(M3ExpressiveWidgetReceiver::class.java, M3PlayWidgetReceiver.ACTION_PREVIOUS))
        v.setOnClickPendingIntent(R.id.wm_exp_next_btn, getActionIntent(M3ExpressiveWidgetReceiver::class.java, M3PlayWidgetReceiver.ACTION_NEXT))
        v.setOnClickPendingIntent(R.id.wm_exp_like_btn, getActionIntent(M3ExpressiveWidgetReceiver::class.java, M3PlayWidgetReceiver.ACTION_LIKE))
        return v
    }

    private fun buildTurntableViews(
        config: WidgetConfig,
        c: ResolvedWidgetPalette,
        title: String,
        discArt: Bitmap?,
        isPlaying: Boolean,
        isLiked: Boolean,
    ): RemoteViews {
        val v = RemoteViews(context.packageName, R.layout.widget_m3_turntable)
        applyTint(v, R.id.wm_turn_bg, c.backgroundRgb, c.bgAlphaInt)

        if (discArt != null) v.setImageViewBitmap(R.id.wm_turn_art, discArt)
        else v.setImageViewResource(R.id.wm_turn_art, R.drawable.default_album_art)

        v.setViewVisibility(R.id.wm_turn_title, if (config.turntableShowTitle) View.VISIBLE else View.GONE)
        v.setTextViewText(R.id.wm_turn_title, title)
        v.setTextColor(R.id.wm_turn_title, c.titleColor)

        v.setViewVisibility(R.id.wm_turn_like_btn, if (config.turntableShowLikeButton) View.VISIBLE else View.GONE)
        applyTint(v, R.id.wm_turn_like_bg, c.buttonSurfaceRgb, c.buttonSurfaceAlphaInt)
        v.setImageViewResource(R.id.wm_turn_like_icon, if (isLiked) R.drawable.favorite else R.drawable.ic_widget_heart_outline_nav)
        applyTint(v, R.id.wm_turn_like_icon, if (isLiked) c.likeActiveColor else c.buttonIconColor, 255)

        val skipVis = if (config.turntableShowSkipButtons) View.VISIBLE else View.GONE
        v.setViewVisibility(R.id.wm_turn_prev_btn, skipVis)
        v.setViewVisibility(R.id.wm_turn_next_btn, skipVis)
        applyTint(v, R.id.wm_turn_prev_bg, c.buttonSurfaceRgb, c.buttonSurfaceAlphaInt)
        applyTint(v, R.id.wm_turn_prev_icon, c.buttonIconColor, 255)
        applyTint(v, R.id.wm_turn_next_bg, c.buttonSurfaceRgb, c.buttonSurfaceAlphaInt)
        applyTint(v, R.id.wm_turn_next_icon, c.buttonIconColor, 255)

        applyTint(v, R.id.wm_turn_play_bg, c.accentRgb, 255)
        v.setImageViewResource(R.id.wm_turn_play_icon, if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play)
        applyTint(v, R.id.wm_turn_play_icon, c.onAccentColor, 255)

        v.setOnClickPendingIntent(R.id.wm_turn_root, getOpenAppIntent())
        v.setOnClickPendingIntent(R.id.wm_turn_play_btn, getActionIntent(M3VinylWidgetReceiver::class.java, M3VinylWidgetReceiver.ACTION_PLAY_PAUSE))
        v.setOnClickPendingIntent(R.id.wm_turn_prev_btn, getActionIntent(M3VinylWidgetReceiver::class.java, M3VinylWidgetReceiver.ACTION_PREVIOUS))
        v.setOnClickPendingIntent(R.id.wm_turn_next_btn, getActionIntent(M3VinylWidgetReceiver::class.java, M3VinylWidgetReceiver.ACTION_NEXT))
        v.setOnClickPendingIntent(R.id.wm_turn_like_btn, getActionIntent(M3VinylWidgetReceiver::class.java, M3VinylWidgetReceiver.ACTION_LIKE))
        return v
    }

    private suspend fun buildPlaylistViews(
        config: WidgetConfig,
        c: ResolvedWidgetPalette,
        title: String,
        artist: String,
        art: Bitmap?,
        isPlaying: Boolean,
        shortcuts: List<PlaylistCardShortcut>,
    ): RemoteViews {
        val v = RemoteViews(context.packageName, R.layout.widget_m3_playlists)
        applyTint(v, R.id.wm_pl_bg, c.backgroundRgb, c.bgAlphaInt)

        v.setViewVisibility(R.id.wm_pl_header, if (config.playlistsShowHeader) View.VISIBLE else View.GONE)
        if (config.playlistsShowHeader) {
            if (art != null) v.setImageViewBitmap(R.id.wm_pl_now_art, art)
            else v.setImageViewResource(R.id.wm_pl_now_art, R.drawable.default_album_art)
            v.setTextViewText(R.id.wm_pl_now_title, title)
            v.setTextColor(R.id.wm_pl_now_title, c.titleColor)
            v.setTextViewText(R.id.wm_pl_now_artist, artist)
            v.setTextColor(R.id.wm_pl_now_artist, c.subtitleColor)
            applyTint(v, R.id.wm_pl_play_bg, c.accentRgb, 255)
            v.setImageViewResource(R.id.wm_pl_play_icon, if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play)
            applyTint(v, R.id.wm_pl_play_icon, c.onAccentColor, 255)
            applyTint(v, R.id.wm_pl_next_icon, c.buttonIconColor, 255)
        }

        val cardIds = intArrayOf(R.id.wm_pl_card_0, R.id.wm_pl_card_1, R.id.wm_pl_card_2, R.id.wm_pl_card_3)
        val bgIds = intArrayOf(R.id.wm_pl_card_bg_0, R.id.wm_pl_card_bg_1, R.id.wm_pl_card_bg_2, R.id.wm_pl_card_bg_3)
        val artIds = intArrayOf(R.id.wm_pl_card_art_0, R.id.wm_pl_card_art_1, R.id.wm_pl_card_art_2, R.id.wm_pl_card_art_3)
        val titleIds = intArrayOf(R.id.wm_pl_card_title_0, R.id.wm_pl_card_title_1, R.id.wm_pl_card_title_2, R.id.wm_pl_card_title_3)
        val subIds = intArrayOf(R.id.wm_pl_card_sub_0, R.id.wm_pl_card_sub_1, R.id.wm_pl_card_sub_2, R.id.wm_pl_card_sub_3)

        for (i in 0 until 4) {
            val item = shortcuts.getOrNull(i)
            if (item == null) {
                v.setViewVisibility(cardIds[i], View.INVISIBLE)
                continue
            }
            v.setViewVisibility(cardIds[i], View.VISIBLE)
            applyTint(v, bgIds[i], c.cardRgb, c.cardAlphaInt)
            v.setTextViewText(titleIds[i], item.title)
            v.setTextColor(titleIds[i], c.titleColor)
            v.setViewVisibility(subIds[i], if (config.playlistsShowSongCount) View.VISIBLE else View.GONE)
            v.setTextViewText(subIds[i], item.subtitle)
            v.setTextColor(subIds[i], c.subtitleColor)

            val cardBmp = item.artworkUrl?.let { url ->
                playlistThumbCache[url] ?: loadBitmap(url, 128)?.let { getRoundedBitmap(it, 0.24f) }?.also { bmp ->
                    if (playlistThumbCache.size > 16) playlistThumbCache.clear()
                    playlistThumbCache[url] = bmp
                }
            }
            if (cardBmp != null) {
                v.setImageViewBitmap(artIds[i], cardBmp)
            } else {
                v.setImageViewResource(
                    artIds[i],
                    when (item.targetType) {
                        M3PlaylistWidgetReceiver.TARGET_LIKED -> R.drawable.favorite
                        else -> R.drawable.playlist_play
                    },
                )
            }
            v.setOnClickPendingIntent(cardIds[i], getPlaylistIntent(i, item))
        }

        v.setOnClickPendingIntent(R.id.wm_pl_root, getOpenAppIntent())
        v.setOnClickPendingIntent(R.id.wm_pl_play_btn, getActionIntent(M3PlaylistWidgetReceiver::class.java, M3PlayWidgetReceiver.ACTION_PLAY_PAUSE))
        v.setOnClickPendingIntent(R.id.wm_pl_next_btn, getActionIntent(M3PlaylistWidgetReceiver::class.java, M3PlayWidgetReceiver.ACTION_NEXT))
        return v
    }

    private suspend fun loadPlaylistShortcuts(config: WidgetConfig): List<PlaylistCardShortcut> = withContext(Dispatchers.IO) {
        val list = mutableListOf<PlaylistCardShortcut>()

        val likedSongs = runCatching { database.likedSongsByCreateDateAsc().first() }.getOrDefault(emptyList())
        if (config.playlistsIncludeLiked) {
            list += PlaylistCardShortcut(
                targetType = M3PlaylistWidgetReceiver.TARGET_LIKED,
                playlistId = "liked",
                title = "Liked Songs",
                subtitle = if (likedSongs.isNotEmpty()) "${likedSongs.size} songs" else "Favorites",
                artworkUrl = likedSongs.lastOrNull()?.song?.thumbnailUrl,
            )
        }

        val playlists = runCatching { database.playlistsByUpdatedDateAsc().first() }.getOrDefault(emptyList())
        playlists.reversed().forEach { pl ->
            if (list.size < 4 && pl.songCount > 0) {
                val thumb = pl.playlist.thumbnailUrl ?: pl.songThumbnails.firstOrNull { !it.isNullOrBlank() }
                list += PlaylistCardShortcut(
                    targetType = M3PlaylistWidgetReceiver.TARGET_LOCAL_PLAYLIST,
                    playlistId = pl.playlist.id,
                    title = pl.playlist.name,
                    subtitle = "${pl.songCount} songs",
                    artworkUrl = thumb,
                )
            }
        }

        if (list.size < 4) {
            list += PlaylistCardShortcut(
                targetType = M3PlaylistWidgetReceiver.TARGET_QUICK_MIX,
                playlistId = "quick_mix",
                title = "Quick Mix",
                subtitle = "Shuffle library",
                artworkUrl = likedSongs.firstOrNull()?.song?.thumbnailUrl,
            )
        }

        list.take(4)
    }

    private fun resolvePalette(config: WidgetConfig, palette: Palette?): ResolvedWidgetPalette {
        val opacityInt = (config.backgroundOpacity.coerceIn(0.45f, 1f) * 255f).roundToInt()
        val isNight = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

        return when (config.themeMode) {
            WidgetThemeMode.ARTWORK -> {
                val base = palette?.darkVibrantSwatch?.rgb
                    ?: palette?.darkMutedSwatch?.rgb
                    ?: palette?.mutedSwatch?.rgb
                    ?: palette?.dominantSwatch?.rgb
                    ?: 0xFF231D29.toInt()
                val bg = ColorUtils.blendARGB(base, Color.BLACK, 0.36f)
                val accent = palette?.lightVibrantSwatch?.rgb
                    ?: palette?.vibrantSwatch?.rgb
                    ?: ColorUtils.blendARGB(base, Color.WHITE, 0.72f)
                val onAccent = if (ColorUtils.calculateLuminance(accent) > 0.45) 0xFF141218.toInt() else Color.WHITE
                ResolvedWidgetPalette(
                    backgroundRgb = bg,
                    bgAlphaInt = opacityInt,
                    cardRgb = ColorUtils.blendARGB(bg, Color.WHITE, 0.12f),
                    cardAlphaInt = (opacityInt * 0.92f).roundToInt().coerceIn(110, 245),
                    titleColor = Color.WHITE,
                    subtitleColor = ColorUtils.setAlphaComponent(Color.WHITE, 200),
                    accentRgb = accent,
                    onAccentColor = onAccent,
                    buttonSurfaceRgb = Color.WHITE,
                    buttonSurfaceAlphaInt = 38,
                    buttonIconColor = Color.WHITE,
                    likeActiveColor = 0xFFFF5A79.toInt(),
                )
            }

            WidgetThemeMode.DYNAMIC -> {
                val dyn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (isNight) {
                        intArrayOf(
                            ContextCompat.getColor(context, android.R.color.system_neutral1_900),
                            ContextCompat.getColor(context, android.R.color.system_neutral1_800),
                            0xFFF3EFF6.toInt(),
                            0xFFC8C2CE.toInt(),
                            ContextCompat.getColor(context, android.R.color.system_accent1_200),
                            ContextCompat.getColor(context, android.R.color.system_accent1_800),
                            Color.WHITE,
                        )
                    } else {
                        intArrayOf(
                            ContextCompat.getColor(context, android.R.color.system_neutral1_50),
                            ContextCompat.getColor(context, android.R.color.system_neutral1_100),
                            0xFF1D1B20.toInt(),
                            0xFF49454F.toInt(),
                            ContextCompat.getColor(context, android.R.color.system_accent1_600),
                            Color.WHITE,
                            Color.BLACK,
                        )
                    }
                } else {
                    if (isNight) {
                        intArrayOf(0xFF201E26.toInt(), 0xFF2E2B36.toInt(), Color.WHITE, 0xFFCAC4D0.toInt(), 0xFFD0BCFF.toInt(), 0xFF381E72.toInt(), Color.WHITE)
                    } else {
                        intArrayOf(0xFFF4EFF8.toInt(), 0xFFE8E0EE.toInt(), 0xFF1D1B20.toInt(), 0xFF49454F.toInt(), 0xFF6750A4.toInt(), Color.WHITE, Color.BLACK)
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
                    buttonSurfaceRgb = dyn[6],
                    buttonSurfaceAlphaInt = if (isNight) 32 else 22,
                    buttonIconColor = dyn[2],
                    likeActiveColor = 0xFFE91E63.toInt(),
                )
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
                buttonSurfaceAlphaInt = 20,
                buttonIconColor = 0xFF1C1B1F.toInt(),
                likeActiveColor = 0xFFE53935.toInt(),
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
            )

            WidgetThemeMode.GLASS -> {
                val tint = palette?.darkMutedSwatch?.rgb ?: 0xFF161822.toInt()
                val glassBg = ColorUtils.blendARGB(tint, Color.BLACK, 0.35f)
                val glassAlpha = (config.backgroundOpacity.coerceIn(0.45f, 0.88f) * 190f).roundToInt().coerceIn(95, 190)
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
                )
            }
        }
    }

    private fun applyTint(views: RemoteViews, viewId: Int, rgb: Int, alpha: Int) {
        views.setInt(viewId, "setColorFilter", rgb or 0xFF000000.toInt())
        views.setInt(viewId, "setImageAlpha", alpha.coerceIn(0, 255))
    }

    private fun bitmapForShape(bitmap: Bitmap, shape: WidgetArtworkShape): Bitmap = when (shape) {
        WidgetArtworkShape.ROUNDED -> cachedRoundedArt ?: getRoundedBitmap(bitmap, 0.22f).also { cachedRoundedArt = it }
        WidgetArtworkShape.COOKIE12 -> cachedCookieArt ?: getCookie12Bitmap(bitmap).also { cachedCookieArt = it }
        WidgetArtworkShape.CIRCLE -> cachedCircleArt ?: getCircularBitmap(bitmap).also { cachedCircleArt = it }
    }

    private suspend fun loadBitmap(uri: String, size: Int): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val request = ImageRequest.Builder(context)
                .data(uri)
                .size(size, size)
                .allowHardware(false)
                .crossfade(false)
                .build()
            imageLoader.execute(request).image?.toBitmap()
        }.getOrNull()
    }

    private fun getRoundedBitmap(bitmap: Bitmap, cornerFraction: Float): Bitmap {
        val size = minOf(bitmap.width, bitmap.height)
        val xOff = (bitmap.width - size) / 2
        val yOff = (bitmap.height - size) / 2
        val square = Bitmap.createBitmap(bitmap, xOff, yOff, size, size)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(square, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        val radius = size * cornerFraction
        canvas.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), radius, radius, paint)
        if (square != bitmap) square.recycle()
        return out
    }

    private fun getCookie12Bitmap(bitmap: Bitmap): Bitmap =
        cachedCookieArt ?: getPolygonBitmap(bitmap, MaterialShapes.Cookie12Sided).also { cachedCookieArt = it }

    private fun getPolygonBitmap(bitmap: Bitmap, polygon: RoundedPolygon): Bitmap {
        val size = minOf(bitmap.width, bitmap.height)
        val xOff = (bitmap.width - size) / 2
        val yOff = (bitmap.height - size) / 2
        val square = Bitmap.createBitmap(bitmap, xOff, yOff, size, size)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(square, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        val path = polygon.toPath()
        val bounds = RectF()
        path.computeBounds(bounds, true)
        if (bounds.width() > 0f && bounds.height() > 0f) {
            val scale = minOf(size / bounds.width(), size / bounds.height())
            val matrix = Matrix().apply {
                postTranslate(-bounds.centerX(), -bounds.centerY())
                postScale(scale, scale)
                postTranslate(size / 2f, size / 2f)
            }
            path.transform(matrix)
        }
        canvas.drawPath(path, paint)
        if (square != bitmap) square.recycle()
        return out
    }

    private fun getCircularBitmap(bitmap: Bitmap): Bitmap {
        val size = minOf(bitmap.width, bitmap.height)
        val xOff = (bitmap.width - size) / 2
        val yOff = (bitmap.height - size) / 2
        val square = Bitmap.createBitmap(bitmap, xOff, yOff, size, size)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(square, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        val r = size / 2f
        canvas.drawCircle(r, r, r, paint)
        if (square != bitmap) square.recycle()
        return out
    }

    private fun getVinylDiscBitmap(bitmap: Bitmap): Bitmap {
        cachedVinylArt?.let { return it }
        val base = getCircularBitmap(bitmap)
        val out = base.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val c = out.width / 2f

        // Subtle vinyl outer rim + delicate concentric grooves
        val groovePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (out.width * 0.008f).coerceAtLeast(1.2f)
            color = ColorUtils.setAlphaComponent(Color.WHITE, 48)
        }
        canvas.drawCircle(c, c, c * 0.96f, groovePaint)
        canvas.drawCircle(c, c, c * 0.80f, groovePaint)
        canvas.drawCircle(c, c, c * 0.64f, groovePaint)

        // Center spindle ring & hole
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = ColorUtils.setAlphaComponent(Color.BLACK, 165)
        }
        canvas.drawCircle(c, c, c * 0.19f, ringPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (out.width * 0.016f).coerceAtLeast(2f)
            color = ColorUtils.setAlphaComponent(Color.WHITE, 140)
        }
        canvas.drawCircle(c, c, c * 0.19f, borderPaint)

        val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = ColorUtils.setAlphaComponent(Color.WHITE, 230)
        }
        canvas.drawCircle(c, c, c * 0.065f, holePaint)

        cachedVinylArt = out
        return out
    }

    private fun getOpenAppIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun getActionIntent(receiverClass: Class<*>, action: String): PendingIntent {
        val intent = Intent(context, receiverClass).apply { this.action = action }
        val reqCode = (receiverClass.simpleName + ":" + action).hashCode()
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun getPlaylistIntent(index: Int, item: PlaylistCardShortcut): PendingIntent {
        val intent = Intent(context, M3PlaylistWidgetReceiver::class.java).apply {
            action = M3PlaylistWidgetReceiver.ACTION_PLAY_PLAYLIST
            putExtra(M3PlaylistWidgetReceiver.EXTRA_TARGET_TYPE, item.targetType)
            putExtra(M3PlaylistWidgetReceiver.EXTRA_PLAYLIST_ID, item.playlistId)
            putExtra(M3PlaylistWidgetReceiver.EXTRA_PLAYLIST_TITLE, item.title)
        }
        return PendingIntent.getBroadcast(
            context,
            ("pl_card_$index:${item.playlistId}").hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
