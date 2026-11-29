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

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> =
        scope.future(Dispatchers.IO) {
            // MediaSession artwork is also used by the lock screen and notification.
            // Do not cap it to the old 128dp icon size (max 512px): that causes blurry artwork.
            // Keep up to the same 1200px source resolution used by the player artwork URLs.
            val maxArtworkSizePx = 1200
            val attempts = 3
            for (attempt in 1..attempts) {
                try {
                    val request = ImageRequest.Builder(context)
                        .data(uri)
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

                                if (scaled == null) {
                                    return@future createBitmap(64, 64)
                                }

                                return@future scaled.copy(Bitmap.Config.ARGB_8888, false)
                            } catch (e: Exception) {
                                reportException(e)
                            }
                        }

                        is ErrorResult -> {
                            result.throwable?.let { reportException(it) }
                        }
                    }
                } catch (e: Exception) {
                    reportException(e)
                }

                if (attempt < attempts) {
                    delay(250L * attempt)
                    continue
                }
            }
            createBitmap(64, 64)
        }
}
