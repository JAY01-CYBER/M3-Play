/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * Full-screen artwork bleed engine ported from Metrolist (GPL-3.0).
 */

package com.j.m3play.ui.player

import com.j.m3play.utils.rememberPreference

import com.j.m3play.utils.rememberEnumPreference

import com.j.m3play.utils.MetrolistArtworkService

import com.j.m3play.utils.ArtworkFetchConfig

import com.j.m3play.constants.YouTubeCanvasQualityKey

import com.j.m3play.constants.YouTubeCanvasQuality

import com.j.m3play.constants.M3PlayCanvasKey

import com.j.m3play.constants.EnableAnimatedCoversKey

import com.j.m3play.constants.DisableAnimatedArtworkOnMobileDataKey

import com.j.m3play.constants.ArtworkSourcesOrderKey

import com.j.m3play.constants.ArtworkSourcesEnabledKey

import com.j.m3play.constants.AnimatedCoverResolutionKey

import com.j.m3play.constants.AnimatedCoverResolution

import androidx.core.view.WindowInsetsCompat

import androidx.compose.ui.platform.LocalView

import androidx.compose.ui.unit.Constraints

import androidx.compose.ui.layout.layout

import androidx.compose.ui.graphics.graphicsLayer

import androidx.compose.ui.graphics.CompositingStrategy

import androidx.compose.ui.graphics.BlendMode

import androidx.compose.ui.draw.drawWithContent

import com.j.m3play.canvas.MonochromeApiCanvas

import com.j.m3play.canvas.MonochromeAlbumCanvas

import com.j.m3play.canvas.CanvasArtwork

import androidx.compose.foundation.layout.fillMaxHeight

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random
import androidx.compose.ui.graphics.Canvas as GraphicsCanvas

private const val CROSSFADE_DURATION_MS = 350
private const val WIDE_ARTWORK_MIN_ASPECT = 1.35f

private val BLUR_RADII = floatArrayOf(0f, 1f, 2f, 3.5f, 5.5f, 8f, 11f, 15f, 20f, 27f, 36f, 48f, 63f, 82f, 105f, 135f, 170f, 210f, 250f)
private const val REFERENCE_WIDTH = 1080f
private const val BLUR_START = 0.84f
private const val BLUR_END = 1.45f

private const val BLUR_CURVE = 1.8f
private const val BLUR_PASSES = 3
private const val TONE_START = 0.90f
private const val TONE_SPAN = 0.95f
private const val TONE_STRENGTH = 0.90f
private const val SHADOW_LOW = 0.10f
private const val SHADOW_HIGH = 0.45f

private const val DETAIL_HEIGHT = 0.40f
private const val SOFT_DIVISOR = 4

private const val HALF_RES_SIGMA = 4f
private const val QUARTER_RES_SIGMA = 8f
private const val GRAIN_TILE = 64
private const val GRAIN_ALPHA = 3
private const val BLEED_CACHE_SIZE = 4

private const val SCRIM_FADE = 0.20f
private const val SCRIM_TEXT_ALPHA = 0.62f
private const val SCRIM_BOTTOM_ALPHA = 0.82f
private const val SCRIM_TOP_ALPHA = 0.45f
private const val SCRIM_TOP_REACH = 1.5f
private const val SCRIM_DARKEN = 0.55f
private const val SCRIM_STOPS = 12

private const val BLEED_SOURCE = 0.18f
private const val CROSSFADE_ROWS = 48

private const val COVER_HEIGHT_FRACTION = 0.64f
private const val MAX_COVER_ZOOM = 1.6f
private const val TOP_BLUR_RATE = 3f

private data class BleedKey(
    val url: String,
    val container: IntSize,
    val topRows: Int,
)

private class FullscreenBleed(
    val tone: Color,
    val preview: ImageBitmap?,
    val detail: ImageBitmap?,
    val soft: ImageBitmap?,
    val sourceWidth: Int,
    val topPreview: ImageBitmap?,
    val top: ImageBitmap?,
)

private val bleedCache = LinkedHashMap<BleedKey, FullscreenBleed>()
private val bleedRenderMutex = Mutex()

private fun pixelsToImageBitmap(pixels: IntArray, width: Int, height: Int): ImageBitmap {
    val safeW = width.coerceAtLeast(1)
    val safeH = height.coerceAtLeast(1)
    return Bitmap.createBitmap(pixels, safeW, safeH, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private val grainBrush: ShaderBrush by lazy {
    val random = Random(0)
    val pixels = IntArray(GRAIN_TILE * GRAIN_TILE) { (GRAIN_ALPHA shl 24) or if (random.nextBoolean()) 0xFFFFFF else 0 }
    ShaderBrush(ImageShader(pixelsToImageBitmap(pixels, GRAIN_TILE, GRAIN_TILE), TileMode.Repeated, TileMode.Repeated))
}

private class BleedLayout(
    viewport: IntSize,
    topInset: Int,
    artWidth: Int,
    artHeight: Int,
) {
    val inset = topInset.coerceIn(0, (viewport.height / 4).coerceAtLeast(0))
    private val coverHeight = viewport.width * artHeight / artWidth.toFloat()
    private val zoom = ((viewport.height * COVER_HEIGHT_FRACTION - inset) / coverHeight).coerceIn(1f, MAX_COVER_ZOOM)
    val displayWidth = (viewport.width * zoom).roundToInt().coerceAtLeast(1)
    val displayArtHeight = (displayWidth * artHeight / artWidth.toFloat()).roundToInt().coerceAtLeast(1)
    val renderScale = min(1f, REFERENCE_WIDTH / maxOf(displayWidth, viewport.height, displayArtHeight).coerceAtLeast(1))
    val topRows = (inset * renderScale / SOFT_DIVISOR).roundToInt() * SOFT_DIVISOR
    val container =
        IntSize(
            (displayWidth * renderScale).roundToInt().coerceAtLeast(1),
            ((viewport.height * renderScale).roundToInt() - topRows).coerceAtLeast(1),
        )
    val displayScale = displayWidth / container.width.toFloat()
    val coverTop = topRows * displayScale
}

private const val VIDEO_TOP_FADE_FRACTION = 0.05f
private const val VIDEO_BOTTOM_FADE_FRACTION = 0.14f

private fun fullscreenCoverRect(
    viewport: IntSize,
    topInset: Int,
    artWidth: Int,
    artHeight: Int,
): Rect {
    val layout = BleedLayout(viewport, topInset, artWidth.coerceAtLeast(1), artHeight.coerceAtLeast(1))
    val left = (viewport.width - layout.displayWidth) / 2f
    return Rect(left, layout.coverTop, left + layout.displayWidth, layout.coverTop + layout.displayArtHeight)
}

private fun fullscreenTextTop(textBounds: Rect?, height: Float): Float =
    textBounds?.takeUnless { it.isEmpty }?.top ?: (height * COVER_HEIGHT_FRACTION)

private fun normalizeFullscreenCanvasSongTitle(raw: String): String =
    raw.replace(Regex("\\s*\\[[^]]*]"), "")
        .replace(Regex("\\s*\\((?:feat\\.?|ft\\.?|featuring|with)\\b[^)]*\\)", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\s*\\((?:official\\s*)?(?:music\\s*)?(?:video|mv|lyrics?|audio|visualizer|live|remaster(?:ed)?|version|edit|mix|remix)[^)]*\\)", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\s*-\\s*(?:official\\s*)?(?:music\\s*)?(?:video|mv|lyrics?|audio|visualizer|live|remaster(?:ed)?|version|edit|mix|remix)\\b.*$", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\s+"), " ")
        .trim()
        .trim('-')
        .trim()

private fun normalizeFullscreenCanvasArtistName(raw: String): String =
    raw.split(Regex("(?:\\s*,\\s*|\\s*&\\s*|\\s+×\\s+|\\s+x\\s+|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\bwith\\b)", RegexOption.IGNORE_CASE), limit = 2)
        .firstOrNull()
        .orEmpty()
        .replace(Regex("\\s+"), " ")
        .trim()

@Composable
fun FullscreenArtworkBackground(
    thumbnailUrl: String?,
    isLandscape: Boolean,
    textBounds: Rect?,
    canvasEnabled: Boolean = false,
    mediaId: String? = null,
    songTitle: String? = null,
    artistName: String? = null,
    albumName: String? = null,
    isPlaying: Boolean = false,
    actionsAtBottom: Boolean = true,
    immersivePlayer: Boolean = false,
    preloadedCanvas: CanvasArtwork? = null,
    onCanvasVideoReadyChanged: (Boolean) -> Unit = {},
    canvasOnly: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val density = LocalDensity.current

    // Read static status-bar height once so toggling immersive mode or collapsing the sheet
    // never animates topInset and never re-triggers CPU blur passes mid-animation.
    val staticStatusBarPx = remember(view) {
        val fromInsets = view.rootWindowInsets?.let {
            WindowInsetsCompat.toWindowInsetsCompat(it, view)
                .getInsetsIgnoringVisibility(WindowInsetsCompat.Type.statusBars())
                .top
        } ?: 0
        if (fromInsets > 0) {
            fromInsets
        } else {
            val resId = view.resources.getIdentifier("status_bar_height", "dimen", "android")
            if (resId > 0) view.resources.getDimensionPixelSize(resId) else 0
        }
    }
    val topBarExtraPx = with(density) { (if (actionsAtBottom) 0.dp else 56.dp).roundToPx() }
    val topInset = (if (immersivePlayer) 0 else staticStatusBarPx) + topBarExtraPx

    val context = LocalContext.current
    val canvasToggleEnabled by rememberPreference(M3PlayCanvasKey, false)
    val animatedCoversEnabled by rememberPreference(EnableAnimatedCoversKey, false)
    val disableOnMobileData by rememberPreference(DisableAnimatedArtworkOnMobileDataKey, false)
    val animatedCoverResolution by rememberEnumPreference(AnimatedCoverResolutionKey, AnimatedCoverResolution.HIGH_1080)
    val sourcesOrderCsv by rememberPreference(ArtworkSourcesOrderKey, MetrolistArtworkService.DEFAULT_SOURCE_ORDER)
    val sourcesEnabledCsv by rememberPreference(ArtworkSourcesEnabledKey, MetrolistArtworkService.DEFAULT_SOURCES_ENABLED)
    val youtubeCanvasQuality by rememberEnumPreference(YouTubeCanvasQualityKey, YouTubeCanvasQuality.P1080)

    val artworkConfig = remember(
        canvasEnabled,
        canvasToggleEnabled,
        animatedCoversEnabled,
        disableOnMobileData,
        animatedCoverResolution,
        sourcesOrderCsv,
        sourcesEnabledCsv,
        youtubeCanvasQuality,
    ) {
        ArtworkFetchConfig(
            canvasEnabled = canvasEnabled && canvasToggleEnabled,
            animatedCoversEnabled = animatedCoversEnabled,
            disableOnMobileData = disableOnMobileData,
            animatedCoverResolution = animatedCoverResolution,
            sourceOrder = MetrolistArtworkService.parseSourceOrder(sourcesOrderCsv),
            enabledSources = MetrolistArtworkService.parseEnabledSources(sourcesEnabledCsv),
            youtubeCanvasQuality = youtubeCanvasQuality,
        )
    }

    var canvasArtwork by remember(mediaId, artworkConfig.cacheKey, disableOnMobileData, preloadedCanvas) {
        mutableStateOf<CanvasArtwork?>(preloadedCanvas)
    }

    LaunchedEffect(mediaId, songTitle, artistName, albumName, artworkConfig.cacheKey, disableOnMobileData, preloadedCanvas) {
        if (preloadedCanvas != null) {
            canvasArtwork = preloadedCanvas
            return@LaunchedEffect
        }
        if (!artworkConfig.isAnyEnabled || mediaId.isNullOrBlank()) {
            canvasArtwork = null
            return@LaunchedEffect
        }
        if (disableOnMobileData && MetrolistArtworkService.isOnMobileData(context)) {
            canvasArtwork = null
            return@LaunchedEffect
        }
        val fetched = MetrolistArtworkService.resolveTrackArtwork(
            context = context,
            mediaId = mediaId,
            songTitle = songTitle.orEmpty(),
            artistName = artistName.orEmpty(),
            albumName = albumName,
            preferTall = true,
            config = artworkConfig,
        )
        canvasArtwork = fetched
        if (fetched != null) {
            CanvasArtworkPlaybackCache.put(mediaId, fetched)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clipToBounds(),
    ) {
        val viewport = with(density) { IntSize(maxWidth.roundToPx(), maxHeight.roundToPx()) }
        val activeArtwork = if (!canvasOnly) rememberFullscreenArtworkBitmap(thumbnailUrl.orEmpty()) else null

        if (!canvasOnly) AnimatedContent(
            targetState = thumbnailUrl.orEmpty(),
            transitionSpec = {
                fadeIn(tween(CROSSFADE_DURATION_MS)) togetherWith fadeOut(tween(CROSSFADE_DURATION_MS))
            },
            label = "fullscreenArtworkCrossfade",
        ) { currentUrl ->
            val artworkBitmap = if (currentUrl == thumbnailUrl.orEmpty()) {
                activeArtwork
            } else {
                rememberFullscreenArtworkBitmap(currentUrl)
            }
            if (artworkBitmap == null) {
                Box(Modifier.fillMaxSize().background(Color.Black))
            } else if (isLandscape) {
                LandscapeFullscreenArtwork(artwork = artworkBitmap)
            } else if (artworkBitmap.width <= artworkBitmap.height * WIDE_ARTWORK_MIN_ASPECT) {
                FullscreenArtworkBleed(
                    url = currentUrl,
                    artwork = artworkBitmap,
                    viewport = viewport,
                    topInset = topInset,
                    textBounds = textBounds.takeIf { currentUrl == thumbnailUrl },
                )
            } else {
                WideFullscreenArtwork(
                    artwork = artworkBitmap,
                    textBounds = textBounds.takeIf { currentUrl == thumbnailUrl },
                    maxHeightDp = maxHeight,
                )
            }
        }

        val activeCanvas = canvasArtwork
        LaunchedEffect(activeCanvas) {
            if (activeCanvas == null) {
                onCanvasVideoReadyChanged(false)
            }
        }
        if (canvasEnabled && activeCanvas != null) {
            if (isLandscape) {
                CanvasArtworkPlayer(
                    primaryUrl = activeCanvas.animated,
                    fallbackUrl = activeCanvas.videoUrl,
                    isPlaying = isPlaying,
                    onVideoReadyChanged = onCanvasVideoReadyChanged,
                    modifier = Modifier
                        .fillMaxWidth(0.58f)
                        .fillMaxHeight()
                        .align(Alignment.CenterStart),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                0.0f to Color.Black.copy(alpha = 0.10f),
                                0.34f to Color.Black.copy(alpha = 0.22f),
                                0.56f to Color.Black.copy(alpha = 0.92f),
                                1.0f to Color.Black.copy(alpha = 0.96f),
                            )
                        ),
                )
            } else if (viewport.width > 0 && viewport.height > 0) {
                var canvasTone by remember(thumbnailUrl) { mutableStateOf(Color(0xFF141414)) }
                LaunchedEffect(thumbnailUrl, activeArtwork) {
                    val bmp = activeArtwork ?: return@LaunchedEffect
                    val extracted = withContext(Dispatchers.Default) {
                        val pixels = bmp.downscaled(32, 32)
                        Color(bleedTone(pixels))
                    }
                    canvasTone = extracted
                }

                var isCanvasVideoReady by remember(activeCanvas.animated, activeCanvas.videoUrl) {
                    mutableStateOf(false)
                }
                val overlayAlpha by animateFloatAsState(
                    targetValue = if (isCanvasVideoReady) 1f else 0f,
                    animationSpec = tween(300),
                    label = "canvasOverlayAlpha",
                )

                val textTop = fullscreenTextTop(textBounds, viewport.height.toFloat())
                // Start Canvas at y = 0 (no top horizontal seam when immersive is OFF) and
                // size it to just below textTop so it never over-zooms to 100% height.
                val canvasHeightPx = (textTop + viewport.height * 0.12f)
                    .coerceIn(viewport.height * 0.58f, viewport.height.toFloat())
                    .roundToInt()
                val canvasHeightDp = with(density) { canvasHeightPx.toDp() }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(canvasHeightDp)
                        .align(Alignment.TopCenter)
                        .clipToBounds(),
                ) {
                    CanvasArtworkPlayer(
                        primaryUrl = activeCanvas.animated,
                        fallbackUrl = activeCanvas.videoUrl,
                        isPlaying = isPlaying,
                        onVideoReadyChanged = { ready ->
                            isCanvasVideoReady = ready
                            onCanvasVideoReadyChanged(ready)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Seamless album-tone scrim over Canvas: reaches 100% solid BEFORE canvasHeightPx
                // so a sharp horizontal bottom line can never appear regardless of GPU/TextureView state.
                Canvas(Modifier.fillMaxSize()) {
                    if (overlayAlpha <= 0.001f) return@Canvas
                    val scrimBase = lerp(canvasTone, Color.Black, SCRIM_DARKEN)
                    val bottomDeep = lerp(scrimBase, Color.Black, 0.30f)

                    val topReach = (max(topInset, staticStatusBarPx) * SCRIM_TOP_REACH)
                        .coerceAtLeast(size.height * 0.08f)
                    drawRect(
                        brush = easedScrim(scrimBase, 0f, topReach, SCRIM_TOP_ALPHA, 0f),
                        topLeft = Offset.Zero,
                        size = Size(size.width, topReach),
                        alpha = overlayAlpha,
                    )

                    val fadeStart = (textTop - size.height * 0.24f).coerceAtLeast(0f)
                    val solidStart = (canvasHeightPx.toFloat() - size.height * 0.03f)
                        .coerceAtLeast(fadeStart + 1f)
                        .coerceAtMost(size.height)

                    drawRect(
                        brush = easedScrim(scrimBase, fadeStart, solidStart, 0f, 1f),
                        topLeft = Offset(0f, fadeStart),
                        size = Size(size.width, (solidStart - fadeStart).coerceAtLeast(0f)),
                        alpha = overlayAlpha,
                    )
                    if (solidStart < size.height) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to scrimBase,
                                1f to bottomDeep,
                                startY = solidStart,
                                endY = size.height,
                            ),
                            topLeft = Offset(0f, solidStart),
                            size = Size(size.width, size.height - solidStart),
                            alpha = overlayAlpha,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberFullscreenArtworkBitmap(url: String): ImageBitmap? {
    val context = LocalContext.current
    var bitmap by remember(url) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(url) {
        if (url.isBlank()) {
            bitmap = null
            return@LaunchedEffect
        }
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(url)
                    .size(coil3.size.Size.ORIGINAL)
                    .allowHardware(false)
                    .build()
                val raw = context.imageLoader.execute(request).image?.toBitmap() ?: return@runCatching null
                val soft = if (raw.config == Bitmap.Config.HARDWARE) {
                    raw.copy(Bitmap.Config.ARGB_8888, false)
                } else {
                    raw
                }
                soft?.asImageBitmap()
            }.getOrNull()
        }
        bitmap = loaded
    }
    return bitmap
}

@Composable
private fun LandscapeFullscreenArtwork(artwork: ImageBitmap) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Image(
            bitmap = artwork,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            filterQuality = FilterQuality.High,
            modifier = Modifier
                .fillMaxWidth(0.58f)
                .fillMaxSize()
                .align(Alignment.CenterStart),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color.Black.copy(alpha = 0.12f),
                        0.34f to Color.Black.copy(alpha = 0.25f),
                        0.56f to Color.Black.copy(alpha = 0.92f),
                        1.0f to Color.Black.copy(alpha = 0.96f),
                    )
                ),
        )
    }
}

@Composable
private fun WideFullscreenArtwork(
    artwork: ImageBitmap,
    textBounds: Rect?,
    maxHeightDp: androidx.compose.ui.unit.Dp,
) {
    val density = LocalDensity.current
    val fitHeight = with(density) {
        val fallback = maxHeightDp * 0.62f
        minOf(
            fallback,
            textBounds?.takeUnless { it.isEmpty }?.top?.toDp() ?: fallback,
        ).coerceAtLeast(0.dp)
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Image(
            bitmap = artwork,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            filterQuality = FilterQuality.Low,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f)),
        )
        Image(
            bitmap = artwork,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            filterQuality = FilterQuality.High,
            modifier = Modifier
                .fillMaxWidth()
                .height(fitHeight)
                .align(Alignment.TopCenter),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.35f),
                        0.22f to Color.Transparent,
                        0.55f to Color.Black.copy(alpha = 0.55f),
                        1.0f to Color.Black.copy(alpha = 0.92f),
                    )
                ),
        )
    }
}

@Composable
private fun FullscreenArtworkBleed(
    url: String,
    artwork: ImageBitmap?,
    viewport: IntSize,
    topInset: Int,
    textBounds: Rect?,
    coverAlpha: () -> Float = { 1f },
) {
    if (artwork == null || artwork.width <= 0 || artwork.height <= 0) return
    if (viewport.width <= 0 || viewport.height <= 0) return

    val layout = BleedLayout(viewport, topInset, artwork.width, artwork.height)
    val inset = layout.inset
    val displayWidth = layout.displayWidth
    val displayArtHeight = layout.displayArtHeight
    val renderScale = layout.renderScale
    val topRows = layout.topRows
    val container = layout.container
    val displayScale = layout.displayScale
    val coverTop = layout.coverTop
    val key = BleedKey(url, container, topRows)
    val artHeight = (displayArtHeight * renderScale).roundToInt().coerceAtLeast(1)
    val detailTop = fullscreenArtworkDetailTop(container.width, artHeight)
    val softTop = detailTop + ceil(DETAIL_HEIGHT * container.width / SOFT_DIVISOR).toInt() * SOFT_DIVISOR

    var bleed by remember(key) { mutableStateOf(bleedCache[key]) }
    LaunchedEffect(key, artwork) {
        val current = bleed
        if (container.height <= detailTop || (current?.detail != null && current.sourceWidth >= artwork.width)) {
            return@LaunchedEffect
        }
        val coarse = current ?: withContext(Dispatchers.Default) {
            bleedRenderMutex.withLock {
                renderCoarseBleed(artwork, container, artHeight, detailTop, topRows)
            }
        }
        bleed = coarse
        bleed = withContext(Dispatchers.Default) {
            bleedRenderMutex.withLock {
                val art = artwork.downscaled(container.width, artHeight)
                renderBleedBitmaps(art, container, artHeight, detailTop, softTop, topRows, coarse, artwork.width)
            }
        }.also {
            bleedCache[key] = it
            if (bleedCache.size > BLEED_CACHE_SIZE) bleedCache.remove(bleedCache.keys.first())
        }
    }

    val previewAlpha by animateFloatAsState(
        targetValue = if (bleed?.preview != null) 1f else 0f,
        animationSpec = tween(CROSSFADE_DURATION_MS),
        label = "bleedPreviewAlpha",
    )
    val bleedAlpha by animateFloatAsState(
        targetValue = if (bleed?.detail != null) 1f else 0f,
        animationSpec = tween(CROSSFADE_DURATION_MS),
        label = "bleedDetailAlpha",
    )

    Canvas(Modifier.fillMaxSize()) {
        val tone = bleed?.tone
        tone?.let { drawRect(it) }
        translate(left = (size.width - displayWidth) / 2f) {
            translate(top = coverTop) {
                drawImage(
                    artwork,
                    dstSize = IntSize(displayWidth, displayArtHeight),
                    alpha = coverAlpha(),
                    filterQuality = FilterQuality.High,
                )
                scale(displayScale, displayScale, pivot = Offset.Zero) {
                    drawBleed(container.width, detailTop, softTop, bleed, previewAlpha, bleedAlpha)
                }
            }
            scale(displayScale, displayScale, pivot = Offset.Zero) {
                bleed?.topPreview?.let {
                    drawImage(
                        it,
                        dstSize = IntSize(it.width * SOFT_DIVISOR, it.height * SOFT_DIVISOR),
                        alpha = previewAlpha * (1f - bleedAlpha),
                        filterQuality = FilterQuality.Low,
                    )
                }
                bleed?.top?.let { drawImage(it, alpha = bleedAlpha) }
            }
        }
        val needsBleed = container.height > detailTop
        if (tone != null || !needsBleed) {
            val scrim = lerp(tone ?: Color.Black, Color.Black, SCRIM_DARKEN)
            val scrimAlpha = if (needsBleed) previewAlpha else 1f
            val textTop = fullscreenTextTop(textBounds, size.height)
            val fadeTop = textTop - size.height * SCRIM_FADE
            drawRect(
                easedScrim(scrim, fadeTop, textTop, 0f, SCRIM_TEXT_ALPHA),
                topLeft = Offset(0f, fadeTop),
                size = Size(size.width, size.height * SCRIM_FADE),
                alpha = scrimAlpha,
            )
            drawRect(
                easedScrim(scrim, textTop, size.height, SCRIM_TEXT_ALPHA, SCRIM_BOTTOM_ALPHA),
                topLeft = Offset(0f, textTop),
                size = Size(size.width, (size.height - textTop).coerceAtLeast(0f)),
                alpha = scrimAlpha,
            )
            val topFade = inset * SCRIM_TOP_REACH
            if (topFade > 0f) {
                drawRect(
                    easedScrim(scrim, 0f, topFade, SCRIM_TOP_ALPHA, 0f),
                    size = Size(size.width, topFade),
                    alpha = scrimAlpha,
                )
            }
        }
    }
}

private fun easedScrim(
    color: Color,
    startY: Float,
    endY: Float,
    fromAlpha: Float,
    toAlpha: Float,
): Brush =
    Brush.verticalGradient(
        colorStops = Array(SCRIM_STOPS + 1) { i ->
            val t = i / SCRIM_STOPS.toFloat()
            t to color.copy(alpha = fromAlpha + (toAlpha - fromAlpha) * smootherstep(t))
        },
        startY = startY,
        endY = endY,
    )

private fun fullscreenArtworkDetailTop(width: Int, artHeight: Int): Int {
    val start = min(BLUR_START * width, (artHeight - CROSSFADE_ROWS).coerceAtLeast(0).toFloat())
    return (start / SOFT_DIVISOR).toInt() * SOFT_DIVISOR
}

private fun DrawScope.drawBleed(
    width: Int,
    detailTop: Int,
    softTop: Int,
    bleed: FullscreenBleed?,
    previewAlpha: Float,
    bleedAlpha: Float,
) {
    bleed?.preview?.let {
        drawImage(
            it,
            dstOffset = IntOffset(0, detailTop),
            dstSize = IntSize(it.width * SOFT_DIVISOR, it.height * SOFT_DIVISOR),
            alpha = previewAlpha,
            filterQuality = FilterQuality.Low,
        )
    }
    bleed?.detail?.let { detail ->
        drawImage(detail, dstOffset = IntOffset(0, detailTop), alpha = bleedAlpha)
        bleed.soft?.let {
            drawImage(
                it,
                dstOffset = IntOffset(0, softTop),
                dstSize = IntSize(it.width * SOFT_DIVISOR, it.height * SOFT_DIVISOR),
                alpha = bleedAlpha,
                filterQuality = FilterQuality.Low,
            )
        }
        drawRect(
            grainBrush,
            topLeft = Offset(0f, detailTop.toFloat()),
            size = Size(width.toFloat(), (size.height - detailTop).coerceAtLeast(0f)),
            alpha = bleedAlpha,
        )
    }
}

private suspend fun renderBleedBitmaps(
    art: IntArray,
    container: IntSize,
    artHeight: Int,
    detailTop: Int,
    softTop: Int,
    topRows: Int,
    coarse: FullscreenBleed,
    sourceWidth: Int,
): FullscreenBleed {
    val tone = coarse.tone.toArgb()
    val width = container.width
    val top = topBand(art, width, artHeight, topRows, width.toFloat(), tone, CROSSFADE_ROWS)
    val canvas = bleedCanvas(art, width, artHeight, container.height)
    val detailBottom = min(softTop, container.height)
    val detailRows = renderBleedRows(canvas, width, container.height, width.toFloat(), detailTop, detailBottom - 1, tone)
    fadeInTopRows(detailRows, width, CROSSFADE_ROWS)
    val detail = pixelsToImageBitmap(detailRows, width, detailBottom - detailTop)
    if (container.height <= softTop) {
        return FullscreenBleed(coarse.tone, coarse.preview, detail, null, sourceWidth, coarse.topPreview, top)
    }
    val softWidth = (width + SOFT_DIVISOR - 1) / SOFT_DIVISOR
    val softHeight = (container.height + SOFT_DIVISOR - 1) / SOFT_DIVISOR
    val softCanvas = canvas.downsampled(width, container.height, 0, container.height - 1, SOFT_DIVISOR)
    val soft = softBitmap(softCanvas, softWidth, softHeight, width, softTop / SOFT_DIVISOR, tone, 0)
    return FullscreenBleed(coarse.tone, coarse.preview, detail, soft, sourceWidth, coarse.topPreview, top)
}

private suspend fun renderCoarseBleed(
    artwork: ImageBitmap,
    container: IntSize,
    artHeight: Int,
    detailTop: Int,
    topRows: Int,
): FullscreenBleed {
    val width = ((container.width + SOFT_DIVISOR - 1) / SOFT_DIVISOR).coerceAtLeast(1)
    val artRows = ((artHeight + SOFT_DIVISOR - 1) / SOFT_DIVISOR).coerceAtLeast(1)
    val height = ((container.height + SOFT_DIVISOR - 1) / SOFT_DIVISOR).coerceAtLeast(1)
    val small = artwork.downscaled(width, artRows)
    val tone = bleedTone(small)
    val canvas = bleedCanvas(small, width, artRows, height)
    val firstRow = (detailTop / SOFT_DIVISOR).coerceIn(0, height - 1)
    val preview = softBitmap(canvas, width, height, container.width, firstRow, tone, CROSSFADE_ROWS / SOFT_DIVISOR)
    val unit = container.width.toFloat() / SOFT_DIVISOR
    val top = topBand(small, width, artRows, topRows / SOFT_DIVISOR, unit, tone, CROSSFADE_ROWS / SOFT_DIVISOR)
    return FullscreenBleed(Color(tone), preview, null, null, 0, top, null)
}

private suspend fun topBand(
    art: IntArray,
    width: Int,
    artHeight: Int,
    rows: Int,
    unit: Float,
    tone: Int,
    fadeRows: Int,
): ImageBitmap? {
    if (rows <= 0) return null
    val height = artHeight + rows
    val canvas = bleedCanvas(art.flippedRows(width), width, artHeight, height)
    val first = (artHeight - fadeRows).coerceAtLeast(0)
    val band = renderBleedRows(canvas, width, height, unit, first, height - 1, tone) { row ->
        BLUR_START + (row - first) / unit * TOP_BLUR_RATE
    }
    fadeInTopRows(band, width, artHeight - first)
    return pixelsToImageBitmap(band.flippedRows(width), width, height - first)
}

private fun IntArray.flippedRows(width: Int): IntArray {
    val rows = size / width
    val out = IntArray(size)
    for (y in 0 until rows) copyInto(out, (rows - 1 - y) * width, y * width, (y + 1) * width)
    return out
}

private suspend fun softBitmap(
    canvas: IntArray,
    width: Int,
    height: Int,
    containerWidth: Int,
    firstRow: Int,
    tone: Int,
    fadeRows: Int,
): ImageBitmap {
    val safeFirst = firstRow.coerceIn(0, (height - 1).coerceAtLeast(0))
    val rows = renderBleedRows(canvas, width, height, containerWidth.toFloat() / SOFT_DIVISOR, safeFirst, height - 1, tone)
    fadeInTopRows(rows, width, fadeRows)
    return pixelsToImageBitmap(rows, width, (height - safeFirst).coerceAtLeast(1))
}

private fun fadeInTopRows(pixels: IntArray, width: Int, fadeRows: Int) {
    if (fadeRows <= 0) return
    for (row in 0 until min(fadeRows, pixels.size / width)) {
        val alpha = (smootherstep((row + 0.5f) / fadeRows) * 255).roundToInt()
        for (i in row * width until (row + 1) * width) {
            pixels[i] = (alpha shl 24) or (pixels[i] and 0xFFFFFF)
        }
    }
}

private fun ImageBitmap.downscaled(width: Int, height: Int): IntArray {
    val safeW = width.coerceAtLeast(1)
    val safeH = height.coerceAtLeast(1)
    val target = ImageBitmap(safeW, safeH)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, GraphicsCanvas(target), Size(safeW.toFloat(), safeH.toFloat())) {
        drawImage(this@downscaled, dstSize = IntSize(safeW, safeH), filterQuality = FilterQuality.High)
    }
    return IntArray(safeW * safeH).also { target.readPixels(it) }
}

private fun smootherstep(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * t * (t * (t * 6f - 15f) + 10f)
}

private fun luminance(argb: Int): Int =
    299 * ((argb shr 16) and 0xFF) + 587 * ((argb shr 8) and 0xFF) + 114 * (argb and 0xFF)

private fun bleedTone(art: IntArray): Int {
    if (art.isEmpty()) return Color.Black.toArgb()
    val byLuminance = art.sortedBy(::luminance)
    val from = (art.size * SHADOW_LOW).toInt().coerceIn(0, art.size - 1)
    val to = max((art.size * SHADOW_HIGH).toInt(), from + 1).coerceAtMost(art.size)
    var red = 0L
    var green = 0L
    var blue = 0L
    for (pixel in byLuminance.subList(from, to)) {
        red += (pixel shr 16) and 0xFF
        green += (pixel shr 8) and 0xFF
        blue += pixel and 0xFF
    }
    val count = (to - from) * 255f
    val r = red / count
    val g = green / count
    val b = blue / count
    val high = maxOf(r, g, b)
    val low = minOf(r, g, b)
    val delta = high - low
    val lightness = (high + low) / 2f
    val saturation = if (delta == 0f) 0f else delta / (1f - abs(2f * lightness - 1f))
    val hue = when {
        delta == 0f -> 0f
        high == r -> 60f * (((g - b) / delta + 6f) % 6f)
        high == g -> 60f * ((b - r) / delta + 2f)
        else -> 60f * ((r - g) / delta + 4f)
    }
    return Color.hsl(hue, min(saturation, 0.5f), (lightness * 1.15f).coerceIn(0.07f, 0.30f)).toArgb()
}

private fun bleedCanvas(art: IntArray, width: Int, artHeight: Int, height: Int): IntArray {
    val canvas = IntArray(width * height)
    art.copyInto(canvas, 0, 0, width * min(artHeight, height))
    if (height <= artHeight) return canvas
    val stripRows = (artHeight * BLEED_SOURCE).roundToInt().coerceIn(minOf(2, artHeight), artHeight)
    val below = height - artHeight
    for (y in artHeight until height) {
        val at = (y - artHeight) * (stripRows - 1f) / below
        val base = at.toInt()
        val t = at - base
        val weights = floatArrayOf(
            ((-0.5f * t + 1f) * t - 0.5f) * t,
            (1.5f * t - 2.5f) * t * t + 1f,
            ((-1.5f * t + 2f) * t + 0.5f) * t,
            (0.5f * t - 0.5f) * t * t,
        )
        for (x in 0 until width) {
            var red = 0f
            var green = 0f
            var blue = 0f
            for (tap in 0..3) {
                val row = artHeight - 1 - (base - 1 + tap).coerceIn(0, stripRows - 1)
                val p = art[row * width + x]
                red += weights[tap] * ((p shr 16) and 0xFF)
                green += weights[tap] * ((p shr 8) and 0xFF)
                blue += weights[tap] * (p and 0xFF)
            }
            canvas[y * width + x] =
                (0xFF shl 24) or
                (red.roundToInt().coerceIn(0, 255) shl 16) or
                (green.roundToInt().coerceIn(0, 255) shl 8) or
                blue.roundToInt().coerceIn(0, 255)
        }
    }
    return canvas
}

private fun IntArray.downsampled(
    width: Int,
    height: Int,
    top: Int,
    bottom: Int,
    factor: Int,
): IntArray {
    val outWidth = (width + factor - 1) / factor
    val outHeight = (bottom - top + factor) / factor
    val out = IntArray(outWidth * outHeight)
    for (y in 0 until outHeight) {
        for (x in 0 until outWidth) {
            var red = 0
            var green = 0
            var blue = 0
            var count = 0
            for (sy in top + y * factor until min(top + (y + 1) * factor, min(bottom + 1, height))) {
                for (sx in x * factor until min((x + 1) * factor, width)) {
                    val p = this[sy * width + sx]
                    red += (p shr 16) and 0xFF
                    green += (p shr 8) and 0xFF
                    blue += p and 0xFF
                    count++
                }
            }
            val safeCount = count.coerceAtLeast(1)
            out[y * outWidth + x] = (0xFF shl 24) or ((red / safeCount) shl 16) or ((green / safeCount) shl 8) or (blue / safeCount)
        }
    }
    return out
}

private fun blurRadiusAt(row: Float): Float {
    if (row <= BLUR_START) return 0f
    return BLUR_RADII.last() * ((row - BLUR_START) / (BLUR_END - BLUR_START)).coerceAtMost(1f).pow(BLUR_CURVE)
}

private suspend fun renderBleedRows(
    canvas: IntArray,
    width: Int,
    height: Int,
    unit: Float,
    firstRow: Int,
    lastRow: Int,
    tone: Int,
    position: (Int) -> Float = { it / unit },
): IntArray {
    val rows = lastRow - firstRow + 1
    if (rows <= 0) return IntArray(0)
    val radii = FloatArray(rows) { blurRadiusAt(position(firstRow + it)) }
    val upper = IntArray(rows) { BLUR_RADII.indexOfFirst { level -> level >= radii[it] }.coerceAtLeast(0) }
    val lower = IntArray(rows) { max(upper[it] - 1, 0) }
    val usedFirst = IntArray(upper.max() + 1) { Int.MAX_VALUE }
    val usedLast = IntArray(usedFirst.size) { -1 }
    for (row in 0 until rows) {
        for (level in intArrayOf(lower[row], upper[row])) {
            usedFirst[level] = min(usedFirst[level], firstRow + row)
            usedLast[level] = max(usedLast[level], firstRow + row)
        }
    }
    val levels = coroutineScope {
        usedFirst.indices.map { level ->
            async(Dispatchers.Default) {
                val top = usedFirst[level]
                if (usedLast[level] < 0) {
                    IntArray(0)
                } else if (level == 0) {
                    canvas.copyOfRange(top * width, (usedLast[level] + 1) * width)
                } else {
                    blurredRows(canvas, width, height, top, usedLast[level], BLUR_RADII[level] * unit / REFERENCE_WIDTH / 2f)
                }
            }
        }.awaitAll()
    }

    val toneRed = (tone shr 16) and 0xFF
    val toneGreen = (tone shr 8) and 0xFF
    val toneBlue = tone and 0xFF
    val out = IntArray(rows * width)
    for (row in 0 until rows) {
        val low = lower[row]
        val high = upper[row]
        val mix = if (high == low) 0f else (radii[row] - BLUR_RADII[low]) / (BLUR_RADII[high] - BLUR_RADII[low])
        val lowerLevel = levels[low]
        val upperLevel = levels[high]
        val lowerStart = (firstRow + row - usedFirst[low]) * width
        val upperStart = (firstRow + row - usedFirst[high]) * width
        val toneMix = TONE_STRENGTH * smootherstep((position(firstRow + row) - TONE_START) / TONE_SPAN)
        for (x in 0 until width) {
            val a = lowerLevel[lowerStart + x]
            val b = upperLevel[upperStart + x]
            out[row * width + x] =
                (0xFF shl 24) or
                (towards(blend(a shr 16, b shr 16, mix), toneRed, toneMix) shl 16) or
                (towards(blend(a shr 8, b shr 8, mix), toneGreen, toneMix) shl 8) or
                towards(blend(a, b, mix), toneBlue, toneMix)
        }
    }
    return out
}

private fun blend(from: Int, to: Int, amount: Float): Float =
    (from and 0xFF) + ((to and 0xFF) - (from and 0xFF)) * amount

private fun towards(value: Float, target: Int, amount: Float): Int =
    (value + (target - value) * amount).roundToInt().coerceIn(0, 255)

private fun blurredRows(
    canvas: IntArray,
    width: Int,
    height: Int,
    firstRow: Int,
    lastRow: Int,
    sigma: Float,
): IntArray {
    val factor = when {
        sigma >= QUARTER_RES_SIGMA -> 4
        sigma >= HALF_RES_SIGMA -> 2
        else -> 1
    }
    val scaled = sigma / factor
    val half = (sqrt(1f + 4f * scaled * scaled) - 1f) / 2f
    val margin = (ceil(BLUR_PASSES * half).toInt() + 1) * factor
    val sliceTop = max(firstRow - margin, 0) / factor * factor
    val sliceBottom = min(lastRow + margin, height - 1)
    val sliceWidth = (width + factor - 1) / factor
    val sliceHeight = (sliceBottom - sliceTop + factor) / factor
    var slice = canvas.downsampled(width, height, sliceTop, sliceBottom, factor)
    repeat(BLUR_PASSES) {
        val horizontal = IntArray(slice.size)
        blurPass(slice, horizontal, lines = sliceHeight, length = sliceWidth, stride = 1, lineStride = sliceWidth, half = half)
        val vertical = IntArray(slice.size)
        blurPass(horizontal, vertical, lines = sliceWidth, length = sliceHeight, stride = sliceWidth, lineStride = 1, half = half)
        slice = vertical
    }
    return upsampledRows(slice, sliceWidth, sliceHeight, width, firstRow - sliceTop, lastRow - sliceTop, factor)
}

private fun upsampledRows(
    small: IntArray,
    smallWidth: Int,
    smallHeight: Int,
    width: Int,
    first: Int,
    last: Int,
    factor: Int,
): IntArray {
    val left = IntArray(width)
    val right = IntArray(width)
    val rightWeight = FloatArray(width)
    samplePositions(0, factor, smallWidth, left, right, rightWeight)
    val rows = last - first + 1
    val top = IntArray(rows)
    val bottom = IntArray(rows)
    val bottomWeight = FloatArray(rows)
    samplePositions(first, factor, smallHeight, top, bottom, bottomWeight)
    val out = IntArray(rows * width)
    for (row in 0 until rows) {
        val topStart = top[row] * smallWidth
        val bottomStart = bottom[row] * smallWidth
        val wy = bottomWeight[row]
        for (x in 0 until width) {
            val a = small[topStart + left[x]]
            val b = small[topStart + right[x]]
            val c = small[bottomStart + left[x]]
            val d = small[bottomStart + right[x]]
            val wx = rightWeight[x]
            out[row * width + x] =
                (0xFF shl 24) or
                (bilinear(a shr 16, b shr 16, c shr 16, d shr 16, wx, wy) shl 16) or
                (bilinear(a shr 8, b shr 8, c shr 8, d shr 8, wx, wy) shl 8) or
                bilinear(a, b, c, d, wx, wy)
        }
    }
    return out
}

private fun samplePositions(
    start: Int,
    factor: Int,
    size: Int,
    lower: IntArray,
    upper: IntArray,
    upperWeight: FloatArray,
) {
    val span = 2 * factor
    for (i in lower.indices) {
        val offset = 2 * (start + i) + 1 - factor
        val below = if (offset > 0) offset / span else 0
        if (offset <= 0 || below >= size - 1) {
            val edge = if (offset <= 0) 0 else size - 1
            lower[i] = edge
            upper[i] = edge
            upperWeight[i] = 0f
        } else {
            lower[i] = below
            upper[i] = below + 1
            upperWeight[i] = (offset - below * span) / span.toFloat()
        }
    }
}

private fun bilinear(a: Int, b: Int, c: Int, d: Int, x: Float, y: Float): Int {
    val top = blend(a, b, x)
    val bottom = blend(c, d, x)
    return (top + (bottom - top) * y).roundToInt().coerceIn(0, 255)
}

private fun blurPass(
    src: IntArray,
    dst: IntArray,
    lines: Int,
    length: Int,
    stride: Int,
    lineStride: Int,
    half: Float,
) {
    val whole = half.toInt()
    val edge = half - whole
    val norm = 1f / (2 * whole + 1 + 2f * edge)
    for (line in 0 until lines) {
        val start = line * lineStride
        var red = 0
        var green = 0
        var blue = 0
        for (i in -whole..whole) {
            val p = src[start + i.coerceIn(0, length - 1) * stride]
            red += (p shr 16) and 0xFF
            green += (p shr 8) and 0xFF
            blue += p and 0xFF
        }
        for (i in 0 until length) {
            val before = src[start + max(i - whole - 1, 0) * stride]
            val after = src[start + min(i + whole + 1, length - 1) * stride]
            val r = ((red + edge * (((before shr 16) and 0xFF) + ((after shr 16) and 0xFF))) * norm).roundToInt()
            val g = ((green + edge * (((before shr 8) and 0xFF) + ((after shr 8) and 0xFF))) * norm).roundToInt()
            val b = ((blue + edge * ((before and 0xFF) + (after and 0xFF))) * norm).roundToInt()
            dst[start + i * stride] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            val leaving = src[start + max(i - whole, 0) * stride]
            red += ((after shr 16) and 0xFF) - ((leaving shr 16) and 0xFF)
            green += ((after shr 8) and 0xFF) - ((leaving shr 8) and 0xFF)
            blue += (after and 0xFF) - (leaving and 0xFF)
        }
    }
}
