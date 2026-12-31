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

import androidx.compose.ui.draw.clipToBounds

import com.j.m3play.constants.ArtworkSource

import kotlin.math.max

import android.graphics.Bitmap

import java.util.concurrent.TimeUnit

import com.j.m3play.utils.YouTubeCanvasClipMuxer

import androidx.media3.exoplayer.trackselection.DefaultTrackSelector

import androidx.media3.exoplayer.DefaultLoadControl

import androidx.compose.runtime.rememberUpdatedState

import android.net.Uri

import com.j.m3play.utils.StreamClientUtils

import kotlin.random.Random

import android.util.Log

import com.j.m3play.utils.MetrolistArtworkService

import com.j.m3play.utils.ArtworkFetchConfig

import com.j.m3play.constants.YouTubeCanvasQualityKey

import com.j.m3play.constants.YouTubeCanvasQuality

import com.j.m3play.constants.EnableAnimatedCoversKey

import com.j.m3play.constants.DisableAnimatedArtworkOnMobileDataKey

import com.j.m3play.constants.ArtworkSourcesOrderKey

import com.j.m3play.constants.ArtworkSourcesEnabledKey

import com.j.m3play.constants.AnimatedCoverResolutionKey

import com.j.m3play.constants.AnimatedCoverResolution

import androidx.compose.runtime.key

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapping.SnapLayoutInfoProvider
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridLayoutInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.j.m3play.LocalAnimatedVisibilityScope
import com.j.m3play.LocalPlayerConnection
import com.j.m3play.LocalSharedTransitionScope
import com.j.m3play.R
import com.j.m3play.canvas.CanvasArtwork
import com.j.m3play.canvas.MonochromeAlbumCanvas
import com.j.m3play.canvas.MonochromeApiCanvas
import com.j.m3play.constants.CropThumbnailToSquareKey
import com.j.m3play.constants.HidePlayerThumbnailKey
import com.j.m3play.constants.M3PlayCanvasKey
import com.j.m3play.constants.MaxCanvasCacheSizeKey
import com.j.m3play.constants.PlayerBackgroundStyle
import com.j.m3play.constants.PlayerBackgroundStyleKey
import com.j.m3play.constants.PlayerHorizontalPadding
import com.j.m3play.constants.SeekExtraSeconds
import com.j.m3play.constants.SwipeThumbnailKey
import com.j.m3play.constants.ThumbnailCornerRadiusKey
import com.j.m3play.extensions.metadata
import com.j.m3play.extensions.toMediaItem
import com.j.m3play.innertube.YouTube
import com.j.m3play.innertube.models.YouTubeClient
import com.j.m3play.utils.rememberEnumPreference
import com.j.m3play.utils.rememberPreference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import timber.log.Timber
import java.io.File
import java.util.LinkedHashMap
import java.util.Locale
import kotlin.math.abs

@Immutable
data class ThumbnailDimensions(
    val itemWidth: Dp,
    val containerSize: Dp,
    val thumbnailSize: Dp,
    val cornerRadius: Dp
)

@Immutable
data class MediaItemsData(
    val items: List<MediaItem>,
    val currentIndex: Int
)

@Stable
private fun calculateThumbnailDimensions(
    containerWidth: Dp,
    containerHeight: Dp = containerWidth,
    horizontalPadding: Dp = PlayerHorizontalPadding,
    cornerRadius: Dp = 16.dp,
    isLandscape: Boolean = false
): ThumbnailDimensions {
    val effectiveSize = if (isLandscape) {
        minOf(containerWidth, containerHeight) - (horizontalPadding * 2)
    } else {
        containerWidth - (horizontalPadding * 2)
    }
    return ThumbnailDimensions(
        itemWidth = containerWidth,
        containerSize = containerWidth,
        thumbnailSize = effectiveSize,
        cornerRadius = cornerRadius
    )
}

@Stable
private fun getMediaItems(
    player: Player,
    swipeThumbnail: Boolean
): MediaItemsData {
    val timeline = player.currentTimeline
    val currentIndex = player.currentMediaItemIndex
    val shuffleModeEnabled = player.shuffleModeEnabled
    
    val currentMediaItem = try {
        player.currentMediaItem
    } catch (e: Exception) { null }
    
    val previousMediaItem = if (swipeThumbnail && !timeline.isEmpty) {
        val previousIndex = timeline.getPreviousWindowIndex(
            currentIndex,
            Player.REPEAT_MODE_OFF,
            shuffleModeEnabled
        )
        if (previousIndex != C.INDEX_UNSET) {
            try { player.getMediaItemAt(previousIndex) } catch (e: Exception) { null }
        } else null
    } else null

    val nextMediaItem = if (swipeThumbnail && !timeline.isEmpty) {
        val nextIndex = timeline.getNextWindowIndex(
            currentIndex,
            Player.REPEAT_MODE_OFF,
            shuffleModeEnabled
        )
        if (nextIndex != C.INDEX_UNSET) {
            try { player.getMediaItemAt(nextIndex) } catch (e: Exception) { null }
        } else null
    } else null

    val items = listOfNotNull(previousMediaItem, currentMediaItem, nextMediaItem)
    val currentMediaIndex = items.indexOf(currentMediaItem)
    
    return MediaItemsData(items, currentMediaIndex)
}

@Stable
@Composable
private fun getTextColor(playerBackground: PlayerBackgroundStyle): Color {
    return when (playerBackground) {
        PlayerBackgroundStyle.DEFAULT -> MaterialTheme.colorScheme.onBackground
        PlayerBackgroundStyle.GRADIENT, PlayerBackgroundStyle.COLORING, PlayerBackgroundStyle.GLOW, PlayerBackgroundStyle.GLOW_ANIMATED -> Color.White
        else -> Color.White
    }
}

object CanvasArtworkPlaybackCache {
    private const val defaultMaxSize = 256
    private const val PERSIST_FILE = "canvas_artwork_cache.json"
    private const val PERSIST_DEBOUNCE_MS = 2_000L

    private val map = LinkedHashMap<String, CanvasArtwork>(defaultMaxSize, 0.75f, true)
    @Volatile private var maxSize = defaultMaxSize
    @Volatile private var cacheFile: File? = null

    private val persistScope = CoroutineScope(Dispatchers.IO)
    private var persistJob: Job? = null

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }

    private val mapSerializer = MapSerializer(String.serializer(), CanvasArtwork.serializer())

    fun init(context: Context) {
        cacheFile = File(context.filesDir, PERSIST_FILE)
        loadFromDisk()
    }

    @Synchronized
    fun get(mediaId: String): CanvasArtwork? {
        if (maxSize <= 0) return null
        return map[mediaId]
    }

    @Synchronized
    fun put(mediaId: String, artwork: CanvasArtwork) {
        val limit = maxSize
        if (limit <= 0) return
        if (mediaId.isBlank()) return
        map[mediaId] = artwork
        while (map.size > limit) {
            val it = map.entries.iterator()
            if (it.hasNext()) {
                it.next()
                it.remove()
            }
        }
        schedulePersist()
    }

    @Synchronized
    fun remove(mediaId: String) {
        if (map.remove(mediaId) != null) {
            schedulePersist()
        }
    }

    @Synchronized
    fun size(): Int = map.size

    @Synchronized
    fun clear() {
        map.clear()
        schedulePersist()
    }

    @Synchronized
    fun setMaxSize(value: Int) {
        maxSize = value.coerceAtLeast(0)
        if (maxSize == 0) {
            map.clear()
            schedulePersist()
            return
        }
        var evicted = false
        while (map.size > maxSize) {
            val it = map.entries.iterator()
            if (it.hasNext()) {
                it.next()
                it.remove()
                evicted = true
            } else {
                break
            }
        }
        if (evicted) schedulePersist()
    }

    @Synchronized
    private fun loadFromDisk() {
        val file = cacheFile ?: return
        if (!file.exists()) return
        try {
            val raw = file.readText()
            if (raw.isBlank()) return
            val restored = json.decodeFromString(mapSerializer, raw)
            map.clear()
            map.putAll(restored)
            while (maxSize > 0 && map.size > maxSize) {
                val it = map.entries.iterator()
                if (it.hasNext()) {
                    it.next()
                    it.remove()
                } else {
                    break
                }
            }
        } catch (e: Exception) {
            runCatching { file.delete() }
        }
    }

    private fun schedulePersist() {
        persistJob?.cancel()
        persistJob = persistScope.launch {
            delay(PERSIST_DEBOUNCE_MS)
            writeToDisk()
        }
    }

    private fun writeToDisk() {
        val file = cacheFile ?: return
        try {
            val snapshot: Map<String, CanvasArtwork>
            synchronized(this@CanvasArtworkPlaybackCache) {
                snapshot = LinkedHashMap(map)
            }
            val raw = json.encodeToString(mapSerializer, snapshot)
            file.writeText(raw)
        } catch (e: Exception) {
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Thumbnail(
    sliderPositionProvider: () -> Long?,
    modifier: Modifier = Modifier,
    isPlayerExpanded: Boolean = true,
    isLandscape: Boolean = false,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val context = LocalContext.current
    val layoutDirection = LocalLayoutDirection.current

    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val error by playerConnection.error.collectAsState()
    val queueTitle by playerConnection.queueTitle.collectAsState()
    val canSkipPrevious by playerConnection.canSkipPrevious.collectAsState()
    val canSkipNext by playerConnection.canSkipNext.collectAsState()

    val swipeThumbnail by rememberPreference(SwipeThumbnailKey, true)
    val hidePlayerThumbnail by rememberPreference(HidePlayerThumbnailKey, false)
    val cropThumbnailToSquare by rememberPreference(CropThumbnailToSquareKey, false)
    val archiveTuneCanvasEnabled by rememberPreference(M3PlayCanvasKey, false)
    val animatedCoversEnabled by rememberPreference(EnableAnimatedCoversKey, false)
    val disableAnimatedOnMobileData by rememberPreference(DisableAnimatedArtworkOnMobileDataKey, false)
    val animatedCoverResolution by rememberEnumPreference(AnimatedCoverResolutionKey, AnimatedCoverResolution.HIGH_1080)
    val artworkSourcesOrderCsv by rememberPreference(ArtworkSourcesOrderKey, MetrolistArtworkService.DEFAULT_SOURCE_ORDER)
    val artworkSourcesEnabledCsv by rememberPreference(ArtworkSourcesEnabledKey, MetrolistArtworkService.DEFAULT_SOURCES_ENABLED)
    val youtubeCanvasQuality by rememberEnumPreference(YouTubeCanvasQualityKey, YouTubeCanvasQuality.P1080)
    val thumbnailArtworkConfig = remember(
        animatedCoversEnabled,
        disableAnimatedOnMobileData,
        animatedCoverResolution,
        artworkSourcesEnabledCsv,
        youtubeCanvasQuality,
    ) {
        val enabled = MetrolistArtworkService.parseEnabledSources(artworkSourcesEnabledCsv)
        val allowAppleCoverInCard = animatedCoversEnabled && ArtworkSource.APPLE_MUSIC in enabled
        ArtworkFetchConfig(
            canvasEnabled = false,
            animatedCoversEnabled = allowAppleCoverInCard,
            disableOnMobileData = disableAnimatedOnMobileData,
            animatedCoverResolution = animatedCoverResolution,
            sourceOrder = if (allowAppleCoverInCard) listOf(ArtworkSource.APPLE_MUSIC) else emptyList(),
            enabledSources = if (allowAppleCoverInCard) setOf(ArtworkSource.APPLE_MUSIC) else emptySet(),
            youtubeCanvasQuality = youtubeCanvasQuality,
        )
    }
    
    val rawPlayerBackground by rememberEnumPreference(
        key = PlayerBackgroundStyleKey,
        defaultValue = PlayerBackgroundStyle.DEFAULT
    )
    val playerBackground = if (rawPlayerBackground == PlayerBackgroundStyle.LIQUID_GLASS) PlayerBackgroundStyle.DEFAULT else rawPlayerBackground
    val (thumbnailCornerRadius, _) = rememberPreference(
        key = ThumbnailCornerRadiusKey,
        defaultValue = 16f
    )
    
    val textBackgroundColor = getTextColor(playerBackground)
    val thumbnailLazyGridState = rememberLazyGridState()
    
    val mediaItemsData by remember(
        playerConnection.player.currentMediaItemIndex,
        playerConnection.player.shuffleModeEnabled,
        swipeThumbnail,
        mediaMetadata
    ) {
        derivedStateOf { getMediaItems(playerConnection.player, swipeThumbnail) }
    }
    
    val mediaItems = mediaItemsData.items
    val currentMediaIndex = mediaItemsData.currentIndex

    val thumbnailSnapLayoutInfoProvider = remember(thumbnailLazyGridState) {
        ThumbnailSnapLayoutInfoProvider(
            lazyGridState = thumbnailLazyGridState,
            positionInLayout = { layoutSize, itemSize ->
                (layoutSize / 2f - itemSize / 2f)
            },
            velocityThreshold = 1000f
        )
    }

    val currentItem by remember { derivedStateOf { thumbnailLazyGridState.firstVisibleItemIndex } }
    val itemScrollOffset by remember { derivedStateOf { thumbnailLazyGridState.firstVisibleItemScrollOffset } }

    LaunchedEffect(itemScrollOffset) {
        if (!thumbnailLazyGridState.isScrollInProgress || !swipeThumbnail || itemScrollOffset != 0 || currentMediaIndex < 0) return@LaunchedEffect

        if (currentItem > currentMediaIndex && canSkipNext) {
            playerConnection.player.seekToNext()
        } else if (currentItem < currentMediaIndex && canSkipPrevious) {
            playerConnection.player.seekToPreviousMediaItem()
        }
    }

    LaunchedEffect(mediaMetadata, canSkipPrevious, canSkipNext) {
        val index = maxOf(0, currentMediaIndex)
        if (index >= 0 && index < mediaItems.size) {
            try {
                thumbnailLazyGridState.animateScrollToItem(index)
            } catch (e: Exception) {
                thumbnailLazyGridState.scrollToItem(index)
            }
        }
    }

    LaunchedEffect(playerConnection.player.currentMediaItemIndex) {
        val index = mediaItemsData.currentIndex
        if (index >= 0 && index != currentItem) {
            thumbnailLazyGridState.scrollToItem(index)
        }
    }

    var showSeekEffect by remember { mutableStateOf(false) }
    var seekDirection by remember { mutableStateOf("") }

    Box(
        modifier = modifier
    ) {
        AnimatedVisibility(
            visible = error != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .align(Alignment.Center),
        ) {
            error?.let { playbackError ->
                PlaybackError(
                    error = playbackError,
                    retry = {
                        playerConnection.player.prepare()
                        playerConnection.player.play()
                    },
                    mediaTitle = mediaMetadata?.title,
                    mediaId = mediaMetadata?.id,
                )
            }
        }

        AnimatedVisibility(
            visible = error == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .fillMaxSize()
                .then(if (!isLandscape) Modifier.statusBarsPadding() else Modifier),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                
                BoxWithConstraints(
                    contentAlignment = Alignment.Center,
                    modifier = if (isLandscape) {
                        Modifier.weight(1f, false)
                    } else {
                        Modifier.fillMaxSize()
                    }
                ) {
                    val dimensions = remember(maxWidth, maxHeight, isLandscape, thumbnailCornerRadius) {
                        calculateThumbnailDimensions(
                            containerWidth = maxWidth,
                            containerHeight = maxHeight,
                            cornerRadius = thumbnailCornerRadius.dp,
                            isLandscape = isLandscape
                        )
                    }

                    val onSeekCallback = remember {
                        { direction: String, showEffect: Boolean ->
                            seekDirection = direction
                            showSeekEffect = showEffect
                        }
                    }
                    
                    val isScrollEnabled by remember(swipeThumbnail) {
                        derivedStateOf { swipeThumbnail && isPlayerExpanded }
                    }
                    
                    LazyHorizontalGrid(
                        state = thumbnailLazyGridState,
                        rows = GridCells.Fixed(1),
                        flingBehavior = rememberSnapFlingBehavior(thumbnailSnapLayoutInfoProvider),
                        userScrollEnabled = isScrollEnabled,
                        modifier = if (isLandscape) {
                            Modifier.size(dimensions.thumbnailSize + (PlayerHorizontalPadding * 2))
                        } else {
                            Modifier.fillMaxSize()
                        }
                    ) {
                        items(
                            items = mediaItems,
                            key = { item -> 
                                item.mediaId.ifEmpty { "unknown_${item.hashCode()}" }
                            }
                        ) { item ->
                            ThumbnailItem(
                                item = item,
                                dimensions = dimensions,
                                hidePlayerThumbnail = hidePlayerThumbnail,
                                cropAlbumArt = cropThumbnailToSquare,
                                textBackgroundColor = textBackgroundColor,
                                layoutDirection = layoutDirection,
                                onSeek = onSeekCallback,
                                playerConnection = playerConnection,
                                context = context,
                                isLandscape = isLandscape,
                                currentMediaId = mediaMetadata?.id,
                                currentMediaThumbnail = mediaMetadata?.thumbnailUrl,
                                archiveTuneCanvasEnabled = archiveTuneCanvasEnabled,
                                artworkConfig = thumbnailArtworkConfig,
                                disableAnimatedOnMobileData = disableAnimatedOnMobileData,
                                currentMediaTitle = mediaMetadata?.title,
                                currentMediaArtist = mediaMetadata?.artists?.joinToString(", ") { it.name },
                                currentMediaAlbum = mediaMetadata?.album?.title,
                            )
                        }
                    }
                }
            }
        }

        LaunchedEffect(showSeekEffect) {
            if (showSeekEffect) {
                delay(1000)
                showSeekEffect = false
            }
        }

        AnimatedVisibility(
            visible = showSeekEffect,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            SeekEffectOverlay(seekDirection = seekDirection)
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun ThumbnailItem(
    item: MediaItem,
    dimensions: ThumbnailDimensions,
    hidePlayerThumbnail: Boolean,
    cropAlbumArt: Boolean,
    textBackgroundColor: Color,
    layoutDirection: LayoutDirection,
    onSeek: (String, Boolean) -> Unit,
    playerConnection: com.j.m3play.playback.PlayerConnection,
    context: android.content.Context,
    isLandscape: Boolean = false,
    currentMediaId: String? = null,
    currentMediaThumbnail: String? = null,
    archiveTuneCanvasEnabled: Boolean,
    artworkConfig: ArtworkFetchConfig? = null,
    disableAnimatedOnMobileData: Boolean = false,
    currentMediaTitle: String? = null,
    currentMediaArtist: String? = null,
    currentMediaAlbum: String? = null,
) {
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val incrementalSeekSkipEnabled by rememberPreference(SeekExtraSeconds, defaultValue = false)
    var skipMultiplier by remember { mutableIntStateOf(1) }
    var lastTapTime by remember { mutableLongStateOf(0L) }

    val sharedTransitionScope = LocalSharedTransitionScope.current
    val animatedVisibilityScope = LocalAnimatedVisibilityScope.current

    Box(
        modifier = Modifier
            .then(
                if (isLandscape) {
                    Modifier.size(dimensions.thumbnailSize + (PlayerHorizontalPadding * 2))
                } else {
                    Modifier
                        .width(dimensions.itemWidth)
                        .fillMaxSize()
                }
            )
            .padding(horizontal = PlayerHorizontalPadding)
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { offset ->
                        val currentPosition = playerConnection.player.currentPosition
                        val duration = playerConnection.player.duration

                        val now = System.currentTimeMillis()
                        if (incrementalSeekSkipEnabled && now - lastTapTime < 1000) {
                            skipMultiplier++
                        } else {
                            skipMultiplier = 1
                        }
                        lastTapTime = now

                        val skipAmount = 5000 * skipMultiplier

                        val isLeftSide = (layoutDirection == LayoutDirection.Ltr && offset.x < size.width / 2) || (layoutDirection == LayoutDirection.Rtl && offset.x > size.width / 2)

                        if (isLeftSide) {
                            playerConnection.player.seekTo((currentPosition - skipAmount).coerceAtLeast(0))
                            onSeek(context.getString(R.string.seek_backward_dynamic, skipAmount / 1000), true)
                        } else {
                            playerConnection.player.seekTo((currentPosition + skipAmount).coerceAtMost(duration))
                            onSeek(context.getString(R.string.seek_forward_dynamic, skipAmount / 1000), true)
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        val playerSharedScope = LocalPlayerArtworkSharedScope.current
        val playerAnimScope = LocalPlayerArtworkAnimatedScope.current
        val albumArtShape = RoundedCornerShape(dimensions.cornerRadius)
        val usePlayerSharedArt =
            item.mediaId == currentMediaId &&
                playerSharedScope != null &&
                playerAnimScope != null

        Box(
            modifier = Modifier
                .then(
                    if (usePlayerSharedArt) {
                        with(playerSharedScope!!) {
                            Modifier.sharedElement(
                                sharedContentState = rememberSharedContentState(key = PLAYER_ALBUM_ART_SHARED_KEY),
                                animatedVisibilityScope = playerAnimScope!!,
                                boundsTransform = PlayerAlbumArtBoundsTransform,
                                clipInOverlayDuringTransition = OverlayClip(albumArtShape),
                            )
                        }
                    } else {
                        Modifier
                    }
                )
                .size(dimensions.thumbnailSize)
                .clip(albumArtShape)
        ) {
            if (hidePlayerThumbnail) {
                HiddenThumbnailPlaceholder(textBackgroundColor = textBackgroundColor)
            } else {
                val artworkUriToUse = if (item.mediaId == currentMediaId && !currentMediaThumbnail.isNullOrBlank()) {
                    currentMediaThumbnail
                } else {
                    item.mediaMetadata.artworkUri?.toString()
                }

                var imageModifier: Modifier = Modifier
                if (!usePlayerSharedArt && sharedTransitionScope != null && animatedVisibilityScope != null) {
                    with(sharedTransitionScope) {
                        imageModifier = Modifier.sharedElement(
                            sharedContentState = rememberSharedContentState(key = "image_${item.mediaId}"),
                            animatedVisibilityScope = animatedVisibilityScope,
                            boundsTransform = { _, _ -> spring(dampingRatio = 0.8f, stiffness = 300f) }
                        )
                    }
                }

                ThumbnailImage(
                    artworkUri = artworkUriToUse,
                    cropArtwork = cropAlbumArt,
                    modifier = imageModifier
                )
            }
            
            val effectiveArtworkConfig = artworkConfig ?: remember(archiveTuneCanvasEnabled, disableAnimatedOnMobileData) {
                ArtworkFetchConfig(
                    canvasEnabled = archiveTuneCanvasEnabled,
                    animatedCoversEnabled = false,
                    disableOnMobileData = disableAnimatedOnMobileData,
                    animatedCoverResolution = AnimatedCoverResolution.HIGH_1080,
                    sourceOrder = MetrolistArtworkService.parseSourceOrder(MetrolistArtworkService.DEFAULT_SOURCE_ORDER),
                    enabledSources = MetrolistArtworkService.parseEnabledSources(MetrolistArtworkService.DEFAULT_SOURCES_ENABLED),
                    youtubeCanvasQuality = YouTubeCanvasQuality.P1080,
                )
            }
            val shouldAnimateCanvas = effectiveArtworkConfig.isAnyEnabled && item.mediaId.isNotBlank() && item.mediaId == currentMediaId

            if (shouldAnimateCanvas) {
                var canvasArtwork by remember(item.mediaId, effectiveArtworkConfig.cacheKey, disableAnimatedOnMobileData) {
                    mutableStateOf<CanvasArtwork?>(null)
                }

                LaunchedEffect(
                    item.mediaId,
                    currentMediaTitle,
                    currentMediaArtist,
                    currentMediaAlbum,
                    effectiveArtworkConfig.cacheKey,
                    disableAnimatedOnMobileData,
                ) {
                    if (disableAnimatedOnMobileData && MetrolistArtworkService.isOnMobileData(context)) {
                        canvasArtwork = null
                        return@LaunchedEffect
                    }
                    val songTitleRaw = currentMediaTitle?.takeIf { it.isNotBlank() }
                        ?: item.mediaMetadata.title?.toString().orEmpty()
                    val artistNameRaw = currentMediaArtist?.takeIf { it.isNotBlank() }
                        ?: item.mediaMetadata.artist?.toString().orEmpty()
                    val albumNameRaw = currentMediaAlbum?.takeIf { it.isNotBlank() }
                        ?: item.mediaMetadata.albumTitle?.toString()

                    val fetched = MetrolistArtworkService.resolveTrackArtwork(
                        context = context,
                        mediaId = item.mediaId,
                        songTitle = songTitleRaw,
                        artistName = artistNameRaw,
                        albumName = albumNameRaw,
                        preferTall = false,
                        config = effectiveArtworkConfig,
                    )
                    canvasArtwork = fetched
                    if (fetched != null) {
                        CanvasArtworkPlaybackCache.put(item.mediaId, fetched)
                    }
                }

                canvasArtwork?.let { artwork ->
                    CanvasArtworkPlayer(
                        primaryUrl = artwork.animated,
                        fallbackUrl = artwork.videoUrl,
                        isPlaying = isPlaying,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

@Composable
private fun HiddenThumbnailPlaceholder(
    textBackgroundColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_app_logo),
            contentDescription = stringResource(R.string.hide_player_thumbnail),
            tint = textBackgroundColor.copy(alpha = 0.7f),
            modifier = Modifier.size(120.dp)
        )
    }
}

@Composable
private fun ThumbnailImage(
    artworkUri: String?,
    cropArtwork: Boolean,
    modifier: Modifier = Modifier
) {
    val highResUri = remember(artworkUri) { highResArtworkUrl(artworkUri) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(highResUri ?: artworkUri) 
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .networkCachePolicy(CachePolicy.ENABLED)
                .build(),
            contentDescription = null,
            contentScale = ContentScale.Crop, 
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun SeekEffectOverlay(
    seekDirection: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = seekDirection,
        color = Color.White,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
            .padding(8.dp)
    )
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun CanvasArtworkPlayer(
    primaryUrl: String?,
    fallbackUrl: String?,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    onVideoReadyChanged: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current.applicationContext
    val primary = primaryUrl?.takeIf { it.isNotBlank() }
    val fallback = fallbackUrl?.takeIf { it.isNotBlank() }
    val initial = primary ?: fallback ?: return
    var currentUrl by remember(initial) { mutableStateOf(initial) }
    var isVideoReady by remember(initial) { mutableStateOf(false) }
    var textureViewRef by remember(initial) { mutableStateOf<android.view.TextureView?>(null) }
    val currentIsPlaying by rememberUpdatedState(isPlaying)
    LaunchedEffect(initial, isVideoReady) { onVideoReadyChanged(isVideoReady) }

    val okHttpClient = remember(YouTube.streamProxy, YouTube.proxy) {
        getSharedCanvasOkHttpClient()
    }
    val okHttpDataSourceFactory = remember(okHttpClient) {
        OkHttpDataSource.Factory(okHttpClient)
    }
    val isYouTubeInitial = initial.contains("googlevideo.com", ignoreCase = true)
    val mediaSourceFactory = remember(context, okHttpClient, okHttpDataSourceFactory, isYouTubeInitial) {
        if (isYouTubeInitial) {
            DefaultMediaSourceFactory(DefaultDataSource.Factory(context, okHttpDataSourceFactory))
        } else {
            CanvasCacheManager.getMediaSourceFactory(context, okHttpClient)
        }
    }

    val exoPlayer = remember(initial) {
        val trackSelector = DefaultTrackSelector(context).apply {
            parameters = buildUponParameters()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(4_000, 15_000, 400, 900)
            .setTargetBufferBytes(8 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()
        ExoPlayer.Builder(context)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
            .apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                        .build(),
                    false,
                )
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ONE
                playWhenReady = isPlaying
            }
    }

    LaunchedEffect(isPlaying) { exoPlayer.playWhenReady = isPlaying }

    DisposableEffect(exoPlayer, primary, fallback) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                Log.w("SpotifyCanvas", "CanvasArtworkPlayer error (${error.errorCodeName}) for $currentUrl", error)
                val next = if (currentUrl == primary && fallback != primary) fallback else null
                if (!next.isNullOrBlank()) {
                    currentUrl = next
                    isVideoReady = false
                }
            }
            override fun onRenderedFirstFrame() { isVideoReady = true }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && exoPlayer.videoSize.width > 0) {
                    isVideoReady = true
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    LaunchedEffect(currentUrl, exoPlayer) {
        val normalized = currentUrl.trim()
        val lowerUrl = normalized.lowercase()
        val isYouTubeVideo = lowerUrl.contains("googlevideo.com")

        isVideoReady = false
        exoPlayer.stop()

        if (isYouTubeVideo) {
            val cachedFile = withContext(Dispatchers.IO) {
                YouTubeCanvasClipMuxer.getCachedClipFile(context, normalized)
            }
            if (cachedFile != null && cachedFile.exists() && cachedFile.length() > 0L) {
                exoPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(cachedFile)))
                exoPlayer.repeatMode = Player.REPEAT_MODE_ONE
                exoPlayer.prepare()
                exoPlayer.playWhenReady = currentIsPlaying
            } else {
                // Start playback IMMEDIATELY on a smooth 12s highlight window (no waiting for mux),
                // while muxing the 4x 3s highlight clips in the background and swapping seamlessly when ready.
                val durMs = YouTubeCanvasClipMuxer.parseDurationMsFromUrl(normalized)
                val immediateItem = MediaItem.Builder().setUri(normalized).apply {
                    if (durMs != null && durMs > 28_000L) {
                        val startMs = (durMs * 0.24).toLong()
                        val endMs = (startMs + 12_000L).coerceAtMost(durMs - 2_000L)
                        if (endMs > startMs + 3_000L) {
                            setClippingConfiguration(
                                MediaItem.ClippingConfiguration.Builder()
                                    .setStartPositionMs(startMs)
                                    .setEndPositionMs(endMs)
                                    .build()
                            )
                        }
                    }
                }.build()
                exoPlayer.setMediaItem(immediateItem)
                exoPlayer.repeatMode = Player.REPEAT_MODE_ONE
                exoPlayer.prepare()
                exoPlayer.playWhenReady = currentIsPlaying

                launch {
                    val preparedFile = YouTubeCanvasClipMuxer.prepareClips(
                        context = context,
                        url = normalized,
                        dataSourceFactory = okHttpDataSourceFactory,
                    )
                    if (preparedFile != null && preparedFile.exists() && preparedFile.length() > 0L) {
                        exoPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(preparedFile)))
                        exoPlayer.repeatMode = Player.REPEAT_MODE_ONE
                        exoPlayer.prepare()
                        exoPlayer.playWhenReady = currentIsPlaying
                    }
                }
            }
        } else {
            val mimeType = if (lowerUrl.contains(".m3u8")) MimeTypes.APPLICATION_M3U8 else null
            val mediaItem = MediaItem.Builder().setUri(normalized).apply {
                if (mimeType != null) setMimeType(mimeType)
            }.build()
            exoPlayer.setMediaItem(mediaItem)
            exoPlayer.repeatMode = Player.REPEAT_MODE_ONE
            exoPlayer.prepare()
            exoPlayer.playWhenReady = currentIsPlaying
        }
    }

    // Metrolist-style baked-in cinema letterbox detection: smoothly zooms out black bars
    // on widescreen YouTube music videos (e.g. 21:9 encoded in 16:9) without distorting normal videos.
    LaunchedEffect(currentUrl, textureViewRef, isVideoReady, isPlaying) {
        val tv = textureViewRef ?: return@LaunchedEffect
        val isYouTubeVideo = currentUrl.trim().lowercase().contains("googlevideo.com")
        if (!isYouTubeVideo || !isVideoReady) {
            tv.animate().cancel()
            tv.scaleX = 1f
            tv.scaleY = 1f
            return@LaunchedEffect
        }
        var appliedZoom = tv.scaleX.takeIf { it in 1f..1.6f } ?: 1f
        val sampleDelays = longArrayOf(120L, 480L, 900L, 2_000L)
        var step = 0
        while (true) {
            delay(sampleDelays[step.coerceAtMost(sampleDelays.lastIndex)])
            step++
            if (!isPlaying || !tv.isAvailable || tv.width <= 0 || tv.height <= 0) continue
            val sample = runCatching { tv.getBitmap(48, 48) }.getOrNull() ?: continue
            val detected = try {
                detectCanvasLetterboxZoom(sample)
            } finally {
                sample.recycle()
            }
            if (detected != null && abs(detected - appliedZoom) > 0.04f) {
                appliedZoom = detected
                tv.pivotX = tv.width / 2f
                tv.pivotY = tv.height / 2f
                tv.animate()
                    .scaleX(appliedZoom)
                    .scaleY(appliedZoom)
                    .setDuration(220L)
                    .start()
            }
        }
    }

    DisposableEffect(exoPlayer) { onDispose { exoPlayer.release() } }

    val alpha by animateFloatAsState(
        targetValue = if (isVideoReady) 1f else 0f,
        animationSpec = tween(260),
        label = "",
    )

    key(exoPlayer) {
        AndroidView(
            factory = { viewContext ->
                val textureView = android.view.TextureView(viewContext).apply {
                    layoutParams = android.view.ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
                    isOpaque = false
                }
                textureViewRef = textureView
                PlayerView(viewContext).apply {
                    layoutParams = android.view.ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
                    player = exoPlayer
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                    clipChildren = true
                    clipToPadding = true
                    clipToOutline = true
                    outlineProvider = android.view.ViewOutlineProvider.BOUNDS

                    val surfaceParent = this.videoSurfaceView?.parent as? android.view.ViewGroup
                    if (surfaceParent != null) {
                        surfaceParent.clipChildren = true
                        surfaceParent.clipToPadding = true
                        val index = surfaceParent.indexOfChild(this.videoSurfaceView)
                        surfaceParent.removeView(this.videoSurfaceView)
                        surfaceParent.addView(textureView, index)
                    }
                    tag = textureView
                    exoPlayer.setVideoTextureView(textureView)
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                    (view.tag as? android.view.TextureView)?.let { tv ->
                        textureViewRef = tv
                        exoPlayer.setVideoTextureView(tv)
                    }
                }
            },
            modifier = modifier.clipToBounds().alpha(alpha),
        )
    }
}

private fun detectCanvasLetterboxZoom(bitmap: Bitmap): Float? {
    val w = bitmap.width
    val h = bitmap.height
    if (w < 8 || h < 12) return null

    fun isDarkRow(y: Int): Boolean {
        var darkCount = 0
        for (x in 0 until w) {
            val px = bitmap.getPixel(x, y)
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            val maxCh = max(r, max(g, b))
            val luma = (r * 77 + g * 150 + b * 29) shr 8
            if (luma <= 18 && maxCh <= 28) darkCount++
        }
        return darkCount >= (w * 9) / 10
    }

    var topBars = 0
    while (topBars < h / 2 && isDarkRow(topBars)) topBars++

    var bottomBars = 0
    while (bottomBars < h / 2 && isDarkRow(h - 1 - bottomBars)) bottomBars++

    val totalDarkFrac = (topBars + bottomBars).toFloat() / h.toFloat()
    // Ignore near-black transition frames so we don't falsely zoom during fade-to-black scenes.
    if (totalDarkFrac > 0.56f) return null

    val maxBarFrac = max(topBars, bottomBars).toFloat() / h.toFloat()
    if (maxBarFrac < 0.035f) return 1f

    val contentFrac = (1f - 2f * maxBarFrac).coerceAtLeast(0.55f)
    return ((1f / contentFrac) * 1.04f).coerceIn(1f, 1.55f)
}

@Volatile
private var sharedCanvasOkHttpPair: Pair<java.net.Proxy?, OkHttpClient>? = null

private fun getSharedCanvasOkHttpClient(): OkHttpClient {
    val activeProxy = YouTube.streamProxy ?: YouTube.proxy
    sharedCanvasOkHttpPair?.let { (proxy, client) ->
        if (proxy == activeProxy) return client
    }
    val client = OkHttpClient.Builder()
        .proxy(activeProxy)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val request = chain.request()
            val host = request.url.host
            val isYouTubeMediaHost = host.endsWith("googlevideo.com") ||
                host.endsWith("googleusercontent.com") ||
                host.endsWith("youtube.com") ||
                host.endsWith("ytimg.com")
            if (!isYouTubeMediaHost) return@addInterceptor chain.proceed(request)
            val clientParam = request.url.queryParameter("c")?.trim().orEmpty()
            val userAgent = StreamClientUtils.resolveUserAgent(clientParam)
            val originReferer = StreamClientUtils.resolveOriginReferer(clientParam)
            val builder = request.newBuilder().header("User-Agent", userAgent)
            originReferer.origin?.let { builder.header("Origin", it) }
            originReferer.referer?.let { builder.header("Referer", it) }
            chain.proceed(builder.build())
        }
        .build()
    sharedCanvasOkHttpPair = activeProxy to client
    return client
}

private fun normalizeCanvasSongTitle(raw: String): String = raw.replace(Regex("\\s*\\[[^]]*]"), "").replace(Regex("\\s*\\((?:feat\\.?|ft\\.?|featuring|with)\\b[^)]*\\)", RegexOption.IGNORE_CASE), "").replace(Regex("\\s*\\((?:official\\s*)?(?:music\\s*)?(?:video|mv|lyrics?|audio|visualizer|live|remaster(?:ed)?|version|edit|mix|remix)[^)]*\\)", RegexOption.IGNORE_CASE), "").replace(Regex("\\s*-\\s*(?:official\\s*)?(?:music\\s*)?(?:video|mv|lyrics?|audio|visualizer|live|remaster(?:ed)?|version|edit|mix|remix)\\b.*$", RegexOption.IGNORE_CASE), "").replace(Regex("\\s+"), " ").trim().trim('-').trim()
private fun normalizeCanvasArtistName(raw: String): String = raw.split(Regex("(?:\\s*,\\s*|\\s*&\\s*|\\s+×\\s+|\\s+x\\s+|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\bwith\\b)", RegexOption.IGNORE_CASE), limit = 2).firstOrNull().orEmpty().replace(Regex("\\s+"), " ").trim()

@ExperimentalFoundationApi
fun ThumbnailSnapLayoutInfoProvider(
    lazyGridState: LazyGridState,
    positionInLayout: (layoutSize: Float, itemSize: Float) -> Float = { layoutSize, itemSize -> (layoutSize / 2f - itemSize / 2f) },
    velocityThreshold: Float = 1000f,
): SnapLayoutInfoProvider = object : SnapLayoutInfoProvider {
    private val layoutInfo: LazyGridLayoutInfo get() = lazyGridState.layoutInfo
    override fun calculateApproachOffset(velocity: Float, decayOffset: Float): Float = 0f
    override fun calculateSnapOffset(velocity: Float): Float {
        val bounds = calculateSnappingOffsetBounds()
        return if (abs(velocity) < velocityThreshold) {
            if (abs(bounds.start) < abs(bounds.endInclusive)) bounds.start else bounds.endInclusive
        } else {
            when {
                velocity < 0 -> bounds.start
                velocity > 0 -> bounds.endInclusive
                else -> 0f
            }
        }
    }
    fun calculateSnappingOffsetBounds(): ClosedFloatingPointRange<Float> {
        var lowerBoundOffset = Float.NEGATIVE_INFINITY
        var upperBoundOffset = Float.POSITIVE_INFINITY
        layoutInfo.visibleItemsInfo.fastForEach { item ->
            val containerSize = layoutInfo.viewportSize.width - layoutInfo.beforeContentPadding - layoutInfo.afterContentPadding
            val offset = item.offset.x.toFloat() - positionInLayout(containerSize.toFloat(), item.size.width.toFloat())
            if (offset <= 0 && offset > lowerBoundOffset) lowerBoundOffset = offset
            if (offset >= 0 && offset < upperBoundOffset) upperBoundOffset = offset
        }
        return lowerBoundOffset.rangeTo(upperBoundOffset)
    }
}
