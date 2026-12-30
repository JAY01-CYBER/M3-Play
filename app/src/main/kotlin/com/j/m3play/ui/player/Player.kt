/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

/*
 * ╭────────────────────────────────────────────╮
 * │             M3Play UI System               │
 * │--------------------------------------------│
 * │  Crafted for expressive music experience   │
 * │                                            │
 * │  Signature: M3PLAY::UI::EXPRESSIVE::V1     │
 * ╰────────────────────────────────────────────╯
 */

package com.j.m3play.ui.player

import com.j.m3play.utils.MetrolistArtworkService

import com.j.m3play.utils.ArtworkFetchConfig

import com.j.m3play.constants.YouTubeCanvasQualityKey

import com.j.m3play.constants.YouTubeCanvasQuality

import com.j.m3play.constants.DisableAnimatedArtworkOnMobileDataKey

import com.j.m3play.constants.ArtworkSourcesOrderKey

import com.j.m3play.constants.ArtworkSourcesEnabledKey

import com.j.m3play.constants.ArtworkSource

import com.j.m3play.constants.AnimatedCoverResolution

import com.j.m3play.canvas.CanvasArtwork

import androidx.compose.runtime.CompositionLocalProvider

import androidx.compose.animation.SharedTransitionLayout

import androidx.compose.animation.ExperimentalSharedTransitionApi

import androidx.compose.ui.layout.onSizeChanged

import androidx.compose.runtime.mutableIntStateOf

import androidx.compose.animation.core.FastOutSlowInEasing

import com.j.m3play.constants.ActiveLyricsAboveArtworkKey

import com.j.m3play.constants.EnableAnimatedCoversKey

import androidx.compose.runtime.derivedStateOf

import com.j.m3play.constants.MonochromePlayerControlsKey

import androidx.compose.runtime.DisposableEffect

import com.j.m3play.constants.PlayerActionsAtBottomKey

import com.j.m3play.constants.ImmersivePlayerKey

import com.j.m3play.constants.M3PlayCanvasKey

import com.j.m3play.constants.SwipeThumbnailKey

import com.j.m3play.constants.PlayerThumbnailStyleKey

import com.j.m3play.constants.PlayerThumbnailStyle

import androidx.compose.ui.layout.onGloballyPositioned

import androidx.compose.ui.layout.boundsInParent

import androidx.compose.ui.geometry.Rect

import androidx.compose.foundation.gestures.detectHorizontalDragGestures

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import com.j.m3play.ui.component.ExpressiveBottomSheet

import com.j.m3play.ui.component.openCastPicker

import androidx.compose.foundation.shape.CircleShape

import com.j.m3play.ui.component.CastButton

import com.kyant.backdrop.Backdrop

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.BitmapDrawable
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.with
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import com.j.m3play.ui.component.M3PlaySlider
import com.j.m3play.ui.theme.appBlur
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import android.net.Uri
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.graphics.graphicsLayer
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Player.STATE_BUFFERING
import androidx.media3.common.Player.STATE_ENDED
import androidx.media3.common.Player.STATE_READY
import androidx.palette.graphics.Palette
import androidx.navigation.NavController
import coil3.ImageLoader
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.j.m3play.LocalDownloadUtil
import com.j.m3play.LocalPlayerConnection
import com.j.m3play.R
import com.j.m3play.constants.DarkModeKey
import com.j.m3play.constants.PlayerDesignStyle
import com.j.m3play.constants.PlayerDesignStyleKey
import com.j.m3play.constants.UseNewMiniPlayerDesignKey
import com.j.m3play.constants.PlayerBackgroundStyle
import com.j.m3play.constants.PlayerBackgroundStyleKey
import com.j.m3play.constants.PlayerCustomImageUriKey
import com.j.m3play.constants.PlayerCustomBlurKey
import com.j.m3play.constants.PlayerCustomContrastKey
import com.j.m3play.constants.PlayerCustomBrightnessKey
import com.j.m3play.constants.DisableBlurKey
import com.j.m3play.constants.PlayerButtonsStyle
import com.j.m3play.constants.PlayerButtonsStyleKey
import com.j.m3play.ui.theme.PlayerBackgroundColorUtils
import com.j.m3play.ui.theme.PlayerColorExtractor
import com.j.m3play.ui.theme.PlayerSliderColors
import com.j.m3play.constants.PlayerHorizontalPadding
import com.j.m3play.constants.QueuePeekHeight
import com.j.m3play.constants.SliderStyle
import com.j.m3play.constants.SliderStyleKey
import com.j.m3play.extensions.togglePlayPause
import com.j.m3play.extensions.toggleRepeatMode
import com.j.m3play.db.entities.FormatEntity
import com.j.m3play.extensions.metadata
import com.j.m3play.models.MediaMetadata
import com.j.m3play.ui.component.BottomSheet
import com.j.m3play.ui.component.BigSeekBar
import com.j.m3play.ui.component.BottomSheetState
import com.j.m3play.ui.component.LocalBottomSheetPageState
import com.j.m3play.ui.component.LocalMenuState
import com.j.m3play.ui.component.BottomSheetPageState
import com.j.m3play.ui.component.MenuState
import com.j.m3play.ui.component.PlayerSliderTrack
import com.j.m3play.ui.component.ResizableIconButton
import com.j.m3play.ui.component.rememberBottomSheetState
import com.j.m3play.ui.menu.PlayerMenu
import com.j.m3play.ui.screens.settings.DarkMode
import com.j.m3play.ui.utils.ShowMediaInfo
import com.j.m3play.utils.makeTimeString
import com.j.m3play.utils.rememberEnumPreference
import com.j.m3play.utils.rememberPreference
import androidx.datastore.preferences.core.booleanPreferencesKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import com.j.m3play.playback.PlayerConnection
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private const val SeekbarSettleToleranceMs = 1_500L

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun BottomSheetPlayer(
    state: BottomSheetState,
    navController: NavController,
    modifier: Modifier = Modifier,
    pureBlack: Boolean,
    backdrop: Backdrop,
) {
    val context = LocalContext.current
    val clipboardManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val menuState = LocalMenuState.current

    val bottomSheetPageState = LocalBottomSheetPageState.current

    val playerConnection = LocalPlayerConnection.current ?: return

    val playerDesignStyle by rememberEnumPreference(
        key = PlayerDesignStyleKey,
        defaultValue = PlayerDesignStyle.V4
    )
    
    val (useNewMiniPlayerDesign) = rememberPreference(
        UseNewMiniPlayerDesignKey,
        defaultValue = true
    )

    val rawPlayerBackground by rememberEnumPreference(
        key = PlayerBackgroundStyleKey,
        defaultValue = PlayerBackgroundStyle.DEFAULT
    )
    val playerBackground = if (rawPlayerBackground == PlayerBackgroundStyle.LIQUID_GLASS) PlayerBackgroundStyle.DEFAULT else rawPlayerBackground

    val playerThumbnailStyle by rememberEnumPreference(
        key = PlayerThumbnailStyleKey,
        defaultValue = PlayerThumbnailStyle.COMPACT,
    )
    val fullscreenSwipeEnabled by rememberPreference(SwipeThumbnailKey, true)
    val canvasSettingEnabled by rememberPreference(M3PlayCanvasKey, false)
    val animatedCoversSettingEnabled by rememberPreference(EnableAnimatedCoversKey, false)
    val fullscreenCanvasEnabled = canvasSettingEnabled || animatedCoversSettingEnabled
    val playerActionsAtBottom by rememberPreference(PlayerActionsAtBottomKey, true)
    val immersivePlayer by rememberPreference(ImmersivePlayerKey, false)
    val monochromePlayerControls by rememberPreference(MonochromePlayerControlsKey, true)
    val isMetrolistPlayerStyle =
        playerDesignStyle == PlayerDesignStyle.MODERN ||
            playerDesignStyle == PlayerDesignStyle.VINTAGE ||
            playerDesignStyle == PlayerDesignStyle.CLASSIC
    val isAppleMusicStyle = playerDesignStyle == PlayerDesignStyle.APPLE_MUSIC
    val effectiveActionsAtBottom = playerActionsAtBottom && playerDesignStyle != PlayerDesignStyle.CLASSIC && !isAppleMusicStyle
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    // In Compact mode, resolve ONLY real Canvas sources (Spotify Canvas / YouTube Video Canvas;
    // Apple Music animated covers animate inside the square Compact card). Promote to Fullscreen
    // Canvas ONLY after the background video renders its first frame so Compact never flashes static fullscreen.
    val compactCanvasContext = LocalContext.current
    val disableCompactCanvasOnMobileData by rememberPreference(DisableAnimatedArtworkOnMobileDataKey, false)
    val compactCanvasOrderCsv by rememberPreference(ArtworkSourcesOrderKey, MetrolistArtworkService.DEFAULT_SOURCE_ORDER)
    val compactCanvasEnabledCsv by rememberPreference(ArtworkSourcesEnabledKey, MetrolistArtworkService.DEFAULT_SOURCES_ENABLED)
    val compactYoutubeCanvasQuality by rememberEnumPreference(YouTubeCanvasQualityKey, YouTubeCanvasQuality.P1080)
    val compactCanvasConfig = remember(
        canvasSettingEnabled,
        disableCompactCanvasOnMobileData,
        compactCanvasOrderCsv,
        compactCanvasEnabledCsv,
        compactYoutubeCanvasQuality,
    ) {
        val enabled = MetrolistArtworkService.parseEnabledSources(compactCanvasEnabledCsv) - ArtworkSource.APPLE_MUSIC
        val order = MetrolistArtworkService.parseSourceOrder(compactCanvasOrderCsv).filter { it in enabled }
        ArtworkFetchConfig(
            canvasEnabled = canvasSettingEnabled && enabled.isNotEmpty(),
            animatedCoversEnabled = false,
            disableOnMobileData = disableCompactCanvasOnMobileData,
            animatedCoverResolution = AnimatedCoverResolution.HIGH_1080,
            sourceOrder = order,
            enabledSources = enabled,
            youtubeCanvasQuality = compactYoutubeCanvasQuality,
        )
    }
    var compactCanvasArtwork by remember(mediaMetadata?.id, compactCanvasConfig.cacheKey, playerThumbnailStyle) {
        mutableStateOf<CanvasArtwork?>(null)
    }
    var isCompactCanvasVideoReady by remember(mediaMetadata?.id, compactCanvasConfig.cacheKey, playerThumbnailStyle) {
        mutableStateOf(false)
    }
    LaunchedEffect(
        mediaMetadata?.id,
        mediaMetadata?.title,
        compactCanvasConfig.cacheKey,
        playerThumbnailStyle,
        disableCompactCanvasOnMobileData,
    ) {
        val meta = mediaMetadata
        if (
            meta == null ||
            meta.id.isBlank() ||
            playerThumbnailStyle != PlayerThumbnailStyle.COMPACT ||
            !compactCanvasConfig.canvasEnabled
        ) {
            compactCanvasArtwork = null
            isCompactCanvasVideoReady = false
            return@LaunchedEffect
        }
        if (disableCompactCanvasOnMobileData && MetrolistArtworkService.isOnMobileData(compactCanvasContext)) {
            compactCanvasArtwork = null
            isCompactCanvasVideoReady = false
            return@LaunchedEffect
        }
        isCompactCanvasVideoReady = false
        val resolved = MetrolistArtworkService.resolveTrackArtwork(
            context = compactCanvasContext,
            mediaId = meta.id,
            songTitle = meta.title,
            artistName = meta.artists.joinToString(", ") { it.name },
            albumName = meta.album?.title,
            preferTall = true,
            config = compactCanvasConfig,
        )
        val isRealCanvas = resolved != null &&
            !resolved.preferredAnimationUrl.isNullOrBlank() &&
            resolved.albumId.isNullOrBlank() &&
            !resolved.preferredAnimationUrl.orEmpty().contains("apple.com", ignoreCase = true) &&
            !resolved.preferredAnimationUrl.orEmpty().contains("mzstatic.com", ignoreCase = true) &&
            !resolved.preferredAnimationUrl.orEmpty().contains(".m3u8", ignoreCase = true)
        if (isRealCanvas) {
            compactCanvasArtwork = resolved
            CanvasArtworkPlaybackCache.put(meta.id, resolved!!)
        } else {
            compactCanvasArtwork = null
            isCompactCanvasVideoReady = false
        }
    }
    val isExplicitFullscreen =
        playerThumbnailStyle == PlayerThumbnailStyle.FULLSCREEN &&
            playerDesignStyle != PlayerDesignStyle.V5 &&
            playerDesignStyle != PlayerDesignStyle.V7 &&
            !isAppleMusicStyle
    val isCompactCanvasActive =
        playerThumbnailStyle == PlayerThumbnailStyle.COMPACT &&
            canvasSettingEnabled &&
            compactCanvasArtwork != null &&
            isCompactCanvasVideoReady &&
            playerDesignStyle != PlayerDesignStyle.V5 &&
            playerDesignStyle != PlayerDesignStyle.V7 &&
            !isAppleMusicStyle
    val isFullscreenThumbnail = isExplicitFullscreen || isCompactCanvasActive
    var fullscreenControlsBounds by remember { mutableStateOf<Rect?>(null) }

    val (playerCustomImageUri) = rememberPreference(PlayerCustomImageUriKey, "")
    val (playerCustomBlur) = rememberPreference(PlayerCustomBlurKey, 0f)
    val (playerCustomContrast) = rememberPreference(PlayerCustomContrastKey, 1f)
    val (playerCustomBrightness) = rememberPreference(PlayerCustomBrightnessKey, 1f)
    
    val (disableBlur) = rememberPreference(DisableBlurKey, true)
    val (showCodecOnPlayer) = rememberPreference(booleanPreferencesKey("show_codec_on_player"), false)
    val (incrementalSeekSkipEnabled) = rememberPreference(com.j.m3play.constants.SeekExtraSeconds, defaultValue = false)
    var keyboardSkipMultiplier by remember { mutableStateOf(1) }
    var lastKeyboardTapTime by remember { mutableLongStateOf(0L) }

    val playerButtonsStyle by rememberEnumPreference(
        key = PlayerButtonsStyleKey,
        defaultValue = PlayerButtonsStyle.DEFAULT
    )

    val isSystemInDarkTheme = isSystemInDarkTheme()
    val darkTheme by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.AUTO)
    val useDarkTheme = remember(darkTheme, isSystemInDarkTheme) {
        if (darkTheme == DarkMode.AUTO) isSystemInDarkTheme else darkTheme == DarkMode.ON
    }
    val onBackgroundColor = if (isFullscreenThumbnail) {
        Color.White
    } else when (playerBackground) {
        PlayerBackgroundStyle.DEFAULT -> MaterialTheme.colorScheme.secondary
        else ->
            if (useDarkTheme)
                MaterialTheme.colorScheme.onSurface
            else
                MaterialTheme.colorScheme.onPrimary
    }
    val useBlackBackground =
        remember(isSystemInDarkTheme, darkTheme, pureBlack) {
            val useDarkTheme =
                if (darkTheme == DarkMode.AUTO) isSystemInDarkTheme else darkTheme == DarkMode.ON
            useDarkTheme && pureBlack
        }
    val backgroundColor = if (useNewMiniPlayerDesign) {
        if (useBlackBackground && state.value > state.collapsedBound) {
            val bgRange = state.expandedBound - state.collapsedBound
            val progress = if (bgRange.value != 0f) {
                ((state.value - state.collapsedBound) / bgRange).coerceIn(0f, 1f)
            } else 0f
            Color.Black.copy(alpha = progress)
        } else {
            val bgRange = state.expandedBound - state.collapsedBound
            val progress = if (bgRange.value != 0f) {
                ((state.value - state.collapsedBound) / bgRange).coerceIn(0f, 1f)
            } else 0f
            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = progress)
        }
    } else {
        if (useBlackBackground) {
            lerp(MaterialTheme.colorScheme.surfaceContainer, Color.Black, state.progress)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        }
    }

    val playbackState by playerConnection.playbackState.collectAsState()
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val castHandler = playerConnection.service.castConnectionHandler
    val isCasting by (castHandler?.isCasting ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }).collectAsState()
    val castDeviceName by (castHandler?.castDeviceName ?: remember { kotlinx.coroutines.flow.MutableStateFlow<String?>(null) }).collectAsState()
    val castPosition by (castHandler?.castPosition ?: remember { kotlinx.coroutines.flow.MutableStateFlow(0L) }).collectAsState()
    val castDuration by (castHandler?.castDuration ?: remember { kotlinx.coroutines.flow.MutableStateFlow(0L) }).collectAsState()
    val castIsBuffering by (castHandler?.castIsBuffering ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }).collectAsState()
    val currentSong by playerConnection.currentSong.collectAsState(initial = null)
    val enrichedMetadata = remember(mediaMetadata, currentSong) {
        val meta = mediaMetadata ?: return@remember null
        if (meta.album != null) return@remember meta
        val dbAlbum = currentSong?.album
        val dbAlbumId = currentSong?.song?.albumId
        when {
            dbAlbum != null -> meta.copy(
                album = MediaMetadata.Album(id = dbAlbum.id, title = dbAlbum.title)
            )
            dbAlbumId != null -> meta.copy(
                album = MediaMetadata.Album(
                    id = dbAlbumId,
                    title = currentSong?.song?.albumName.orEmpty()
                )
            )
            else -> meta
        }
    }

    // Read Canvas artwork cached by the existing Canvas player and wait briefly
    // for artwork discovery to finish before passing the URLs to the V9 player.
    var v9CanvasArtwork by remember(enrichedMetadata?.id) {
        mutableStateOf(enrichedMetadata?.let { CanvasArtworkPlaybackCache.get(it.id) })
    }
    LaunchedEffect(enrichedMetadata?.id) {
        val metadataId = enrichedMetadata?.id ?: return@LaunchedEffect
        repeat(40) {
            val cachedArtwork = CanvasArtworkPlaybackCache.get(metadataId)
            if (cachedArtwork != null) {
                v9CanvasArtwork = cachedArtwork
                return@LaunchedEffect
            }
            delay(250)
        }
    }

    val currentSongLiked = currentSong?.song?.liked == true
    val currentFormat by playerConnection.currentFormat.collectAsState(initial = null)
    val queueWindows by playerConnection.queueWindows.collectAsState()
    val currentWindowIndex by playerConnection.currentWindowIndex.collectAsState()
    val playerVolume = playerConnection.service.playerVolume.collectAsState()

    val automix by playerConnection.service.automixItems.collectAsState()
    val repeatMode by playerConnection.repeatMode.collectAsState()

    val canSkipPrevious by playerConnection.canSkipPrevious.collectAsState()
    val canSkipNext by playerConnection.canSkipNext.collectAsState()

    val sliderStyle by rememberEnumPreference(SliderStyleKey, SliderStyle.Standard)

    var position by rememberSaveable(mediaMetadata?.id) {
        mutableLongStateOf(playerConnection.player.currentPosition)
    }
    var duration by rememberSaveable(mediaMetadata?.id) {
        mutableLongStateOf(playerConnection.player.duration)
    }
    var sliderPosition by remember(mediaMetadata?.id) {
        mutableStateOf<Long?>(null)
    }
    var isUserSeeking by remember(mediaMetadata?.id) {
        mutableStateOf(false)
    }

    val showInlineLyrics = false
    val activeLyricsAboveArtwork by rememberPreference(ActiveLyricsAboveArtworkKey, false)
    val currentLyrics by playerConnection.currentLyrics.collectAsState(initial = null)
    var showLyricsScreen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(mediaMetadata?.id) {
        if (mediaMetadata == null) showLyricsScreen = false
    }
    var isFullScreen by rememberSaveable { mutableStateOf(false) }

    // STATUS BAR HIDE LOGIC FOR FULL SCREEN 
    val view = androidx.compose.ui.platform.LocalView.current
    val window = (context as? android.app.Activity)?.window

    val isPlayerExpandedForImmersive by remember(state) {
        derivedStateOf { !state.isDismissed && state.progress > 0.65f }
    }
    val shouldHideSystemBars = isFullScreen || (immersivePlayer && isPlayerExpandedForImmersive)
    var hasHiddenSystemBars by remember { mutableStateOf(false) }

    LaunchedEffect(shouldHideSystemBars) {
        val win = window ?: return@LaunchedEffect
        val insetsController = androidx.core.view.WindowCompat.getInsetsController(win, view)
        insetsController.systemBarsBehavior =
            androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (shouldHideSystemBars) {
            hasHiddenSystemBars = true
            insetsController.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        } else if (hasHiddenSystemBars) {
            kotlinx.coroutines.delay(180L)
            insetsController.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            hasHiddenSystemBars = false
        }
    }

    LaunchedEffect(isPlayerExpandedForImmersive) {
        if (!isPlayerExpandedForImmersive && isFullScreen) {
            isFullScreen = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (hasHiddenSystemBars) {
                window?.let { win ->
                    androidx.core.view.WindowCompat.getInsetsController(win, view)
                        .show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                }
                hasHiddenSystemBars = false
            }
        }
    }
    //  --------------------------------------- 

    val isLoading = if (isCasting) (castIsBuffering || sliderPosition != null) else (playbackState == STATE_BUFFERING || sliderPosition != null)

    var gradientColors by remember {
        mutableStateOf<List<Color>>(emptyList())
    }
    var galaxyColors by remember {
        mutableStateOf<List<Color>>(emptyList())
    }
    
    var previousThumbnailUrl by remember { mutableStateOf<String?>(null) }
    var previousGradientColors by remember { mutableStateOf<List<Color>>(emptyList()) }
    val gradientColorsCache = remember { mutableMapOf<String, List<Color>>() }
    val galaxyColorsCache = remember { mutableMapOf<String, List<Color>>() }

    if (!canSkipNext && automix.isNotEmpty()) {
        playerConnection.service.addToQueueAutomix(automix[0], 0)
    }

    val defaultGradientColors = listOf(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.surfaceVariant)
    val fallbackColor = MaterialTheme.colorScheme.surface.toArgb()
    
    LaunchedEffect(mediaMetadata?.id) {
        val currentThumbnail = mediaMetadata?.thumbnailUrl
        if (currentThumbnail != previousThumbnailUrl) {
            previousThumbnailUrl = currentThumbnail
            previousGradientColors = gradientColors
        }
    }
    
    LaunchedEffect(mediaMetadata?.id, playerBackground) {
        if (playerBackground == PlayerBackgroundStyle.GRADIENT ||
            playerBackground == PlayerBackgroundStyle.COLORING || 
            playerBackground == PlayerBackgroundStyle.GLOW ||
            playerBackground == PlayerBackgroundStyle.GLOW_ANIMATED ||
            playerBackground == PlayerBackgroundStyle.GALAXY_BLUR) {
            val currentMetadata = mediaMetadata
            if (currentMetadata != null && currentMetadata.thumbnailUrl != null) {
                val cachedGradient = gradientColorsCache[currentMetadata.id]
                val cachedGalaxy = galaxyColorsCache[currentMetadata.id]

                if (cachedGradient != null && cachedGalaxy != null) {
                    gradientColors = cachedGradient
                    galaxyColors = cachedGalaxy
                } else {
                    val request = ImageRequest.Builder(context)
                        .data(currentMetadata.thumbnailUrl)
                        .size(PlayerColorExtractor.Config.IMAGE_SIZE, PlayerColorExtractor.Config.IMAGE_SIZE)
                        .allowHardware(false)
                        .build()

                    val result = runCatching {
                        withContext(Dispatchers.IO) {
                            context.imageLoader.execute(request)
                        }
                    }.getOrNull()

                    if (result != null) {
                        val bitmap = result.image?.toBitmap()
                        if (bitmap != null) {
                            val palette = withContext(Dispatchers.Default) {
                                Palette.from(bitmap)
                                    .maximumColorCount(PlayerColorExtractor.Config.MAX_COLOR_COUNT)
                                    .resizeBitmapArea(PlayerColorExtractor.Config.BITMAP_AREA)
                                    .generate()
                            }

                            val extractedGradient = PlayerColorExtractor.extractGradientColors(
                                palette = palette,
                                fallbackColor = fallbackColor
                            )

                            // Safely extracting galaxy colors using same palette mechanism
                            val extractedGalaxy = try {
                                PlayerColorExtractor.extractGradientColors(palette, fallbackColor)
                            } catch (e: Exception) { extractedGradient }

                            gradientColorsCache[currentMetadata.id] = extractedGradient
                            galaxyColorsCache[currentMetadata.id] = extractedGalaxy
                            gradientColors = extractedGradient
                            galaxyColors = extractedGalaxy
                        } else {
                            gradientColors = defaultGradientColors
                            galaxyColors = defaultGradientColors
                        }
                    } else {
                        gradientColors = defaultGradientColors
                        galaxyColors = defaultGradientColors
                    }
                }
            } else {
                gradientColors = emptyList()
                galaxyColors = emptyList()
            }
        } else {
            gradientColors = emptyList()
            galaxyColors = emptyList()
        }
    }

    val changeBound = state.expandedBound / 3

    val TextBackgroundColor =
        if (isFullscreenThumbnail) Color.White
        else when (playerBackground) {
            PlayerBackgroundStyle.DEFAULT -> MaterialTheme.colorScheme.onBackground
            PlayerBackgroundStyle.GRADIENT,
            PlayerBackgroundStyle.COLORING,
            PlayerBackgroundStyle.GLOW,
            PlayerBackgroundStyle.GLOW_ANIMATED,
            PlayerBackgroundStyle.BLUR,
            PlayerBackgroundStyle.GALAXY_BLUR -> Color.White
            else -> Color.White
        }

    val icBackgroundColor =
        if (isFullscreenThumbnail) Color.Black
        else when (playerBackground) {
            PlayerBackgroundStyle.DEFAULT -> MaterialTheme.colorScheme.surface
            PlayerBackgroundStyle.GRADIENT,
            PlayerBackgroundStyle.COLORING,
            PlayerBackgroundStyle.GLOW,
            PlayerBackgroundStyle.GLOW_ANIMATED,
            PlayerBackgroundStyle.BLUR,
            PlayerBackgroundStyle.GALAXY_BLUR -> Color.Black
            else -> Color.Black
        }

    val (textButtonColor, iconButtonColor) = when (playerButtonsStyle) {
        PlayerButtonsStyle.DEFAULT -> Pair(TextBackgroundColor, icBackgroundColor)
        PlayerButtonsStyle.SECONDARY -> Pair(
            MaterialTheme.colorScheme.secondary,
            MaterialTheme.colorScheme.onSecondary
        )
    }

    val download by LocalDownloadUtil.current.getDownload(mediaMetadata?.id ?: "")
        .collectAsState(initial = null)

    val sleepTimerEnabled =
        remember(
            playerConnection.service.sleepTimer.triggerTime,
            playerConnection.service.sleepTimer.pauseWhenSongEnd
        ) {
            playerConnection.service.sleepTimer.isActive
        }

    var sleepTimerTimeLeft by remember {
        mutableLongStateOf(0L)
    }

    LaunchedEffect(sleepTimerEnabled) {
        if (sleepTimerEnabled) {
            while (isActive) {
                sleepTimerTimeLeft =
                    if (playerConnection.service.sleepTimer.pauseWhenSongEnd) {
                        (playerConnection.player.duration - playerConnection.player.currentPosition).coerceAtLeast(0L)
                    } else {
                        playerConnection.service.sleepTimer.triggerTime - System.currentTimeMillis()
                    }
                delay(1000L)
            }
        }
    }

    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var sleepTimerValue by remember { mutableFloatStateOf(30f) }
    
    if (showSleepTimerDialog) {
        val sleepHaptic = LocalHapticFeedback.current
        var fadeOutEnabled by remember {
            mutableStateOf(playerConnection.service.sleepTimer.fadeOutEnabled)
        }
        ExpressiveBottomSheet(
            onDismiss = { showSleepTimerDialog = false },
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    painter = painterResource(R.drawable.bedtime),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp),
                )

                Spacer(Modifier.height(10.dp))

                Text(
                    text = stringResource(R.string.sleep_timer),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )

                Spacer(Modifier.height(10.dp))

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Text(
                        text = pluralStringResource(
                            R.plurals.minute,
                            sleepTimerValue.roundToInt(),
                            sleepTimerValue.roundToInt(),
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 7.dp),
                    )
                }

                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    val presets = listOf(15 to "15m", 30 to "30m", 45 to "45m", 60 to "1h")
                    presets.forEach { (minutes, label) ->
                        val selected = sleepTimerValue.roundToInt() == minutes
                        val interaction = remember { MutableInteractionSource() }
                        val pressed by interaction.collectIsPressedAsState()
                        val pillScale by animateFloatAsState(
                            targetValue = if (pressed) 0.91f else 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium,
                            ),
                            label = "player_sleep_preset_$minutes",
                        )
                        Surface(
                            onClick = {
                                sleepHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                sleepTimerValue = minutes.toFloat()
                            },
                            interactionSource = interaction,
                            shape = CircleShape,
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = if (selected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.scale(pillScale),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                M3PlaySlider(
                    value = sleepTimerValue,
                    onValueChange = { next ->
                        if (next.roundToInt() != sleepTimerValue.roundToInt()) {
                            sleepHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        sleepTimerValue = next
                    },
                    valueRange = 5f..120f,
                    steps = (120 - 5) / 5 - 1,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(10.dp))

                FilledTonalButton(
                    onClick = {
                        sleepHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showSleepTimerDialog = false
                        playerConnection.service.sleepTimer.start(-1)
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.end_of_song))
                }

                Spacer(Modifier.height(8.dp))

                androidx.compose.material3.FilterChip(
                    selected = fadeOutEnabled,
                    onClick = {
                        sleepHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        fadeOutEnabled = !fadeOutEnabled
                        playerConnection.service.sleepTimer.setFadeOut(fadeOutEnabled)
                    },
                    label = {
                        Text(stringResource(R.string.five_sec_smooth_fade_out))
                    },
                )

                Spacer(Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { showSleepTimerDialog = false },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(android.R.string.cancel))
                    }
                    Button(
                        onClick = {
                            sleepHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showSleepTimerDialog = false
                            playerConnection.service.sleepTimer.start(sleepTimerValue.roundToInt())
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(android.R.string.ok))
                    }
                }
            }
        }
    }

    var showChoosePlaylistDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(isCasting, castPosition, castDuration, mediaMetadata?.id) {
        if (!isCasting) return@LaunchedEffect
        position = castPosition.coerceAtLeast(0L)
        val effectiveDuration = if (castDuration > 0L && castDuration != C.TIME_UNSET) {
            castDuration
        } else {
            (mediaMetadata?.duration?.toLong() ?: 0L) * 1000L
        }
        duration = effectiveDuration
        if (!isUserSeeking) {
            sliderPosition?.let { targetPosition ->
                val clampedTarget = if (effectiveDuration > 0L) {
                    targetPosition.coerceIn(0L, effectiveDuration)
                } else {
                    targetPosition.coerceAtLeast(0L)
                }
                if (abs(castPosition - clampedTarget) <= SeekbarSettleToleranceMs) {
                    sliderPosition = null
                }
            }
        }
    }

    LaunchedEffect(mediaMetadata?.id, playbackState, showLyricsScreen, isCasting) {
        if (showLyricsScreen || isCasting) return@LaunchedEffect
        val startTime = SystemClock.elapsedRealtime()
        if (playbackState == STATE_READY) {
            while (isActive) {
                delay(if (playerConnection.player.isPlaying) 100L else 500L)
                val isTransitioning = playerConnection.player.currentMediaItem?.mediaId != mediaMetadata?.id
                val currentPlayerPosition = playerConnection.player.currentPosition
                val currentPlayerDuration = playerConnection.player.duration
                
                if (isTransitioning) {
                    val elapsedSinceStart = SystemClock.elapsedRealtime() - startTime
                    position = elapsedSinceStart
                    mediaMetadata?.let {
                        val metaDuration = it.duration.toLong() * 1000
                        duration = if (metaDuration > 0) metaDuration else 0L
                    }
                } else {
                    position = currentPlayerPosition
                    duration = currentPlayerDuration
                    if (!isUserSeeking) {
                        sliderPosition?.let { targetPosition ->
                            val clampedTargetPosition = when {
                                currentPlayerDuration > 0L && currentPlayerDuration != C.TIME_UNSET -> {
                                    targetPosition.coerceIn(0L, currentPlayerDuration)
                                }
                                else -> targetPosition.coerceAtLeast(0L)
                            }
                            if (abs(currentPlayerPosition - clampedTargetPosition) <= SeekbarSettleToleranceMs) {
                                sliderPosition = null
                            }
                        }
                    }
                }
            }
        } else {
            mediaMetadata?.let {
                val metaDuration = it.duration.toLong() * 1000
                duration = if (metaDuration > 0) metaDuration else 0L
            }
            val currentPlayerPosition = playerConnection.player.currentPosition
            if (sliderPosition == null && currentPlayerPosition > 0L) {
                position = currentPlayerPosition
            }
        }
    }

    val dynamicQueuePeekHeight =
        if (playerDesignStyle == PlayerDesignStyle.V5 || isAppleMusicStyle) {
            0.dp
        } else if (showCodecOnPlayer) {
            88.dp
        } else {
            QueuePeekHeight
        }

    val dismissedBound = dynamicQueuePeekHeight + WindowInsets.systemBars.asPaddingValues().calculateBottomPadding()

    val queueSheetState = rememberBottomSheetState(
        dismissedBound = dismissedBound,
        expandedBound = state.expandedBound,
        collapsedBound = dismissedBound + 1.dp,
        initialAnchor = 1
    )

    BackHandler(
        enabled = (!queueSheetState.isCollapsed && !queueSheetState.isDismissed) ||
        (!state.isCollapsed && !state.isDismissed)
    ) {
        when {
            !queueSheetState.isCollapsed && !queueSheetState.isDismissed -> queueSheetState.collapseSoft()
            !state.isCollapsed && !state.isDismissed -> state.collapseSoft()
        }
    }

    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(state.isExpanded) {
        if (state.isExpanded) {
            focusRequester.requestFocus()
        }
    }

    BottomSheet(
        state = state,
        modifier = modifier
            .focusRequester(focusRequester)
            .focusable()
            .onKeyEvent { keyEvent ->
            if (keyEvent.type != KeyEventType.KeyDown || state.isCollapsed) return@onKeyEvent false

            when (keyEvent.key) {
                Key.DirectionLeft -> {
                    val now = SystemClock.uptimeMillis()
                    if (incrementalSeekSkipEnabled && now - lastKeyboardTapTime < 1000) {
                        keyboardSkipMultiplier++
                    } else {
                        keyboardSkipMultiplier = 1
                    }
                    lastKeyboardTapTime = now
                    val skipAmount = 5000L * keyboardSkipMultiplier
                    if (isCasting) playerConnection.seekTo((castPosition - skipAmount).coerceAtLeast(0)) else playerConnection.player.seekTo((playerConnection.player.currentPosition - skipAmount).coerceAtLeast(0))
                    true
                }
                Key.DirectionRight -> {
                    val now = SystemClock.uptimeMillis()
                    if (incrementalSeekSkipEnabled && now - lastKeyboardTapTime < 1000) {
                        keyboardSkipMultiplier++
                    } else {
                        keyboardSkipMultiplier = 1
                    }
                    lastKeyboardTapTime = now
                    val skipAmount = 5000L * keyboardSkipMultiplier
                    if (isCasting) playerConnection.seekTo((castPosition + skipAmount).coerceAtMost(duration.coerceAtLeast(0))) else playerConnection.player.seekTo((playerConnection.player.currentPosition + skipAmount).coerceAtMost(playerConnection.player.duration))
                    true
                }
                Key.DirectionUp -> {
                    playerConnection.service.playerVolume.value = (playerConnection.service.playerVolume.value + 0.05f).coerceAtMost(1f)
                    true
                }
                Key.DirectionDown -> {
                    playerConnection.service.playerVolume.value = (playerConnection.service.playerVolume.value - 0.05f).coerceAtLeast(0f)
                    true
                }
                Key.Spacebar -> {
                    playerConnection.togglePlayPause()
                    true
                }
                Key.N -> {
                    if (keyEvent.isShiftPressed) {
                        playerConnection.seekToNext()
                        true
                    } else false
                }
                Key.P -> {
                    if (keyEvent.isShiftPressed) {
                        playerConnection.seekToPrevious()
                        true
                    } else false
                }
                Key.L -> {
                    playerConnection.toggleLike()
                    true
                }
                else -> false
            }
        },
        backgroundColor = when (playerBackground) {
            PlayerBackgroundStyle.GRADIENT -> {
                val bgRange = state.expandedBound - state.collapsedBound
                val progress = if (bgRange.value != 0f) {
                    ((state.value - state.collapsedBound) / bgRange).coerceIn(0f, 1f)
                } else 0f
                val fadeProgress = if (progress < 0.2f) { ((0.2f - progress) / 0.2f).coerceIn(0f, 1f) } else { 0f }
                MaterialTheme.colorScheme.surface.copy(alpha = 1f - fadeProgress)
            }
            else -> {
                val bgRange = state.expandedBound - state.collapsedBound
                val progress = if (bgRange.value != 0f) {
                    ((state.value - state.collapsedBound) / bgRange).coerceIn(0f, 1f)
                } else 0f
                val fadeProgress = if (progress < 0.2f) { ((0.2f - progress) / 0.2f).coerceIn(0f, 1f) } else { 0f }
                if (useBlackBackground) {
                    Color.Black.copy(alpha = 1f - fadeProgress)
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = 1f - fadeProgress)
                }
            }
        },
        onDismiss = {
            playerConnection.service.stopAndClearPlayback()
        },
        collapsedContent = {
            Box(
                modifier = Modifier.graphicsLayer {
                    val range = state.expandedBound - state.collapsedBound
                    val expandProgressRaw = if (range.value != 0f) {
                        (state.value - state.collapsedBound) / range
                    } else 0f
                    val collapseProgress = (1f - expandProgressRaw).coerceIn(0f, 1f)
                    val scale = 0.85f + (0.15f * collapseProgress)
                    scaleX = scale
                    scaleY = scale
                }
            ) {
                MiniPlayer(
                    position = position,
                    duration = duration,
                    pureBlack = pureBlack,
                    backdrop = backdrop,
                )
            }
        },
    ) {
        val onSliderValueChange: (Long) -> Unit = {
            isUserSeeking = true
            sliderPosition = it
        }
        val onSliderValueChangeFinished: () -> Unit = {
            sliderPosition?.let {
                if (isCasting) {
                    playerConnection.seekTo(it)
                    position = it
                } else {
                    val isTransitioning = playerConnection.player.currentMediaItem?.mediaId != mediaMetadata?.id
                    if (isTransitioning) {
                        playerConnection.player.seekToNext()
                        playerConnection.player.seekTo(it)
                    } else {
                        playerConnection.player.seekTo(it)
                    }
                    position = it
                }
            }
            isUserSeeking = false
        }
        val seekEnabled = duration > 0L && duration != C.TIME_UNSET
        val updatedOnSliderValueChange by rememberUpdatedState(onSliderValueChange)
        val updatedOnSliderValueChangeFinished by rememberUpdatedState(onSliderValueChangeFinished)

        val nextUpMetadata =
            remember(queueWindows, currentWindowIndex) {
                queueWindows.getOrNull(currentWindowIndex + 1)?.mediaItem?.metadata
            }

        val controlsContent: @Composable ColumnScope.(MediaMetadata) -> Unit = { mediaMetadata ->
            PlayerControlsContent(
                mediaMetadata = mediaMetadata,
                playerDesignStyle = playerDesignStyle,
                sliderStyle = sliderStyle,
                playbackState = playbackState,
                isPlaying = isPlaying,
                isLoading = isLoading,
                repeatMode = repeatMode,
                canSkipPrevious = canSkipPrevious,
                canSkipNext = canSkipNext,
                textButtonColor = textButtonColor,
                iconButtonColor = iconButtonColor,
                textBackgroundColor = TextBackgroundColor,
                icBackgroundColor = icBackgroundColor,
                sliderPosition = sliderPosition,
                position = position,
                duration = duration,
                playerConnection = playerConnection,
                navController = navController,
                state = state,
                menuState = menuState,
                bottomSheetPageState = bottomSheetPageState,
                clipboardManager = clipboardManager,
                context = context,
                onSliderValueChange = onSliderValueChange,
                onSliderValueChangeFinished = onSliderValueChangeFinished,
                currentFormat = currentFormat,
                showInlineLyrics = showInlineLyrics,
                showSmallArtwork = isFullscreenThumbnail,
                useSharedAlbumArt = !isExplicitFullscreen,
                isFullScreen = isFullScreen,
                onToggleFullScreen = { isFullScreen = !isFullScreen }
            )
        }

        val compactCanvasBackdropAlpha by animateFloatAsState(
            targetValue = if (isCompactCanvasActive) 1f else 0f,
            animationSpec = tween(durationMillis = 360),
            label = "compactCanvasBackdropAlpha",
        )
        if (!state.isCollapsed && playerDesignStyle != PlayerDesignStyle.V5 && !isAppleMusicStyle) {
            if (isExplicitFullscreen) {
                FullscreenArtworkBackground(
                    thumbnailUrl = enrichedMetadata?.thumbnailUrl ?: mediaMetadata?.thumbnailUrl,
                    isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE,
                    textBounds = fullscreenControlsBounds,
                    canvasEnabled = fullscreenCanvasEnabled,
                    mediaId = enrichedMetadata?.id ?: mediaMetadata?.id,
                    songTitle = enrichedMetadata?.title ?: mediaMetadata?.title,
                    artistName = (enrichedMetadata ?: mediaMetadata)?.artists?.joinToString(", ") { it.name },
                    albumName = (enrichedMetadata ?: mediaMetadata)?.album?.title,
                    isPlaying = isPlaying,
                    actionsAtBottom = effectiveActionsAtBottom,
                    immersivePlayer = immersivePlayer,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                PlayerBackground(
                    playerBackground = playerBackground,
                    mediaMetadata = mediaMetadata,
                    gradientColors = gradientColors,
                    galaxyColors = galaxyColors,
                    disableBlur = disableBlur,
                    playerCustomImageUri = playerCustomImageUri,
                    playerCustomBlur = playerCustomBlur,
                    playerCustomContrast = playerCustomContrast,
                    playerCustomBrightness = playerCustomBrightness,
                    isPlaying = isPlaying,
                    isVisible = !state.isCollapsed && compactCanvasBackdropAlpha < 0.99f,
                )
                val readyCompactCanvas = compactCanvasArtwork
                if (readyCompactCanvas != null && canvasSettingEnabled) {
                    FullscreenArtworkBackground(
                        thumbnailUrl = enrichedMetadata?.thumbnailUrl ?: mediaMetadata?.thumbnailUrl,
                        isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE,
                        textBounds = fullscreenControlsBounds,
                        canvasEnabled = true,
                        mediaId = enrichedMetadata?.id ?: mediaMetadata?.id,
                        songTitle = enrichedMetadata?.title ?: mediaMetadata?.title,
                        artistName = (enrichedMetadata ?: mediaMetadata)?.artists?.joinToString(", ") { it.name },
                        albumName = (enrichedMetadata ?: mediaMetadata)?.album?.title,
                        isPlaying = isPlaying,
                        actionsAtBottom = effectiveActionsAtBottom,
                        immersivePlayer = immersivePlayer,
                        preloadedCanvas = readyCompactCanvas,
                        onCanvasVideoReadyChanged = { ready -> isCompactCanvasVideoReady = ready },
                        canvasOnly = true,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = compactCanvasBackdropAlpha },
                    )
                }
            }
        }

        val mainRange = state.expandedBound - state.collapsedBound
        val expandProgressRaw = if (mainRange.value != 0f) {
            (state.value - state.collapsedBound) / mainRange
        } else 0f
        val expandProgressSafeAlpha = expandProgressRaw.coerceIn(0f, 1f)

        val bottomPadding by animateDpAsState(
            targetValue = if (isFullScreen) 0.dp else queueSheetState.collapsedBound,
            label = "bottomPadding"
        )
        val landscapeBottomPadding by animateDpAsState(
            targetValue = if (isFullScreen) 24.dp else (queueSheetState.collapsedBound + 48.dp),
            label = "landscapeBottomPadding"
        )

        when (LocalConfiguration.current.orientation) {
            Configuration.ORIENTATION_LANDSCAPE -> {
                if (isAppleMusicStyle) {
                    var amLyricsOpen by remember(enrichedMetadata?.id) { mutableStateOf(false) }
                    var amQueueOpen by remember { mutableStateOf(false) }
                    val amForeground = Color.White
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                            .then(
                                if (!amLyricsOpen && !amQueueOpen) {
                                    Modifier.nestedScroll(state.preUpPostDownNestedScrollConnection)
                                } else {
                                    Modifier
                                }
                            ),
                    ) {
                        LiquidBackground(
                            artworkUrl = enrichedMetadata?.thumbnailUrl,
                            isPlaying = isPlaying,
                            visible = !state.isCollapsed,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.35f)),
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = expandProgressSafeAlpha },
                        ) {
                            enrichedMetadata?.let { meta ->
                                AppleMusicPlayerPortrait(
                                    mediaMetadata = meta,
                                    currentLyrics = currentLyrics,
                                    lyricsOpen = amLyricsOpen,
                                    onToggleLyrics = {
                                        amQueueOpen = false
                                        amLyricsOpen = !amLyricsOpen
                                    },
                                    onCloseLyrics = { amLyricsOpen = false },
                                    queueOpen = amQueueOpen,
                                    onToggleQueue = {
                                        amLyricsOpen = false
                                        amQueueOpen = !amQueueOpen
                                    },
                                    onCloseQueue = { amQueueOpen = false },
                                    playbackState = playbackState,
                                    isPlaying = isPlaying,
                                    isLoading = playbackState == STATE_BUFFERING,
                                    canSkipPrevious = canSkipPrevious,
                                    canSkipNext = canSkipNext,
                                    currentSongLiked = currentSong?.song?.liked == true,
                                    sliderPosition = sliderPosition,
                                    position = position,
                                    duration = duration,
                                    currentFormat = currentFormat,
                                    foreground = amForeground,
                                    menuState = menuState,
                                    navController = navController,
                                    playerBottomSheetState = state,
                                    onShowDetailsDialog = {
                                        bottomSheetPageState.show { ShowMediaInfo(meta.id) }
                                    },
                                    onToggleLike = { playerConnection.toggleLike() },
                                    onPreviousClick = { playerConnection.player.seekToPrevious() },
                                    onNextClick = { playerConnection.player.seekToNext() },
                                    onPlayPauseClick = {
                                        if (isPlaying) playerConnection.player.pause() else playerConnection.player.play()
                                    },
                                    onSliderValueChange = { sliderPosition = it },
                                    onSliderValueChangeFinished = {
                                        sliderPosition?.let { pos ->
                                            playerConnection.player.seekTo(pos)
                                            position = pos
                                        }
                                        sliderPosition = null
                                    },
                                    onShowLyricsScreen = { showLyricsScreen = true },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            AppleMusicBottomBar(
                                textBackgroundColor = amForeground,
                                lyricsOpen = amLyricsOpen,
                                queueOpen = amQueueOpen,
                                onToggleLyrics = {
                                    amQueueOpen = false
                                    amLyricsOpen = !amLyricsOpen
                                },
                                onExpandQueue = {
                                    amLyricsOpen = false
                                    amQueueOpen = !amQueueOpen
                                },
                            )
                        }
                    }
                } else if (playerDesignStyle == PlayerDesignStyle.V5) {
                    val littleBackground = MaterialTheme.colorScheme.primaryContainer
                    val littleTextColor = MaterialTheme.colorScheme.onPrimaryContainer
                    val displayPositionMs = sliderPosition ?: position
                    val progressFraction =
                        remember(displayPositionMs, duration) {
                            if (duration <= 0L || duration == C.TIME_UNSET) 0f
                            else (displayPositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                        }
                    val progressOverlayColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)

                    Box(
                        modifier =
                        Modifier
                            .fillMaxSize()
                            .background(littleBackground)
                            .graphicsLayer {
                                val scale = 0.85f + (0.15f * expandProgressRaw)
                                scaleX = scale
                                scaleY = scale
                                translationY = (1f - expandProgressRaw) * 60.dp.toPx()
                                alpha = expandProgressSafeAlpha
                            },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(progressFraction)
                                .align(Alignment.TopStart)
                                .background(progressOverlayColor),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .littlePlayerOverlayGestures(
                                    seekEnabled = seekEnabled,
                                    durationMs = duration,
                                    progressFraction = progressFraction,
                                    canSkipPrevious = canSkipPrevious,
                                    canSkipNext = canSkipNext,
                                    onSeekToPositionMs = updatedOnSliderValueChange,
                                    onSeekFinished = updatedOnSliderValueChangeFinished,
                                    onSkipPrevious = playerConnection::seekToPrevious,
                                    onSkipNext = playerConnection::seekToNext,
                                )
                                .windowInsetsPadding(
                                    WindowInsets.systemBars.only(
                                        WindowInsetsSides.Horizontal + WindowInsetsSides.Top + WindowInsetsSides.Bottom
                                    )
                                ),
                        ) {
                            enrichedMetadata?.let { metadata ->
                                LittlePlayerContent(
                                    mediaMetadata = metadata,
                                    sliderPosition = sliderPosition,
                                    positionMs = position,
                                    durationMs = duration,
                                    textColor = littleTextColor,
                                    liked = currentSongLiked,
                                    onCollapse = state::collapseSoft,
                                    onToggleLike = playerConnection::toggleLike,
                                    onExpandQueue = queueSheetState::expandSoft,
                                    onMenuClick = {
                                        menuState.show {
                                            PlayerMenu(
                                                mediaMetadata = metadata,
                                                navController = navController,
                                                playerBottomSheetState = state,
                                                onShowDetailsDialog = {
                                                    bottomSheetPageState.show { ShowMediaInfo(metadata.id) }
                                                },
                                                onDismiss = menuState::dismiss
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }
                } else if (playerDesignStyle == PlayerDesignStyle.V7) {
                    enrichedMetadata?.let { metadata ->
                        V9PlayerContent(
                            mediaMetadata = metadata,
                            playbackState = playbackState,
                            isPlaying = isPlaying,
                            isLoading = isLoading,
                            canSkipPrevious = canSkipPrevious,
                            canSkipNext = canSkipNext,
                            sliderPosition = sliderPosition,
                            position = position,
                            duration = duration,
                            playerConnection = playerConnection,
                            navController = navController,
                            state = state,
                            textBackgroundColor = TextBackgroundColor,
                            textButtonColor = textButtonColor,
                            iconButtonColor = iconButtonColor,
                            canvasPrimaryUrl = v9CanvasArtwork?.animated,
                            canvasFallbackUrl = v9CanvasArtwork?.videoUrl,
                            onCollapseClick = { state.collapseSoft() },
                            onQueueClick = { queueSheetState.expandSoft() },
                            onLyricsClick = { showLyricsScreen = true },
                            onSliderValueChange = onSliderValueChange,
                            onSliderValueChangeFinished = onSliderValueChangeFinished,
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .padding(bottom = if (playerDesignStyle == PlayerDesignStyle.V7) 0.dp else queueSheetState.collapsedBound)
                                    .windowInsetsPadding(
                                        WindowInsets.systemBars.only(
                                            WindowInsetsSides.Top + WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                                        ),
                                    )
                                    .nestedScroll(state.preUpPostDownNestedScrollConnection),
                            landscape = true,
                            gradientColors = gradientColors,
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
                            .padding(bottom = landscapeBottomPadding) 
                            .animateContentSize(),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .graphicsLayer {
                                    val scale = 0.8f + (0.2f * expandProgressRaw)
                                    scaleX = scale
                                    scaleY = scale
                                    translationY = -(1f - expandProgressRaw) * 50.dp.toPx()
                                    alpha = expandProgressSafeAlpha
                                },
                        ) {
                            if (isFullscreenThumbnail) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .nestedScroll(state.preUpPostDownNestedScrollConnection)
                                        .pointerInput(fullscreenSwipeEnabled, canSkipPrevious, canSkipNext) {
                                            if (!fullscreenSwipeEnabled) return@pointerInput
                                            var totalDrag = 0f
                                            detectHorizontalDragGestures(
                                                onDragStart = { totalDrag = 0f },
                                                onHorizontalDrag = { _, dragAmount -> totalDrag += dragAmount },
                                                onDragEnd = {
                                                    val threshold = 110f
                                                    if (totalDrag < -threshold && canSkipNext) {
                                                        playerConnection.seekToNext()
                                                    } else if (totalDrag > threshold && canSkipPrevious) {
                                                        playerConnection.seekToPrevious()
                                                    }
                                                },
                                            )
                                        },
                                )
                            } else {
                                val screenWidth = LocalConfiguration.current.screenWidthDp
                                val thumbnailSize = (screenWidth * 0.4).dp
                                Thumbnail(
                                    sliderPositionProvider = { sliderPosition },
                                    modifier = Modifier.size(thumbnailSize),
                                    isPlayerExpanded = state.isExpanded,
                                )
                            }
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top))
                                .graphicsLayer {
                                    translationX = (1f - expandProgressRaw) * 50.dp.toPx()
                                    alpha = expandProgressSafeAlpha
                                },
                        ) {
                            Spacer(Modifier.weight(1f))
                            enrichedMetadata?.let { controlsContent(it) }
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            else -> {
                if (isAppleMusicStyle) {
                    var amLyricsOpen by remember(enrichedMetadata?.id) { mutableStateOf(false) }
                    var amQueueOpen by remember { mutableStateOf(false) }
                    val amForeground = Color.White
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                            .then(
                                if (!amLyricsOpen && !amQueueOpen) {
                                    Modifier.nestedScroll(state.preUpPostDownNestedScrollConnection)
                                } else {
                                    Modifier
                                }
                            ),
                    ) {
                        LiquidBackground(
                            artworkUrl = enrichedMetadata?.thumbnailUrl,
                            isPlaying = isPlaying,
                            visible = !state.isCollapsed,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.35f)),
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = expandProgressSafeAlpha },
                        ) {
                            enrichedMetadata?.let { meta ->
                                AppleMusicPlayerPortrait(
                                    mediaMetadata = meta,
                                    currentLyrics = currentLyrics,
                                    lyricsOpen = amLyricsOpen,
                                    onToggleLyrics = {
                                        amQueueOpen = false
                                        amLyricsOpen = !amLyricsOpen
                                    },
                                    onCloseLyrics = { amLyricsOpen = false },
                                    queueOpen = amQueueOpen,
                                    onToggleQueue = {
                                        amLyricsOpen = false
                                        amQueueOpen = !amQueueOpen
                                    },
                                    onCloseQueue = { amQueueOpen = false },
                                    playbackState = playbackState,
                                    isPlaying = isPlaying,
                                    isLoading = playbackState == STATE_BUFFERING,
                                    canSkipPrevious = canSkipPrevious,
                                    canSkipNext = canSkipNext,
                                    currentSongLiked = currentSong?.song?.liked == true,
                                    sliderPosition = sliderPosition,
                                    position = position,
                                    duration = duration,
                                    currentFormat = currentFormat,
                                    foreground = amForeground,
                                    menuState = menuState,
                                    navController = navController,
                                    playerBottomSheetState = state,
                                    onShowDetailsDialog = {
                                        bottomSheetPageState.show { ShowMediaInfo(meta.id) }
                                    },
                                    onToggleLike = { playerConnection.toggleLike() },
                                    onPreviousClick = { playerConnection.player.seekToPrevious() },
                                    onNextClick = { playerConnection.player.seekToNext() },
                                    onPlayPauseClick = {
                                        if (isPlaying) playerConnection.player.pause() else playerConnection.player.play()
                                    },
                                    onSliderValueChange = { sliderPosition = it },
                                    onSliderValueChangeFinished = {
                                        sliderPosition?.let { pos ->
                                            playerConnection.player.seekTo(pos)
                                            position = pos
                                        }
                                        sliderPosition = null
                                    },
                                    onShowLyricsScreen = { showLyricsScreen = true },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            AppleMusicBottomBar(
                                textBackgroundColor = amForeground,
                                lyricsOpen = amLyricsOpen,
                                queueOpen = amQueueOpen,
                                onToggleLyrics = {
                                    amQueueOpen = false
                                    amLyricsOpen = !amLyricsOpen
                                },
                                onExpandQueue = {
                                    amLyricsOpen = false
                                    amQueueOpen = !amQueueOpen
                                },
                            )
                        }
                    }
                } else if (playerDesignStyle == PlayerDesignStyle.V5) {
                    val littleBackground = MaterialTheme.colorScheme.primaryContainer
                    val littleTextColor = MaterialTheme.colorScheme.onPrimaryContainer
                    val displayPositionMs = sliderPosition ?: position
                    val progressFraction =
                        remember(displayPositionMs, duration) {
                            if (duration <= 0L || duration == C.TIME_UNSET) 0f
                            else (displayPositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                        }
                    val progressOverlayColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                    val seekEnabled = duration > 0L && duration != C.TIME_UNSET

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(littleBackground)
                            .graphicsLayer {
                                val scale = 0.85f + (0.15f * expandProgressRaw)
                                scaleX = scale
                                scaleY = scale
                                translationY = (1f - expandProgressRaw) * 60.dp.toPx()
                                alpha = expandProgressSafeAlpha
                            },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(progressFraction)
                                .align(Alignment.TopStart)
                                .background(progressOverlayColor),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .littlePlayerOverlayGestures(
                                    seekEnabled = seekEnabled,
                                    durationMs = duration,
                                    progressFraction = progressFraction,
                                    canSkipPrevious = canSkipPrevious,
                                    canSkipNext = canSkipNext,
                                    onSeekToPositionMs = updatedOnSliderValueChange,
                                    onSeekFinished = updatedOnSliderValueChangeFinished,
                                    onSkipPrevious = playerConnection::seekToPrevious,
                                    onSkipNext = playerConnection::seekToNext,
                                )
                                .windowInsetsPadding(
                                    WindowInsets.systemBars.only(
                                        WindowInsetsSides.Horizontal + WindowInsetsSides.Top + WindowInsetsSides.Bottom
                                    )
                                ),
                        ) {
                            enrichedMetadata?.let { metadata ->
                                LandscapeLikeBox(modifier = Modifier.fillMaxSize()) {
                                    LittlePlayerContent(
                                        mediaMetadata = metadata,
                                        sliderPosition = sliderPosition,
                                        positionMs = position,
                                        durationMs = duration,
                                        textColor = littleTextColor,
                                        liked = currentSongLiked,
                                        onCollapse = state::collapseSoft,
                                        onToggleLike = playerConnection::toggleLike,
                                        onExpandQueue = queueSheetState::expandSoft,
                                        onMenuClick = {
                                            menuState.show {
                                                PlayerMenu(
                                                    mediaMetadata = metadata,
                                                    navController = navController,
                                                    playerBottomSheetState = state,
                                                    onShowDetailsDialog = {
                                                        bottomSheetPageState.show { ShowMediaInfo(metadata.id) }
                                                    },
                                                    onDismiss = menuState::dismiss
                                                )
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                } else if (playerDesignStyle == PlayerDesignStyle.V7) {
                    enrichedMetadata?.let { metadata ->
                        V9PlayerContent(
                            mediaMetadata = metadata,
                            playbackState = playbackState,
                            isPlaying = isPlaying,
                            isLoading = isLoading,
                            canSkipPrevious = canSkipPrevious,
                            canSkipNext = canSkipNext,
                            sliderPosition = sliderPosition,
                            position = position,
                            duration = duration,
                            playerConnection = playerConnection,
                            navController = navController,
                            state = state,
                            textBackgroundColor = TextBackgroundColor,
                            textButtonColor = textButtonColor,
                            iconButtonColor = iconButtonColor,
                            canvasPrimaryUrl = v9CanvasArtwork?.animated,
                            canvasFallbackUrl = v9CanvasArtwork?.videoUrl,
                            onCollapseClick = { state.collapseSoft() },
                            onQueueClick = { queueSheetState.expandSoft() },
                            onLyricsClick = { showLyricsScreen = true },
                            onSliderValueChange = onSliderValueChange,
                            onSliderValueChangeFinished = onSliderValueChangeFinished,
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .padding(bottom = queueSheetState.collapsedBound)
                                    .windowInsetsPadding(
                                        WindowInsets.systemBars.only(
                                            WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                                        ),
                                    )
                                    .nestedScroll(state.preUpPostDownNestedScrollConnection),
                            landscape = false,
                            gradientColors = gradientColors,
                        )
                    }
                } else {
                    SharedTransitionLayout(
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        CompositionLocalProvider(LocalPlayerArtworkSharedScope provides this@SharedTransitionLayout) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
                                    .padding(bottom = bottomPadding),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .graphicsLayer {
                                            val scale = 0.75f + (0.25f * expandProgressRaw)
                                            scaleX = scale
                                            scaleY = scale
                                            translationY = (1f - expandProgressRaw) * 60.dp.toPx()
                                            alpha = expandProgressSafeAlpha
                                        },
                                ) {
                                    if (isFullscreenThumbnail) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .nestedScroll(state.preUpPostDownNestedScrollConnection)
                                                .pointerInput(fullscreenSwipeEnabled, canSkipPrevious, canSkipNext) {
                                                    if (!fullscreenSwipeEnabled) return@pointerInput
                                                    var totalDrag = 0f
                                                    detectHorizontalDragGestures(
                                                        onDragStart = { totalDrag = 0f },
                                                        onHorizontalDrag = { _, dragAmount -> totalDrag += dragAmount },
                                                        onDragEnd = {
                                                            val threshold = 110f
                                                            if (totalDrag < -threshold && canSkipNext) {
                                                                playerConnection.seekToNext()
                                                            } else if (totalDrag > threshold && canSkipPrevious) {
                                                                playerConnection.seekToPrevious()
                                                            }
                                                        },
                                                    )
                                                },
                                        ) {
                                            if (activeLyricsAboveArtwork) {
                                                ActiveLyricsAboveArtwork(
                                                    mediaMetadata = enrichedMetadata,
                                                    lyricsEntity = currentLyrics,
                                                    isPlaying = isPlaying,
                                                    isActive = state.isExpanded && !showLyricsScreen,
                                                    playbackPositionMs = position,
                                                    sliderPosition = sliderPosition,
                                                    positionProvider = {
                                                        sliderPosition ?: if (isCasting) castPosition else playerConnection.player.currentPosition
                                                    },
                                                    playbackSpeedProvider = {
                                                        playerConnection.player.playbackParameters.speed
                                                    },
                                                    textColor = Color.White,
                                                    hasBackdrop = true,
                                                    aboveArtwork = false,
                                                    fillHeight = false,
                                                    onClick = { showLyricsScreen = true },
                                                    modifier = Modifier
                                                        .align(Alignment.BottomCenter)
                                                        .fillMaxWidth()
                                                        .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                                                )
                                            }
                                        }
                                    }

                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = !isFullscreenThumbnail,
                                        enter = fadeIn(tween(240)),
                                        exit = fadeOut(tween(200)),
                                        label = "compactArtworkSharedVisibility",
                                        modifier = Modifier.fillMaxSize(),
                                    ) {
                                        CompositionLocalProvider(LocalPlayerArtworkAnimatedScope provides this@AnimatedVisibility) {
                                            if (activeLyricsAboveArtwork) {
                                                BoxWithConstraints(
                                                    modifier = Modifier.fillMaxSize(),
                                                ) {
                                                    val topSystemInset = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
                                                    val topBarClearance = if (isMetrolistPlayerStyle && !effectiveActionsAtBottom) 48.dp else 8.dp
                                                    val topSafePadding = topSystemInset + topBarClearance
                                                    val minLyricsHeight = activeLyricsMinSlotHeight()
                                                    val usableHeight = (maxHeight - topSafePadding).coerceAtLeast(220.dp)
                                                    val artworkMaxHeight = (usableHeight - minLyricsHeight)
                                                        .coerceAtLeast(180.dp)
                                                        .coerceAtMost(maxWidth)

                                                    var activeLyricsVisible by remember { mutableStateOf(false) }
                                                    var activeLyricsBlockHeight by remember { mutableIntStateOf(0) }
                                                    val activeLyricsSpace by animateFloatAsState(
                                                        targetValue = if (activeLyricsVisible) 1f else 0f,
                                                        animationSpec = tween(
                                                            durationMillis = 450,
                                                            delayMillis = if (activeLyricsVisible) 0 else 200,
                                                            easing = FastOutSlowInEasing,
                                                        ),
                                                        label = "activeLyricsSpace",
                                                    )

                                                    Column(
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .padding(top = topSafePadding),
                                                    ) {
                                                        Box(
                                                            contentAlignment = Alignment.Center,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .weight(1f)
                                                                .onSizeChanged { activeLyricsBlockHeight = it.height }
                                                                .padding(horizontal = 16.dp),
                                                        ) {
                                                            ActiveLyricsAboveArtwork(
                                                                mediaMetadata = enrichedMetadata,
                                                                lyricsEntity = currentLyrics,
                                                                isPlaying = isPlaying,
                                                                isActive = state.isExpanded && !showLyricsScreen,
                                                                playbackPositionMs = position,
                                                                sliderPosition = sliderPosition,
                                                                positionProvider = {
                                                                    sliderPosition ?: if (isCasting) castPosition else playerConnection.player.currentPosition
                                                                },
                                                                playbackSpeedProvider = {
                                                                    playerConnection.player.playbackParameters.speed
                                                                },
                                                                textColor = TextBackgroundColor,
                                                                hasBackdrop = TextBackgroundColor == Color.White,
                                                                aboveArtwork = true,
                                                                fillHeight = true,
                                                                onVisibleChange = { activeLyricsVisible = it },
                                                                onClick = { showLyricsScreen = true },
                                                                modifier = Modifier.fillMaxSize(),
                                                            )
                                                        }
                                                        Box(
                                                            contentAlignment = Alignment.Center,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .height(artworkMaxHeight)
                                                                .graphicsLayer {
                                                                    val centeringOffset = activeLyricsBlockHeight / 2f
                                                                    translationY = -(1f - activeLyricsSpace) * centeringOffset
                                                                },
                                                        ) {
                                                            Thumbnail(
                                                                sliderPositionProvider = { sliderPosition },
                                                                modifier = Modifier.nestedScroll(state.preUpPostDownNestedScrollConnection),
                                                                isPlayerExpanded = state.isExpanded,
                                                            )
                                                        }
                                                    }
                                                }
                                            } else {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier.fillMaxSize(),
                                                ) {
                                                    Thumbnail(
                                                        sliderPositionProvider = { sliderPosition },
                                                        modifier = Modifier.nestedScroll(state.preUpPostDownNestedScrollConnection),
                                                        isPlayerExpanded = state.isExpanded,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                Column(
                                    modifier = Modifier
                                        .onGloballyPositioned { coords ->
                                            if (state.isExpanded) {
                                                val b = coords.boundsInParent()
                                                val prev = fullscreenControlsBounds
                                                if (prev == null || kotlin.math.abs(prev.top - b.top) > 2f) {
                                                    fullscreenControlsBounds = b
                                                }
                                            }
                                        }
                                        .graphicsLayer {
                                            translationY = (1f - expandProgressRaw) * 80.dp.toPx()
                                            alpha = expandProgressSafeAlpha
                                        }
                                ) {
                                    enrichedMetadata?.let { controlsContent(it) }
                                }
                                Spacer(Modifier.height(30.dp))
                            }
                        }
                    }
                }
            }
        }

        val queueOnBackgroundColor = if (useBlackBackground) Color.White else MaterialTheme.colorScheme.onSurface
        val queueSurfaceColor = if (useBlackBackground) Color.Black else MaterialTheme.colorScheme.surface

        val (queueTextButtonColor, queueIconButtonColor) = when (playerButtonsStyle) {
            PlayerButtonsStyle.DEFAULT -> Pair(queueOnBackgroundColor, queueSurfaceColor)
            PlayerButtonsStyle.SECONDARY -> Pair(
                MaterialTheme.colorScheme.secondary,
                MaterialTheme.colorScheme.onSecondary
            )
        }

        AnimatedVisibility(
            visible = isMetrolistPlayerStyle && !effectiveActionsAtBottom && !state.isCollapsed && !isFullScreen,
            enter = fadeIn(),
            exit = fadeOut(),
            label = "metrolistTopCollapseBar",
            modifier = Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            val isDarkBackdrop = TextBackgroundColor == Color.White
            val collapseBg = if (monochromePlayerControls) {
                if (isDarkBackdrop) Color.White.copy(alpha = 0.20f) else Color.Black.copy(alpha = 0.12f)
            } else {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f)
            }
            val collapseFg = if (monochromePlayerControls) {
                if (isDarkBackdrop) Color.White else Color.Black
            } else {
                MaterialTheme.colorScheme.onSecondaryContainer
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(collapseBg)
                    .clickable { state.collapseSoft() },
            ) {
                Icon(
                    painter = painterResource(R.drawable.expand_more),
                    contentDescription = null,
                    tint = collapseFg,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        AnimatedVisibility(
            visible = isCasting && !state.isCollapsed && !isFullScreen,
            enter = fadeIn() + slideInVertically(initialOffsetY = { -it }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { -it }),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top))
                    .padding(top = 8.dp, start = 56.dp, end = 56.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    onClick = { openCastPicker(menuState, castHandler) },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    tonalElevation = 4.dp,
                    shadowElevation = 4.dp,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.cast_connected),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(
                                R.string.casting_to_device,
                                castDeviceName ?: stringResource(R.string.cast_device),
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = !isFullScreen && !isAppleMusicStyle,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = shrinkVertically(shrinkTowards = Alignment.Top) + slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            Queue(
                state = queueSheetState,
                playerBottomSheetState = state,
                navController = navController,
                backgroundColor = if (useBlackBackground) Color.Black else MaterialTheme.colorScheme.surfaceContainer,
                onBackgroundColor = queueOnBackgroundColor,
                TextBackgroundColor = TextBackgroundColor,
                textButtonColor = textButtonColor,
                iconButtonColor = iconButtonColor,
                onShowLyrics = { showLyricsScreen = true },
                pureBlack = pureBlack,
            )
        }
    }
    if (showLyricsScreen) {
        enrichedMetadata?.let { metadata ->
            androidx.compose.ui.window.Dialog(
                onDismissRequest = { showLyricsScreen = false },
                properties = androidx.compose.ui.window.DialogProperties(
                    usePlatformDefaultWidth = false,
                    decorFitsSystemWindows = false,
                ),
            ) {
                androidx.compose.runtime.CompositionLocalProvider(
                    com.j.m3play.ui.theme.LocalBackdropState provides dev.chrisbanes.haze.rememberHazeState(),
                ) {
                    LyricsScreen(
                        mediaMetadata = metadata,
                        onBackClick = { showLyricsScreen = false },
                        navController = navController,
                        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LittlePlayerContent(
    mediaMetadata: MediaMetadata,
    sliderPosition: Long?,
    positionMs: Long,
    durationMs: Long,
    textColor: Color,
    liked: Boolean,
    onCollapse: () -> Unit,
    onToggleLike: () -> Unit,
    onExpandQueue: () -> Unit,
    onMenuClick: () -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val titleColor = textColor.copy(alpha = 0.95f)
        val secondaryColor = textColor.copy(alpha = 0.6f)
        val timeColor = textColor.copy(alpha = 0.85f)
        val scale = minOf(maxWidth / 420.dp, maxHeight / 260.dp).coerceIn(0.78f, 1.15f)
        val titleSize = (56f * scale).sp
        val timeSize = (44f * scale).sp
        val iconSize = (26f * scale).dp
        val collapseIconSize = (28f * scale).dp
        val horizontalPadding = (18f * scale).dp
        val verticalPadding = (10f * scale).dp

        val displayPositionMs = sliderPosition ?: positionMs
        val timeText = remember(displayPositionMs, durationMs) {
            val positionText = makeTimeString(displayPositionMs)
            val durationText = if (durationMs != C.TIME_UNSET) makeTimeString(durationMs) else ""
            if (durationText.isBlank()) positionText else "$positionText/$durationText"
        }
        val artistsText = remember(mediaMetadata.artists) {
            mediaMetadata.artists.joinToString(separator = ", ") { artist -> artist.name }
        }

        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPadding, vertical = verticalPadding),
        ) {
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = mediaMetadata.title,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "little_title",
                    ) { title ->
                        Text(
                            text = title,
                            color = titleColor,
                            fontSize = titleSize,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.basicMarquee(),
                        )
                    }
                    Spacer(Modifier.height((10f * scale).dp))
                    mediaMetadata.album?.title?.takeIf { it.isNotBlank() }?.let { albumTitle ->
                        AnimatedContent(
                            targetState = albumTitle,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "little_album",
                        ) { album ->
                            Text(
                                text = album,
                                color = secondaryColor,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.basicMarquee(),
                            )
                        }
                    }
                    artistsText.takeIf { it.isNotBlank() }?.let { artists ->
                        AnimatedContent(
                            targetState = artists,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "little_artists",
                        ) { artistLine ->
                            Text(
                                text = "by - $artistLine",
                                color = secondaryColor,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.basicMarquee(),
                            )
                        }
                    }
                }
                Spacer(Modifier.width((16f * scale).dp))
                Text(
                    text = timeText,
                    color = timeColor,
                    fontSize = timeSize,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier.widthIn(min = (140f * scale).dp),
                )
            }
            Spacer(Modifier.height((14f * scale).dp))
            Spacer(Modifier.height((6f * scale).dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.expand_more),
                    contentDescription = null,
                    tint = textColor.copy(alpha = 0.8f),
                    modifier = Modifier.size(collapseIconSize).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onCollapse),
                )
                Spacer(Modifier.weight(1f))
                CastButton(tintColor = textColor.copy(alpha = 0.78f))
                Spacer(Modifier.width((12f * scale).dp))
                Icon(
                    painter = painterResource(if (liked) R.drawable.favorite else R.drawable.favorite_border),
                    contentDescription = null,
                    tint = if (liked) MaterialTheme.colorScheme.error.copy(alpha = 0.9f) else textColor.copy(alpha = 0.78f),
                    modifier = Modifier.size(iconSize).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onToggleLike),
                )
                Spacer(Modifier.width((18f * scale).dp))
                Icon(
                    painter = painterResource(R.drawable.queue_music),
                    contentDescription = null,
                    tint = textColor.copy(alpha = 0.78f),
                    modifier = Modifier.size(iconSize).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onExpandQueue),
                )
                Spacer(Modifier.width((18f * scale).dp))
                Icon(
                    painter = painterResource(R.drawable.more_vert),
                    contentDescription = null,
                    tint = textColor.copy(alpha = 0.78f),
                    modifier = Modifier.size(iconSize).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onMenuClick),
                )
            }
        }
    }
}

@Composable
private fun LandscapeLikeBox(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(
        content = content,
        modifier = modifier.graphicsLayer { clip = true },
    ) { measurables, constraints ->
        val measurable = measurables.firstOrNull()
        if (measurable == null) {
            layout(constraints.minWidth, constraints.minHeight) {}
        } else {
            val swappedConstraints =
                Constraints(
                    minWidth = constraints.minHeight,
                    maxWidth = constraints.maxHeight,
                    minHeight = constraints.minWidth,
                    maxHeight = constraints.maxWidth,
                )
            val placeable = measurable.measure(swappedConstraints)
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val rotatedWidth = placeable.height
            val rotatedHeight = placeable.width
            val x = ((width - rotatedWidth) / 2).coerceAtLeast(0)
            val y = ((height - rotatedHeight) / 2).coerceAtLeast(0)

            layout(width, height) {
                placeable.placeWithLayer(x, y) {
                    transformOrigin = TransformOrigin(0f, 0f)
                    rotationZ = 90f
                    translationX = placeable.height.toFloat()
                }
            }
        }
    }
}

private fun Modifier.littlePlayerOverlayGestures(
    seekEnabled: Boolean,
    durationMs: Long,
    progressFraction: Float,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    onSeekToPositionMs: (Long) -> Unit,
    onSeekFinished: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
): Modifier {
    return pointerInput(seekEnabled, durationMs, canSkipPrevious, canSkipNext) {
        var lastTapUptimeMs = 0L
        var lastTapPosition: Offset? = null
        val doubleTapTimeoutMs = viewConfiguration.doubleTapTimeoutMillis.toLong()
        val touchSlop = viewConfiguration.touchSlop

        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = true)
            val pointerId = down.id
            var upPosition = down.position
            val minOverlayHeightPx = 24.dp.toPx()
            val overlayHeightPx = (progressFraction * size.height).coerceAtLeast(minOverlayHeightPx)
            val seekAllowedFromDown = seekEnabled && durationMs > 0L && durationMs != C.TIME_UNSET && down.position.y <= overlayHeightPx
            var isSeeking = false

            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val change = event.changes.firstOrNull { it.id == pointerId } ?: continue
                upPosition = change.position
                if (!change.pressed) break
                if (!isSeeking && seekAllowedFromDown) {
                    val distanceFromDown = (change.position - down.position).getDistance()
                    if (distanceFromDown > touchSlop) isSeeking = true
                }
                if (isSeeking) {
                    val fraction = if (size.height > 0) (change.position.y / size.height.toFloat()) else 0f
                    val clampedFraction = fraction.coerceIn(0f, 1f)
                    val targetMs = (durationMs.toDouble() * clampedFraction.toDouble()).roundToLong().coerceIn(0L, durationMs)
                    onSeekToPositionMs(targetMs)
                    change.consume()
                }
            }

            if (isSeeking) {
                onSeekFinished()
                lastTapUptimeMs = 0L
                lastTapPosition = null
            } else {
                val now = SystemClock.uptimeMillis()
                val previousTapPosition = lastTapPosition
                val isDoubleTap = previousTapPosition != null && (now - lastTapUptimeMs) <= doubleTapTimeoutMs && (upPosition - previousTapPosition).getDistance() <= (touchSlop * 2f)

                if (isDoubleTap) {
                    val isTopSide = upPosition.y < size.height / 2f
                    if (isTopSide) {
                        if (canSkipPrevious) onSkipPrevious()
                    } else {
                        if (canSkipNext) onSkipNext()
                    }
                    lastTapUptimeMs = 0L
                    lastTapPosition = null
                } else {
                    lastTapUptimeMs = now
                    lastTapPosition = upPosition
                }
            }
        }
    }
}
