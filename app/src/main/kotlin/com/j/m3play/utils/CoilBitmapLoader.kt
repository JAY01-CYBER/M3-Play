/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

/*
 * M3Play Utility Module
 *
 * Internal helper functions
 * Signature: M3PLAY::UTILITY::V1
 */

 package com.j.m3play.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.j.m3play.utils.reportException
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.media3.common.util.BitmapLoader
import coil3.imageLoader
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.delay
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.guava.future
import kotlin.math.roundToInt

class CoilBitmapLoader(
    private val context: Context,
    private val scope: CoroutineScope,
) : BitmapLoader {
    override fun supportsMimeType(mimeType: String): Boolean = mimeType.startsWith("image/")

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> =
        scope.future(Dispatchers.IO) {
            try {
                if (data.isEmpty()) {
                    throw IllegalArgumentException("Empty image data")
                }

                BitmapFactory.decodeByteArray(data, 0, data.size)?.also { bitmap ->
                    return@future bitmap
                }

                throw IllegalStateException("Could not decode image data")
            } catch (e: Exception) {
                reportException(e)
                return@future createBitmap(64, 64)
            }
        }

    private fun buildCandidateUris(uri: Uri): List<Uri> {
        val raw = uri.toString()
        if (!raw.startsWith("http://") && !raw.startsWith("https://")) {
            return listOf(uri)
        }

        val candidates = LinkedHashSet<String>()
        val whRegex = Regex("=w(\\d+)-h(\\d+)[^&?]*")
        val sRegex = Regex("=s(\\d+)[^&?]*")

        if (raw.contains("googleusercontent.com") || raw.contains("ggpht.com")) {
            whRegex.find(raw)?.let { match ->
                val origW = match.groupValues[1].toIntOrNull() ?: 512
                val origH = match.groupValues[2].toIntOrNull() ?: 512
                val (targetW, targetH) =
                    if (origW <= 0 || origH <= 0 || origW == origH) {
                        512 to 512
                    } else if (origW > origH) {
                        512 to ((512f * origH / origW).roundToInt().coerceAtLeast(1))
                    } else {
                        ((512f * origW / origH).roundToInt().coerceAtLeast(1)) to 512
                    }
                candidates.add(raw.replaceRange(match.range, "=w$targetW-h$targetH-l90-rj"))
            }
            sRegex.find(raw)?.let { match ->
                candidates.add(raw.replaceRange(match.range, "=s512"))
            }
        }

        val ytImgRegex = Regex("(https?://i\\.ytimg\\.com/vi(?:_webp)?/[^/]+/)(?:default|mqdefault|hqdefault|sddefault)(\\.(?:jpg|webp))(\\?.*)?$")
        ytImgRegex.matchEntire(raw)?.let { match ->
            val prefix = match.groupValues[1]
            val ext = match.groupValues[2]
            val query = match.groupValues[3]
            candidates.add("${prefix}hqdefault$ext$query")
            candidates.add("${prefix}sddefault$ext$query")
            candidates.add("${prefix}hqdefault$ext$query")
        }

        candidates.add(raw)
        return candidates.map { Uri.parse(it) }
    }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> =
        scope.future(Dispatchers.IO) {
            val maxArtworkSizePx = 512
            val candidateUris = buildCandidateUris(uri)
            val fallbackUri = candidateUris.last()

            for (candidateUri in candidateUris) {
                val maxAttempts = if (candidateUri == fallbackUri) 2 else 1
                for (attempt in 1..maxAttempts) {
                    try {
                        val request = ImageRequest.Builder(context)
                            .data(candidateUri)
                            .allowHardware(false)
                            .size(maxArtworkSizePx, maxArtworkSizePx)
                            .build()

                        val result = context.imageLoader.execute(request)

                        when (result) {
                            is SuccessResult -> {
                                try {
                                    val bitmap = result.image.toBitmap()
                                    val scaled =
                                        if (bitmap.width <= 0 || bitmap.height <= 0) {
                                            null
                                        } else if (bitmap.width <= maxArtworkSizePx && bitmap.height <= maxArtworkSizePx) {
                                            bitmap
                                        } else {
                                            val scale =
                                                minOf(
                                                    maxArtworkSizePx.toFloat() / bitmap.width.toFloat(),
                                                    maxArtworkSizePx.toFloat() / bitmap.height.toFloat(),
                                                )
                                            val targetWidth = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
                                            val targetHeight = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
                                            Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
                                        }

                                    if (scaled != null) {
                                        val independent = createBitmap(scaled.width, scaled.height)
                                        android.graphics.Canvas(independent).drawBitmap(scaled, 0f, 0f, null)
                                        return@future independent
                                    }
                                } catch (e: Exception) {
                                    reportException(e)
                                }
                            }

                            is ErrorResult -> {
                                if (candidateUri == fallbackUri) {
                                    result.throwable?.let { reportException(it) }
                                }
                            }
                        }
                    } catch (e: Exception) {
                        if (candidateUri == fallbackUri) {
                            reportException(e)
                        }
                    }

                    if (attempt < maxAttempts) {
                        delay(200L * attempt)
                    }
                }
            }
            createBitmap(64, 64)
        }
}
