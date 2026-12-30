/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * Dedicated Apple Music-style luminous fluid mesh background.
 * Separate from LiquidBackground so existing player styles remain untouched.
 */

package com.j.m3play.ui.player

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint as AndroidPaint
import android.graphics.Rect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private const val AM_TEX_SIZE = 128
private const val AM_TEX_PAD = 32

// Vibrant Apple Music fluid mesh AGSL shader (API 33+):
// Soft saturated artwork clouds + perceptual luminance clamp (no flat muddy black scrim).
private val APPLE_MUSIC_MESH_SHADER =
    """
    uniform shader artwork;
    uniform shader previous;
    uniform float2 viewport;
    uniform float4 cosines;
    uniform float4 sines;
    uniform float crossfade;
    uniform float overlayDim;

    float2 rot(float2 p, float c, float s) {
        return float2(c * p.x + s * p.y, -s * p.x + c * p.y);
    }

    half4 sampleCloud(float2 uv, float usePrev) {
        float2 clamped = clamp(uv, float2(0.0), float2(1.0));
        float2 p = clamped * ${AM_TEX_SIZE}.0 + ${AM_TEX_PAD}.0;
        return usePrev > 0.5 ? previous.eval(p) : artwork.eval(p);
    }

    half3 meshLayer(float2 frag, float usePrev) {
        float2 n = frag / max(viewport, float2(1.0));
        float2 centered = n - float2(0.5);

        // Four drifting spatial pockets so complementary colors stay distinct & jewel-toned
        float2 p1 = float2(0.24 + 0.18 * cosines.x, 0.22 + 0.14 * sines.x);
        float2 p2 = float2(0.76 + 0.16 * sines.y,   0.28 + 0.16 * cosines.y);
        float2 p3 = float2(0.26 + 0.18 * sines.z,   0.74 + 0.14 * cosines.z);
        float2 p4 = float2(0.74 + 0.16 * cosines.w, 0.72 + 0.16 * sines.w);

        float w1 = exp(-dot(n - p1, n - p1) * 3.1);
        float w2 = exp(-dot(n - p2, n - p2) * 3.1);
        float w3 = exp(-dot(n - p3, n - p3) * 3.1);
        float w4 = exp(-dot(n - p4, n - p4) * 3.1);
        float wSum = max(w1 + w2 + w3 + w4, 0.0001);

        float2 uv1 = rot(centered * 0.72, cosines.x, sines.x) + float2(0.32, 0.30);
        float2 uv2 = rot(centered * 0.78, cosines.y, sines.y) + float2(0.68, 0.32);
        float2 uv3 = rot(centered * 0.76, cosines.z, sines.z) + float2(0.32, 0.70);
        float2 uv4 = rot(centered * 0.80, cosines.w, sines.w) + float2(0.68, 0.68);

        half3 c1 = sampleCloud(uv1, usePrev).rgb;
        half3 c2 = sampleCloud(uv2, usePrev).rgb;
        half3 c3 = sampleCloud(uv3, usePrev).rgb;
        half3 c4 = sampleCloud(uv4, usePrev).rgb;

        return (c1 * half(w1) + c2 * half(w2) + c3 * half(w3) + c4 * half(w4)) / half(wSum);
    }

    half4 main(float2 frag) {
        half3 col = meshLayer(frag, 0.0);
        if (crossfade < 0.999) {
            half3 prevCol = meshLayer(frag, 1.0);
            col = mix(prevCol, col, half(crossfade));
        }

        // Post-blend vibrance lift (prevents complementary colors from turning grey/brown)
        float luma = dot(float3(col), float3(0.2126, 0.7152, 0.0722));
        col = clamp(mix(half3(half(luma)), col, half(1.26)), half3(0.0), half3(1.0));

        // Keep rich deep floor on dark covers
        col = max(col, half3(0.04, 0.04, 0.05));

        // Soft perceptual luminance ceiling so white text & controls stay crisp
        float lum = dot(float3(col), float3(0.2126, 0.7152, 0.0722));
        float targetMaxLum = 0.42;
        if (lum > targetMaxLum) {
            float compressed = targetMaxLum + (lum - targetMaxLum) * 0.14;
            col *= half(compressed / max(lum, 0.001));
        }

        // Subtle bottom depth behind playback controls
        float ny = clamp(frag.y / max(viewport.y, 1.0), 0.0, 1.0);
        float t = clamp((ny - 0.45) / 0.55, 0.0, 1.0);
        float smoothT = t * t * (3.0 - 2.0 * t);
        col *= half(mix(1.0, 0.78, smoothT));

        // Smooth dim when inline Lyrics or Playing Next queue is open
        col *= half(1.0 - overlayDim * 0.22);

        return half4(col, 1.0);
    }
    """.trimIndent()

private data class PreparedAppleMusicArt(
    val url: String,
    val cloudBitmap: Bitmap,
    val paletteColors: List<Color>,
)

private val appleMusicArtCache = LinkedHashMap<String, PreparedAppleMusicArt>(8, 0.75f, true)
private var lastAppleMusicArt: PreparedAppleMusicArt? = null

private fun getCachedAppleArt(url: String): PreparedAppleMusicArt? = synchronized(appleMusicArtCache) {
    appleMusicArtCache[url]?.takeIf { !it.cloudBitmap.isRecycled }
}

private fun putCachedAppleArt(url: String, art: PreparedAppleMusicArt) = synchronized(appleMusicArtCache) {
    if (appleMusicArtCache.size >= 8) {
        appleMusicArtCache.keys.firstOrNull()?.let { appleMusicArtCache.remove(it) }
    }
    appleMusicArtCache[url] = art
    lastAppleMusicArt = art
}

private fun prepareAppleMusicCloudBitmap(url: String, source: Bitmap): PreparedAppleMusicArt {
    val safeSource = if (source.config == Bitmap.Config.HARDWARE) {
        source.copy(Bitmap.Config.ARGB_8888, false) ?: source
    } else {
        source
    }

    // Multi-step bilinear downsample -> upsample creates ultra-silky color clouds without sharp edges
    val step1 = Bitmap.createScaledBitmap(safeSource, 28, 28, true)
    val tiny = Bitmap.createScaledBitmap(step1, 10, 10, true)
    if (step1 !== safeSource) step1.recycle()

    // Extract 4 vibrant fallback colors from quadrants of tiny bitmap
    val quadCoords = listOf(2 to 2, 7 to 2, 2 to 7, 7 to 7)
    val fallbackColors = quadCoords.map { (x, y) ->
        val px = tiny.getPixel(x.coerceIn(0, tiny.width - 1), y.coerceIn(0, tiny.height - 1))
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(px, hsv)
        hsv[1] = (hsv[1] * 1.38f).coerceIn(0.20f, 0.92f)
        hsv[2] = hsv[2].coerceIn(0.16f, 0.56f)
        Color(AndroidColor.HSVToColor(hsv))
    }

    val total = AM_TEX_SIZE + AM_TEX_PAD * 2
    val cloud = Bitmap.createBitmap(total, total, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(cloud)

    val satMatrix = ColorMatrix().apply { setSaturation(1.62f) }
    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(satMatrix)
    }

    // Draw scaled cloud filling the padded canvas so clamp-sampling never hits transparent edges
    canvas.drawBitmap(tiny, null, Rect(0, 0, total, total), paint)
    tiny.recycle()
    if (safeSource !== source) safeSource.recycle()

    return PreparedAppleMusicArt(
        url = url,
        cloudBitmap = cloud,
        paletteColors = fallbackColors,
    )
}

@Composable
internal fun AppleMusicBackground(
    artworkUrl: String?,
    isPlaying: Boolean,
    visible: Boolean,
    dimForOverlay: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var currentArt by remember { mutableStateOf<PreparedAppleMusicArt?>(artworkUrl?.let(::getCachedAppleArt) ?: lastAppleMusicArt) }
    var previousArt by remember { mutableStateOf<PreparedAppleMusicArt?>(null) }
    val crossfade = remember { Animatable(1f) }

    LaunchedEffect(artworkUrl) {
        if (artworkUrl.isNullOrBlank()) return@LaunchedEffect
        if (currentArt?.url == artworkUrl && currentArt?.cloudBitmap?.isRecycled == false) return@LaunchedEffect

        val cached = getCachedAppleArt(artworkUrl)
        val loaded = cached ?: withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(artworkUrl)
                    .size(160)
                    .allowHardware(false)
                    .build()
                val result = context.imageLoader.execute(request)
                val bmp = result.image?.toBitmap() ?: return@runCatching null
                prepareAppleMusicCloudBitmap(artworkUrl, bmp).also { putCachedAppleArt(artworkUrl, it) }
            }.getOrNull()
        }

        if (loaded != null) {
            previousArt = currentArt
            currentArt = loaded
            crossfade.snapTo(0f)
            crossfade.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
            )
            previousArt = null
        }
    }

    val overlayDim by animateFloatAsState(
        targetValue = if (dimForOverlay) 1f else 0f,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "amBgOverlayDim",
    )

    // Continuous smooth time phase: drifts gracefully while playing, slows gently when paused
    var phaseSec by remember { mutableFloatStateOf(0f) }
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    LaunchedEffect(visible, isResumed) {
        if (!visible || !isResumed) return@LaunchedEffect
        var lastNanos = 0L
        while (isActive) {
            withFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dtSec = ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    val speed = if (latestIsPlaying) 1.0f else 0.22f
                    phaseSec += dtSec * speed
                }
                lastNanos = nanos
            }
        }
    }

    val art = currentArt
    if (art == null || art.cloudBitmap.isRecycled) {
        Box(modifier = modifier.fillMaxSize().background(Color(0xFF121216)))
        return
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        AppleMusicMeshShaderCanvas(
            current = art,
            previous = previousArt?.takeUnless { it.cloudBitmap.isRecycled },
            crossfade = crossfade.value,
            phaseSec = phaseSec,
            overlayDim = overlayDim,
            modifier = modifier,
        )
    } else {
        AppleMusicFallbackMeshCanvas(
            colors = art.paletteColors,
            phaseSec = phaseSec,
            overlayDim = overlayDim,
            modifier = modifier,
        )
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AppleMusicMeshShaderCanvas(
    current: PreparedAppleMusicArt,
    previous: PreparedAppleMusicArt?,
    crossfade: Float,
    phaseSec: Float,
    overlayDim: Float,
    modifier: Modifier = Modifier,
) {
    val runtimeShader = remember {
        runCatching { RuntimeShader(APPLE_MUSIC_MESH_SHADER) }.getOrNull()
    }
    if (runtimeShader == null) {
        AppleMusicFallbackMeshCanvas(
            colors = current.paletteColors,
            phaseSec = phaseSec,
            overlayDim = overlayDim,
            modifier = modifier,
        )
        return
    }

    val currentShader = remember(current.url) {
        BitmapShader(current.cloudBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    }
    val previousShader = remember(previous?.url) {
        previous?.let { BitmapShader(it.cloudBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
    }
    val paint = remember { AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG) }

    Canvas(modifier = modifier.fillMaxSize().clipToBounds()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Four gentle, non-repeating organic rotation speeds (Apple Music fluid drift)
        val a1 = (phaseSec * 0.14f) % (2f * PI.toFloat())
        val a2 = (-phaseSec * 0.11f + 1.4f) % (2f * PI.toFloat())
        val a3 = (phaseSec * 0.085f + 2.9f) % (2f * PI.toFloat())
        val a4 = (-phaseSec * 0.07f + 4.3f) % (2f * PI.toFloat())

        runtimeShader.setInputShader("artwork", currentShader)
        runtimeShader.setInputShader("previous", previousShader ?: currentShader)
        runtimeShader.setFloatUniform("viewport", w, h)
        runtimeShader.setFloatUniform("cosines", cos(a1), cos(a2), cos(a3), cos(a4))
        runtimeShader.setFloatUniform("sines", sin(a1), sin(a2), sin(a3), sin(a4))
        runtimeShader.setFloatUniform("crossfade", if (previousShader == null) 1f else crossfade)
        runtimeShader.setFloatUniform("overlayDim", overlayDim)

        paint.shader = runtimeShader
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRect(0f, 0f, w, h, paint)
        }
    }
}

@Composable
private fun AppleMusicFallbackMeshCanvas(
    colors: List<Color>,
    phaseSec: Float,
    overlayDim: Float,
    modifier: Modifier = Modifier,
) {
    val c0 = colors.getOrElse(0) { Color(0xFF282038) }
    val c1 = colors.getOrElse(1) { Color(0xFF1D2B42) }
    val c2 = colors.getOrElse(2) { Color(0xFF3A1E2E) }
    val c3 = colors.getOrElse(3) { Color(0xFF1B2430) }

    Canvas(modifier = modifier.fillMaxSize().clipToBounds()) {
        val w = size.width
        val h = size.height
        val radius = max(w, h) * 0.82f

        drawRect(Color(0xFF101014))

        val centers = listOf(
            Offset(w * (0.25f + 0.16f * cos(phaseSec * 0.24f)), h * (0.24f + 0.12f * sin(phaseSec * 0.21f))),
            Offset(w * (0.78f + 0.15f * sin(phaseSec * 0.19f)), h * (0.30f + 0.14f * cos(phaseSec * 0.23f))),
            Offset(w * (0.26f + 0.18f * sin(phaseSec * 0.17f)), h * (0.74f + 0.12f * cos(phaseSec * 0.20f))),
            Offset(w * (0.76f + 0.14f * cos(phaseSec * 0.22f)), h * (0.72f + 0.13f * sin(phaseSec * 0.18f))),
        )
        val palette = listOf(c0, c1, c2, c3)

        centers.forEachIndexed { i, center ->
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(palette[i].copy(alpha = 0.85f), Color.Transparent),
                    center = center,
                    radius = radius,
                ),
            )
        }

        if (overlayDim > 0.01f) {
            drawRect(Color.Black.copy(alpha = 0.22f * overlayDim))
        }
    }
}
