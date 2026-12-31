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
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import androidx.core.content.ContextCompat
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

data class WidgetPlaybackSnapshot(
    val title: String = "M3-Play",
    val artist: String = "Tap to play",
    val artworkUri: String? = null,
    val isPlaying: Boolean = false,
    val isLiked: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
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
    private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val updateGeneration = AtomicLong(0L)

    private val imageLoader by lazy {
        ImageLoader.Builder(context).crossfade(false).build()
    }

    private var cachedArtworkUri: String? = null
    private var cachedRawArt: Bitmap? = null
    private var cachedArtworkSeed: Int? = null
    private var cachedRoundedArt: Bitmap? = null
    private var cachedCookieArt: Bitmap? = null
    private var cachedCircleArt: Bitmap? = null
    private var cachedVinylArt: Bitmap? = null
    private val playlistThumbCache = LinkedHashMap<String, Bitmap>()

    init {
        activeInstance = this
        loadPersistedSnapshot()
    }

    fun hasMusicPlayerWidget(): Boolean {
        val mgr = AppWidgetManager.getInstance(context) ?: return false
        return mgr.getAppWidgetIds(ComponentName(context, M3MusicWidgetReceiver::class.java)).isNotEmpty()
    }

    fun requestUpdate(
        title: String,
        artist: String,
        artworkUri: String?,
        isPlaying: Boolean,
        isLiked: Boolean = false,
        positionMs: Long = 0L,
        durationMs: Long = 0L,
    ) {
        val snap = WidgetPlaybackSnapshot(
            title = title,
            artist = artist,
            artworkUri = artworkUri,
            isPlaying = isPlaying,
            isLiked = isLiked,
            positionMs = positionMs,
            durationMs = durationMs,
        )
        _snapshot.value = snap
        persistSnapshot(snap)
        val gen = updateGeneration.incrementAndGet()
        widgetScope.launch {
            renderWidgetsInternal(snap, gen)
        }
    }

    fun markPlaybackStopped() {
        val stopped = _snapshot.value.copy(isPlaying = false)
        _snapshot.value = stopped
        persistSnapshot(stopped)
        val gen = updateGeneration.incrementAndGet()
        widgetScope.launch {
            renderWidgetsInternal(stopped, gen)
        }
    }

    fun refreshNow() {
        val snap = _snapshot.value
        val gen = updateGeneration.incrementAndGet()
        widgetScope.launch {
            renderWidgetsInternal(snap, gen)
        }
    }

    suspend fun refreshNowSuspend() {
        val snap = _snapshot.value
        val gen = updateGeneration.incrementAndGet()
        renderWidgetsInternal(snap, gen)
    }

    suspend fun updateWidget(
        title: String,
        artist: String,
        artworkUri: String?,
        isPlaying: Boolean,
        isLiked: Boolean = false,
        positionMs: Long = 0L,
        durationMs: Long = 0L,
    ) {
        requestUpdate(title, artist, artworkUri, isPlaying, isLiked, positionMs, durationMs)
    }

    private suspend fun renderWidgetsInternal(
        snap: WidgetPlaybackSnapshot,
        generation: Long,
    ) {
        val appWidgetManager = AppWidgetManager.getInstance(context) ?: return

        val musicIds = appWidgetManager.getAppWidgetIds(ComponentName(context, M3MusicWidgetReceiver::class.java))
        val miniIds = appWidgetManager.getAppWidgetIds(ComponentName(context, M3PlayWidgetReceiver::class.java))
        val expressiveIds = appWidgetManager.getAppWidgetIds(ComponentName(context, M3ExpressiveWidgetReceiver::class.java))
        val turntableIds = appWidgetManager.getAppWidgetIds(ComponentName(context, M3VinylWidgetReceiver::class.java))
        val playlistIds = appWidgetManager.getAppWidgetIds(ComponentName(context, M3PlaylistWidgetReceiver::class.java))
        val recogIds = appWidgetManager.getAppWidgetIds(ComponentName(context, M3RecognitionWidgetReceiver::class.java))

        if (musicIds.isEmpty() && miniIds.isEmpty() && expressiveIds.isEmpty() && turntableIds.isEmpty() && playlistIds.isEmpty() && recogIds.isEmpty()) {
            return
        }

        val config = WidgetPreferences.get(context)

        val rawArt: Bitmap?
        if (snap.artworkUri != null && snap.artworkUri == cachedArtworkUri && cachedRawArt != null) {
            rawArt = cachedRawArt
        } else {
            rawArt = snap.artworkUri?.let { loadBitmap(it, 256) }
            if (updateGeneration.get() != generation) return
            cachedArtworkUri = snap.artworkUri
            cachedRawArt = rawArt
            cachedRoundedArt = null
            cachedCookieArt = null
            cachedCircleArt = null
            cachedVinylArt = null
            cachedArtworkSeed = if (rawArt != null) {
                withContext(Dispatchers.Default) { extractSeedColor(rawArt) }
            } else null
            _artworkSeed.value = snap.artworkUri to cachedArtworkSeed
        }

        if (updateGeneration.get() != generation) return

        val progressScaled = if (snap.durationMs > 0L) {
            ((snap.positionMs.coerceIn(0L, snap.durationMs).toFloat() / snap.durationMs.toFloat()) * 1000f)
                .roundToInt()
                .coerceIn(0, 1000)
        } else 0

        if (musicIds.isNotEmpty()) {
            val style = config.styleFor(WidgetType.MUSIC_PLAYER)
            val colors = WidgetColorResolver.resolve(context, style, cachedArtworkSeed)
            val art = rawArt?.let { bitmapForShape(it, style.artworkShape) } ?: placeholderForShape(colors, style.artworkShape)
            val views = buildMusicPlayerViews(config, colors, snap.title, snap.artist, art, snap.isPlaying, snap.isLiked, progressScaled)
            if (updateGeneration.get() == generation) {
                musicIds.forEach { appWidgetManager.updateAppWidget(it, views) }
            }
        }

        if (miniIds.isNotEmpty()) {
            val style = config.styleFor(WidgetType.MINI_PLAYER)
            val colors = WidgetColorResolver.resolve(context, style, cachedArtworkSeed)
            val art = rawArt?.let { bitmapForShape(it, style.artworkShape) } ?: placeholderForShape(colors, style.artworkShape)
            val views = buildMiniPlayerViews(config, colors, snap.title, snap.artist, art, snap.isPlaying, snap.isLiked)
            if (updateGeneration.get() == generation) {
                miniIds.forEach { appWidgetManager.updateAppWidget(it, views) }
            }
        }

        if (expressiveIds.isNotEmpty()) {
            val style = config.styleFor(WidgetType.EXPRESSIVE_PLAYER)
            val colors = WidgetColorResolver.resolve(context, style, cachedArtworkSeed)
            val expArt = rawArt?.let {
                if (config.expressiveScallopedArt) getCookie12Bitmap(it) else bitmapForShape(it, style.artworkShape)
            } ?: placeholderForShape(
                colors,
                if (config.expressiveScallopedArt) WidgetArtworkShape.COOKIE12 else style.artworkShape,
            )
            val views = buildExpressiveViews(config, colors, snap.title, expArt, snap.isPlaying, snap.isLiked)
            if (updateGeneration.get() == generation) {
                expressiveIds.forEach { appWidgetManager.updateAppWidget(it, views) }
            }
        }

        if (turntableIds.isNotEmpty()) {
            val style = config.styleFor(WidgetType.TURNTABLE)
            val colors = WidgetColorResolver.resolve(context, style, cachedArtworkSeed)
            val discArt = rawArt?.let {
                if (config.turntableVinylGrooves) getVinylDiscBitmap(it) else getCircularBitmap(it)
            } ?: placeholderForTurntable(colors, config.turntableVinylGrooves)
            val views = buildTurntableViews(config, colors, snap.title, discArt, snap.isPlaying, snap.isLiked)
            if (updateGeneration.get() == generation) {
                turntableIds.forEach { appWidgetManager.updateAppWidget(it, views) }
            }
        }

        if (playlistIds.isNotEmpty()) {
            val style = config.styleFor(WidgetType.PLAYLISTS)
            val colors = WidgetColorResolver.resolve(context, style, cachedArtworkSeed)
            val art = rawArt?.let { bitmapForShape(it, style.artworkShape) } ?: placeholderForShape(colors, style.artworkShape)
            val shortcuts = loadPlaylistShortcuts(config)
            if (updateGeneration.get() != generation) return
            val views = buildPlaylistViews(config, colors, snap.title, snap.artist, art, snap.isPlaying, shortcuts)
            if (updateGeneration.get() == generation) {
                playlistIds.forEach { appWidgetManager.updateAppWidget(it, views) }
            }
        }

        if (recogIds.isNotEmpty()) {
            val style = config.styleFor(WidgetType.RECOGNITION)
            val colors = WidgetColorResolver.resolve(context, style, cachedArtworkSeed)
            val views = buildRecognitionViews(config, colors)
            if (updateGeneration.get() == generation) {
                recogIds.forEach { appWidgetManager.updateAppWidget(it, views) }
            }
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
            else v.setImageViewResource(R.id.wm_music_art, R.drawable.widget_m3_placeholder_art)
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
                v.setColorStateList(R.id.wm_music_progress, "setProgressBackgroundTintList", ColorStateList.valueOf(c.progressTrackColor))
            }
        }

        v.setViewVisibility(R.id.wm_music_like_btn, if (config.musicShowLikeButton) View.VISIBLE else View.GONE)
        applyTint(v, R.id.wm_music_like_bg, c.buttonSurfaceRgb, c.buttonSurfaceAlphaInt)
        v.setImageViewResource(R.id.wm_music_like_icon, if (isLiked) R.drawable.widget_ic_heart_filled else R.drawable.widget_ic_heart_outline)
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
            else v.setImageViewResource(R.id.wm_mini_art, R.drawable.widget_m3_placeholder_art)
        }

        v.setTextViewText(R.id.wm_mini_title, title)
        v.setTextColor(R.id.wm_mini_title, c.titleColor)

        v.setViewVisibility(R.id.wm_mini_artist, if (config.miniShowArtist) View.VISIBLE else View.GONE)
        v.setTextViewText(R.id.wm_mini_artist, artist)
        v.setTextColor(R.id.wm_mini_artist, c.subtitleColor)

        v.setViewVisibility(R.id.wm_mini_like_btn, if (config.miniShowLikeButton) View.VISIBLE else View.GONE)
        v.setImageViewResource(R.id.wm_mini_like_icon, if (isLiked) R.drawable.widget_ic_heart_filled else R.drawable.widget_ic_heart_outline)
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
        else v.setImageViewResource(R.id.wm_exp_art, R.drawable.widget_m3_placeholder_art)

        v.setViewVisibility(R.id.wm_exp_title, if (config.expressiveShowTitle) View.VISIBLE else View.GONE)
        v.setTextViewText(R.id.wm_exp_title, title)
        v.setTextColor(R.id.wm_exp_title, c.titleColor)

        v.setViewVisibility(R.id.wm_exp_like_btn, if (config.expressiveShowLikeButton) View.VISIBLE else View.GONE)
        applyTint(v, R.id.wm_exp_like_bg, c.buttonSurfaceRgb, c.buttonSurfaceAlphaInt)
        v.setImageViewResource(R.id.wm_exp_like_icon, if (isLiked) R.drawable.widget_ic_heart_filled else R.drawable.widget_ic_heart_outline)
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
        else v.setImageViewResource(R.id.wm_turn_art, R.drawable.widget_m3_placeholder_art)

        v.setViewVisibility(R.id.wm_turn_title, if (config.turntableShowTitle) View.VISIBLE else View.INVISIBLE)
        v.setTextViewText(R.id.wm_turn_title, title)
        v.setTextColor(R.id.wm_turn_title, c.titleColor)

        v.setViewVisibility(R.id.wm_turn_like_btn, if (config.turntableShowLikeButton) View.VISIBLE else View.GONE)
        applyTint(v, R.id.wm_turn_like_bg, c.buttonSurfaceRgb, c.buttonSurfaceAlphaInt)
        v.setImageViewResource(R.id.wm_turn_like_icon, if (isLiked) R.drawable.widget_ic_heart_filled else R.drawable.widget_ic_heart_outline)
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
            else v.setImageViewResource(R.id.wm_pl_now_art, R.drawable.widget_m3_placeholder_art)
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
                v.setInt(artIds[i], "setImageAlpha", 255)
            } else {
                v.setImageViewResource(
                    artIds[i],
                    when (item.targetType) {
                        M3PlaylistWidgetReceiver.TARGET_LIKED -> R.drawable.widget_ic_heart_filled
                        else -> R.drawable.playlist_play
                    },
                )
                applyTint(
                    v,
                    artIds[i],
                    if (item.targetType == M3PlaylistWidgetReceiver.TARGET_LIKED) c.likeActiveColor else c.accentRgb,
                    255,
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

    private fun applyTint(views: RemoteViews, viewId: Int, rgb: Int, alpha: Int) {
        views.setInt(viewId, "setColorFilter", rgb or 0xFF000000.toInt())
        views.setInt(viewId, "setImageAlpha", alpha.coerceIn(0, 255))
    }

    private fun createThemedPlaceholderBase(c: ResolvedWidgetPalette, size: Int = 200): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val startColor = ColorUtils.blendARGB(c.accentRgb, c.backgroundRgb, 0.72f)
        val endColor = ColorUtils.blendARGB(c.accentRgb, c.backgroundRgb, 0.86f)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, size.toFloat(), size.toFloat(),
                startColor, endColor, Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (size * 0.025f).coerceAtLeast(2f)
            color = ColorUtils.setAlphaComponent(c.accentRgb, 48)
        }
        canvas.drawCircle(size / 2f, size / 2f, size * 0.34f, ringPaint)

        runCatching {
            val icon = ContextCompat.getDrawable(context, R.drawable.music_note)?.mutate()
            if (icon != null) {
                icon.setTint(c.accentRgb)
                val iconSize = (size * 0.42f).roundToInt()
                val pad = (size - iconSize) / 2
                icon.setBounds(pad, pad, pad + iconSize, pad + iconSize)
                icon.draw(canvas)
            }
        }
        return out
    }

    private fun placeholderForShape(c: ResolvedWidgetPalette, shape: WidgetArtworkShape): Bitmap {
        val base = createThemedPlaceholderBase(c)
        val shaped = when (shape) {
            WidgetArtworkShape.ROUNDED -> getRoundedBitmap(base, 0.24f)
            WidgetArtworkShape.COOKIE12 -> getPolygonBitmap(base, MaterialShapes.Cookie12Sided)
            WidgetArtworkShape.CIRCLE -> getCircularBitmap(base)
        }
        if (shaped != base) base.recycle()
        return shaped
    }

    private fun placeholderForTurntable(c: ResolvedWidgetPalette, vinylGrooves: Boolean): Bitmap {
        val base = createThemedPlaceholderBase(c)
        val shaped = if (vinylGrooves) drawVinylDisc(base) else getCircularBitmap(base)
        if (shaped != base) base.recycle()
        return shaped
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
        return drawVinylDisc(bitmap).also { cachedVinylArt = it }
    }

    private fun drawVinylDisc(bitmap: Bitmap): Bitmap {
        val base = getCircularBitmap(bitmap)
        val out = base.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val c = out.width / 2f

        val groovePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (out.width * 0.008f).coerceAtLeast(1.2f)
            color = ColorUtils.setAlphaComponent(Color.WHITE, 48)
        }
        canvas.drawCircle(c, c, c * 0.96f, groovePaint)
        canvas.drawCircle(c, c, c * 0.80f, groovePaint)
        canvas.drawCircle(c, c, c * 0.64f, groovePaint)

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

        return out
    }

    private fun persistSnapshot(snap: WidgetPlaybackSnapshot) {
        context.getSharedPreferences(SNAPSHOT_PREFS, Context.MODE_PRIVATE).edit()
            .putString("title", snap.title)
            .putString("artist", snap.artist)
            .putString("artworkUri", snap.artworkUri)
            .putBoolean("isLiked", snap.isLiked)
            .putLong("positionMs", snap.positionMs)
            .putLong("durationMs", snap.durationMs)
            .apply()
    }

    private fun loadPersistedSnapshot() {
        val p = context.getSharedPreferences(SNAPSHOT_PREFS, Context.MODE_PRIVATE)
        val title = p.getString("title", null) ?: return
        _snapshot.value = WidgetPlaybackSnapshot(
            title = title,
            artist = p.getString("artist", "Tap to play") ?: "Tap to play",
            artworkUri = p.getString("artworkUri", null),
            isPlaying = false,
            isLiked = p.getBoolean("isLiked", false),
            positionMs = p.getLong("positionMs", 0L),
            durationMs = p.getLong("durationMs", 0L),
        )
    }

    private fun buildRecognitionViews(
        config: WidgetConfig,
        c: ResolvedWidgetPalette,
    ): RemoteViews {
        val v = RemoteViews(context.packageName, R.layout.widget_m3_recognition)
        applyTint(v, R.id.wm_recog_bg, c.backgroundRgb, c.bgAlphaInt)
        applyTint(v, R.id.wm_recog_ring, c.accentRgb, 52)
        applyTint(v, R.id.wm_recog_btn_bg, c.accentRgb, 255)
        applyTint(v, R.id.wm_recog_icon, c.onAccentColor, 255)
        v.setTextColor(R.id.wm_recog_title, c.titleColor)
        v.setViewVisibility(R.id.wm_recog_sub, if (config.recognitionShowSubtitle) View.VISIBLE else View.GONE)
        v.setTextColor(R.id.wm_recog_sub, c.subtitleColor)
        v.setOnClickPendingIntent(R.id.wm_recog_root, getOpenRecognitionIntent())
        return v
    }

    private fun getOpenRecognitionIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("navigate_to", com.j.m3play.ui.screens.musicrecognition.MusicRecognitionRoute)
        }
        return PendingIntent.getActivity(
            context,
            9041,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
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
        val intent = Intent(context, receiverClass).apply {
            this.action = action
            addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        }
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
            addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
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

    companion object {
        private const val SNAPSHOT_PREFS = "m3play_widget_last_snapshot"

        @Volatile
        private var activeInstance: M3PlayWidgetManager? = null

        private val _snapshot = MutableStateFlow(WidgetPlaybackSnapshot())
        val snapshot: StateFlow<WidgetPlaybackSnapshot> = _snapshot.asStateFlow()

        private val _artworkSeed = MutableStateFlow<Pair<String?, Int?>>(null to null)
        val artworkSeed: StateFlow<Pair<String?, Int?>> = _artworkSeed.asStateFlow()

        fun extractSeedColor(bitmap: Bitmap): Int? {
            val palette = runCatching {
                Palette.from(bitmap).maximumColorCount(16).generate()
            }.getOrNull()
            return WidgetColorResolver.extractSeed(palette)
        }

        fun cacheExternalSeed(uri: String?, seed: Int?) {
            if (uri != null && seed != null && _artworkSeed.value.first != uri) {
                _artworkSeed.value = uri to seed
            }
        }

        fun triggerInstantRefresh() {
            activeInstance?.refreshNow()
        }
    }
}
