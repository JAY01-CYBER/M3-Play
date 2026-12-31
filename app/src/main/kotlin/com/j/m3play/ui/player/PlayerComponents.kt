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

import androidx.compose.animation.ExperimentalSharedTransitionApi

import androidx.compose.animation.shrinkHorizontally

import androidx.compose.animation.expandHorizontally

import androidx.compose.ui.draw.scale

import androidx.compose.animation.core.FastOutSlowInEasing

import androidx.compose.animation.core.Animatable

import androidx.compose.ui.unit.Constraints

import androidx.compose.ui.platform.LocalDensity

import androidx.compose.ui.layout.Layout

import com.j.m3play.constants.RoundedRectPlayButtonKey

import com.j.m3play.constants.MonochromePlayerControlsKey

import androidx.compose.foundation.interaction.collectIsPressedAsState

import androidx.compose.material3.LoadingIndicator



import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import com.j.m3play.utils.rememberEnumPreference
import com.j.m3play.utils.rememberPreference
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import kotlinx.coroutines.delay
import com.j.m3play.ui.component.LocalMenuState
import androidx.compose.material3.SliderDefaults
import androidx.compose.ui.graphics.toArgb
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.Crossfade
import com.j.m3play.ui.theme.appBackdropSource

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import com.j.m3play.ui.theme.appBlur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Player.STATE_ENDED
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import com.j.m3play.LocalPlayerConnection
import com.j.m3play.R
import com.j.m3play.constants.PlayerBackgroundStyle
import com.j.m3play.constants.PlayerButtonsStyle
import com.j.m3play.constants.PlayerDesignStyle
import com.j.m3play.constants.PlayerHorizontalPadding
import com.j.m3play.constants.SliderStyle
import com.j.m3play.extensions.togglePlayPause
import com.j.m3play.extensions.toggleRepeatMode
import com.j.m3play.db.entities.FormatEntity
import com.j.m3play.models.MediaMetadata
import com.j.m3play.playback.PlayerConnection
import com.j.m3play.ui.component.BottomSheetPageState
import com.j.m3play.ui.component.BottomSheetState
import com.j.m3play.ui.component.MenuState
import com.j.m3play.ui.component.PlayerSliderTrack
import com.j.m3play.ui.component.M3PlayCircularSlider
import com.j.m3play.ui.component.M3PlayWavySlider
import com.j.m3play.ui.component.ResizableIconButton
import com.j.m3play.ui.menu.PlayerMenu
import com.j.m3play.ui.menu.LyricsMenu
import com.j.m3play.ui.theme.PlayerBackgroundColorUtils
import com.j.m3play.ui.theme.PlayerSliderColors
import com.j.m3play.ui.utils.ShowMediaInfo
import com.j.m3play.utils.makeTimeString
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt

@Composable
fun PlayerTitleSection(
    mediaMetadata: MediaMetadata,
    textBackgroundColor: Color,
    navController: NavController,
    state: BottomSheetState,
    clipboardManager: ClipboardManager,
    context: Context
) {
    AnimatedContent(
        targetState = mediaMetadata.title,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "",
    ) { title ->
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = textBackgroundColor,
            modifier =
            Modifier
                .basicMarquee()
                .combinedClickable(
                    enabled = true,
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {
                        if (mediaMetadata.album != null) {
                            state.snapTo(state.collapsedBound)
                            navController.navigate("album/${mediaMetadata.album.id}")
                        }
                    },
                    onLongClick = {
                        val clip = ClipData.newPlainText("Copied Title", title)
                        clipboardManager.setPrimaryClip(clip)
                        Toast.makeText(context, context.getString(R.string.copied_title), Toast.LENGTH_SHORT).show()
                    }
                ),
        )
    }

    Spacer(Modifier.height(6.dp))

    val annotatedString = buildAnnotatedString {
        mediaMetadata.artists.forEachIndexed { index, artist ->
            val tag = "artist_${artist.id.orEmpty()}"
            pushStringAnnotation(tag = tag, annotation = artist.id.orEmpty())
            withStyle(SpanStyle(color = textBackgroundColor, fontSize = 16.sp)) {
                append(artist.name)
            }
            pop()
            if (index != mediaMetadata.artists.lastIndex) append(", ")
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .basicMarquee()
            .padding(end = 12.dp)
    ) {
        var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
        var clickOffset by remember { mutableStateOf<Offset?>(null) }
        Text(
            text = annotatedString,
            style = MaterialTheme.typography.titleMedium.copy(color = textBackgroundColor),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { layoutResult = it },
            modifier = Modifier
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            val tapPosition = event.changes.firstOrNull()?.position
                            if (tapPosition != null) {
                                clickOffset = tapPosition
                            }
                        }
                    }
                }
                .combinedClickable(
                    enabled = true,
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {
                        val tapPosition = clickOffset
                        val layout = layoutResult
                        if (tapPosition != null && layout != null) {
                            val offset = layout.getOffsetForPosition(tapPosition)
                            annotatedString.getStringAnnotations(offset, offset)
                                .firstOrNull()
                                ?.let { ann ->
                                    val artistId = ann.item
                                    if (artistId.isNotBlank()) {
                                        navController.navigate("artist/$artistId")
                                        state.collapseSoft()
                                    }
                                }
                        }
                    },
                    onLongClick = {
                        val clip = ClipData.newPlainText("Copied Artist", annotatedString)
                        clipboardManager.setPrimaryClip(clip)
                        Toast.makeText(context, context.getString(R.string.copied_artist), Toast.LENGTH_SHORT).show()
                    }
                )
        )
    }
}

@Composable
fun PlayerTopActions(
    mediaMetadata: MediaMetadata,
    playerDesignStyle: PlayerDesignStyle,
    textButtonColor: Color,
    iconButtonColor: Color,
    textBackgroundColor: Color,
    playerConnection: PlayerConnection,
    navController: NavController,
    menuState: MenuState,
    state: BottomSheetState,
    bottomSheetPageState: BottomSheetPageState,
    context: Context,
    currentSongLiked: Boolean,
    showInlineLyrics: Boolean, 
    isFullScreen: Boolean,     
    onToggleFullScreen: () -> Unit 
) {
    val currentLyrics by playerConnection.currentLyrics.collectAsState(initial = null)

    when (playerDesignStyle) {
        PlayerDesignStyle.MODERN, PlayerDesignStyle.VINTAGE -> {
            val monochromeControls by rememberPreference(MonochromePlayerControlsKey, true)
            val isDarkBackdrop = textBackgroundColor == Color.White
            val inactiveContainer = if (monochromeControls) {
                if (isDarkBackdrop) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.12f)
            } else {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f)
            }
            val inactiveContent = if (monochromeControls) {
                if (isDarkBackdrop) Color.White else Color.Black
            } else {
                MaterialTheme.colorScheme.onSecondaryContainer
            }
            val likedContainer = if (monochromeControls) {
                if (isDarkBackdrop) Color.White else Color.Black
            } else {
                MaterialTheme.colorScheme.primary
            }
            val likedContent = if (monochromeControls) {
                if (isDarkBackdrop) Color.Black else Color.White
            } else {
                MaterialTheme.colorScheme.onPrimary
            }
            val shareShape = RoundedCornerShape(
                topStart = 22.dp, bottomStart = 22.dp,
                topEnd = 8.dp, bottomEnd = 8.dp
            )
            val likeShape = RoundedCornerShape(
                topStart = 8.dp, bottomStart = 8.dp,
                topEnd = 22.dp, bottomEnd = 22.dp
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(width = 46.dp, height = 40.dp)
                        .clip(shareShape)
                        .background(inactiveContainer)
                        .clickable {
                            val intent = Intent().apply {
                                action = Intent.ACTION_SEND
                                type = "text/plain"
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "https://music.youtube.com/watch?v=${mediaMetadata.id}"
                                )
                            }
                            context.startActivity(Intent.createChooser(intent, null))
                        },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.share),
                        contentDescription = stringResource(R.string.share),
                        tint = inactiveContent,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(width = 46.dp, height = 40.dp)
                        .clip(likeShape)
                        .background(if (currentSongLiked) likedContainer else inactiveContainer)
                        .clickable(onClick = playerConnection::toggleLike),
                ) {
                    Icon(
                        painter = painterResource(
                            if (currentSongLiked) R.drawable.favorite else R.drawable.favorite_border
                        ),
                        contentDescription = null,
                        tint = if (currentSongLiked) likedContent else inactiveContent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        PlayerDesignStyle.CLASSIC -> {
            val monochromeControls by rememberPreference(MonochromePlayerControlsKey, true)
            val isDarkBackdrop = textBackgroundColor == Color.White
            val actionBg = if (monochromeControls) {
                if (isDarkBackdrop) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.14f)
            } else {
                MaterialTheme.colorScheme.primary
            }
            val actionFg = if (monochromeControls) {
                if (isDarkBackdrop) Color.White else Color.Black
            } else {
                MaterialTheme.colorScheme.onPrimary
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnimatedContent(targetState = showInlineLyrics, label = "ClassicFirstAction") { showLyrics ->
                    if (showLyrics) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(actionBg)
                                .clickable(onClick = onToggleFullScreen),
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (isFullScreen) R.drawable.fullscreen_exit else R.drawable.fullscreen
                                ),
                                contentDescription = null,
                                tint = actionFg,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(actionBg)
                                .clickable {
                                    val intent = Intent().apply {
                                        action = Intent.ACTION_SEND
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "https://music.youtube.com/watch?v=${mediaMetadata.id}"
                                        )
                                    }
                                    context.startActivity(Intent.createChooser(intent, null))
                                },
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.share),
                                contentDescription = stringResource(R.string.share),
                                tint = actionFg,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(actionBg)
                        .clickable {
                            menuState.show {
                                PlayerMenu(
                                    mediaMetadata = mediaMetadata,
                                    navController = navController,
                                    playerBottomSheetState = state,
                                    onShowDetailsDialog = {
                                        bottomSheetPageState.show {
                                            ShowMediaInfo(mediaMetadata.id)
                                        }
                                    },
                                    onDismiss = menuState::dismiss,
                                )
                            }
                        },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.more_horiz),
                        contentDescription = null,
                        tint = actionFg,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }

        PlayerDesignStyle.V2 -> {
            val shareShape = RoundedCornerShape(
                topStart = 50.dp, bottomStart = 50.dp,
                topEnd = 10.dp, bottomEnd = 10.dp
            )

            val favShape = RoundedCornerShape(
                topStart = 10.dp, bottomStart = 10.dp,
                topEnd = 50.dp, bottomEnd = 50.dp
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedContent(targetState = showInlineLyrics, label = "ShareFullscreen") { showLyrics ->
                    if (showLyrics) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(shareShape)
                                .background(if (isFullScreen) textButtonColor.copy(alpha = 0.5f) else textButtonColor)
                                .clickable(onClick = onToggleFullScreen)
                        ) {
                            Image(
                                painter = painterResource(if (isFullScreen) R.drawable.fullscreen_exit else R.drawable.fullscreen),
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(iconButtonColor),
                                modifier = Modifier.align(Alignment.Center).size(24.dp)
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(shareShape)
                                .background(textButtonColor)
                                .clickable {
                                    val intent = Intent().apply {
                                        action = Intent.ACTION_SEND
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, "https://music.youtube.com/watch?v=${mediaMetadata.id}")
                                    }
                                    context.startActivity(Intent.createChooser(intent, null))
                                }
                        ) {
                            Image(
                                painter = painterResource(R.drawable.share),
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(iconButtonColor),
                                modifier = Modifier.align(Alignment.Center).size(24.dp)
                            )
                        }
                    }
                }

                AnimatedContent(targetState = showInlineLyrics, label = "FavoriteLyricsMenu") { showLyrics ->
                    if (showLyrics) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(favShape)
                                .background(textButtonColor)
                                .clickable {
                                    menuState.show {
                                        LyricsMenu(
                                            lyricsProvider = { currentLyrics },
                                            mediaMetadataProvider = { mediaMetadata },
                                            onDismiss = menuState::dismiss
                                        )
                                    }
                                }
                        ) {
                            Image(
                                painter = painterResource(R.drawable.more_horiz),
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(iconButtonColor),
                                modifier = Modifier.align(Alignment.Center).size(24.dp)
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(favShape)
                                .background(textButtonColor)
                                .clickable { playerConnection.toggleLike() }
                        ) {
                            Image(
                                painter = painterResource(if (currentSongLiked) R.drawable.favorite else R.drawable.favorite_border),
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(iconButtonColor),
                                modifier = Modifier.align(Alignment.Center).size(24.dp)
                            )
                        }
                    }
                }
            }
        }

        PlayerDesignStyle.V3, PlayerDesignStyle.APPLE_MUSIC -> {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedContent(targetState = showInlineLyrics, label = "ShareFullscreen") { showLyrics ->
                    if (showLyrics) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isFullScreen) textBackgroundColor.copy(alpha = 0.2f) else Color.Transparent)
                                .clickable(onClick = onToggleFullScreen),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(painter = painterResource(if (isFullScreen) R.drawable.fullscreen_exit else R.drawable.fullscreen), contentDescription = null, tint = textBackgroundColor.copy(alpha = 0.7f), modifier = Modifier.size(20.dp))
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    val intent = Intent().apply {
                                        action = Intent.ACTION_SEND
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, "https://music.youtube.com/watch?v=${mediaMetadata.id}")
                                    }
                                    context.startActivity(Intent.createChooser(intent, null))
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(painter = painterResource(R.drawable.share), contentDescription = null, tint = textBackgroundColor.copy(alpha = 0.7f), modifier = Modifier.size(20.dp))
                        }
                    }
                }
                
                AnimatedContent(targetState = showInlineLyrics, label = "FavoriteLyricsMenu") { showLyrics ->
                    if (showLyrics) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    menuState.show {
                                        LyricsMenu(lyricsProvider = { currentLyrics }, mediaMetadataProvider = { mediaMetadata }, onDismiss = menuState::dismiss)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(painter = painterResource(R.drawable.more_horiz), contentDescription = null, tint = textBackgroundColor.copy(alpha = 0.7f), modifier = Modifier.size(20.dp))
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { playerConnection.toggleLike() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(if (currentSongLiked) R.drawable.favorite else R.drawable.favorite_border),
                                contentDescription = null,
                                tint = if (currentSongLiked) MaterialTheme.colorScheme.error.copy(alpha = 0.9f) else textBackgroundColor.copy(alpha = 0.7f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        PlayerDesignStyle.V4 -> {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedContent(targetState = showInlineLyrics, label = "ShareFullscreen", transitionSpec = { fadeIn() togetherWith fadeOut() }) { showLyrics ->
                    if (showLyrics) {
                        Surface(
                            onClick = onToggleFullScreen,
                            shape = RoundedCornerShape(14.dp),
                            color = if (isFullScreen) textBackgroundColor.copy(alpha = 0.25f) else textBackgroundColor.copy(alpha = 0.12f),
                            modifier = Modifier.height(44.dp).width(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(painter = painterResource(if (isFullScreen) R.drawable.fullscreen_exit else R.drawable.fullscreen), contentDescription = null, tint = textBackgroundColor, modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    } else {
                        Surface(
                            onClick = {
                                val intent = Intent().apply {
                                    action = Intent.ACTION_SEND
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "https://music.youtube.com/watch?v=${mediaMetadata.id}")
                                }
                                context.startActivity(Intent.createChooser(intent, null))
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = textBackgroundColor.copy(alpha = 0.12f),
                            modifier = Modifier.height(44.dp).width(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(painter = painterResource(R.drawable.share), contentDescription = null, tint = textBackgroundColor, modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                }

                AnimatedContent(targetState = showInlineLyrics, label = "LikeLyricsMenu", transitionSpec = { fadeIn() togetherWith fadeOut() }) { showLyrics ->
                    if (showLyrics) {
                        Surface(
                            onClick = {
                                menuState.show {
                                    LyricsMenu(
                                        lyricsProvider = { currentLyrics },
                                        mediaMetadataProvider = { mediaMetadata },
                                        onDismiss = menuState::dismiss
                                    )
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = textBackgroundColor.copy(alpha = 0.12f),
                            modifier = Modifier.height(44.dp).width(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(painter = painterResource(R.drawable.more_horiz), contentDescription = null, tint = textBackgroundColor, modifier = Modifier.size(22.dp))
                            }
                        }
                    } else {
                        Surface(
                            onClick = { playerConnection.toggleLike() },
                            shape = RoundedCornerShape(14.dp),
                            color = if (currentSongLiked) MaterialTheme.colorScheme.error.copy(alpha = 0.25f) else textBackgroundColor.copy(alpha = 0.12f),
                            modifier = Modifier.height(44.dp).width(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(painter = painterResource(if (currentSongLiked) R.drawable.favorite else R.drawable.favorite_border), contentDescription = null, tint = if (currentSongLiked) MaterialTheme.colorScheme.error else textBackgroundColor, modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = !showInlineLyrics) {
                    Surface(
                        onClick = {
                            menuState.show {
                                PlayerMenu(
                                    mediaMetadata = mediaMetadata,
                                    navController = navController,
                                    playerBottomSheetState = state,
                                    onShowDetailsDialog = {
                                        mediaMetadata.id.let {
                                            bottomSheetPageState.show { ShowMediaInfo(it) }
                                        }
                                    },
                                    onDismiss = menuState::dismiss,
                                )
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = textBackgroundColor.copy(alpha = 0.12f),
                        modifier = Modifier.height(44.dp).width(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(painter = painterResource(R.drawable.more_horiz), contentDescription = null, tint = textBackgroundColor, modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
        }

        PlayerDesignStyle.V1 -> {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedContent(targetState = showInlineLyrics, label = "ShareFullscreen") { showLyrics ->
                    if (showLyrics) {
                        Surface(
                            onClick = onToggleFullScreen,
                            shape = RoundedCornerShape(50),
                            color = if (isFullScreen) textBackgroundColor.copy(alpha = 0.25f) else textBackgroundColor.copy(alpha = 0.1f),
                            border = BorderStroke(0.5.dp, textBackgroundColor.copy(alpha = 0.2f)),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(painterResource(if (isFullScreen) R.drawable.fullscreen_exit else R.drawable.fullscreen), null, tint = textBackgroundColor, modifier = Modifier.size(20.dp))
                            }
                        }
                    } else {
                        Surface(
                            onClick = { 
                                val intent = Intent().apply {
                                    action = Intent.ACTION_SEND
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "https://music.youtube.com/watch?v=${mediaMetadata.id}")
                                }
                                context.startActivity(Intent.createChooser(intent, null))
                            },
                            shape = RoundedCornerShape(50),
                            color = textBackgroundColor.copy(alpha = 0.1f),
                            border = BorderStroke(0.5.dp, textBackgroundColor.copy(alpha = 0.2f)),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(painterResource(R.drawable.share), null, tint = textBackgroundColor, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }

                AnimatedContent(targetState = showInlineLyrics, label = "MoreLyricsMenu") { showLyrics ->
                    if (showLyrics) {
                        Surface(
                            onClick = {
                                menuState.show {
                                    LyricsMenu(lyricsProvider = { currentLyrics }, mediaMetadataProvider = { mediaMetadata }, onDismiss = menuState::dismiss)
                                }
                            },
                            shape = RoundedCornerShape(50),
                            color = textBackgroundColor.copy(alpha = 0.1f),
                            border = BorderStroke(0.5.dp, textBackgroundColor.copy(alpha = 0.2f)),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(painterResource(R.drawable.more_horiz), null, tint = textBackgroundColor, modifier = Modifier.size(22.dp))
                            }
                        }
                    } else {
                        Surface(
                            onClick = { 
                                menuState.show { 
                                    PlayerMenu(
                                        mediaMetadata = mediaMetadata, 
                                        navController = navController, 
                                        playerBottomSheetState = state, 
                                        onShowDetailsDialog = { bottomSheetPageState.show { ShowMediaInfo(mediaMetadata.id) } }, 
                                        onDismiss = menuState::dismiss
                                    ) 
                                } 
                            },
                            shape = RoundedCornerShape(50),
                            color = textBackgroundColor.copy(alpha = 0.1f),
                            border = BorderStroke(0.5.dp, textBackgroundColor.copy(alpha = 0.2f)),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(painterResource(R.drawable.more_horiz), null, tint = textBackgroundColor, modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                }
            }
        }

        PlayerDesignStyle.V6, PlayerDesignStyle.V7 -> {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedContent(targetState = showInlineLyrics, label = "ShareFullscreen") { showLyrics ->
                    if (showLyrics) {
                        Surface(
                            onClick = onToggleFullScreen,
                            shape = RoundedCornerShape(topStart = 50.dp, bottomStart = 50.dp, topEnd = 6.dp, bottomEnd = 6.dp),
                            color = if (isFullScreen) textBackgroundColor.copy(alpha = 0.25f) else textBackgroundColor.copy(alpha = 0.12f),
                            modifier = Modifier.height(42.dp).width(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(painter = painterResource(if (isFullScreen) R.drawable.fullscreen_exit else R.drawable.fullscreen), contentDescription = null, tint = textBackgroundColor, modifier = Modifier.size(20.dp))
                            }
                        }
                    } else {
                        Surface(
                            onClick = {
                                val intent = Intent().apply {
                                    action = Intent.ACTION_SEND
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "https://music.youtube.com/watch?v=${mediaMetadata.id}")
                                }
                                context.startActivity(Intent.createChooser(intent, null))
                            },
                            shape = RoundedCornerShape(topStart = 50.dp, bottomStart = 50.dp, topEnd = 6.dp, bottomEnd = 6.dp),
                            color = textBackgroundColor.copy(alpha = 0.12f),
                            modifier = Modifier.height(42.dp).width(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(painter = painterResource(R.drawable.share), contentDescription = null, tint = textBackgroundColor, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }

                AnimatedContent(targetState = showInlineLyrics, label = "LikeLyricsMenu") { showLyrics ->
                    if (showLyrics) {
                        Surface(
                            onClick = {
                                menuState.show {
                                    LyricsMenu(lyricsProvider = { currentLyrics }, mediaMetadataProvider = { mediaMetadata }, onDismiss = menuState::dismiss)
                                }
                            },
                            shape = RoundedCornerShape(50),
                            color = textBackgroundColor.copy(alpha = 0.12f),
                            modifier = Modifier.height(42.dp).width(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(painter = painterResource(R.drawable.more_horiz), contentDescription = null, tint = textBackgroundColor, modifier = Modifier.size(20.dp))
                            }
                        }
                    } else {
                        Surface(
                            onClick = { playerConnection.toggleLike() },
                            shape = RoundedCornerShape(50),
                            color = if (currentSongLiked) MaterialTheme.colorScheme.error.copy(alpha = 0.18f) else textBackgroundColor.copy(alpha = 0.12f),
                            modifier = Modifier.height(42.dp).width(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(painter = painterResource(if (currentSongLiked) R.drawable.favorite else R.drawable.favorite_border), contentDescription = null, tint = if (currentSongLiked) MaterialTheme.colorScheme.error else textBackgroundColor, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = !showInlineLyrics) {
                    Surface(
                        onClick = {
                            menuState.show {
                                PlayerMenu(
                                    mediaMetadata = mediaMetadata,
                                    navController = navController,
                                    playerBottomSheetState = state,
                                    onShowDetailsDialog = {
                                        mediaMetadata.id.let {
                                            bottomSheetPageState.show { ShowMediaInfo(it) }
                                        }
                                    },
                                    onDismiss = menuState::dismiss,
                                )
                            }
                        },
                        shape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 50.dp, bottomEnd = 50.dp),
                        color = textBackgroundColor.copy(alpha = 0.12f),
                        modifier = Modifier.height(42.dp).width(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(painter = painterResource(R.drawable.more_horiz), contentDescription = null, tint = textBackgroundColor, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerSlider(
    sliderStyle: SliderStyle,
    sliderPosition: Long?,
    position: Long,
    duration: Long,
    isPlaying: Boolean,
    textButtonColor: Color,
    onValueChange: (Long) -> Unit,
    onValueChangeFinished: () -> Unit
) {
    val safeDuration = if (duration <= 0L) 0f else duration.toFloat()
    val safeValue = (sliderPosition ?: position).toFloat().coerceIn(0f, maxOf(0f, safeDuration))
    
    StyledPlaybackSlider(
        sliderStyle = sliderStyle,
        value = safeValue,
        valueRange = 0f..maxOf(1f, safeDuration),
        onValueChange = { onValueChange(it.toLong()) },
        onValueChangeFinished = onValueChangeFinished,
        activeColor = textButtonColor,
        isPlaying = isPlaying,
        modifier = Modifier.padding(horizontal = PlayerHorizontalPadding)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StyledPlaybackSlider(
    sliderStyle: SliderStyle,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    activeColor: Color,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    when (sliderStyle) {
        SliderStyle.Standard -> {
            Slider(
                state = com.j.m3play.ui.component.rememberPlayerSliderState(value, valueRange),
                onValueChange = onValueChange,
                onValueChangeFinished = onValueChangeFinished,
                colors = PlayerSliderColors.standardSliderColors(activeColor),
                modifier = modifier
            )
        }

        SliderStyle.Wavy -> {
            M3PlayWavySlider(
                value = value,
                valueRange = valueRange,
                onValueChange = onValueChange,
                onValueChangeFinished = onValueChangeFinished,
                colors = PlayerSliderColors.wavySliderColors(activeColor),
                modifier = modifier,
                amplitude = if (isPlaying) 2.dp else 0.dp,
                strokeWidth = 6.dp,
                animated = isPlaying
            )
        }

        SliderStyle.Thick -> {
            Slider(
                state = com.j.m3play.ui.component.rememberPlayerSliderState(value, valueRange),
                onValueChange = onValueChange,
                onValueChangeFinished = onValueChangeFinished,
                colors = PlayerSliderColors.thickSliderColors(activeColor),
                thumb = { Spacer(modifier = Modifier.size(0.dp)) },
                track = { sliderState ->
                    PlayerSliderTrack(
                        sliderState = sliderState,
                        colors = PlayerSliderColors.thickSliderColors(activeColor),
                        trackHeight = 12.dp
                    )
                },
                modifier = modifier
            )
        }

        SliderStyle.Circular -> {
            M3PlayCircularSlider(
                value = value,
                valueRange = valueRange,
                onValueChange = onValueChange,
                onValueChangeFinished = onValueChangeFinished,
                colors = PlayerSliderColors.circularSliderColors(activeColor),
                modifier = modifier,
                animated = isPlaying,
            )
        }

        SliderStyle.Simple -> {
            Slider(
                state = com.j.m3play.ui.component.rememberPlayerSliderState(value, valueRange),
                onValueChange = onValueChange,
                onValueChangeFinished = onValueChangeFinished,
                colors = PlayerSliderColors.simpleSliderColors(activeColor),
                thumb = { Spacer(modifier = Modifier.size(0.dp)) },
                track = { sliderState ->
                    PlayerSliderTrack(
                        sliderState = sliderState,
                        colors = PlayerSliderColors.simpleSliderColors(activeColor),
                        trackHeight = 3.dp
                    )
                },
                modifier = modifier
            )
        }
    }
}

@Composable
fun PlayerTimeLabel(
    sliderPosition: Long?,
    position: Long,
    duration: Long,
    textBackgroundColor: Color,
    currentFormat: FormatEntity? = null,
    playerDesignStyle: PlayerDesignStyle
) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = PlayerHorizontalPadding + 4.dp),
    ) {
        Text(text = makeTimeString(sliderPosition ?: position), style = MaterialTheme.typography.labelMedium, color = textBackgroundColor, maxLines = 1)

        if (playerDesignStyle == PlayerDesignStyle.V1 && currentFormat != null) {
            val codec = currentFormat.mimeType.substringAfter("/").uppercase()
            val label = when {
                codec.contains("FLAC") || codec.contains("ALAC") -> "LOSSLESS"
                codec.contains("OPUS") -> "OPUS"
                codec.contains("AAC") || codec.contains("MP4A") -> "AAC"
                codec.contains("VORBIS") -> "VORBIS"
                else -> codec
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.White.copy(alpha = 0.12f),
                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.3f))
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Icon(painterResource(R.drawable.graphic_eq), null, modifier = Modifier.size(12.dp), tint = Color.White)
                    Spacer(Modifier.width(4.dp))
                    Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }

        Text(text = if (duration != C.TIME_UNSET) makeTimeString(duration) else "", style = MaterialTheme.typography.labelMedium, color = textBackgroundColor, maxLines = 1)
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PlayerPlaybackControls(
    playerDesignStyle: PlayerDesignStyle,
    playbackState: Int,
    isPlaying: Boolean,
    isLoading: Boolean,
    repeatMode: Int,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    textButtonColor: Color,
    iconButtonColor: Color,
    textBackgroundColor: Color,
    icBackgroundColor: Color,
    playPauseRoundness: androidx.compose.ui.unit.Dp,
    playerConnection: PlayerConnection,
    currentSongLiked: Boolean
) {
    val shuffleModeEnabled by playerConnection.shuffleModeEnabled.collectAsState()

    when (playerDesignStyle) {
        PlayerDesignStyle.MODERN -> {
            val useRoundedRect by rememberPreference(RoundedRectPlayButtonKey, false)
            val monochromeControls by rememberPreference(MonochromePlayerControlsKey, true)
            val isDarkBackdrop = textBackgroundColor == Color.White
            val haptics = LocalHapticFeedback.current

            val sideContainer = if (monochromeControls) {
                if (isDarkBackdrop) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.14f)
            } else {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f)
            }
            val sideContent = if (monochromeControls) {
                if (isDarkBackdrop) Color.White else Color.Black
            } else {
                MaterialTheme.colorScheme.onSecondaryContainer
            }
            val centerContainer = if (monochromeControls) {
                if (isDarkBackdrop) Color.White else Color.Black
            } else {
                MaterialTheme.colorScheme.primary
            }
            val centerContent = if (monochromeControls) {
                if (isDarkBackdrop) Color.Black else Color.White
            } else {
                MaterialTheme.colorScheme.onPrimary
            }

            val prevInteraction = remember { MutableInteractionSource() }
            val playInteraction = remember { MutableInteractionSource() }
            val nextInteraction = remember { MutableInteractionSource() }

            val isPrevPressed by prevInteraction.collectIsPressedAsState()
            val isPlayPressed by playInteraction.collectIsPressedAsState()
            val isNextPressed by nextInteraction.collectIsPressedAsState()

            val restingPlayWeight = 1.9f
            val restingSideWeight = 0.6f

            val playPauseWeight = animateFloatAsState(
                targetValue = when {
                    isPlayPressed -> 2.2f
                    isPrevPressed || isNextPressed -> 1.3f
                    else -> restingPlayWeight
                },
                animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
                label = "modernPlayPauseWeight",
            )
            val backButtonWeight = animateFloatAsState(
                targetValue = when {
                    isPrevPressed -> 0.9f
                    isPlayPressed -> 0.4f
                    isNextPressed -> 0.5f
                    else -> restingSideWeight
                },
                animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
                label = "modernBackWeight",
            )
            val nextButtonWeight = animateFloatAsState(
                targetValue = when {
                    isNextPressed -> 0.9f
                    isPlayPressed -> 0.4f
                    isPrevPressed -> 0.5f
                    else -> restingSideWeight
                },
                animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
                label = "modernNextWeight",
            )

            val buttonHeight = 76.dp
            val sideShape = RoundedCornerShape(buttonHeight / 2)
            val playCorner by animateDpAsState(
                targetValue = when {
                    isPlayPressed -> 10.dp
                    useRoundedRect -> 16.dp
                    isPlaying -> 20.dp
                    else -> buttonHeight / 2
                },
                animationSpec = spring(dampingRatio = 0.65f, stiffness = 550f),
                label = "modernPlayCorner",
            )
            val playShape = RoundedCornerShape(playCorner)
            val gap = 8.dp
            val density = LocalDensity.current

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PlayerHorizontalPadding),
            ) {
                val gapPx = with(density) { gap.roundToPx() }
                val availablePx = (constraints.maxWidth - gapPx * 2).coerceAtLeast(0)
                val restingSidePx = (availablePx * restingSideWeight / (restingPlayWeight + 2f * restingSideWeight)).roundToInt()
                val restingPlayWidthPx = (availablePx - 2 * restingSidePx).coerceAtLeast(1)

                Layout(
                    content = {
                        Surface(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                playerConnection.seekToPrevious()
                            },
                            enabled = canSkipPrevious,
                            shape = sideShape,
                            color = sideContainer,
                            contentColor = sideContent,
                            interactionSource = prevInteraction,
                            modifier = Modifier
                                .height(buttonHeight)
                                .alpha(if (canSkipPrevious) 1f else 0.45f),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(
                                    painter = painterResource(R.drawable.skip_previous),
                                    contentDescription = null,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }

                        Surface(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (playbackState == STATE_ENDED) {
                                    playerConnection.player.seekTo(0, 0)
                                    playerConnection.player.playWhenReady = true
                                } else {
                                    playerConnection.player.togglePlayPause()
                                }
                            },
                            shape = playShape,
                            color = centerContainer,
                            contentColor = centerContent,
                            interactionSource = playInteraction,
                            modifier = Modifier.height(buttonHeight),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .layout { measurable, bounds ->
                                        val child = measurable.measure(
                                            Constraints(maxWidth = restingPlayWidthPx, maxHeight = bounds.maxHeight)
                                        )
                                        val width = minOf(child.width, bounds.maxWidth)
                                        layout(width, child.height) {
                                            val scale = if (child.width > width && child.width > 0) width.toFloat() / child.width else 1f
                                            child.placeRelativeWithLayer((width - child.width) / 2, 0) {
                                                scaleX = scale
                                                scaleY = scale
                                            }
                                        }
                                    },
                            ) {
                                AnimatedContent(
                                    targetState = if (playbackState == STATE_ENDED) 2 else if (isPlaying) 1 else 0,
                                    transitionSpec = {
                                        fadeIn(tween(150)) togetherWith fadeOut(tween(120))
                                    },
                                    label = "modernPlayPauseLabel",
                                ) { playState ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            painter = painterResource(
                                                when (playState) {
                                                    2 -> R.drawable.replay
                                                    1 -> R.drawable.pause
                                                    else -> R.drawable.play
                                                }
                                            ),
                                            contentDescription = null,
                                            modifier = Modifier.size(28.dp),
                                        )
                                        Text(
                                            text = when (playState) {
                                                2 -> "Replay"
                                                1 -> "Pause"
                                                else -> "Play"
                                            },
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }

                        Surface(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                playerConnection.seekToNext()
                            },
                            enabled = canSkipNext,
                            shape = sideShape,
                            color = sideContainer,
                            contentColor = sideContent,
                            interactionSource = nextInteraction,
                            modifier = Modifier
                                .height(buttonHeight)
                                .alpha(if (canSkipNext) 1f else 0.45f),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(
                                    painter = painterResource(R.drawable.skip_next),
                                    contentDescription = null,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
                    },
                ) { measurables, bounds ->
                    val backWeight = backButtonWeight.value
                    val playWeight = playPauseWeight.value
                    val nextWeight = nextButtonWeight.value
                    val total = backWeight + playWeight + nextWeight
                    val spacing = minOf(gapPx, bounds.maxWidth / 2)
                    val space = (bounds.maxWidth - 2 * spacing).coerceAtLeast(0)
                    val back = (space * backWeight / total).roundToInt()
                    val next = (space * nextWeight / total).roundToInt()
                    val widths = intArrayOf(back, (space - back - next).coerceAtLeast(0), next)
                    val placeables = measurables.mapIndexed { index, measurable ->
                        measurable.measure(
                            Constraints(
                                minWidth = widths[index],
                                maxWidth = widths[index],
                                maxHeight = bounds.maxHeight,
                            )
                        )
                    }
                    val height = placeables.maxOf { it.height }
                    layout(space + spacing * 2, height) {
                        var x = 0
                        placeables.forEach { placeable ->
                            placeable.placeRelative(x, (height - placeable.height) / 2)
                            x += placeable.width + spacing
                        }
                    }
                }
            }
        }

        PlayerDesignStyle.VINTAGE -> {
            val monochromeControls by rememberPreference(MonochromePlayerControlsKey, true)
            val isDarkBackdrop = textBackgroundColor == Color.White
            val haptics = LocalHapticFeedback.current
            val iconColor = if (monochromeControls) {
                if (isDarkBackdrop) Color.White else Color.Black
            } else {
                MaterialTheme.colorScheme.primary
            }

            val playInteraction = remember { MutableInteractionSource() }
            val isPressed by playInteraction.collectIsPressedAsState()
            val playScale = remember { Animatable(1f) }

            LaunchedEffect(isPressed) {
                if (!isPressed) {
                    if (playScale.value != 1f) {
                        playScale.animateTo(
                            targetValue = 1.2f,
                            animationSpec = tween(durationMillis = 100, easing = FastOutSlowInEasing),
                        )
                        playScale.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessLow,
                            ),
                        )
                    }
                } else {
                    playScale.animateTo(0.95f)
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
            ) {
                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        playerConnection.seekToPrevious()
                    },
                    enabled = canSkipPrevious,
                    colors = IconButtonDefaults.iconButtonColors(
                        contentColor = iconColor,
                        disabledContentColor = iconColor.copy(alpha = 0.38f),
                    ),
                    modifier = Modifier.size(72.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.skip_previous),
                        contentDescription = null,
                        modifier = Modifier.size(54.dp),
                    )
                }

                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (playbackState == STATE_ENDED) {
                            playerConnection.player.seekTo(0, 0)
                            playerConnection.player.playWhenReady = true
                        } else {
                            playerConnection.player.togglePlayPause()
                        }
                    },
                    interactionSource = playInteraction,
                    colors = IconButtonDefaults.iconButtonColors(contentColor = iconColor),
                    modifier = Modifier
                        .size(76.dp)
                        .scale(playScale.value),
                ) {
                    Icon(
                        painter = painterResource(
                            when {
                                playbackState == STATE_ENDED -> R.drawable.replay
                                isPlaying -> R.drawable.pause
                                else -> R.drawable.play
                            }
                        ),
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(62.dp),
                    )
                }

                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        playerConnection.seekToNext()
                    },
                    enabled = canSkipNext,
                    colors = IconButtonDefaults.iconButtonColors(
                        contentColor = iconColor,
                        disabledContentColor = iconColor.copy(alpha = 0.38f),
                    ),
                    modifier = Modifier.size(72.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.skip_next),
                        contentDescription = null,
                        modifier = Modifier.size(54.dp),
                    )
                }
            }
        }

        PlayerDesignStyle.CLASSIC -> {
            val monochromeControls by rememberPreference(MonochromePlayerControlsKey, true)
            val isDarkBackdrop = textBackgroundColor == Color.White
            val haptics = LocalHapticFeedback.current

            val contentColor = if (monochromeControls) {
                if (isDarkBackdrop) Color.White else Color.Black
            } else {
                MaterialTheme.colorScheme.primary
            }
            val buttonColor = if (monochromeControls) {
                if (isDarkBackdrop) Color.White else Color.Black
            } else {
                MaterialTheme.colorScheme.primary
            }
            val onButtonColor = if (monochromeControls) {
                if (isDarkBackdrop) Color.Black else Color.White
            } else {
                MaterialTheme.colorScheme.onPrimary
            }

            val buttonSize = 72.dp
            val classicRoundness by animateDpAsState(
                targetValue = if (isPlaying) buttonSize / 3 else buttonSize / 2,
                animationSpec = tween(durationMillis = 90, easing = LinearEasing),
                label = "classicPlayPauseRoundness",
            )
            val iconColors = IconButtonDefaults.iconButtonColors(
                contentColor = contentColor,
                disabledContentColor = contentColor.copy(alpha = 0.38f),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PlayerHorizontalPadding),
            ) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            playerConnection.player.toggleRepeatMode()
                        },
                        colors = iconColors,
                        modifier = Modifier
                            .size(48.dp)
                            .alpha(if (repeatMode == Player.REPEAT_MODE_OFF) 0.5f else 1f),
                    ) {
                        Icon(
                            painter = painterResource(
                                if (repeatMode == Player.REPEAT_MODE_ONE) R.drawable.repeat_one else R.drawable.repeat
                            ),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            playerConnection.seekToPrevious()
                        },
                        enabled = canSkipPrevious,
                        colors = iconColors,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.skip_previous),
                            contentDescription = null,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(buttonSize)
                        .clip(RoundedCornerShape(classicRoundness))
                        .background(buttonColor)
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (playbackState == STATE_ENDED) {
                                playerConnection.player.seekTo(0, 0)
                                playerConnection.player.playWhenReady = true
                            } else {
                                playerConnection.player.togglePlayPause()
                            }
                        },
                ) {
                    Icon(
                        painter = painterResource(
                            when {
                                playbackState == STATE_ENDED -> R.drawable.replay
                                isPlaying -> R.drawable.pause
                                else -> R.drawable.play
                            }
                        ),
                        contentDescription = null,
                        tint = onButtonColor,
                        modifier = Modifier.size(36.dp),
                    )
                }

                Spacer(Modifier.width(8.dp))

                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            playerConnection.seekToNext()
                        },
                        enabled = canSkipNext,
                        colors = iconColors,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.skip_next),
                            contentDescription = null,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    val favTint = if (monochromeControls && isDarkBackdrop) {
                        Color.White
                    } else if (currentSongLiked) {
                        MaterialTheme.colorScheme.error
                    } else {
                        contentColor
                    }
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            playerConnection.toggleLike()
                        },
                        colors = IconButtonDefaults.iconButtonColors(contentColor = favTint),
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            painter = painterResource(
                                if (currentSongLiked) R.drawable.favorite else R.drawable.favorite_border
                            ),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }

        PlayerDesignStyle.V2 -> {
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth()
            ) {
                val maxW = maxWidth
                val playButtonHeight = maxW / 6f
                val playButtonWidth = playButtonHeight * 1.6f
                val sideButtonHeight = playButtonHeight * 0.8f
                val sideButtonWidth = sideButtonHeight * 1.3f

                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {

                    FilledTonalIconButton(
                        onClick = playerConnection::seekToPrevious,
                        enabled = canSkipPrevious,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = textButtonColor,
                            contentColor = iconButtonColor
                        ),
                        modifier = Modifier
                            .size(width = sideButtonWidth, height = sideButtonHeight)
                            .clip(RoundedCornerShape(32.dp))
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.skip_previous),
                            contentDescription = null,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    FilledIconButton(
                        onClick = {
                            if (playbackState == STATE_ENDED) {
                                playerConnection.player.seekTo(0, 0)
                                playerConnection.player.playWhenReady = true
                            } else {
                                playerConnection.togglePlayPause()
                            }
                        },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = textButtonColor,
                            contentColor = iconButtonColor
                        ),
                        modifier = Modifier
                            .size(width = playButtonWidth, height = playButtonHeight)
                            .clip(RoundedCornerShape(32.dp))
                    ) {
                        if (isLoading) {
                            LoadingIndicator(
                                modifier = Modifier.size(44.dp),
                                color = iconButtonColor
                            )
                        } else {
                            Icon(
                                painter = painterResource(
                                    when {
                                        playbackState == STATE_ENDED -> R.drawable.replay
                                        isPlaying -> R.drawable.pause
                                        else -> R.drawable.play
                                    }
                                ),
                                contentDescription = null,
                                modifier = Modifier.size(42.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    FilledTonalIconButton(
                        onClick = playerConnection::seekToNext,
                        enabled = canSkipNext,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = textButtonColor,
                            contentColor = iconButtonColor
                        ),
                        modifier = Modifier
                            .size(width = sideButtonWidth, height = sideButtonHeight)
                            .clip(RoundedCornerShape(32.dp))
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.skip_next),
                            contentDescription = null,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }
        }

        PlayerDesignStyle.V3 -> {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PlayerHorizontalPadding)
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                playerConnection.player.shuffleModeEnabled = !shuffleModeEnabled
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.shuffle),
                            contentDescription = null,
                            tint = textBackgroundColor.copy(
                                alpha = if (shuffleModeEnabled) 1f else 0.4f
                            ),
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(textBackgroundColor.copy(alpha = 0.08f))
                            .clickable(enabled = canSkipPrevious) {
                                playerConnection.seekToPrevious()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.skip_previous),
                            contentDescription = null,
                            tint = textBackgroundColor.copy(alpha = if (canSkipPrevious) 0.9f else 0.4f),
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(70.dp)
                            .clip(RoundedCornerShape(50))
                            .background(textBackgroundColor)
                            .clickable {
                                if (playbackState == STATE_ENDED) {
                                    playerConnection.player.seekTo(0, 0)
                                    playerConnection.player.playWhenReady = true
                                } else {
                                    playerConnection.togglePlayPause()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isLoading) {
                            LoadingIndicator(
                                modifier = Modifier.size(36.dp),
                                color = icBackgroundColor
                            )
                        } else {
                            Icon(
                                painter = painterResource(
                                    when {
                                        playbackState == STATE_ENDED -> R.drawable.replay
                                        isPlaying -> R.drawable.pause
                                        else -> R.drawable.play
                                    }
                                ),
                                contentDescription = null,
                                tint = icBackgroundColor,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(textBackgroundColor.copy(alpha = 0.08f))
                            .clickable(enabled = canSkipNext) {
                                playerConnection.seekToNext()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.skip_next),
                            contentDescription = null,
                            tint = textBackgroundColor.copy(alpha = if (canSkipNext) 0.9f else 0.4f),
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { playerConnection.player.toggleRepeatMode() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(
                                when (repeatMode) {
                                    Player.REPEAT_MODE_OFF, Player.REPEAT_MODE_ALL -> R.drawable.repeat
                                    Player.REPEAT_MODE_ONE -> R.drawable.repeat_one
                                    else -> R.drawable.repeat
                                }
                            ),
                            contentDescription = null,
                            tint = textBackgroundColor.copy(
                                alpha = if (repeatMode == Player.REPEAT_MODE_OFF) 0.4f else 1f
                            ),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        PlayerDesignStyle.V4 -> {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PlayerHorizontalPadding)
            ) {
                val baseLarge = 56.dp
                val baseSmall = 46.dp
                val baseGap = 12.dp
                val baseLargeIcon = 28.dp
                val baseSmallIcon = 22.dp
                val baseLargeRadius = 18.dp
                val baseSmallRadius = 16.dp
                val centerSize = 88.dp
                val centerPadding = 40.dp
                val sideTotal = (maxWidth - centerSize - centerPadding) / 2f
                val scale =
                    ((sideTotal - baseGap) / (baseLarge + baseSmall)).coerceAtMost(1f).coerceAtLeast(0.6f)
                val large = baseLarge * scale
                val small = baseSmall * scale
                val gap = baseGap * scale
                val largeIcon = baseLargeIcon * scale
                val smallIcon = baseSmallIcon * scale
                val largeRadius = baseLargeRadius * scale
                val smallRadius = baseSmallRadius * scale

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = {
                                playerConnection.player.shuffleModeEnabled = !shuffleModeEnabled
                            },
                            shape = RoundedCornerShape(smallRadius),
                            color = textBackgroundColor.copy(
                                alpha = if (shuffleModeEnabled) 0.2f else 0.08f
                            ),
                            modifier = Modifier.size(small)
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.shuffle),
                                    contentDescription = null,
                                    tint = textBackgroundColor.copy(
                                        alpha = if (shuffleModeEnabled) 1f else 0.6f
                                    ),
                                    modifier = Modifier.size(smallIcon)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(gap))

                        Surface(
                            onClick = { playerConnection.seekToPrevious() },
                            enabled = canSkipPrevious,
                            shape = RoundedCornerShape(largeRadius),
                            color = textBackgroundColor.copy(alpha = 0.15f),
                            modifier = Modifier.size(large)
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.skip_previous),
                                    contentDescription = null,
                                    tint = textBackgroundColor.copy(
                                        alpha = if (canSkipPrevious) 1f else 0.4f
                                    ),
                                    modifier = Modifier.size(largeIcon)
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = {
                            if (playbackState == STATE_ENDED) {
                                playerConnection.player.seekTo(0, 0)
                                playerConnection.player.playWhenReady = true
                            } else {
                                playerConnection.togglePlayPause()
                            }
                        },
                        shape = RoundedCornerShape(28.dp),
                        color = textButtonColor,
                        modifier = Modifier
                            .padding(horizontal = 20.dp)
                            .size(88.dp)
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isLoading) {
                                LoadingIndicator(
                                    modifier = Modifier.size(44.dp),
                                    color = icBackgroundColor
                                )
                            } else {
                                Icon(
                                    painter = painterResource(
                                        when {
                                            playbackState == STATE_ENDED -> R.drawable.replay
                                            isPlaying -> R.drawable.pause
                                            else -> R.drawable.play
                                        }
                                    ),
                                    contentDescription = null,
                                    tint = icBackgroundColor,
                                    modifier = Modifier.size(44.dp)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.Start,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = { playerConnection.seekToNext() },
                            enabled = canSkipNext,
                            shape = RoundedCornerShape(largeRadius),
                            color = textBackgroundColor.copy(alpha = 0.15f),
                            modifier = Modifier.size(large)
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.skip_next),
                                    contentDescription = null,
                                    tint = textBackgroundColor.copy(
                                        alpha = if (canSkipNext) 1f else 0.4f
                                    ),
                                    modifier = Modifier.size(largeIcon)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(gap))

                        Surface(
                            onClick = { playerConnection.player.toggleRepeatMode() },
                            shape = RoundedCornerShape(smallRadius),
                            color = textBackgroundColor.copy(
                                alpha = if (repeatMode != Player.REPEAT_MODE_OFF) 0.2f else 0.08f
                            ),
                            modifier = Modifier.size(small)
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(
                                        when (repeatMode) {
                                            Player.REPEAT_MODE_ONE -> R.drawable.repeat_one
                                            else -> R.drawable.repeat
                                        }
                                    ),
                                    contentDescription = null,
                                    tint = textBackgroundColor.copy(
                                        alpha = if (repeatMode == Player.REPEAT_MODE_OFF) 0.6f else 1f
                                    ),
                                    modifier = Modifier.size(smallIcon)
                                )
                            }
                        }
                    }
                }
            }
        }

        PlayerDesignStyle.V1, PlayerDesignStyle.APPLE_MUSIC -> {
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = PlayerHorizontalPadding)
            ) {
                // Shuffle
                Surface(
                    onClick = { playerConnection.player.shuffleModeEnabled = !shuffleModeEnabled },
                    shape = RoundedCornerShape(50),
                    color = Color.Transparent,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(painterResource(R.drawable.shuffle), null, tint = textBackgroundColor.copy(alpha = if (shuffleModeEnabled) 1f else 0.5f), modifier = Modifier.size(24.dp))
                    }
                }

                // Previous
                Surface(
                    onClick = playerConnection::seekToPrevious,
                    enabled = canSkipPrevious,
                    shape = RoundedCornerShape(50),
                    color = textBackgroundColor.copy(alpha = 0.1f),
                    border = BorderStroke(0.5.dp, textBackgroundColor.copy(alpha = 0.2f)),
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(painterResource(R.drawable.skip_previous), null, tint = textBackgroundColor.copy(alpha = if (canSkipPrevious) 1f else 0.4f), modifier = Modifier.size(32.dp))
                    }
                }

                // Play / Pause
                Surface(
                    onClick = { if (playbackState == STATE_ENDED) { playerConnection.player.seekTo(0, 0); playerConnection.player.playWhenReady = true } else { playerConnection.togglePlayPause() } },
                    shape = RoundedCornerShape(50),
                    color = textBackgroundColor.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, textBackgroundColor.copy(alpha = 0.4f)),
                    modifier = Modifier.size(76.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        if (isLoading) {
                            LoadingIndicator(modifier = Modifier.size(40.dp), color = textBackgroundColor)
                        } else {
                            Icon(painterResource(if (playbackState == STATE_ENDED) R.drawable.replay else if (isPlaying) R.drawable.pause else R.drawable.play), null, tint = textBackgroundColor, modifier = Modifier.size(40.dp))
                        }
                    }
                }

                // Next
                Surface(
                    onClick = { playerConnection.seekToNext() },
                    enabled = canSkipNext,
                    shape = RoundedCornerShape(50),
                    color = textBackgroundColor.copy(alpha = 0.1f),
                    border = BorderStroke(0.5.dp, textBackgroundColor.copy(alpha = 0.2f)),
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(painterResource(R.drawable.skip_next), null, tint = textBackgroundColor.copy(alpha = if (canSkipNext) 1f else 0.4f), modifier = Modifier.size(32.dp))
                    }
                }

                // Repeat
                Surface(
                    onClick = { playerConnection.player.toggleRepeatMode() },
                    shape = RoundedCornerShape(50),
                    color = Color.Transparent,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(painterResource(when (repeatMode) { Player.REPEAT_MODE_ONE -> R.drawable.repeat_one else -> R.drawable.repeat }), null, tint = textBackgroundColor.copy(alpha = if (repeatMode == Player.REPEAT_MODE_OFF) 0.5f else 1f), modifier = Modifier.size(24.dp))
                    }
                }
            }
        }

        PlayerDesignStyle.V7 -> {
            // Material Extended V9 renders its transport and the single bottom toggle row
            // inside V9PlayerContent. Do not render legacy V7 controls here.
        }

        PlayerDesignStyle.V6 -> {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PlayerHorizontalPadding)
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = textBackgroundColor.copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = { playerConnection.seekToPrevious() },
                            enabled = canSkipPrevious,
                            shape = RoundedCornerShape(
                                topStart = 22.dp, bottomStart = 22.dp,
                                topEnd = 8.dp, bottomEnd = 8.dp
                            ),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.skip_previous),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(
                                        alpha = if (canSkipPrevious) 1f else 0.4f
                                    ),
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        Surface(
                            onClick = {
                                if (playbackState == STATE_ENDED) {
                                    playerConnection.player.seekTo(0, 0)
                                    playerConnection.player.playWhenReady = true
                                } else {
                                    playerConnection.togglePlayPause()
                                }
                            },
                            shape = RoundedCornerShape(28.dp),
                            color = textButtonColor,
                            modifier = Modifier
                                .size(width = 88.dp, height = 80.dp)
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isLoading) {
                                    LoadingIndicator(
                                        modifier = Modifier.size(44.dp),
                                        color = iconButtonColor
                                    )
                                } else {
                                    Icon(
                                        painter = painterResource(
                                            when {
                                                playbackState == STATE_ENDED -> R.drawable.replay
                                                isPlaying -> R.drawable.pause
                                                else -> R.drawable.play
                                            }
                                        ),
                                        contentDescription = null,
                                        tint = iconButtonColor,
                                        modifier = Modifier.size(44.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        Surface(
                            onClick = { playerConnection.seekToNext() },
                            enabled = canSkipNext,
                            shape = RoundedCornerShape(
                                topStart = 8.dp, bottomStart = 8.dp,
                                topEnd = 22.dp, bottomEnd = 22.dp
                            ),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.skip_next),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(
                                        alpha = if (canSkipNext) 1f else 0.4f
                                    ),
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        onClick = {
                            playerConnection.player.shuffleModeEnabled = !shuffleModeEnabled
                        },
                        shape = RoundedCornerShape(50),
                        color = if (shuffleModeEnabled)
                            MaterialTheme.colorScheme.tertiaryContainer
                        else textBackgroundColor.copy(alpha = 0.08f),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.shuffle),
                                contentDescription = null,
                                tint = if (shuffleModeEnabled)
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                else textBackgroundColor.copy(alpha = 0.5f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    Surface(
                        onClick = { playerConnection.player.toggleRepeatMode() },
                        shape = RoundedCornerShape(50),
                        color = if (repeatMode != Player.REPEAT_MODE_OFF)
                            MaterialTheme.colorScheme.tertiaryContainer
                        else textBackgroundColor.copy(alpha = 0.08f),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(
                                    when (repeatMode) {
                                        Player.REPEAT_MODE_ONE -> R.drawable.repeat_one
                                        else -> R.drawable.repeat
                                    }
                                ),
                                contentDescription = null,
                                tint = if (repeatMode != Player.REPEAT_MODE_OFF)
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                else textBackgroundColor.copy(alpha = 0.5f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val ExplicitBadgeInlineId = "explicitBadge"

@Composable
internal fun PlayerTitleText(
    title: String,
    explicit: Boolean,
    color: Color,
    style: TextStyle,
    fontWeight: FontWeight,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = TextUnit.Unspecified,
    textAlign: TextAlign? = null,
) {
    val annotatedTitle =
        remember(title, explicit) {
            buildAnnotatedString {
                append(title)
                if (explicit) {
                    append(" ")
                    appendInlineContent(ExplicitBadgeInlineId, "\uFFFC")
                }
            }
        }
    val badgePainter = painterResource(R.drawable.explicit)
    val inlineContent =
        remember(badgePainter, color, explicit) {
            if (explicit) {
                mapOf(
                    ExplicitBadgeInlineId to
                        InlineTextContent(
                            placeholder =
                                Placeholder(
                                    width = 0.82.em,
                                    height = 0.82.em,
                                    placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
                                ),
                        ) {
                            Icon(
                                painter = badgePainter,
                                contentDescription = null,
                                tint = color,
                                modifier = Modifier.fillMaxSize(),
                            )
                        },
                )
            } else {
                emptyMap()
            }
        }

    Text(
        text = annotatedTitle,
        inlineContent = inlineContent,
        color = color,
        style = style,
        fontSize = fontSize,
        fontWeight = fontWeight,
        textAlign = textAlign,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}


@Composable
fun V9PlayerContent(
    mediaMetadata: MediaMetadata,
    playbackState: Int,
    isPlaying: Boolean,
    isLoading: Boolean,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    sliderPosition: Long?,
    position: Long,
    duration: Long,
    playerConnection: PlayerConnection,
    navController: NavController,
    state: BottomSheetState,
    textBackgroundColor: Color,
    textButtonColor: Color,
    iconButtonColor: Color,
    canvasPrimaryUrl: String?,
    canvasFallbackUrl: String?,
    onCollapseClick: () -> Unit,
    onQueueClick: () -> Unit,
    onLyricsClick: () -> Unit,
    onSliderValueChange: (Long) -> Unit,
    onSliderValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
    landscape: Boolean = false,
    gradientColors: List<Color> = emptyList(),
) {
    val artworkUrl = mediaMetadata.thumbnailUrl
    val onTitleClick: () -> Unit = {}
    val onArtistClick: (String) -> Unit = {}
    val onPlayPauseClick = {
        if (playbackState == STATE_ENDED) {
            playerConnection.player.seekTo(0, 0)
            playerConnection.player.playWhenReady = true
        } else {
            playerConnection.togglePlayPause()
        }
    }

    val shuffleModeEnabled by playerConnection.shuffleModeEnabled.collectAsState()
    val repeatMode by playerConnection.repeatMode.collectAsState()
    val currentSong by playerConnection.currentSong.collectAsState(initial = null)
    var v9CanvasArtwork by remember(mediaMetadata.id) {
        mutableStateOf(CanvasArtworkPlaybackCache.get(mediaMetadata.id))
    }
    LaunchedEffect(mediaMetadata.id) {
        v9CanvasArtwork = CanvasArtworkPlaybackCache.get(mediaMetadata.id)
        repeat(40) {
            if (v9CanvasArtwork == null) {
                delay(250)
                v9CanvasArtwork = CanvasArtworkPlaybackCache.get(mediaMetadata.id)
            }
        }
    }
    val liked = currentSong?.song?.liked == true
    val onToggleLike = playerConnection::toggleLike
    val menuState = LocalMenuState.current

    val onShuffleClick = {
        playerConnection.player.shuffleModeEnabled = !shuffleModeEnabled
    }
    val onRepeatClick = {
        playerConnection.player.repeatMode =
            when (repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_OFF
                else -> Player.REPEAT_MODE_OFF
            }
    }
    val onMenuClick = {
        menuState.show {
            PlayerMenu(
                mediaMetadata = mediaMetadata,
                navController = navController,
                playerBottomSheetState = state,
                onShowDetailsDialog = {},
                onDismiss = menuState::dismiss,
            )
        }
    }

    if (landscape) {
        V9LandscapeContent(
            title = mediaMetadata.title,
            explicit = mediaMetadata.explicit,
            artists = mediaMetadata.artists,
            artworkUrl = artworkUrl,
            canvasPrimaryUrl = canvasPrimaryUrl,
            canvasFallbackUrl = canvasFallbackUrl,
            playbackState = playbackState,
            isPlaying = isPlaying,
            isLoading = isLoading,
            canSkipPrevious = canSkipPrevious,
            canSkipNext = canSkipNext,
            sliderPosition = sliderPosition,
            position = position,
            duration = duration,
            textBackgroundColor = textBackgroundColor,
            textButtonColor = textButtonColor,
            iconButtonColor = iconButtonColor,
            onCollapseClick = onCollapseClick,
            onQueueClick = onQueueClick,
            onLyricsClick = onLyricsClick,
            onTitleClick = onTitleClick,
            onArtistClick = onArtistClick,
            onPreviousClick = playerConnection::seekToPrevious,
            onPlayPauseClick = onPlayPauseClick,
            onNextClick = playerConnection::seekToNext,
            onSliderValueChange = onSliderValueChange,
            onSliderValueChangeFinished = onSliderValueChangeFinished,
            shuffleModeEnabled = shuffleModeEnabled,
            repeatMode = repeatMode,
            onShuffleClick = onShuffleClick,
            onRepeatClick = onRepeatClick,
            onMenuClick = onMenuClick,
            modifier = modifier,
        )
    } else {
        V9PortraitContent(
            title = mediaMetadata.title,
            explicit = mediaMetadata.explicit,
            artists = mediaMetadata.artists,
            artworkUrl = artworkUrl,
            canvasPrimaryUrl = canvasPrimaryUrl,
            canvasFallbackUrl = canvasFallbackUrl,
            playbackState = playbackState,
            isPlaying = isPlaying,
            isLoading = isLoading,
            canSkipPrevious = canSkipPrevious,
            canSkipNext = canSkipNext,
            sliderPosition = sliderPosition,
            position = position,
            duration = duration,
            textBackgroundColor = textBackgroundColor,
            textButtonColor = textButtonColor,
            iconButtonColor = iconButtonColor,
            onCollapseClick = onCollapseClick,
            onQueueClick = onQueueClick,
            onLyricsClick = onLyricsClick,
            onTitleClick = onTitleClick,
            onArtistClick = onArtistClick,
            onPreviousClick = playerConnection::seekToPrevious,
            onPlayPauseClick = onPlayPauseClick,
            onNextClick = playerConnection::seekToNext,
            onSliderValueChange = onSliderValueChange,
            onSliderValueChangeFinished = onSliderValueChangeFinished,
            liked = liked,
            onToggleLike = onToggleLike,
            shuffleModeEnabled = shuffleModeEnabled,
            repeatMode = repeatMode,
            onShuffleClick = onShuffleClick,
            onRepeatClick = onRepeatClick,
            onMenuClick = onMenuClick,
            modifier = modifier,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun V9PortraitContent(
    title: String,
    explicit: Boolean,
    artists: List<MediaMetadata.Artist>,
    artworkUrl: String?,
    canvasPrimaryUrl: String?,
    canvasFallbackUrl: String?,
    playbackState: Int,
    isPlaying: Boolean,
    isLoading: Boolean,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    sliderPosition: Long?,
    position: Long,
    duration: Long,
    textBackgroundColor: Color,
    textButtonColor: Color,
    iconButtonColor: Color,
    onCollapseClick: () -> Unit,
    onQueueClick: () -> Unit,
    onLyricsClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onSliderValueChange: (Long) -> Unit,
    onSliderValueChangeFinished: () -> Unit,
    onTitleClick: () -> Unit,
    onArtistClick: (artistId: String) -> Unit,
    liked: Boolean,
    onToggleLike: () -> Unit,
    shuffleModeEnabled: Boolean,
    repeatMode: Int,
    onShuffleClick: () -> Unit,
    onRepeatClick: () -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val horizontalPadding = if (maxWidth < 380.dp) 16.dp else 20.dp
        val compactHeight = maxHeight < 760.dp
        val veryCompactHeight = maxHeight < 700.dp

        val headerGap =
            when {
                veryCompactHeight -> 14.dp
                compactHeight -> 18.dp
                else -> 26.dp
            }

        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = horizontalPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(if (compactHeight) 8.dp else 14.dp))

            // TOP HEADER BAR
            V9Header(
                textColor = textBackgroundColor,
                containerColor = textButtonColor.copy(alpha = 0.16f),
                iconColor = textBackgroundColor,
                onCollapseClick = onCollapseClick,
                onLyricsClick = onLyricsClick,
                onQueueClick = onQueueClick,
            )

            Spacer(Modifier.height(headerGap))

            // ALBUM COVER (Large 1:1 squircle)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                V9Artwork(
                    artworkUrl = artworkUrl,
                    canvasPrimaryUrl = canvasPrimaryUrl,
                    canvasFallbackUrl = canvasFallbackUrl,
                    isPlaying = isPlaying,
                    placeholderColor = textButtonColor.copy(alpha = 0.12f),
                    modifier = Modifier
                        .fillMaxWidth(0.86f)
                        .aspectRatio(1f)
                )
            }

            Spacer(Modifier.height(headerGap))

            // METADATA (Title & Artist on left, Heart button on right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PlayerTitleText(
                        title = title,
                        explicit = explicit,
                        color = textBackgroundColor,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Start,
                        modifier = Modifier
                            .fillMaxWidth()
                            .basicMarquee()
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() },
                                onClick = onTitleClick,
                            ),
                    )
                    ClickableArtists(
                        artists = artists,
                        onArtistClick = onArtistClick,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = textBackgroundColor.copy(alpha = 0.72f),
                        textAlign = TextAlign.Start,
                        modifier = Modifier
                            .fillMaxWidth()
                            .basicMarquee(),
                    )
                }

                Spacer(Modifier.width(16.dp))

                // Heart / Like Action Button (replaces lyrics button)
                val v9Haptic = LocalHapticFeedback.current
                IconButton(
                    onClick = {
                        v9Haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onToggleLike()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        painter = painterResource(if (liked) R.drawable.favorite else R.drawable.favorite_border),
                        contentDescription = stringResource(if (liked) R.string.action_remove_like else R.string.action_like),
                        tint = if (liked) MaterialTheme.colorScheme.error else textBackgroundColor,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            Spacer(Modifier.height(headerGap))

            // PLAYBACK PROGRESS WAVY SLIDER
            val (smoothProgressFraction, displayedPosition) = rememberSmoothProgress(
                isPlayingProvider = { isPlaying },
                currentPositionProvider = { sliderPosition ?: position },
                totalDuration = duration.coerceAtLeast(0L),
                isVisible = true
            )

            Column(modifier = Modifier.fillMaxWidth()) {
                WavySliderExpressive(
                    value = { smoothProgressFraction.value },
                    onValueChange = { fraction ->
                        onSliderValueChange((fraction * duration.coerceAtLeast(0L)).toLong())
                    },
                    onValueCommit = { fraction ->
                        onSliderValueChangeFinished()
                    },
                    enabled = duration > 0L,
                    activeTrackColor = textButtonColor,
                    inactiveTrackColor = textButtonColor.copy(alpha = 0.24f),
                    thumbColor = textButtonColor,
                    isPlaying = isPlaying,
                    isVisible = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp),
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                ) {
                    Text(
                        text = makeTimeString(sliderPosition ?: displayedPosition.value),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = textBackgroundColor.copy(alpha = 0.78f),
                        maxLines = 1,
                        modifier = Modifier.align(Alignment.CenterStart)
                    )

                    Text(
                        text = if (duration != C.TIME_UNSET) makeTimeString(duration) else "",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = textBackgroundColor.copy(alpha = 0.78f),
                        maxLines = 1,
                        modifier = Modifier.align(Alignment.CenterEnd)
                    )
                }
            }

            Spacer(Modifier.height(if (compactHeight) 16.dp else 24.dp))

            // TRANSPORT CONTROLS (Material Extended animated weight style, placed at the bottom)
            val motionScheme = remember { MotionScheme.expressive() }
            val controlSpatialSpec = remember { motionScheme.fastSpatialSpec<Float>() }
            V9AnimatedPlaybackControls(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                isPlayingProvider = { isPlaying },
                onPrevious = onPreviousClick,
                onPlayPause = onPlayPauseClick,
                onNext = onNextClick,
                height = 80.dp,
                pressAnimationSpec = controlSpatialSpec,
                releaseDelay = 220L,
                colorOtherButtons = textButtonColor.copy(alpha = 0.16f),
                colorPlayPause = textButtonColor,
                tintPlayPauseIcon = iconButtonColor,
                tintOtherIcons = textBackgroundColor,
            )

        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun V9LandscapeContent(
    title: String,
    explicit: Boolean,
    artists: List<MediaMetadata.Artist>,
    artworkUrl: String?,
    canvasPrimaryUrl: String?,
    canvasFallbackUrl: String?,
    playbackState: Int,
    isPlaying: Boolean,
    isLoading: Boolean,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    sliderPosition: Long?,
    position: Long,
    duration: Long,
    textBackgroundColor: Color,
    textButtonColor: Color,
    iconButtonColor: Color,
    onCollapseClick: () -> Unit,
    onQueueClick: () -> Unit,
    onLyricsClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onSliderValueChange: (Long) -> Unit,
    onSliderValueChangeFinished: () -> Unit,
    onTitleClick: () -> Unit,
    onArtistClick: (artistId: String) -> Unit,
    shuffleModeEnabled: Boolean,
    repeatMode: Int,
    onShuffleClick: () -> Unit,
    onRepeatClick: () -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val artworkSize =
            (maxHeight * 0.74f)
                .coerceAtMost(maxWidth * 0.4f)
                .coerceAtLeast(236.dp)

        Row(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            V9Artwork(
                artworkUrl = artworkUrl,
                canvasPrimaryUrl = canvasPrimaryUrl,
                canvasFallbackUrl = canvasFallbackUrl,
                isPlaying = isPlaying,
                size = artworkSize,
                placeholderColor = textButtonColor.copy(alpha = 0.12f),
            )

            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                V9Header(
                    textColor = textBackgroundColor,
                    containerColor = textButtonColor.copy(alpha = 0.16f),
                    iconColor = textBackgroundColor,
                    onCollapseClick = onCollapseClick,
                    onLyricsClick = onLyricsClick,
                    onQueueClick = onQueueClick,
                )

                Spacer(Modifier.height(14.dp))

                V9Metadata(
                    title = title,
                    explicit = explicit,
                    artists = artists,
                    textColor = textBackgroundColor,
                    onTitleClick = onTitleClick,
                    onArtistClick = onArtistClick,
                )

                Spacer(Modifier.height(12.dp))

                V9PlaybackProgress(
                    sliderPosition = sliderPosition,
                    position = position,
                    duration = duration,
                    isPlaying = isPlaying,
                    activeColor = textButtonColor,
                    inactiveColor = textButtonColor.copy(alpha = 0.24f),
                    textColor = textBackgroundColor,
                    onSliderValueChange = onSliderValueChange,
                    onSliderValueChangeFinished = onSliderValueChangeFinished,
                )

                Spacer(Modifier.height(12.dp))

                val motionScheme = remember { MotionScheme.expressive() }
                val controlSpatialSpec = remember { motionScheme.fastSpatialSpec<Float>() }
                V9AnimatedPlaybackControls(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    isPlayingProvider = { isPlaying },
                    onPrevious = onPreviousClick,
                    onPlayPause = onPlayPauseClick,
                    onNext = onNextClick,
                    height = 64.dp,
                    pressAnimationSpec = controlSpatialSpec,
                    releaseDelay = 220L,
                    colorOtherButtons = textButtonColor.copy(alpha = 0.14f),
                    colorPlayPause = textButtonColor,
                    tintPlayPauseIcon = iconButtonColor,
                    tintOtherIcons = textBackgroundColor,
                )

                Spacer(Modifier.height(10.dp))

            }
        }
    }
}

@Composable
private fun V9Header(
    textColor: Color,
    containerColor: Color,
    iconColor: Color,
    onCollapseClick: () -> Unit,
    onLyricsClick: () -> Unit,
    onQueueClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        V9HeaderButton(
            iconRes = R.drawable.expand_more,
            contentDescription = null,
            containerColor = containerColor,
            iconColor = iconColor,
            shape = CircleShape,
            onClick = onCollapseClick,
        )

        Spacer(modifier = Modifier.weight(1f))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            V9HeaderButton(
                iconRes = R.drawable.lyrics,
                contentDescription = stringResource(R.string.lyrics),
                containerColor = containerColor,
                iconColor = iconColor,
                shape = RoundedCornerShape(22.dp),
                onClick = onLyricsClick,
            )
            V9HeaderButton(
                iconRes = R.drawable.queue_music,
                contentDescription = stringResource(R.string.queue),
                containerColor = containerColor,
                iconColor = iconColor,
                shape = RoundedCornerShape(22.dp),
                onClick = onQueueClick,
            )
        }
    }
}

@Composable
private fun V9HeaderButton(
    iconRes: Int,
    contentDescription: String?,
    containerColor: Color,
    iconColor: Color,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = shape,
        color = containerColor,
        modifier = Modifier.size(56.dp),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = contentDescription,
                tint = iconColor,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

@Composable
private fun V9Artwork(
    artworkUrl: String?,
    canvasPrimaryUrl: String?,
    canvasFallbackUrl: String?,
    isPlaying: Boolean,
    placeholderColor: Color,
    modifier: Modifier = Modifier,
    size: Dp? = null,
) {
    val baseModifier = if (size != null) Modifier.size(size) else Modifier
    Box(
        modifier =
            modifier
                .then(baseModifier)
                .clip(RoundedCornerShape(36.dp))
                .background(placeholderColor),
    ) {
        AsyncImage(
            model = artworkUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (!canvasPrimaryUrl.isNullOrBlank() || !canvasFallbackUrl.isNullOrBlank()) {
            CanvasArtworkPlayer(
                primaryUrl = canvasPrimaryUrl,
                fallbackUrl = canvasFallbackUrl,
                isPlaying = isPlaying,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun V9Metadata(
    title: String,
    explicit: Boolean,
    artists: List<MediaMetadata.Artist>,
    textColor: Color,
    onTitleClick: () -> Unit,
    onArtistClick: (artistId: String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PlayerTitleText(
            title = title,
            explicit = explicit,
            color = textColor,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .basicMarquee()
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = onTitleClick,
                    ),
        )
        ClickableArtists(
            artists = artists,
            onArtistClick = onArtistClick,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            color = textColor.copy(alpha = 0.72f),
            textAlign = TextAlign.Center,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .basicMarquee(),
        )
    }
}

@Composable
private fun V9PlaybackProgress(
    sliderPosition: Long?,
    position: Long,
    duration: Long,
    isPlaying: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    textColor: Color,
    onSliderValueChange: (Long) -> Unit,
    onSliderValueChangeFinished: () -> Unit,
) {
    val (smoothProgressFraction, displayedPosition) = rememberSmoothProgress(
        isPlayingProvider = { isPlaying },
        currentPositionProvider = { sliderPosition ?: position },
        totalDuration = duration.coerceAtLeast(0L),
        isVisible = true
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        WavySliderExpressive(
            value = { smoothProgressFraction.value },
            onValueChange = { fraction ->
                onSliderValueChange((fraction * duration.coerceAtLeast(0L)).toLong())
            },
            onValueCommit = { fraction ->
                onSliderValueChangeFinished()
            },
            enabled = duration > 0L,
            activeTrackColor = activeColor,
            inactiveTrackColor = inactiveColor,
            thumbColor = activeColor,
            isPlaying = isPlaying,
            isVisible = true,
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
        )

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = makeTimeString(sliderPosition ?: displayedPosition.value),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = textColor.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (duration != C.TIME_UNSET) makeTimeString(duration) else "",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = textColor.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable


fun PlayerControlsContent(
    mediaMetadata: MediaMetadata,
    playerDesignStyle: PlayerDesignStyle,
    sliderStyle: SliderStyle,
    playbackState: Int,
    isPlaying: Boolean,
    isLoading: Boolean,
    repeatMode: Int,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    textButtonColor: Color,
    iconButtonColor: Color,
    textBackgroundColor: Color,
    icBackgroundColor: Color,
    sliderPosition: Long?,
    position: Long,
    duration: Long,
    playerConnection: PlayerConnection,
    navController: NavController,
    state: BottomSheetState,
    menuState: MenuState,
    bottomSheetPageState: BottomSheetPageState,
    clipboardManager: ClipboardManager,
    context: Context,
    onSliderValueChange: (Long) -> Unit,
    onSliderValueChangeFinished: () -> Unit,
    currentFormat: FormatEntity? = null,
    showInlineLyrics: Boolean = false, 
    isFullScreen: Boolean = false,
    onToggleFullScreen: () -> Unit = {}
,
    showSmallArtwork: Boolean = false,
    useSharedAlbumArt: Boolean = false
) {
    if (playerDesignStyle == PlayerDesignStyle.V7) {
        val configuration = androidx.compose.ui.platform.LocalConfiguration.current
        V9PlayerContent(
            mediaMetadata = mediaMetadata,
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
            textBackgroundColor = textBackgroundColor,
            textButtonColor = textButtonColor,
            iconButtonColor = iconButtonColor,
            canvasPrimaryUrl = null,
            canvasFallbackUrl = null,
            onCollapseClick = { state.collapseSoft() },
            onQueueClick = { menuState.show { PlayerMenu(mediaMetadata = mediaMetadata, navController = navController, playerBottomSheetState = state, onShowDetailsDialog = {}, onDismiss = menuState::dismiss) } },
            onLyricsClick = { navController.navigate("lyrics") },
            onSliderValueChange = onSliderValueChange,
            onSliderValueChangeFinished = onSliderValueChangeFinished,
            landscape = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE,
        )
        return
    }

    val currentSong by playerConnection.currentSong.collectAsState(initial = null)
    val currentSongLiked = currentSong?.song?.liked == true

    val playPauseRoundness by animateDpAsState(
        targetValue = if (isPlaying) 24.dp else 36.dp,
        animationSpec = tween(durationMillis = 90, easing = LinearEasing),
        label = "playPauseRoundness",
    )

    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PlayerHorizontalPadding),
    ) {
        
        val playerSharedScope = LocalPlayerArtworkSharedScope.current
        val smallThumbUrl = remember(mediaMetadata.thumbnailUrl) {
            highResArtworkUrl(mediaMetadata.thumbnailUrl)
        }
        val smallThumbRequest = remember(smallThumbUrl, context) {
            ImageRequest.Builder(context)
                .data(smallThumbUrl)
                .crossfade(false)
                .build()
        }
        AnimatedVisibility(
            visible = (showInlineLyrics || showSmallArtwork) && !mediaMetadata.thumbnailUrl.isNullOrBlank(),
            enter = expandHorizontally(
                animationSpec = tween(260, easing = FastOutSlowInEasing),
                clip = false,
            ) + fadeIn(tween(180)),
            exit = shrinkHorizontally(
                animationSpec = tween(220, easing = FastOutSlowInEasing),
                clip = false,
            ) + fadeOut(tween(150)),
            label = "SmallArtworkBesideTitle",
        ) {
            val smallArtShape = RoundedCornerShape(10.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .then(
                            if (playerSharedScope != null && useSharedAlbumArt) {
                                with(playerSharedScope) {
                                    Modifier.sharedElement(
                                        sharedContentState = rememberSharedContentState(key = PLAYER_ALBUM_ART_SHARED_KEY),
                                        animatedVisibilityScope = this@AnimatedVisibility,
                                        boundsTransform = PlayerAlbumArtBoundsTransform,
                                        clipInOverlayDuringTransition = OverlayClip(smallArtShape),
                                    )
                                }
                            } else {
                                Modifier
                            }
                        )
                        .size(48.dp)
                        .clip(smallArtShape),
                ) {
                    AsyncImage(
                        model = smallThumbRequest,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            PlayerTitleSection(
                mediaMetadata = mediaMetadata,
                textBackgroundColor = textBackgroundColor,
                navController = navController,
                state = state,
                clipboardManager = clipboardManager,
                context = context
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        PlayerTopActions(
            mediaMetadata = mediaMetadata,
            playerDesignStyle = playerDesignStyle,
            textButtonColor = textButtonColor,
            iconButtonColor = iconButtonColor,
            textBackgroundColor = textBackgroundColor,
            playerConnection = playerConnection,
            navController = navController,
            menuState = menuState,
            state = state,
            bottomSheetPageState = bottomSheetPageState,
            context = context,
            currentSongLiked = currentSongLiked,
            showInlineLyrics = showInlineLyrics,
            isFullScreen = isFullScreen,
            onToggleFullScreen = onToggleFullScreen
        )
    }

    Spacer(Modifier.height(12.dp))

    PlayerSlider(
        sliderStyle = sliderStyle,
        sliderPosition = sliderPosition,
        position = position,
        duration = duration,
        isPlaying = isPlaying,
        textButtonColor = textButtonColor,
        onValueChange = onSliderValueChange,
        onValueChangeFinished = onSliderValueChangeFinished
    )

    Spacer(Modifier.height(4.dp))

    PlayerTimeLabel(
        sliderPosition = sliderPosition,
        position = position,
        duration = duration,
        textBackgroundColor = textBackgroundColor,
        currentFormat = currentFormat,
        playerDesignStyle = playerDesignStyle
    )

    AnimatedVisibility(
        visible = !isFullScreen,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Top) + slideOutVertically(targetOffsetY = { it }) + fadeOut()
    ) {
        Column {
            Spacer(Modifier.height(12.dp))

            PlayerPlaybackControls(
                playerDesignStyle = playerDesignStyle,
                playbackState = playbackState,
                isPlaying = isPlaying,
                isLoading = isLoading,
                repeatMode = repeatMode,
                canSkipPrevious = canSkipPrevious,
                canSkipNext = canSkipNext,
                textButtonColor = textButtonColor,
                iconButtonColor = iconButtonColor,
                textBackgroundColor = textBackgroundColor,
                icBackgroundColor = icBackgroundColor,
                playPauseRoundness = playPauseRoundness,
                playerConnection = playerConnection,
                currentSongLiked = currentSongLiked
            )
        }
    }
}

@Composable
fun PlayerBackground(
    playerBackground: PlayerBackgroundStyle,
    mediaMetadata: MediaMetadata?,
    gradientColors: List<Color>,
    galaxyColors: List<Color> = emptyList(), 
    disableBlur: Boolean,
    playerCustomImageUri: String,
    playerCustomBlur: Float,
    playerCustomContrast: Float,
    playerCustomBrightness: Float,
    showInlineLyrics: Boolean = false,
    isPlaying: Boolean = true,
    isVisible: Boolean = true,
) {
    val context = LocalContext.current
    val blurEnabled = com.j.m3play.ui.theme.LocalBlurEnabled.current
    Box(modifier = Modifier.fillMaxSize().appBackdropSource(zIndex = 10f)) {
        when (playerBackground) {
            
            PlayerBackgroundStyle.BLUR -> {
                AnimatedContent(
                    targetState = mediaMetadata?.thumbnailUrl,
                    transitionSpec = {
                        fadeIn(tween(1000)) togetherWith fadeOut(tween(1000))
                    },
                    label = "BlurBackground"
                ) { thumbnailUrl ->
                    if (thumbnailUrl != null) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            AsyncImage(
                                model = ImageRequest.Builder(LocalContext.current)
                                    .data(thumbnailUrl)
                                    .size(if (blurEnabled) 100 else 600)
                                    .allowHardware(false)
                                    .build(),
                                contentDescription = "Blur Background",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .let { if (disableBlur) it else it.appBlur(radius = 120.dp) }
                            )
                            
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.4f)) 
                            )
                        }
                    }
                }
            }
            
            PlayerBackgroundStyle.GALAXY_BLUR -> {
                val nightSkyColors = if (galaxyColors.isNotEmpty()) {
                    listOf(
                        Color(0xFF050505),
                        Color(0xFF000000), 
                        galaxyColors.first().copy(alpha = 0.15f), 
                        Color.White 
                    )
                } else {
                    listOf(Color.Black, Color.Black, Color.Black, Color.White)
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black))

                    GalaxyStarOverlay(
                        modifier = Modifier.fillMaxSize(),
                        intensity = 1.3f, 
                        skyColors = nightSkyColors,
                    )
                }
            }
            
            PlayerBackgroundStyle.GRADIENT -> {
                AnimatedContent(
                    targetState = gradientColors,
                    transitionSpec = {
                        fadeIn(tween(1000)) togetherWith fadeOut(tween(1000))
                    },
                    label = ""
                ) { colors ->
                    if (colors.isNotEmpty()) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            val gradientColorStops = if (colors.size >= 3) {
                                arrayOf(
                                    0.0f to colors[0].copy(alpha = 0.92f), 
                                    0.5f to colors[1].copy(alpha = 0.75f), 
                                    1.0f to colors[2].copy(alpha = 0.65f)  
                                )
                            } else {
                                arrayOf(
                                    0.0f to colors[0].copy(alpha = 0.9f), 
                                    0.6f to colors[0].copy(alpha = 0.55f), 
                                    1.0f to Color.Black.copy(alpha = 0.7f) 
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Brush.verticalGradient(colorStops = gradientColorStops))
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.18f))
                            )
                        }
                    }
                }
            }

            PlayerBackgroundStyle.COLORING -> {
                AnimatedContent(
                    targetState = gradientColors,
                    transitionSpec = {
                        fadeIn(tween(1000)) togetherWith fadeOut(tween(1000))
                    },
                    label = ""
                ) { colors ->
                    if (colors.isNotEmpty()) {
                        val baseColor = PlayerBackgroundColorUtils.ensureComfortableColor(colors.first())
                        val gradientStops = PlayerBackgroundColorUtils.buildColoringStops(baseColor)
                        Box(modifier = Modifier.fillMaxSize()) {
                            Box(modifier = Modifier.fillMaxSize().background(baseColor))
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Brush.verticalGradient(colorStops = gradientStops))
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.25f))
                            )
                        }
                    }
                }
            }

            PlayerBackgroundStyle.GLOW -> {
                AnimatedContent(
                    targetState = gradientColors,
                    transitionSpec = {
                        fadeIn(tween(1200)) togetherWith fadeOut(tween(1200))
                    },
                    label = ""
                ) { colors ->
                    if (colors.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .drawWithCache {
                                    val width = size.width
                                    val height = size.height

                                    val baseColor = Color(0xFF050505)

                                    val color1 = colors.getOrElse(0) { Color.DarkGray }
                                    val color2 = colors.getOrElse(1) { color1 }
                                    val color3 = colors.getOrElse(2) { color2 }
                                    val color4 = colors.getOrElse(3) { color1 }
                                    val color5 = colors.getOrElse(4) { color2 }
                                    val color6 = colors.getOrElse(5) { color3 }

                                    val brush1 = Brush.radialGradient(
                                        colors = listOf(
                                            color1.copy(alpha = 0.8f),
                                            color1.copy(alpha = 0.5f),
                                            Color.Transparent
                                        ),
                                        center = Offset(width * 0.2f, height * 0.25f),
                                        radius = width * 1.2f
                                    )

                                    val brush2 = Brush.radialGradient(
                                        colors = listOf(
                                            color2.copy(alpha = 0.75f),
                                            color2.copy(alpha = 0.45f),
                                            Color.Transparent
                                        ),
                                        center = Offset(width * 0.85f, height * 0.8f),
                                        radius = width * 1.1f
                                    )

                                    val brush3 = Brush.radialGradient(
                                        colors = listOf(
                                            color3.copy(alpha = 0.7f),
                                            color3.copy(alpha = 0.4f),
                                            Color.Transparent
                                        ),
                                        center = Offset(width * 0.9f, height * 0.15f),
                                        radius = width * 1.0f
                                    )
                                    
                                    val brush4 = Brush.radialGradient(
                                        colors = listOf(
                                            color4.copy(alpha = 0.65f),
                                            color4.copy(alpha = 0.35f),
                                            Color.Transparent
                                        ),
                                        center = Offset(width * 0.1f, height * 0.9f),
                                        radius = width * 1.0f
                                    )
                                    
                                    val brush5 = Brush.radialGradient(
                                        colors = listOf(
                                            color5.copy(alpha = 0.6f),
                                            color5.copy(alpha = 0.3f),
                                            Color.Transparent
                                        ),
                                        center = Offset(width * 0.5f, height * 0.1f),
                                        radius = width * 0.9f
                                    )
                                    
                                    val brush6 = Brush.radialGradient(
                                        colors = listOf(
                                            color6.copy(alpha = 0.6f),
                                            color6.copy(alpha = 0.25f),
                                            Color.Transparent
                                        ),
                                        center = Offset(width * 0.5f, height * 0.95f),
                                        radius = width * 0.9f
                                    )

                                    onDrawBehind {
                                        drawRect(color = baseColor)
                                        drawRect(brush = brush1)
                                        drawRect(brush = brush2)
                                        drawRect(brush = brush3)
                                        drawRect(brush = brush4)
                                        drawRect(brush = brush5)
                                        drawRect(brush = brush6)
                                    }
                                }
                        )
                    }
                }
            }

            PlayerBackgroundStyle.GLOW_ANIMATED -> {
                AnimatedContent(
                    targetState = gradientColors,
                    transitionSpec = {
                        fadeIn(tween(1200)) togetherWith fadeOut(tween(1200))
                    },
                    label = "GlowAnimatedContent"
                ) { colors ->
                    if (colors.isNotEmpty()) {
                        val infiniteTransition = rememberInfiniteTransition(label = "GlowAnimation")

                        val progress by infiniteTransition.animateFloat(
                            initialValue = 0f,
                            targetValue = 1f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(20000, easing = LinearEasing),
                                repeatMode = RepeatMode.Restart
                            ),
                            label = "glowProgress"
                        )

                        fun rotatedColorAt(index: Int): Color {
                            val size = colors.size
                            val idx = index.toFloat() + progress * size
                            val a = kotlin.math.floor(idx).toInt() % size
                            val b = (a + 1) % size
                            val frac = idx - kotlin.math.floor(idx)
                            return androidx.compose.ui.graphics.lerp(colors.getOrElse(a) { Color.DarkGray }, colors.getOrElse(b) { Color.DarkGray }, frac)
                        }

                        fun oscillate(min: Float, max: Float, phase: Float, speed: Float = 1f): Float {
                            val v = kotlin.math.sin(2f * kotlin.math.PI.toFloat() * (progress * speed + phase)).toFloat()
                            return min + (max - min) * ((v + 1f) * 0.5f)
                        }

                        val color1 = rotatedColorAt(0)
                        val color2 = rotatedColorAt(1)
                        val color3 = rotatedColorAt(2)
                        val color4 = rotatedColorAt(3)
                        val color5 = rotatedColorAt(4)
                        val color6 = rotatedColorAt(5)

                        val o1x = oscillate(0.0f, 1.0f, 0.00f, 1.0f)
                        val o1y = oscillate(0.0f, 0.5f, 0.07f, 1.0f)
                        val r1 = oscillate(0.8f, 1.6f, 0.12f, 1.0f)

                        val o2x = oscillate(1.0f, 0.0f, 0.2f, 1.0f)
                        val o2y = oscillate(0.5f, 1.0f, 0.25f, 1.0f)
                        val r2 = oscillate(0.7f, 1.5f, 0.18f, 1.0f)

                        val o3x = oscillate(0.2f, 0.8f, 0.33f, 1.0f)
                        val o3y = oscillate(0.8f, 0.2f, 0.36f, 1.0f)
                        val r3 = oscillate(0.6f, 1.4f, 0.29f, 1.0f)

                        val o4x = oscillate(0.3f, 0.7f, 0.44f, 1.0f)
                        val o4y = oscillate(0.2f, 0.8f, 0.41f, 1.0f)
                        val r4 = oscillate(0.9f, 1.7f, 0.47f, 1.0f)

                        val o5x = oscillate(0.4f, 0.6f, 0.55f, 1.0f)
                        val o5y = oscillate(0.0f, 1.0f, 0.51f, 1.0f)
                        val r5 = oscillate(0.7f, 1.5f, 0.58f, 1.0f)

                        val o6x = oscillate(0.0f, 1.0f, 0.66f, 1.0f)
                        val o6y = oscillate(0.5f, 0.7f, 0.62f, 1.0f)
                        val r6 = oscillate(0.8f, 1.8f, 0.69f, 1.0f)

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .drawWithCache {
                                    val width = size.width
                                    val height = size.height
                                    val baseColor = Color(0xFF050505)

                                    val brush1 = Brush.radialGradient(
                                        colors = listOf(color1.copy(alpha = 0.85f), color1.copy(alpha = 0.5f), Color.Transparent),
                                        center = Offset(width * o1x, height * o1y),
                                        radius = width * r1
                                    )
                                    val brush2 = Brush.radialGradient(
                                        colors = listOf(color2.copy(alpha = 0.8f), color2.copy(alpha = 0.45f), Color.Transparent),
                                        center = Offset(width * o2x, height * o2y),
                                        radius = width * r2
                                    )
                                    val brush3 = Brush.radialGradient(
                                        colors = listOf(color3.copy(alpha = 0.75f), color3.copy(alpha = 0.4f), Color.Transparent),
                                        center = Offset(width * o3x, height * o3y),
                                        radius = width * r3
                                    )
                                    val brush4 = Brush.radialGradient(
                                        colors = listOf(color4.copy(alpha = 0.7f), color4.copy(alpha = 0.35f), Color.Transparent),
                                        center = Offset(width * o4x, height * o4y),
                                        radius = width * r4
                                    )
                                    val brush5 = Brush.radialGradient(
                                        colors = listOf(color5.copy(alpha = 0.65f), color5.copy(alpha = 0.3f), Color.Transparent),
                                        center = Offset(width * o5x, height * o5y),
                                        radius = width * r5
                                    )
                                    val brush6 = Brush.radialGradient(
                                        colors = listOf(color6.copy(alpha = 0.6f), color6.copy(alpha = 0.25f), Color.Transparent),
                                        center = Offset(width * o6x, height * o6y),
                                        radius = width * r6
                                    )

                                    onDrawBehind {
                                        drawRect(color = baseColor)
                                        drawRect(brush = brush1)
                                        drawRect(brush = brush2)
                                        drawRect(brush = brush3)
                                        drawRect(brush = brush4)
                                        drawRect(brush = brush5)
                                        drawRect(brush = brush6)
                                    }
                                }
                        )
                    }
                }
            }

            PlayerBackgroundStyle.LIQUID -> {
                LiquidBackground(
                    artworkUrl = mediaMetadata?.thumbnailUrl,
                    isPlaying = isPlaying,
                    visible = isVisible,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            PlayerBackgroundStyle.LIVE_MESH -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF0A0A0A))
                ) {
                    AnimatedContent(
                        targetState = mediaMetadata?.thumbnailUrl,
                        transitionSpec = {
                            fadeIn(tween(1000)) togetherWith fadeOut(tween(1000))
                        },
                        label = "LiveMeshBackground"
                    ) { thumbnailUrl ->
                        if (thumbnailUrl != null) {
                            val infiniteTransition = rememberInfiniteTransition(label = "liveMesh")
                            val rotation by infiniteTransition.animateFloat(
                                initialValue = 0f,
                                targetValue = 360f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(60000, easing = LinearEasing),
                                    repeatMode = RepeatMode.Restart
                                ),
                                label = "liveMeshRotation"
                            )
                            val matrix = remember { ColorMatrix().apply { setToSaturation(1.6f) } }

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = 1.65f
                                        scaleY = 1.65f
                                    }
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current)
                                        .data(thumbnailUrl)
                                        .size(128, 128)
                                        .allowHardware(false)
                                        .build(),
                                    contentDescription = "Live Mesh Background",
                                    contentScale = ContentScale.Crop,
                                    colorFilter = ColorFilter.colorMatrix(matrix),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .appBlur(48.dp)
                                        .graphicsLayer { rotationZ = rotation }
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.32f))
                                )
                            }
                        }
                    }
                }
            }

            else -> {
                // DEFAULT or other modes - no background
            }
        }
    }
}

// ==========================================
// GALAXY STAR OVERLAY & HELPERS 
// ==========================================

private const val StarPoolSize = 500 
private const val ShootingStarCount = 3 
private const val TwinkleCycleSeconds = 6.5f
private const val FrameIntervalMs = 33L

private data class StarryNightStar(
    val x: Float,
    val y: Float,
    val sizePx: Float,
    val opacity: Float,
    val twinklePattern: Int,
    val twinkles: Boolean,
)

private data class ShootingStarBase(
    val cycleSeconds: Float,
    val delaySeconds: Float,
)

@Composable
fun GalaxyStarOverlay(
    modifier: Modifier = Modifier,
    intensity: Float = 1f,
    skyColors: List<Color> = emptyList(),
    animated: Boolean = true,
) {
    val stars = remember {
        List(StarPoolSize) { index ->
            StarryNightStar(
                x = seededUnit(index, 29, 7),
                y = seededUnit(index, 47, 13),
                sizePx = if (seededUnit(index, 17, 3) < 0.58f) 1.5f else 2.5f, 
                opacity = 0.5f + seededUnit(index, 71, 19) * 0.5f,
                twinklePattern = (index * 11 + 5) % 4,
                twinkles = (index * 23 + 3) % 5 == 0,
            )
        }
    }
    val shootingStars = remember {
        List(ShootingStarCount) { index ->
            ShootingStarBase(
                cycleSeconds = 5.4f + seededUnit(index, 31, 11) * 2.8f,
                delaySeconds = seededUnit(index, 67, 23) * 9f,
            )
        }
    }
    var frameMillis by remember { mutableLongStateOf(0L) }
    val topColor by animateColorAsState(
        targetValue = skyColors.getOrNull(0) ?: Color.Black,
        animationSpec = tween(900),
        label = "galaxyTopColor",
    )
    val midColor by animateColorAsState(
        targetValue = skyColors.getOrNull(1) ?: Color(0xFF020202),
        animationSpec = tween(900),
        label = "galaxyMidColor",
    )
    val bottomColor by animateColorAsState(
        targetValue = skyColors.getOrNull(2) ?: Color.Black,
        animationSpec = tween(900),
        label = "galaxyBottomColor",
    )
    val glowColor by animateColorAsState(
        targetValue = skyColors.getOrNull(3) ?: Color.White,
        animationSpec = tween(900),
        label = "galaxyGlowColor",
    )

    LaunchedEffect(animated) {
        if (!animated) return@LaunchedEffect
        var lastDrawnFrame = 0L
        while (true) {
            val nextFrame = withFrameMillis { it }
            if (nextFrame - lastDrawnFrame >= FrameIntervalMs) {
                lastDrawnFrame = nextFrame
                frameMillis = nextFrame
            }
        }
    }

    Canvas(modifier = modifier) {
        val alphaScale = intensity.coerceIn(0f, 2f) 
        val timeSeconds = frameMillis / 1000f

        drawRect(
            brush = Brush.verticalGradient(
                0f to topColor,
                0.58f to midColor,
                1f to bottomColor,
            ),
            size = size,
        )

        val starCount = ((size.width * size.height) / 4500f) 
            .roundToInt()
            .coerceIn(50, stars.size)

        for (index in 0 until starCount) {
            val star = stars[index]
            val center = Offset(size.width * star.x, size.height * star.y)
            val coreRadius = star.sizePx / 2f
            val coreAlpha = (star.opacity * alphaScale).coerceIn(0f, 1f)
            val glowAlpha =
                if (star.twinkles) {
                    coreAlpha * twinkleGlow(star.twinklePattern, timeSeconds)
                } else {
                    0f
                }

            if (glowAlpha > 0.02f) {
                drawCircle(
                    color = glowColor.copy(alpha = glowAlpha * 0.15f), 
                    radius = coreRadius + 8f,
                    center = center,
                )
                drawCircle(
                    color = glowColor.copy(alpha = glowAlpha * 0.25f),
                    radius = coreRadius + 4f,
                    center = center,
                )
            }
            drawCircle(
                color = Color.White.copy(alpha = coreAlpha),
                radius = coreRadius,
                center = center,
            )
        }

        shootingStars.forEachIndexed { index, star ->
            val shiftedTime = timeSeconds + star.delaySeconds
            val cycle = floor(shiftedTime / star.cycleSeconds).toInt()
            val progress = (shiftedTime % star.cycleSeconds) / star.cycleSeconds
            val fromTop = seededUnit(index + cycle * 17, 41, 5) < 0.75f
            val edgePosition = seededUnit(index + cycle * 29, 73, 31) * 0.9f
            val crossPosition = seededUnit(index + cycle * 37, 97, 43) * 0.5f
            drawShootingStar(
                fromTop = fromTop,
                edgePosition = edgePosition,
                crossPosition = crossPosition,
                progress = progress,
                alphaScale = alphaScale,
                glowColor = glowColor,
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawShootingStar(
    fromTop: Boolean,
    edgePosition: Float,
    crossPosition: Float,
    progress: Float,
    alphaScale: Float,
    glowColor: Color,
) {
    val visibleProgress = progress.coerceIn(0f, 1f)
    val fade =
        if (visibleProgress < 0.7f) {
            1f
        } else {
            (1f - ((visibleProgress - 0.7f) / 0.3f)).coerceIn(0f, 1f)
        } * alphaScale
    if (fade <= 0.01f) return

    val start =
        if (fromTop) {
            Offset(size.width * edgePosition, -4f)
        } else {
            Offset(size.width + 4f, size.height * crossPosition)
        }
    val direction = Offset(-1f / sqrt(2f), 1f / sqrt(2f))
    val travel = size.maxDimension * 1.5f
    val head = Offset(
        x = start.x + direction.x * travel * visibleProgress,
        y = start.y + direction.y * travel * visibleProgress,
    )
    val tailLength = size.minDimension.coerceAtLeast(320f) * 0.62f
    val segmentCount = 5

    repeat(segmentCount) { segment ->
        val startFactor = segment / segmentCount.toFloat()
        val endFactor = (segment + 1) / segmentCount.toFloat()
        val startPoint = Offset(
            x = head.x - direction.x * tailLength * startFactor,
            y = head.y - direction.y * tailLength * startFactor,
        )
        val endPoint = Offset(
            x = head.x - direction.x * tailLength * endFactor,
            y = head.y - direction.y * tailLength * endFactor,
        )
        val segmentAlpha = fade * (1f - startFactor).coerceIn(0f, 1f)
        drawLine(
            color = glowColor.copy(alpha = segmentAlpha * 0.10f),
            start = startPoint,
            end = endPoint,
            strokeWidth = 10f,
        )
        drawLine(
            color = glowColor.copy(alpha = segmentAlpha * 0.20f),
            start = startPoint,
            end = endPoint,
            strokeWidth = 2.5f,
        )
    }

    drawCircle(
        color = glowColor.copy(alpha = fade * 0.12f),
        radius = 10f,
        center = head,
    )
    drawCircle(
        color = glowColor.copy(alpha = fade * 0.24f),
        radius = 7f,
        center = head,
    )
    drawCircle(
        color = Color.White.copy(alpha = fade),
        radius = 2f,
        center = head,
    )
}

private fun seededUnit(
    index: Int,
    multiplier: Int,
    offset: Int,
): Float =
    (((index * multiplier + offset).floorMod(1000)) / 1000f)

private fun Int.floorMod(modulus: Int): Int =
    ((this % modulus) + modulus) % modulus

private fun twinkleGlow(
    pattern: Int,
    timeSeconds: Float,
): Float {
    val phase = (((timeSeconds / TwinkleCycleSeconds) + pattern * 0.21f) % 1f)
    val pulse = if (phase < 0.5f) phase * 2f else (1f - phase) * 2f
    return pulse * pulse
}
