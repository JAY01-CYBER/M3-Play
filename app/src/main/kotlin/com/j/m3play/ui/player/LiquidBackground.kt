/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Ported from Metrolist LiquidBackground / PlatformLiquidBackgroundCanvas.
 */

package com.j.m3play.ui.player

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas as AndroidCanvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint as AndroidPaint
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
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
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val LIQUID_TEXTURE_SIZE = 128
private const val LIQUID_TEXTURE_PADDING = 48
private const val LIQUID_SCRIM_COLOR_1 = 0x80000000.toInt()
private const val LIQUID_SCRIM_COLOR_2 = 0x0DFFFFFF

// Exact Metrolist AGSL Liquid Background shader (API 33+).
private val LIQUID_BACKGROUND_SHADER =
    """
    uniform shader artwork;
    uniform shader previous;
    uniform float2 viewport;
    uniform float2 ratios;
    uniform float3 cosines;
    uniform float3 sines;
    uniform float crossfade;

    float2 unrotate(float2 p, float c, float s) {
        return float2(c*p.x + s*p.y, -s*p.x + c*p.y);
    }
    half4 over(half4 a, half4 b) { return a + b*(1.0-a.a); }
    half4 sampleArt(float2 uv, float old) {
        float2 p = uv*${LIQUID_TEXTURE_SIZE}.0 + ${LIQUID_TEXTURE_PADDING}.0;
        return old > 0.5 ? previous.eval(p) : artwork.eval(p);
    }
    half4 layers(float2 p, float ratio, float old, float alpha) {
        float d = max(viewport.x, viewport.y)*1.3;
        float2 pivot = float2(d*0.5);
        float2 offset = (viewport-float2(d))*0.5;
        float2 dimensions = float2(d*ratio, d);
        float2 a = (unrotate(p-offset-pivot, cosines.x, sines.x)+pivot)/dimensions;
        float2 b = (unrotate(p-offset+viewport*float2(0.95,0.7)-pivot, cosines.y, sines.y)+pivot)/dimensions;
        float2 q = unrotate(p-viewport*0.5, cosines.z, sines.z)+viewport*0.5;
        float2 c = (unrotate(q-offset+viewport*float2(0.5,-0.7)-pivot, cosines.z, sines.z)+pivot)/dimensions;
        half4 first = sampleArt(a,old)*alpha;
        half4 second = sampleArt(b,old)*alpha;
        half4 third = sampleArt(c,old)*alpha;
        return third + (second + first*(1.0-second.a))*(1.0-third.a);
    }
    half4 main(float2 p) {
        p = (p-viewport*0.5)/1.3+viewport*0.5;
        half4 color = layers(p, ratios.x, 0.0, crossfade);
        if (crossfade < 1.0) color = over(color, layers(p, ratios.y, 1.0, 1.0-crossfade));
        color = over(half4(0.0,0.0,0.0,128.0/255.0), color);
        return over(half4(13.0/255.0), color);
    }
    """.trimIndent()

private data class PreparedLiquidArt(
    val url: String,
    val sourceBitmap: Bitmap,
    val shaderTextureBitmap: Bitmap?,
    val aspectRatio: Float,
)

private val liquidPreparedCache = LinkedHashMap<String, PreparedLiquidArt>(8, 0.75f, true)
private var lastRenderedLiquidArt: PreparedLiquidArt? = null
private var globalLiquidRotationTimeMs = 0L

private fun getCachedLiquidArt(url: String): PreparedLiquidArt? = synchronized(liquidPreparedCache) {
    liquidPreparedCache[url]?.takeIf {
        !it.sourceBitmap.isRecycled && (it.shaderTextureBitmap == null || !it.shaderTextureBitmap.isRecycled)
    }
}

private fun putCachedLiquidArt(url: String, art: PreparedLiquidArt) = synchronized(liquidPreparedCache) {
    if (liquidPreparedCache.size >= 8) {
        val oldest = liquidPreparedCache.keys.firstOrNull()
        if (oldest != null) liquidPreparedCache.remove(oldest)
    }
    liquidPreparedCache[url] = art
    lastRenderedLiquidArt = art
}

private fun liquidRotationAngles(timeMs: Long): FloatArray =
    floatArrayOf(
        (-2.0 * PI * (timeMs % 130_000L) / 130_000.0).toFloat(),
        (2.0 * PI * (timeMs % 90_000L) / 90_000.0).toFloat(),
        (2.0 * PI * (timeMs % 70_000L) / 70_000.0).toFloat(),
    )

private fun blurLiquidTexturePixels(
    pixels: IntArray,
    width: Int,
    height: Int,
    sigma: Int,
    sigmaX: Int = sigma,
) {
    if (width <= 0 || height <= 0 || pixels.size != width * height || sigma <= 0) return
    val radius = ((sqrt(4.0 * sigma * sigma + 1.0) - 1.0) / 2.0).roundToInt().coerceAtLeast(1)
    val radiusX = ((sqrt(4.0 * sigmaX * sigmaX + 1.0) - 1.0) / 2.0).roundToInt().coerceAtLeast(1)
    val channels = Array(4) { FloatArray(pixels.size) }
    pixels.forEachIndexed { i, color ->
        val alpha = (color ushr 24).toFloat()
        channels[0][i] = alpha
        channels[1][i] = ((color ushr 16) and 255) * alpha / 255f
        channels[2][i] = ((color ushr 8) and 255) * alpha / 255f
        channels[3][i] = (color and 255) * alpha / 255f
    }
    val scratch = FloatArray(pixels.size)
    val divisor = (radius * 2 + 1).toFloat()
    val divisorX = (radiusX * 2 + 1).toFloat()
    repeat(3) {
        for (channel in channels) {
            for (y in 0 until height) {
                val row = y * width
                var sum = 0f
                for (x in -radiusX..radiusX) sum += channel[row + x.coerceIn(0, width - 1)]
                for (x in 0 until width) {
                    scratch[row + x] = sum / divisorX
                    sum += channel[row + (x + radiusX + 1).coerceAtMost(width - 1)] -
                        channel[row + (x - radiusX).coerceAtLeast(0)]
                }
            }
            for (x in 0 until width) {
                var sum = 0f
                for (y in -radius..radius) sum += scratch[y.coerceIn(0, height - 1) * width + x]
                for (y in 0 until height) {
                    channel[y * width + x] = sum / divisor
                    sum += scratch[(y + radius + 1).coerceAtMost(height - 1) * width + x] -
                        scratch[(y - radius).coerceAtLeast(0) * width + x]
                }
            }
        }
    }
    for (i in pixels.indices) {
        val alpha = channels[0][i].roundToInt().coerceIn(0, 255)
        fun ch(index: Int): Int =
            if (alpha == 0) 0 else (channels[index][i] * 255f / channels[0][i]).roundToInt().coerceIn(0, 255)
        pixels[i] = (alpha shl 24) or (ch(1) shl 16) or (ch(2) shl 8) or ch(3)
    }
}

private fun buildLiquidShaderTextureBitmap(source: Bitmap): Bitmap {
    val pad = LIQUID_TEXTURE_PADDING.toFloat()
    val size = LIQUID_TEXTURE_SIZE.toFloat()
    val side = LIQUID_TEXTURE_SIZE + LIQUID_TEXTURE_PADDING * 2
    val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    val layer = AndroidPaint(AndroidPaint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(2.5f) })
    }
    canvas.drawBitmap(source, null, RectF(pad, pad, pad + size, pad + size), layer)
    val pixels = IntArray(side * side)
    bitmap.getPixels(pixels, 0, side, 0, 0, side, side)
    val sigma = 7
    val sigmaX = (sigma.toFloat() * source.height / source.width.coerceAtLeast(1)).roundToInt().coerceAtLeast(1)
    blurLiquidTexturePixels(pixels, side, side, sigma, sigmaX)
    bitmap.setPixels(pixels, 0, side, 0, 0, side, side)
    return bitmap
}

private class LiquidFastStackBlurBuffers(
    width: Int,
    height: Int,
    radius: Int,
) {
    val wh = width * height
    val r = IntArray(wh)
    val g = IntArray(wh)
    val b = IntArray(wh)
    val div = radius + radius + 1
    val divsum = ((div + 1) shr 1) * ((div + 1) shr 1)
    val temp = IntArray(256 * divsum) { it / divsum }
    val stack = IntArray(div * 3)
}

private fun liquidFastStackBlurInPlace(
    bitmap: Bitmap,
    radius: Int,
    pix: IntArray,
    buffers: LiquidFastStackBlurBuffers,
) {
    if (radius < 1) return
    val w = bitmap.width
    val h = bitmap.height
    bitmap.getPixels(pix, 0, w, 0, 0, w, h)

    val wm = w - 1
    val hm = h - 1
    val div = radius + radius + 1
    val r = buffers.r
    val g = buffers.g
    val b = buffers.b
    val temp = buffers.temp
    val stack = buffers.stack

    var yi = 0
    for (y in 0 until h) {
        val rowStart = y * w
        var rinsum = 0; var ginsum = 0; var binsum = 0
        var routsum = 0; var goutsum = 0; var boutsum = 0
        var rsum = 0; var gsum = 0; var bsum = 0

        for (i in -radius..radius) {
            val p = pix[rowStart + minOf(wm, maxOf(i, 0))]
            val si = (i + radius) * 3
            val pr = (p shr 16) and 0xff
            val pg = (p shr 8) and 0xff
            val pb = p and 0xff
            stack[si] = pr; stack[si + 1] = pg; stack[si + 2] = pb
            val rbs = radius + 1 - if (i < 0) -i else i
            rsum += pr * rbs; gsum += pg * rbs; bsum += pb * rbs
            if (i > 0) {
                rinsum += pr; ginsum += pg; binsum += pb
            } else {
                routsum += pr; goutsum += pg; boutsum += pb
            }
        }
        var stackpointer = radius
        for (x in 0 until w) {
            r[yi] = temp[rsum]; g[yi] = temp[gsum]; b[yi] = temp[bsum]
            rsum -= routsum; gsum -= goutsum; bsum -= boutsum
            var stackstart = stackpointer - radius + div
            if (stackstart >= div) stackstart -= div
            val so = stackstart * 3
            routsum -= stack[so]; goutsum -= stack[so + 1]; boutsum -= stack[so + 2]
            val p = pix[rowStart + minOf(x + radius + 1, wm)]
            val pr = (p shr 16) and 0xff
            val pg = (p shr 8) and 0xff
            val pb = p and 0xff
            stack[so] = pr; stack[so + 1] = pg; stack[so + 2] = pb
            rinsum += pr; ginsum += pg; binsum += pb
            rsum += rinsum; gsum += ginsum; bsum += binsum
            stackpointer = if (stackpointer + 1 == div) 0 else stackpointer + 1
            val sp = stackpointer * 3
            routsum += stack[sp]; goutsum += stack[sp + 1]; boutsum += stack[sp + 2]
            rinsum -= stack[sp]; ginsum -= stack[sp + 1]; binsum -= stack[sp + 2]
            yi++
        }
    }

    for (x in 0 until w) {
        var rinsum = 0; var ginsum = 0; var binsum = 0
        var routsum = 0; var goutsum = 0; var boutsum = 0
        var rsum = 0; var gsum = 0; var bsum = 0

        for (i in -radius..radius) {
            val idx = x + maxOf(0, i) * w
            val si = (i + radius) * 3
            val pr = r[idx]; val pg = g[idx]; val pb = b[idx]
            stack[si] = pr; stack[si + 1] = pg; stack[si + 2] = pb
            val rbs = radius + 1 - if (i < 0) -i else i
            rsum += pr * rbs; gsum += pg * rbs; bsum += pb * rbs
            if (i > 0) {
                rinsum += pr; ginsum += pg; binsum += pb
            } else {
                routsum += pr; goutsum += pg; boutsum += pb
            }
        }
        yi = x
        var stackpointer = radius
        for (y in 0 until h) {
            pix[yi] = (0xFF shl 24) or (temp[rsum] shl 16) or (temp[gsum] shl 8) or temp[bsum]
            rsum -= routsum; gsum -= goutsum; bsum -= boutsum
            var stackstart = stackpointer - radius + div
            if (stackstart >= div) stackstart -= div
            val so = stackstart * 3
            routsum -= stack[so]; goutsum -= stack[so + 1]; boutsum -= stack[so + 2]
            val p = x + minOf(y + radius + 1, hm) * w
            val pr = r[p]; val pg = g[p]; val pb = b[p]
            stack[so] = pr; stack[so + 1] = pg; stack[so + 2] = pb
            rinsum += pr; ginsum += pg; binsum += pb
            rsum += rinsum; gsum += ginsum; bsum += binsum
            stackpointer = if (stackpointer + 1 == div) 0 else stackpointer + 1
            val sp = stackpointer * 3
            routsum += stack[sp]; goutsum += stack[sp + 1]; boutsum += stack[sp + 2]
            rinsum -= stack[sp]; ginsum -= stack[sp + 1]; binsum -= stack[sp + 2]
            yi += w
        }
    }
    bitmap.setPixels(pix, 0, w, 0, 0, w, h)
}

private class LegacyLiquidBlurCache(
    val width: Int,
    val height: Int,
    val blurRadius: Int,
) {
    private val bitmapA: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private val bitmapB: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private val imageA: ImageBitmap = bitmapA.asImageBitmap()
    private val imageB: ImageBitmap = bitmapB.asImageBitmap()
    private var useA = true

    private val canvasA = AndroidCanvas(bitmapA)
    private val canvasB = AndroidCanvas(bitmapB)
    private val pixels = IntArray(width * height)
    private val blurBuffers = LiquidFastStackBlurBuffers(width, height, blurRadius)
    private val workMatrix = Matrix()

    private val layerPaint =
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG or AndroidPaint.DITHER_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(2.5f) })
        }
    private val scrimPaint =
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG or AndroidPaint.DITHER_FLAG).apply {
            style = AndroidPaint.Style.FILL
        }

    private val w = width.toFloat()
    private val h = height.toFloat()
    private val maxDim = (max(w, h) * 1.3f).roundToInt().toFloat()
    private val pivot = maxDim / 2f
    private val offsetX = -(maxDim - w) / 2f
    private val offsetY = -(maxDim - h) / 2f

    private var lastResult: ImageBitmap? = null
    private var lastActive: Bitmap? = null
    private var lastPrevious: Bitmap? = null
    private var lastAlpha: Float = -1f
    private var lastRotation: Long = Long.MIN_VALUE

    fun render(
        activeBitmap: Bitmap?,
        previousBitmap: Bitmap?,
        crossfadeAlpha: Float,
        rotationTimeMs: Long,
    ): ImageBitmap {
        val cached = lastResult
        if (cached != null &&
            activeBitmap === lastActive &&
            previousBitmap === lastPrevious &&
            crossfadeAlpha == lastAlpha &&
            rotationTimeMs == lastRotation
        ) {
            return cached
        }
        lastActive = activeBitmap
        lastPrevious = previousBitmap
        lastAlpha = crossfadeAlpha
        lastRotation = rotationTimeMs

        useA = !useA
        val targetBmp = if (useA) bitmapA else bitmapB
        val targetCanvas = if (useA) canvasA else canvasB
        targetBmp.eraseColor(0)

        val curRotM = -360f * (rotationTimeMs % 130_000L) / 130_000f
        val curRotN = 360f * (rotationTimeMs % 90_000L) / 90_000f
        val curRotO = 360f * (rotationTimeMs % 70_000L) / 70_000f

        if (previousBitmap != null && crossfadeAlpha < 1f) {
            drawLayers(targetCanvas, previousBitmap, 1f - crossfadeAlpha, curRotM, curRotN, curRotO)
        }
        drawLayers(targetCanvas, activeBitmap, crossfadeAlpha, curRotM, curRotN, curRotO)

        scrimPaint.color = LIQUID_SCRIM_COLOR_1
        targetCanvas.drawPaint(scrimPaint)
        scrimPaint.color = LIQUID_SCRIM_COLOR_2
        targetCanvas.drawPaint(scrimPaint)

        liquidFastStackBlurInPlace(targetBmp, blurRadius, pixels, blurBuffers)

        val result = if (useA) imageA else imageB
        lastResult = result
        return result
    }

    private fun drawLayers(
        targetCanvas: AndroidCanvas,
        srcBitmap: Bitmap?,
        alpha: Float,
        curRotM: Float,
        curRotN: Float,
        curRotO: Float,
    ) {
        if (alpha <= 0f || srcBitmap == null || srcBitmap.isRecycled) return
        val srcH = srcBitmap.height.toFloat()
        if (srcBitmap.width <= 0 || srcH <= 0f) return

        layerPaint.alpha = (alpha * 255f).roundToInt().coerceIn(0, 255)
        val scale = maxDim / srcH

        workMatrix.setScale(scale, scale)
        workMatrix.postRotate(curRotM, pivot, pivot)
        workMatrix.postTranslate(offsetX, offsetY)
        targetCanvas.drawBitmap(srcBitmap, workMatrix, layerPaint)

        workMatrix.setScale(scale, scale)
        workMatrix.postRotate(curRotN, pivot, pivot)
        workMatrix.postTranslate(offsetX - 0.95f * w, offsetY - 0.7f * h)
        targetCanvas.drawBitmap(srcBitmap, workMatrix, layerPaint)

        workMatrix.setScale(scale, scale)
        workMatrix.postRotate(curRotO, pivot, pivot)
        workMatrix.postTranslate(offsetX - 0.5f * w, offsetY + 0.7f * h)
        workMatrix.postRotate(curRotO, w / 2f, h / 2f)
        targetCanvas.drawBitmap(srcBitmap, workMatrix, layerPaint)
    }
}

@RequiresApi(33)
private class LiquidShaderRenderer {
    private val shader = runCatching { RuntimeShader(LIQUID_BACKGROUND_SHADER) }.getOrNull()
    var available by mutableStateOf(shader != null)
        private set
    private val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG)
    private val shaderCache = LinkedHashMap<Bitmap, BitmapShader>(6, 0.75f, true)

    private fun bitmapShaderFor(textureBitmap: Bitmap): BitmapShader {
        shaderCache[textureBitmap]?.let { return it }
        val bs = BitmapShader(textureBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
        }
        if (shaderCache.size >= 4) {
            shaderCache.keys.firstOrNull()?.let { shaderCache.remove(it) }
        }
        shaderCache[textureBitmap] = bs
        return bs
    }

    fun draw(
        scope: DrawScope,
        active: PreparedLiquidArt,
        previous: PreparedLiquidArt?,
        alpha: Float,
        timeMs: Long,
    ): Boolean {
        val runtimeShader = shader ?: return false
        val activeTex = active.shaderTextureBitmap ?: return false
        if (!available || activeTex.isRecycled || scope.size.width <= 0f || scope.size.height <= 0f) return false
        val prevTex = previous?.shaderTextureBitmap?.takeUnless { it.isRecycled }
        return try {
            val w = scope.size.width
            val h = scope.size.height
            val activeShader = bitmapShaderFor(activeTex)
            val previousShader = prevTex?.let { bitmapShaderFor(it) } ?: activeShader
            runtimeShader.setInputShader("artwork", activeShader)
            runtimeShader.setInputShader("previous", previousShader)
            runtimeShader.setFloatUniform("viewport", w, h)
            runtimeShader.setFloatUniform("ratios", active.aspectRatio, previous?.aspectRatio ?: active.aspectRatio)
            val angles = liquidRotationAngles(timeMs)
            runtimeShader.setFloatUniform("cosines", cos(angles[0]), cos(angles[1]), cos(angles[2]))
            runtimeShader.setFloatUniform("sines", sin(angles[0]), sin(angles[1]), sin(angles[2]))
            runtimeShader.setFloatUniform("crossfade", if (prevTex == null) 1f else alpha)
            paint.shader = runtimeShader
            scope.drawIntoCanvas { it.nativeCanvas.drawRect(0f, 0f, w, h, paint) }
            true
        } catch (_: Exception) {
            available = false
            false
        }
    }
}

private class M3PlayLiquidRenderer {
    private var legacyCache: LegacyLiquidBlurCache? = null
    private val shaderRenderer = if (Build.VERSION.SDK_INT >= 33) LiquidShaderRenderer() else null

    fun draw(
        scope: DrawScope,
        active: PreparedLiquidArt,
        previous: PreparedLiquidArt?,
        crossfadeAlpha: Float,
        rotationTimeMs: Long,
    ) {
        val width = scope.size.width
        val height = scope.size.height
        if (width <= 0f || height <= 0f) return

        if (Build.VERSION.SDK_INT >= 33 &&
            shaderRenderer?.draw(scope, active, previous, crossfadeAlpha, rotationTimeMs) == true
        ) {
            return
        }

        val maxTargetDim = 128f
        val aspect = width / height
        val scaledW: Int
        val scaledH: Int
        if (aspect >= 1f) {
            scaledW = maxTargetDim.roundToInt()
            scaledH = (maxTargetDim / aspect).roundToInt().coerceAtLeast(1)
        } else {
            scaledW = (maxTargetDim * aspect).roundToInt().coerceAtLeast(1)
            scaledH = maxTargetDim.roundToInt()
        }

        val blurRadius = 20
        var current = legacyCache
        if (current == null || current.width != scaledW || current.height != scaledH || current.blurRadius != blurRadius) {
            current = LegacyLiquidBlurCache(scaledW, scaledH, blurRadius)
            legacyCache = current
        }

        val rendered = current.render(
            activeBitmap = active.sourceBitmap,
            previousBitmap = previous?.sourceBitmap,
            crossfadeAlpha = crossfadeAlpha,
            rotationTimeMs = rotationTimeMs,
        )

        val bw = (width * 1.3f).roundToInt()
        val bh = (height * 1.3f).roundToInt()
        val tx = -(bw - width.roundToInt()) / 2
        val ty = -(bh - height.roundToInt()) / 2

        scope.drawImage(
            image = rendered,
            dstOffset = IntOffset(tx, ty),
            dstSize = IntSize(bw, bh),
            filterQuality = FilterQuality.Low,
        )
    }
}

@Composable
fun LiquidBackground(
    artworkUrl: String?,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    isPlaying: Boolean = true,
    visible: Boolean = true,
) {
    val context = LocalContext.current
    var activeArt by remember {
        mutableStateOf(artworkUrl?.let { getCachedLiquidArt(it) } ?: lastRenderedLiquidArt)
    }
    var previousArt by remember { mutableStateOf<PreparedLiquidArt?>(null) }
    val crossfadeAlpha = remember { Animatable(1f) }

    LaunchedEffect(artworkUrl) {
        if (artworkUrl.isNullOrBlank()) {
            activeArt = null
            previousArt = null
            crossfadeAlpha.snapTo(1f)
            return@LaunchedEffect
        }

        val prepared = getCachedLiquidArt(artworkUrl) ?: withContext(Dispatchers.IO) {
            val request = ImageRequest.Builder(context)
                .data(artworkUrl)
                .size(256, 256)
                .allowHardware(false)
                .memoryCacheKey("liquid_bg_$artworkUrl")
                .build()
            val result = runCatching { context.imageLoader.execute(request) }.getOrNull()
            val rawBmp = result?.image?.toBitmap() ?: return@withContext null
            val softBmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && rawBmp.config == Bitmap.Config.HARDWARE) {
                runCatching { rawBmp.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull() ?: return@withContext null
            } else {
                rawBmp
            }
            val shaderTex = if (Build.VERSION.SDK_INT >= 33) {
                withContext(Dispatchers.Default) { buildLiquidShaderTextureBitmap(softBmp) }
            } else {
                null
            }
            val art = PreparedLiquidArt(
                url = artworkUrl,
                sourceBitmap = softBmp,
                shaderTextureBitmap = shaderTex,
                aspectRatio = softBmp.width.toFloat() / softBmp.height.coerceAtLeast(1),
            )
            putCachedLiquidArt(artworkUrl, art)
            art
        }

        if (prepared != null) {
            val prev = activeArt
            if (prev != null && prev.url != prepared.url) {
                previousArt = prev
                activeArt = prepared
                crossfadeAlpha.snapTo(0f)
                crossfadeAlpha.animateTo(1f, tween(1000))
                previousArt = null
            } else {
                previousArt = null
                activeArt = prepared
                crossfadeAlpha.snapTo(1f)
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var lifecycleStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            lifecycleStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val rotationTimeMs = remember { mutableLongStateOf(globalLiquidRotationTimeMs) }
    val rotationEnabled = animate && isPlaying && visible && lifecycleStarted
    LaunchedEffect(rotationEnabled) {
        if (!rotationEnabled) return@LaunchedEffect
        var lastCommitNs = 0L
        while (isActive) {
            withFrameNanos { frameNs ->
                if (lastCommitNs == 0L) {
                    lastCommitNs = frameNs
                } else if (frameNs - lastCommitNs >= 33_000_000L) {
                    val dtMs = ((frameNs - lastCommitNs) / 1_000_000L).coerceIn(0L, 250L)
                    val cur = rotationTimeMs.longValue + dtMs
                    rotationTimeMs.longValue = cur
                    globalLiquidRotationTimeMs = cur
                    lastCommitNs = frameNs
                }
            }
        }
    }

    val renderer = remember { M3PlayLiquidRenderer() }
    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds(),
    ) {
        val currentActive = activeArt
        if (currentActive != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                renderer.draw(
                    scope = this,
                    active = currentActive,
                    previous = previousArt,
                    crossfadeAlpha = crossfadeAlpha.value,
                    rotationTimeMs = rotationTimeMs.longValue,
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
            )
        }
    }
}
