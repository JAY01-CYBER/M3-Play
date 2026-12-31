/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

/*
 * ╭────────────────────────────────────────────╮
 * │            M3Play Core Engine              │
 * │--------------------------------------------│
 * │  Handles playback, audio pipeline & logic  │
 * │                                            │
 * │  Signature: M3PLAY::CORE::ENGINE::V1       │
 * ╰────────────────────────────────────────────╯
 */

package com.j.m3play.playback

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.minutes

class SleepTimer(
    private val scope: CoroutineScope,
    val player: Player,
    private val playbackFadeFactor: MutableStateFlow<Float> = MutableStateFlow(1f),
) : Player.Listener {
    private var sleepTimerJob: Job? = null

    var triggerTime by mutableStateOf(-1L)
        private set

    var pauseWhenSongEnd by mutableStateOf(false)
        private set

    var fadeOutEnabled by mutableStateOf(true)
        private set

    val isActive: Boolean
        get() = triggerTime != -1L || pauseWhenSongEnd

    fun setFadeOut(enabled: Boolean) {
        fadeOutEnabled = enabled
        if (!enabled) {
            playbackFadeFactor.value = 1f
        }
    }

    fun start(minute: Int) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        playbackFadeFactor.value = 1f

        if (minute == -1) {
            triggerTime = -1L
            pauseWhenSongEnd = true
            sleepTimerJob =
                scope.launch {
                    while (isActive && pauseWhenSongEnd) {
                        if (fadeOutEnabled && player.isPlaying) {
                            val duration = player.duration
                            val position = player.currentPosition
                            if (duration > MIN_TRACK_DURATION_FOR_FADE_MS && position >= 0L) {
                                val remainingMs = duration - position
                                if (remainingMs in 1L..FADE_OUT_DURATION_MS) {
                                    val fraction = (remainingMs.toFloat() / FADE_OUT_DURATION_MS.toFloat()).coerceIn(0f, 1f)
                                    playbackFadeFactor.value = fraction * fraction
                                } else if (remainingMs > FADE_OUT_DURATION_MS && playbackFadeFactor.value < 1f) {
                                    playbackFadeFactor.value = 1f
                                }
                            }
                        } else if (playbackFadeFactor.value < 1f) {
                            playbackFadeFactor.value = 1f
                        }
                        delay(150L)
                    }
                }
        } else {
            pauseWhenSongEnd = false
            val totalMs = minute.coerceAtLeast(1).minutes.inWholeMilliseconds
            triggerTime = System.currentTimeMillis() + totalMs
            sleepTimerJob =
                scope.launch {
                    if (fadeOutEnabled) {
                        val fadeDurationMs = minOf(FADE_OUT_DURATION_MS, totalMs / 2L).coerceAtLeast(1_000L)
                        val waitMs = (totalMs - fadeDurationMs).coerceAtLeast(0L)
                        if (waitMs > 0L) {
                            delay(waitMs)
                        }
                        val steps = 25
                        val stepDelayMs = (fadeDurationMs / steps).coerceAtLeast(40L)
                        for (step in 1..steps) {
                            val remainingFraction = 1f - (step.toFloat() / steps.toFloat())
                            playbackFadeFactor.value = (remainingFraction * remainingFraction).coerceIn(0f, 1f)
                            delay(stepDelayMs)
                        }
                        playbackFadeFactor.value = 0f
                    } else {
                        delay(totalMs)
                    }

                    player.pause()
                    triggerTime = -1L
                    delay(150L)
                    playbackFadeFactor.value = 1f
                }
        }
    }

    fun clear() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        pauseWhenSongEnd = false
        triggerTime = -1L
        playbackFadeFactor.value = 1f
    }

    override fun onMediaItemTransition(
        mediaItem: MediaItem?,
        reason: Int,
    ) {
        if (pauseWhenSongEnd) {
            pauseWhenSongEnd = false
            sleepTimerJob?.cancel()
            sleepTimerJob = null
            player.pause()
            playbackFadeFactor.value = 1f
        }
    }

    override fun onPlaybackStateChanged(
        @Player.State playbackState: Int,
    ) {
        if (playbackState == Player.STATE_ENDED && pauseWhenSongEnd) {
            pauseWhenSongEnd = false
            sleepTimerJob?.cancel()
            sleepTimerJob = null
            player.pause()
            playbackFadeFactor.value = 1f
        }
    }

    companion object {
        private const val FADE_OUT_DURATION_MS = 5_000L
        private const val MIN_TRACK_DURATION_FOR_FADE_MS = 8_000L
    }
}
