/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * Apple Music player design ported from LunarTune (AppleMusicPlayer.kt).
 */

package com.j.m3play.ui.player

import android.content.Context
import android.media.AudioManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import coil3.compose.AsyncImage
import com.j.m3play.R
import com.j.m3play.db.entities.FormatEntity
import com.j.m3play.db.entities.LyricsEntity
import com.j.m3play.models.MediaMetadata
import com.j.m3play.ui.component.Lyrics
import com.j.m3play.ui.component.BottomSheetState
import com.j.m3play.ui.component.MenuState
import com.j.m3play.ui.menu.PlayerMenu
import com.j.m3play.utils.makeTimeString
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val AppleMusicGutter = 26.dp
private val LyricsHandoverEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private const val LYRICS_HANDOVER_COVER_MS = 320
private const val LYRICS_HANDOVER_REVEAL_MS = 460
private const val LYRICS_HANDOVER_REVEAL_DELAY_MS = 60

@Composable
internal fun AppleMusicPlayerPortrait(
    mediaMetadata: MediaMetadata,
    currentLyrics: LyricsEntity?,
    lyricsOpen: Boolean,
    onToggleLyrics: () -> Unit,
    onCloseLyrics: () -> Unit,
    queueOpen: Boolean,
    onToggleQueue: () -> Unit,
    onCloseQueue: () -> Unit,
    playbackState: Int,
    isPlaying: Boolean,
    isLoading: Boolean,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    currentSongLiked: Boolean,
    sliderPosition: Long?,
    position: Long,
    duration: Long,
    currentFormat: FormatEntity?,
    foreground: Color,
    menuState: MenuState,
    navController: androidx.navigation.NavController,
    playerBottomSheetState: BottomSheetState,
    onShowDetailsDialog: () -> Unit,
    onToggleLike: () -> Unit,
    onPreviousClick: () -> Unit,
    onNextClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onSliderValueChange: (Long) -> Unit,
    onSliderValueChangeFinished: () -> Unit,
    onShowLyricsScreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val rootView = LocalView.current

    val statusTop = maxOf(
        WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding(),
        WindowInsets.displayCutout.asPaddingValues().calculateTopPadding(),
        with(density) {
            (rootView.rootWindowInsets?.displayCutout?.safeInsetTop ?: 0).toDp()
        },
    )

    val collapse by animateFloatAsState(
        targetValue = if (lyricsOpen || queueOpen) 1f else 0f,
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "appleMusicLyricsCollapse",
    )
    val collapseProvider = rememberUpdatedState(collapse)
    val p: () -> Float = { collapseProvider.value }

    var controlsVisible by remember { mutableStateOf(true) }
    var controlsPoke by remember { mutableIntStateOf(0) }
    LaunchedEffect(lyricsOpen, controlsPoke, sliderPosition != null) {
        controlsVisible = true
        if (!lyricsOpen) {
            controlsPoke = 0
            return@LaunchedEffect
        }
        if (sliderPosition != null) return@LaunchedEffect
        if (controlsPoke > 0) {
            delay(5_000L)
            controlsVisible = false
        }
    }

    var controlsHoldSpace by remember { mutableStateOf(true) }
    val lyricsCover = remember { Animatable(1f) }
    LaunchedEffect(controlsVisible) {
        if (controlsVisible) {
            lyricsCover.animateTo(
                targetValue = 1f,
                animationSpec = tween(LYRICS_HANDOVER_COVER_MS, easing = LyricsHandoverEasing),
            )
            controlsHoldSpace = true
        } else {
            controlsHoldSpace = false
            lyricsCover.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = LYRICS_HANDOVER_REVEAL_MS,
                    delayMillis = LYRICS_HANDOVER_REVEAL_DELAY_MS,
                    easing = LyricsHandoverEasing,
                ),
            )
        }
    }

    val controlsAlpha by animateFloatAsState(
        targetValue = if (controlsVisible) 1f else 0f,
        animationSpec = tween(if (controlsVisible) 180 else 140),
        label = "appleMusicControlsAlpha",
    )

    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    var volume by remember(mediaMetadata.id) {
        val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
        val curVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: maxVol
        mutableStateOf((curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f))
    }

    val thumb = 56.dp
    val thumbStart = AppleMusicGutter
    val thumbTop = 16.dp
    val miniHeaderHeight = statusTop + thumbTop + thumb + 8.dp
    val artUrl = remember(mediaMetadata.thumbnailUrl) {
        highResArtworkUrl(mediaMetadata.thumbnailUrl) ?: mediaMetadata.thumbnailUrl
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(lyricsOpen) {
                if (!lyricsOpen) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    controlsPoke++
                }
            },
    ) {
        val compactHeight = maxHeight < 720.dp
        val gap = if (compactHeight) 8.dp else 16.dp
        val fullArt = maxWidth

        var controlsHeightPx by remember { mutableIntStateOf(0) }
        var controlsMetadataHeightPx by remember { mutableIntStateOf(0) }
        val controlsHeight = with(density) { controlsHeightPx.toDp() }
        val controlsReserve = (controlsHeight - with(density) { controlsMetadataHeightPx.toDp() }).coerceAtLeast(0.dp)
        val artHeight = if (controlsHeightPx == 0) {
            fullArt
        } else {
            maxOf(fullArt, maxHeight - controlsHeight + 56.dp).coerceAtMost(maxHeight)
        }

        // Collapsing full-bleed artwork -> 56dp mini header thumbnail
        Box(
            modifier = Modifier
                .layout { measurable, _ ->
                    val t = p()
                    val w = lerp(fullArt, thumb, t).roundToPx()
                    val h = lerp(artHeight, thumb, t).roundToPx()
                    val placeable = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
                    layout(w, h) {
                        placeable.place(
                            lerp(0.dp, thumbStart, t).roundToPx(),
                            lerp(0.dp, statusTop + thumbTop, t).roundToPx(),
                        )
                    }
                }
                .graphicsLayer {
                    val t = p()
                    shape = RoundedCornerShape(lerp(0.dp, 8.dp, t))
                    clip = t > 0f
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    drawContent()
                    val t = p()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color.Black,
                            0.72f to Color.Black,
                            1f to Color.Black.copy(alpha = t),
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                },
        ) {
            AsyncImage(
                model = artUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Mini header beside collapsed thumbnail
        if (collapse > 0f) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(
                        start = thumbStart + thumb + 12.dp,
                        end = AppleMusicGutter - 8.dp,
                        top = statusTop + thumbTop,
                    )
                    .height(thumb)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val t = p()
                        alpha = ((t - 0.4f) / 0.6f).coerceIn(0f, 1f)
                        translationY = (1f - t) * 24.dp.toPx()
                    },
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { if (queueOpen) onCloseQueue() else onCloseLyrics() },
                        ),
                ) {
                    Text(
                        text = mediaMetadata.title,
                        color = foreground,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.basicMarquee(),
                    )
                    Text(
                        text = mediaMetadata.artists.joinToString { it.name },
                        color = foreground.copy(alpha = 0.6f),
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                AppleMusicPlainIcon(
                    iconRes = if (currentSongLiked) R.drawable.star_filled else R.drawable.star,
                    tint = if (currentSongLiked) Color(0xFFFFC83D) else foreground.copy(alpha = 0.55f),
                    iconSize = 22.dp,
                    onClick = onToggleLike,
                )
                AppleMusicPlainIcon(
                    iconRes = R.drawable.more_horiz,
                    tint = foreground.copy(alpha = 0.8f),
                    iconSize = 24.dp,
                    onClick = {
                        menuState.show {
                            PlayerMenu(
                                mediaMetadata = mediaMetadata,
                                navController = navController,
                                playerBottomSheetState = playerBottomSheetState,
                                onShowDetailsDialog = onShowDetailsDialog,
                                onDismiss = menuState::dismiss,
                            )
                        }
                    },
                )
            }
        }

        // Inline lyrics pane under mini header
        if (collapse > 0.01f && !queueOpen) {
            val lyricsAlpha = ((collapse - 0.35f) / 0.65f).coerceIn(0f, 1f)
            val bottomClearance = if (controlsHoldSpace) controlsReserve else 0.dp
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = miniHeaderHeight, bottom = bottomClearance)
                    .graphicsLayer {
                        alpha = lyricsAlpha
                        translationY = (1f - collapse) * 32.dp.toPx()
                    }
                    .drawWithContent {
                        drawContent()
                        val fadePx = with(density) { 48.dp.toPx() }
                        val coverFrac = lyricsCover.value.coerceIn(0f, 1f)
                        if (coverFrac > 0.01f && fadePx > 0f) {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0f to Color.Black,
                                    (size.height - fadePx).coerceAtLeast(0f) to Color.Black,
                                    size.height to Color.Black.copy(alpha = 1f - coverFrac),
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        }
                    },
            ) {
                Lyrics(
                    sliderPositionProvider = { sliderPosition },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Bottom controls column
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { controlsHeightPx = it.height }
                .graphicsLayer {
                    alpha = controlsAlpha
                    translationY = (1f - controlsAlpha) * 24.dp.toPx()
                }
                .padding(horizontal = AppleMusicGutter),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .onSizeChanged { controlsMetadataHeightPx = it.height }
                    .graphicsLayer {
                        val t = p()
                        alpha = (1f - t / 0.6f).coerceIn(0f, 1f)
                        translationY = -t * 24.dp.toPx()
                    },
            ) {
                AppleMusicMetadataRow(
                    title = mediaMetadata.title,
                    artists = mediaMetadata.artists,
                    liked = currentSongLiked,
                    foreground = foreground,
                    interactive = collapse < 0.5f,
                    onToggleLike = onToggleLike,
                    onTitleClick = onShowLyricsScreen,
                    onMenuClick = {
                        menuState.show {
                            PlayerMenu(
                                mediaMetadata = mediaMetadata,
                                navController = navController,
                                playerBottomSheetState = playerBottomSheetState,
                                onShowDetailsDialog = onShowDetailsDialog,
                                onDismiss = menuState::dismiss,
                            )
                        }
                    },
                )
            }
            Spacer(Modifier.height(if (compactHeight) 10.dp else 14.dp))
            AppleMusicProgress(
                sliderPosition = sliderPosition,
                position = position,
                duration = duration,
                currentFormat = currentFormat,
                foreground = foreground,
                onSliderValueChange = onSliderValueChange,
                onSliderValueChangeFinished = onSliderValueChangeFinished,
            )
            Spacer(Modifier.height(gap))
            AppleMusicTransport(
                isPlaying = isPlaying,
                isLoading = isLoading,
                canSkipPrevious = canSkipPrevious,
                canSkipNext = canSkipNext,
                foreground = foreground,
                onPreviousClick = onPreviousClick,
                onPlayPauseClick = onPlayPauseClick,
                onNextClick = onNextClick,
            )
            Spacer(Modifier.height(gap))
            AppleMusicVolume(
                volume = volume,
                foreground = foreground,
                onVolumeChange = { newVol ->
                    val clamped = newVol.coerceIn(0f, 1f)
                    volume = clamped
                    audioManager?.let { am ->
                        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        am.setStreamVolume(
                            AudioManager.STREAM_MUSIC,
                            (clamped * maxVol).roundToInt().coerceIn(0, maxVol),
                            0,
                        )
                    }
                },
            )
            Spacer(Modifier.height(2.dp))
        }
    }
}

@Composable
private fun AppleMusicMetadataRow(
    title: String,
    artists: List<MediaMetadata.Artist>,
    liked: Boolean,
    foreground: Color,
    interactive: Boolean,
    onToggleLike: () -> Unit,
    onTitleClick: () -> Unit,
    onMenuClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = foreground,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .basicMarquee()
                    .clickable(
                        enabled = interactive,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onTitleClick,
                    ),
            )
            Text(
                text = artists.joinToString { it.name },
                color = foreground.copy(alpha = 0.6f),
                fontSize = 18.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.basicMarquee(),
            )
        }
        AppleMusicPlainIcon(
            iconRes = if (liked) R.drawable.star_filled else R.drawable.star,
            tint = if (liked) Color(0xFFFFC83D) else foreground.copy(alpha = 0.55f),
            iconSize = 22.dp,
            enabled = interactive,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onToggleLike()
            },
        )
        AppleMusicPlainIcon(
            iconRes = R.drawable.more_horiz,
            tint = foreground.copy(alpha = 0.8f),
            iconSize = 24.dp,
            enabled = interactive,
            onClick = onMenuClick,
        )
    }
}

@Composable
private fun AppleMusicPlainIcon(
    iconRes: Int,
    tint: Color,
    iconSize: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    boxSize: Dp = 40.dp,
    enabled: Boolean = true,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(boxSize)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = if (enabled) tint else tint.copy(alpha = 0.3f),
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
private fun AppleMusicProgress(
    sliderPosition: Long?,
    position: Long,
    duration: Long,
    currentFormat: FormatEntity?,
    foreground: Color,
    onSliderValueChange: (Long) -> Unit,
    onSliderValueChangeFinished: () -> Unit,
) {
    val safeDuration = if (duration <= 0L || duration == C.TIME_UNSET) 0f else duration.toFloat()
    val current = (sliderPosition ?: position).coerceAtLeast(0L)
    val safeValue = current.toFloat().coerceIn(0f, safeDuration.coerceAtLeast(0f))
    val dimmed = foreground.copy(alpha = 0.55f)
    Column(modifier = Modifier.fillMaxWidth()) {
        Slider(
            value = safeValue,
            valueRange = 0f..safeDuration.coerceAtLeast(0f),
            enabled = safeDuration > 0f,
            onValueChange = { onSliderValueChange(it.toLong()) },
            onValueChangeFinished = onSliderValueChangeFinished,
            colors = SliderDefaults.colors(
                thumbColor = Color.Transparent,
                activeTrackColor = foreground.copy(alpha = 0.85f),
                inactiveTrackColor = foreground.copy(alpha = 0.22f),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(if (sliderPosition != null) 22.dp else 16.dp),
        )
        Box(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(
                text = makeTimeString(current),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = dimmed,
                modifier = Modifier.align(Alignment.CenterStart),
            )
            if (currentFormat != null) {
                Text(
                    text = currentFormat.mimeType.substringAfter("/").uppercase(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = dimmed,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            Text(
                text = if (safeDuration > 0f) "-" + makeTimeString((duration - current).coerceAtLeast(0L)) else "",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = dimmed,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

@Composable
private fun AppleMusicTransport(
    isPlaying: Boolean,
    isLoading: Boolean,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    foreground: Color,
    onPreviousClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppleMusicPlainIcon(
            iconRes = R.drawable.skip_previous,
            tint = foreground,
            iconSize = 40.dp,
            boxSize = 72.dp,
            enabled = canSkipPrevious,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onPreviousClick()
            },
        )
        Box(modifier = Modifier.size(80.dp), contentAlignment = Alignment.Center) {
            if (isLoading) {
                CircularProgressIndicator(color = foreground, strokeWidth = 3.dp, modifier = Modifier.size(40.dp))
            } else {
                AppleMusicPlainIcon(
                    iconRes = if (isPlaying) R.drawable.pause else R.drawable.play,
                    tint = foreground,
                    iconSize = 54.dp,
                    boxSize = 80.dp,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onPlayPauseClick()
                    },
                )
            }
        }
        AppleMusicPlainIcon(
            iconRes = R.drawable.skip_next,
            tint = foreground,
            iconSize = 40.dp,
            boxSize = 72.dp,
            enabled = canSkipNext,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onNextClick()
            },
        )
    }
}

@Composable
private fun AppleMusicVolume(
    volume: Float,
    foreground: Color,
    onVolumeChange: (Float) -> Unit,
) {
    val dimmed = foreground.copy(alpha = 0.55f)
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.volume_off), null, tint = dimmed, modifier = Modifier.size(16.dp))
        Slider(
            value = volume.coerceIn(0f, 1f),
            valueRange = 0f..1f,
            onValueChange = onVolumeChange,
            colors = SliderDefaults.colors(
                thumbColor = Color.Transparent,
                activeTrackColor = foreground.copy(alpha = 0.85f),
                inactiveTrackColor = foreground.copy(alpha = 0.22f),
            ),
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp).height(16.dp),
        )
        Icon(painterResource(R.drawable.volume_up), null, tint = dimmed, modifier = Modifier.size(18.dp))
    }
}

@Composable
internal fun AppleMusicBottomBar(
    textBackgroundColor: Color,
    lyricsOpen: Boolean,
    queueOpen: Boolean,
    onToggleLyrics: () -> Unit,
    onExpandQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint = textBackgroundColor.copy(alpha = 0.7f)
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.Top,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 16.dp)
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
            .padding(
                bottom = (WindowInsets.systemBars.asPaddingValues().calculateBottomPadding() - 4.dp)
                    .coerceAtLeast(0.dp),
            ),
    ) {
        @Composable
        fun plain(onClick: () -> Unit, active: Boolean = false, content: @Composable () -> Unit) {
            val bg by animateColorAsState(
                if (active) Color.White.copy(alpha = 0.2f) else Color.Transparent,
                label = "amButtonBg",
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(bg)
                    .clickable(onClick = onClick),
            ) { content() }
        }
        plain(onToggleLyrics, active = lyricsOpen) {
            Crossfade(lyricsOpen, label = "amLyricsIcon") { open ->
                Icon(
                    painterResource(if (open) R.drawable.am_quote_bubble_fill else R.drawable.am_quote_bubble),
                    null,
                    tint = if (open) Color.White else tint,
                    modifier = Modifier.size(25.dp),
                )
            }
        }
        plain(onClick = {}) {
            Icon(
                painterResource(R.drawable.am_airplay_audio),
                null,
                tint = tint,
                modifier = Modifier.size(25.dp),
            )
        }
        plain(onExpandQueue, active = queueOpen) {
            Icon(
                painterResource(R.drawable.am_list_bullet),
                null,
                tint = if (queueOpen) Color.White else tint,
                modifier = Modifier.size(25.dp),
            )
        }
    }
}
