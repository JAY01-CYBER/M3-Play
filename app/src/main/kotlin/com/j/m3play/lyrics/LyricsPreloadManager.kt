/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

/*
 * M3Play - Modern Music Player
 *
 * Copyright (c) 2026 JAY01-CYBER
 * Signature: M3PLAY::GENERAL::V1
 */

package com.j.m3play.lyrics

import android.util.Log
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import com.j.m3play.constants.PreloadQueueLyricsEnabledKey
import com.j.m3play.constants.QueueLyricsPreloadCountKey
import com.j.m3play.db.MusicDatabase
import com.j.m3play.db.entities.LyricsEntity
import com.j.m3play.models.MediaMetadata
import com.j.m3play.utils.NetworkConnectivityObserver
import com.j.m3play.utils.dataStore
import com.j.m3play.utils.reportException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

/**
 * Manages pre-loading of lyrics and high-resolution artwork for current and upcoming songs in the queue.
 */
class LyricsPreloadManager @Inject constructor(
    @ApplicationContext private val context: android.content.Context,
    private val database: MusicDatabase,
    private val networkConnectivity: NetworkConnectivityObserver,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lyricsHelper by lazy { LyricsHelper(context, networkConnectivity) }
    private var preloadJob: Job? = null

    @Volatile
    private var lastPrefetchedSignature: String = ""

    private val prefetchedArtworkUrls = object : LinkedHashSet<String>() {
        override fun add(element: String): Boolean {
            if (size >= MAX_CACHED_ARTWORK_URLS) {
                val iterator = iterator()
                if (iterator.hasNext()) {
                    iterator.next()
                    iterator.remove()
                }
            }
            return super.add(element)
        }
    }

    /**
     * Called when the active song changes in the player.
     */
    fun onSongChanged(currentIndex: Int, queue: List<MediaMetadata>) {
        triggerPrefetch(currentIndex, queue, force = true)
    }

    /**
     * Called when queue items are added, removed, or reordered (e.g., Play Next).
     */
    fun onQueueUpdated(currentIndex: Int, queue: List<MediaMetadata>) {
        triggerPrefetch(currentIndex, queue, force = false)
    }

    private fun triggerPrefetch(currentIndex: Int, queue: List<MediaMetadata>, force: Boolean) {
        if (queue.isEmpty() || currentIndex !in queue.indices) return

        val currentSong = queue[currentIndex]
        val upcomingWindow = getNextSongs(queue, currentIndex, MAX_ARTWORK_PRELOAD_COUNT)
        val signature = buildString {
            append(currentSong.id)
            append("->")
            append(upcomingWindow.joinToString(",") { it.id })
        }

        if (!force && signature == lastPrefetchedSignature) {
            return
        }
        lastPrefetchedSignature = signature

        // Warm artwork cache immediately for current & upcoming tracks (UI + Notification)
        prefetchArtwork(currentSong)
        upcomingWindow.forEach { prefetchArtwork(it) }

        preloadJob?.cancel()
        preloadJob = scope.launch {
            try {
                val isNetworkAvailable =
                    try {
                        networkConnectivity.isCurrentlyConnected()
                    } catch (_: Exception) {
                        true
                    }

                if (!isNetworkAvailable) {
                    Log.w(TAG, "Network unavailable, skipping lyrics pre-load")
                    return@launch
                }

                // Ensure active track lyrics are cached first so opening Lyrics sheet is instant
                preloadSingleSongLyrics(currentSong)

                val preferences = context.dataStore.data.first()
                val isEnabled = preferences[PreloadQueueLyricsEnabledKey] ?: true
                if (!isEnabled) {
                    Log.d(TAG, "Queue lyrics pre-load is disabled")
                    return@launch
                }

                val preloadCount =
                    (preferences[QueueLyricsPreloadCountKey] ?: DEFAULT_PRELOAD_COUNT)
                        .coerceIn(1, 10)
                val nextSongs = getNextSongs(queue, currentIndex, preloadCount)
                if (nextSongs.isEmpty()) return@launch

                Log.d(TAG, "Pre-loading lyrics for ${nextSongs.size} upcoming songs")
                nextSongs.forEach { song ->
                    preloadSingleSongLyrics(song)
                }
            } catch (e: Exception) {
                reportException(e)
            }
        }
    }

    private fun getNextSongs(queue: List<MediaMetadata>, currentIndex: Int, count: Int): List<MediaMetadata> {
        if (queue.isEmpty() || currentIndex < 0) return emptyList()
        val startIndex = currentIndex + 1
        if (startIndex >= queue.size) return emptyList()
        val endIndex = minOf(startIndex + count, queue.size)
        return queue.subList(startIndex, endIndex)
    }

    private suspend fun preloadSingleSongLyrics(song: MediaMetadata) {
        val existingLyrics = database.lyrics(song.id).first()
        if (existingLyrics != null && existingLyrics.lyrics != LyricsEntity.LYRICS_NOT_FOUND) {
            return
        }

        try {
            val result = fetchLyricsForSong(song)
            if (result != null && result.lyrics != LyricsEntity.LYRICS_NOT_FOUND) {
                database.query {
                    upsert(
                        LyricsEntity(
                            id = song.id,
                            lyrics = result.lyrics,
                            provider = result.providerName,
                        ),
                    )
                }
                Log.d(TAG, "Pre-loaded lyrics for: ${song.title} (${result.providerName})")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to pre-load lyrics for ${song.title}: ${e.message}")
        }
    }

    private suspend fun fetchLyricsForSong(song: MediaMetadata): LyricsResult? {
        return try {
            val preferred = lyricsHelper.getLyrics(song, preferredProviderOnly = true)
            if (preferred.lyrics != LyricsEntity.LYRICS_NOT_FOUND && preferred.lyrics.isNotBlank()) {
                preferred
            } else {
                lyricsHelper.getLyrics(song, preferredProviderOnly = false)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error fetching lyrics for ${song.title}: ${e.message}")
            null
        }
    }

    private fun prefetchArtwork(song: MediaMetadata) {
        val rawUrl = song.thumbnailUrl?.trim().orEmpty()
        if (rawUrl.isBlank()) return

        val urlsToWarm = LinkedHashSet<String>(2)
        urlsToWarm.add(rawUrl)
        normalizeNotificationArtworkUrl(rawUrl)?.let { urlsToWarm.add(it) }

        val loader = context.imageLoader
        for (url in urlsToWarm) {
            val shouldEnqueue = synchronized(prefetchedArtworkUrls) {
                prefetchedArtworkUrls.add(url)
            }
            if (!shouldEnqueue) continue

            runCatching {
                val requestBuilder = ImageRequest.Builder(context)
                    .data(url)
                    .allowHardware(false)
                if (url != rawUrl) {
                    requestBuilder.size(512, 512)
                }
                loader.enqueue(requestBuilder.build())
            }
        }
    }

    private fun normalizeNotificationArtworkUrl(raw: String): String? {
        if (!raw.contains("googleusercontent.com") && !raw.contains("ggpht.com")) {
            return null
        }
        val whRegex = Regex("=w(\\d+)-h(\\d+)[^&?]*")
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
            return raw.replaceRange(match.range, "=w$targetW-h$targetH-l90-rj")
        }
        val sRegex = Regex("=s(\\d+)[^&?]*")
        sRegex.find(raw)?.let { match ->
            return raw.replaceRange(match.range, "=s512")
        }
        return null
    }

    fun cancel() {
        preloadJob?.cancel()
        preloadJob = null
    }

    fun destroy() {
        cancel()
        scope.cancel()
    }

    companion object {
        private const val TAG = "LyricsPreloadManager"
        private const val DEFAULT_PRELOAD_COUNT = 3
        private const val MAX_ARTWORK_PRELOAD_COUNT = 3
        private const val MAX_CACHED_ARTWORK_URLS = 160
    }
}
