/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

package com.j.m3play.utils

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.inspector.MediaExtractorCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

/**
 * Extracts 4 short highlight clips (3 seconds each, lossless remux with zero re-encoding)
 * from a YouTube Music Video stream into a single local MP4/WebM file cached on disk.
 *
 * Playing the resulting 12-second local file with ExoPlayer REPEAT_MODE_ONE eliminates
 * network seek stalls and rebuffering completely.
 */
object YouTubeCanvasClipMuxer {
    private const val TAG = "YouTubeCanvasMuxer"
    private const val CACHE_DIR_NAME = "yt_canvas_clips"
    private const val MAX_CACHE_BYTES = 48L * 1024L * 1024L
    private const val MAX_CACHE_FILES = 24
    private const val CLIP_COUNT = 4
    private const val CLIP_DURATION_MS = 3_000L
    private const val MUX_TIMEOUT_MS = 14_000L

    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<File?>>()

    fun parseDurationMsFromUrl(url: String): Long? {
        val dur = runCatching { Uri.parse(url).getQueryParameter("dur")?.toDoubleOrNull() }.getOrNull()
        return dur?.takeIf { it > 0.0 }?.times(1000.0)?.toLong()
    }

    fun getCachedClipFile(context: Context, url: String): File? {
        val cacheDir = File(context.cacheDir, CACHE_DIR_NAME)
        if (!cacheDir.exists()) return null
        val key = buildStableCacheKey(url)
        return findCachedFile(cacheDir, key)?.also {
            it.setLastModified(System.currentTimeMillis())
        }
    }

    @OptIn(UnstableApi::class)
    suspend fun prepareClips(
        context: Context,
        url: String,
        dataSourceFactory: DataSource.Factory,
    ): File? {
        val cacheDir = File(context.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }
        val key = buildStableCacheKey(url)

        findCachedFile(cacheDir, key)?.let { cached ->
            cached.setLastModified(System.currentTimeMillis())
            return cached
        }

        val ownDeferred = CompletableDeferred<File?>()
        val existing = inFlight.putIfAbsent(key, ownDeferred)
        if (existing != null) {
            val shared = existing.await()
            if (shared != null && shared.exists() && shared.length() > 0L) {
                return shared
            }
            // Predecessor was cancelled or failed; retry once via cache check.
            return findCachedFile(cacheDir, key)
        }

        return try {
            val result = withContext(Dispatchers.IO) {
                withTimeoutOrNull(MUX_TIMEOUT_MS) {
                    muxHighlightClips(
                        url = url,
                        dataSourceFactory = dataSourceFactory,
                        cacheDir = cacheDir,
                        cacheKey = key,
                    )
                }
            }
            ownDeferred.complete(result)
            result
        } catch (e: CancellationException) {
            ownDeferred.complete(null)
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed to mux YouTube canvas clips: ${e.message}")
            ownDeferred.complete(null)
            null
        } finally {
            inFlight.remove(key, ownDeferred)
            if (!ownDeferred.isCompleted) {
                ownDeferred.complete(null)
            }
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun muxHighlightClips(
        url: String,
        dataSourceFactory: DataSource.Factory,
        cacheDir: File,
        cacheKey: String,
    ): File? {
        val coroutineCtx = currentCoroutineContext()
        val extractor = MediaExtractorCompat(DefaultExtractorsFactory(), dataSourceFactory)
        val tempFile = File.createTempFile("canvas-mux-", ".tmp", cacheDir)
        var muxer: MediaMuxer? = null
        var finalFile: File? = null

        try {
            extractor.setDataSource(Uri.parse(url), 0L)
            val videoTrack = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index)
                    .getString(MediaFormat.KEY_MIME)
                    ?.startsWith("video/", ignoreCase = true) == true
            } ?: return null

            val format = extractor.getTrackFormat(videoTrack)
            extractor.selectTrack(videoTrack)

            val formatDurationMs = format
                .takeIf { it.containsKey(MediaFormat.KEY_DURATION) }
                ?.getLong(MediaFormat.KEY_DURATION)
                ?.div(1000L)
                ?.takeIf { it > 0L }
            val videoDurationMs = formatDurationMs ?: parseDurationMsFromUrl(url)
            val clips = selectHighlightClips(videoDurationMs)
            if (clips.isEmpty()) return null

            val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
            val isWebm = mime in setOf("video/x-vnd.on2.vp8", "video/x-vnd.on2.vp9")
            val containerFormat = if (isWebm) {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
            } else {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
            }
            val extension = if (isWebm) ".webm" else ".mp4"

            val writer = MediaMuxer(tempFile.absolutePath, containerFormat).also { muxer = it }
            if (format.containsKey(MediaFormat.KEY_ROTATION)) {
                writer.setOrientationHint(format.getInteger(MediaFormat.KEY_ROTATION))
            }
            val outputTrack = writer.addTrack(format)
            writer.start()

            var buffer = ByteBuffer.allocateDirect(256 * 1024)
            val bufferInfo = MediaCodec.BufferInfo()
            var timelineUs = 0L
            var writtenClips = 0
            val usedStartsUs = HashSet<Long>()

            for ((startMs, endMs) in clips) {
                coroutineCtx.ensureActive()
                if (endMs <= startMs) continue

                extractor.seekTo(startMs * 1000L, MediaExtractorCompat.SEEK_TO_CLOSEST_SYNC)
                val startUs = extractor.sampleTime
                if (startUs < 0L) continue
                if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC == 0) continue
                if (!usedStartsUs.add(startUs)) continue

                val clipLenUs = (endMs - startMs) * 1000L
                val endUs = startUs + clipLenUs
                var lastUs = startUs
                var previousUs = startUs
                var sampleCount = 0

                while (extractor.sampleTime in startUs until endUs) {
                    coroutineCtx.ensureActive()
                    val sampleTime = extractor.sampleTime
                    val size = extractor.sampleSize
                    if (size !in 1L..Int.MAX_VALUE.toLong()) break
                    if (buffer.capacity() < size) {
                        buffer = ByteBuffer.allocateDirect(size.toInt())
                    }
                    buffer.clear()
                    val read = extractor.readSampleData(buffer, 0)
                    if (read <= 0) break
                    if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_ENCRYPTED != 0) {
                        return null
                    }
                    val flags = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
                        MediaCodec.BUFFER_FLAG_KEY_FRAME
                    } else {
                        0
                    }
                    bufferInfo.set(0, read, timelineUs + (sampleTime - startUs), flags)
                    writer.writeSampleData(outputTrack, buffer, bufferInfo)
                    if (sampleTime > lastUs) {
                        previousUs = lastUs
                        lastUs = sampleTime
                    } else if (sampleTime > previousUs && sampleTime < lastUs) {
                        previousUs = sampleTime
                    }
                    sampleCount++
                    if (!extractor.advance()) break
                }

                if (sampleCount > 0) {
                    val frameStepUs = (lastUs - previousUs).takeIf { it > 0L } ?: 33_333L
                    timelineUs += (lastUs - startUs) + frameStepUs
                    writtenClips++
                }
            }

            if (writtenClips == 0) return null

            writer.stop()
            writer.release()
            muxer = null
            coroutineCtx.ensureActive()

            val target = File(cacheDir, "$cacheKey$extension")
            if (target.exists()) target.delete()
            if (tempFile.renameTo(target) && target.length() > 0L) {
                target.setLastModified(System.currentTimeMillis())
                finalFile = target
                pruneCache(cacheDir)
                Log.d(TAG, "Muxed $writtenClips YouTube canvas clips (${target.length() / 1024} KB) -> ${target.name}")
                return target
            }
            return null
        } finally {
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
            if (finalFile == null && tempFile.exists()) {
                tempFile.delete()
            }
        }
    }

    private fun selectHighlightClips(durationMs: Long?): List<Pair<Long, Long>> {
        if (durationMs == null) {
            return listOf(
                18_000L to 21_000L,
                48_000L to 51_000L,
                78_000L to 81_000L,
                108_000L to 111_000L,
            )
        }
        if (durationMs <= 16_000L) {
            val end = durationMs.coerceAtMost(12_000L)
            return if (end > 1_000L) listOf(0L to end) else emptyList()
        }
        val minStart = (durationMs * 0.12).toLong().coerceAtLeast(0L)
        val maxStart = (durationMs * 0.85 - CLIP_DURATION_MS).toLong().coerceAtLeast(minStart)
        val span = (maxStart - minStart).coerceAtLeast(1L)
        val slice = (span / CLIP_COUNT.toLong()).coerceAtLeast(1L)
        return List(CLIP_COUNT) { idx ->
            val qStart = minStart + idx * slice
            val qEnd = (qStart + slice - 1L).coerceAtMost(maxStart)
            val start = if (qEnd > qStart) Random.nextLong(qStart, qEnd + 1L) else qStart
            start to (start + CLIP_DURATION_MS)
        }
    }

    private fun buildStableCacheKey(url: String): String {
        val uri = runCatching { Uri.parse(url) }.getOrNull()
        val itag = uri?.getQueryParameter("itag")
        val clen = uri?.getQueryParameter("clen")
        val dur = uri?.getQueryParameter("dur")
        val raw = if (!itag.isNullOrBlank() && !clen.isNullOrBlank() && !dur.isNullOrBlank()) {
            "yt_${itag}_${clen}_${dur}"
        } else {
            url
        }
        return MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8))
            .take(12)
            .joinToString("") { "%02x".format(it) }
    }

    private fun findCachedFile(cacheDir: File, key: String): File? {
        for (ext in arrayOf(".mp4", ".webm")) {
            val f = File(cacheDir, "$key$ext")
            if (f.exists() && f.length() > 1024L) return f
        }
        return null
    }

    private fun pruneCache(cacheDir: File) {
        val files = cacheDir.listFiles { f -> f.isFile && (f.name.endsWith(".mp4") || f.name.endsWith(".webm")) }
            ?.sortedByDescending { it.lastModified() }
            ?: return
        var totalBytes = 0L
        for ((index, file) in files.withIndex()) {
            totalBytes += file.length()
            if (index >= MAX_CACHE_FILES || totalBytes > MAX_CACHE_BYTES) {
                file.delete()
            }
        }
    }
}
