/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.ui.screens.settings

import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import com.j.m3play.db.entities.Song
import com.j.m3play.utils.DiscordImageResolver
import com.j.m3play.utils.DiscordRPC
import com.my.kizzy.repository.KizzyRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

object DiscordPresenceManager {
    private val started = AtomicBoolean(false)
    private var scope: CoroutineScope? = null
    private var job: Job? = null
    private var immediateSyncJob: Job? = null
    private var imageJob: Job? = null
    private var lifecycleObserver: LifecycleEventObserver? = null
    private var rpcInstance: DiscordRPC? = null
    private var rpcToken: String? = null
    private val logTag = "DiscordPresenceManager"

    private var lastStartContext: Context? = null
    private var lastToken: String? = null
    private var lastSongProvider: (() -> Song?)? = null
    private var lastPositionProvider: (() -> Long)? = null
    private var lastIsPausedProvider: (() -> Boolean)? = null
    private var lastIntervalProvider: (() -> Long)? = null

    private var consecutiveFailures = 0
    private const val MAX_CONSECUTIVE_FAILURES = 3
    private var lastRestartTime = 0L
    private const val MIN_RESTART_INTERVAL = 15_000L

    private val syncGeneration = AtomicLong(0L)
    private val rpcMutex = Mutex()

    private val _lastRpcStartTime = MutableStateFlow<Long?>(null)
    val lastRpcStartTimeFlow = _lastRpcStartTime.asStateFlow()
    val lastRpcStartTime: Long? get() = _lastRpcStartTime.value

    private val _lastRpcEndTime = MutableStateFlow<Long?>(null)
    val lastRpcEndTimeFlow = _lastRpcEndTime.asStateFlow()
    val lastRpcEndTime: Long? get() = _lastRpcEndTime.value

    fun setLastRpcTimestamps(start: Long?, end: Long?) {
        _lastRpcStartTime.value = start
        _lastRpcEndTime.value = end
    }

    suspend fun getOrCreateRpc(context: Context, rawToken: String): DiscordRPC {
        val token = rawToken.trim().removeSurrounding("\"")
        KizzyRepository.setGlobalToken(token)
        if (rpcInstance == null || rpcToken != token) {
            runCatching { rpcInstance?.stopActivity() }
            runCatching { rpcInstance?.closeRPC() }
            rpcInstance = DiscordRPC(context.applicationContext, token)
            rpcToken = token
        }
        return rpcInstance!!
    }

    suspend fun updatePresence(
        context: Context,
        token: String,
        song: Song?,
        positionMs: Long,
        isPaused: Boolean,
    ): Boolean = withContext(Dispatchers.IO) {
        val generation = syncGeneration.incrementAndGet()
        imageJob?.cancel()

        rpcMutex.withLock {
            try {
                if (token.isBlank()) {
                    Timber.tag(logTag).w("updatePresence skipped (token missing)")
                    return@withLock false
                }

                val rpc = getOrCreateRpc(context, token)

                if (song == null) {
                    rpc.stopActivity()
                    consecutiveFailures = 0
                    return@withLock true
                }

                val hadCachedImages = DiscordImageResolver.getCachedImages(song.song.id) != null
                val sendStart = System.currentTimeMillis()
                val result = rpc.updateSong(
                    song = song,
                    currentPlaybackTimeMillis = positionMs,
                    isPaused = isPaused,
                    skipImageNetworkResolve = !hadCachedImages,
                )

                if (result.isSuccess) {
                    consecutiveFailures = 0
                    if (!isPaused) {
                        val now = System.currentTimeMillis()
                        val calcStart = now - positionMs
                        val calcEnd = calcStart + song.song.duration * 1000L
                        setLastRpcTimestamps(calcStart, calcEnd)
                    }

                    if (!hadCachedImages) {
                        val activeScope = scope ?: CoroutineScope(SupervisorJob() + Dispatchers.IO)
                        imageJob = activeScope.launch {
                            if (syncGeneration.get() != generation) return@launch
                            val resolved = runCatching {
                                withTimeoutOrNull(4_500L) {
                                    DiscordImageResolver.resolveImagesForSong(context.applicationContext, song)
                                }
                            }.getOrNull() ?: return@launch

                            if (syncGeneration.get() != generation) return@launch
                            if (resolved.thumbnailResolvedId != null || resolved.artistResolvedId != null) {
                                rpcMutex.withLock {
                                    if (syncGeneration.get() != generation) return@withLock
                                    val elapsed = System.currentTimeMillis() - sendStart
                                    runCatching {
                                        rpc.updateSong(
                                            song = song,
                                            currentPlaybackTimeMillis = positionMs + elapsed,
                                            isPaused = isPaused,
                                            skipImageNetworkResolve = false,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    true
                } else {
                    consecutiveFailures++
                    Timber.tag(logTag).w("updatePresence failed (consecutive=%d)", consecutiveFailures)
                    false
                }
            } catch (ex: Exception) {
                consecutiveFailures++
                Timber.tag(logTag).e(ex, "updatePresence exception (consecutive=%d)", consecutiveFailures)
                false
            }
        }
    }

    fun requestImmediateSync(debounceMs: Long = 200L) {
        val ctx = lastStartContext ?: return
        val token = lastToken ?: return
        val songProv = lastSongProvider ?: return
        val posProv = lastPositionProvider ?: return
        val pausedProv = lastIsPausedProvider ?: return

        immediateSyncJob?.cancel()
        val activeScope = scope ?: CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scope = it }
        immediateSyncJob = activeScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            val (song, position, isPaused) = withContext(Dispatchers.Main) {
                Triple(songProv(), posProv(), pausedProv())
            }
            val success = updatePresence(
                context = ctx,
                token = token,
                song = song,
                positionMs = position,
                isPaused = isPaused,
            )
            if (!success && consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                restart()
            }
        }
    }

    fun start(
        context: Context,
        token: String,
        songProvider: () -> Song?,
        positionProvider: () -> Long,
        isPausedProvider: () -> Boolean,
        intervalProvider: () -> Long,
    ) {
        lastStartContext = context.applicationContext
        lastToken = token
        lastSongProvider = songProvider
        lastPositionProvider = positionProvider
        lastIsPausedProvider = isPausedProvider
        lastIntervalProvider = intervalProvider

        if (started.getAndSet(true)) {
            requestImmediateSync(debounceMs = 0L)
            return
        }

        resetFailureCount()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        job = scope!!.launch {
            try {
                val (firstSong, firstPosition, firstIsPaused) = withContext(Dispatchers.Main) {
                    Triple(songProvider(), positionProvider(), isPausedProvider())
                }
                updatePresence(
                    context = context.applicationContext,
                    token = token,
                    song = firstSong,
                    positionMs = firstPosition,
                    isPaused = firstIsPaused,
                )
            } catch (e: Exception) {
                Timber.tag(logTag).e(e, "initial updatePresence failed")
            }

            while (isActive) {
                val delayMs = intervalProvider()
                if (delayMs <= 0L) break
                delay(delayMs)
                try {
                    val (song, position, isPaused) = withContext(Dispatchers.Main) {
                        Triple(songProvider(), positionProvider(), isPausedProvider())
                    }
                    updatePresence(
                        context = context.applicationContext,
                        token = token,
                        song = song,
                        positionMs = position,
                        isPaused = isPaused,
                    )
                } catch (e: CancellationException) {
                    break
                } catch (e: Exception) {
                    Timber.tag(logTag).e(e, "periodic loop error")
                }
            }
        }

        lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_DESTROY) {
                stop()
            }
        }
        ProcessLifecycleOwner.get().lifecycle.addObserver(lifecycleObserver!!)
    }

    fun restart(): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastRestartTime < MIN_RESTART_INTERVAL) return false
        val ctx = lastStartContext ?: return false
        val token = lastToken ?: return false
        val songProv = lastSongProvider ?: return false
        val posProv = lastPositionProvider ?: return false
        val pausedProv = lastIsPausedProvider ?: return false
        val intervalProv = lastIntervalProvider ?: return false

        lastRestartTime = now
        consecutiveFailures = 0
        stop()
        start(ctx, token, songProv, posProv, pausedProv, intervalProv)
        return true
    }

    fun resetFailureCount() {
        consecutiveFailures = 0
    }

    suspend fun updateNow(
        context: Context,
        token: String,
        song: Song?,
        positionMs: Long,
        isPaused: Boolean,
    ): Boolean = updatePresence(
        context = context,
        token = token,
        song = song,
        positionMs = positionMs,
        isPaused = isPaused,
    )

    fun stop() {
        if (!started.getAndSet(false)) return

        syncGeneration.incrementAndGet()
        immediateSyncJob?.cancel()
        immediateSyncJob = null
        imageJob?.cancel()
        imageJob = null

        val rpcToClose = rpcInstance
        rpcInstance = null
        rpcToken = null

        job?.cancel()
        job = null
        scope?.cancel()
        scope = null
        lifecycleObserver?.let {
            runCatching { ProcessLifecycleOwner.get().lifecycle.removeObserver(it) }
        }
        lifecycleObserver = null

        if (rpcToClose != null) {
            CoroutineScope(Dispatchers.IO).launch {
                runCatching { rpcToClose.stopActivity() }
                runCatching { rpcToClose.closeRPC() }
            }
        }
        Timber.tag(logTag).d("stopped")
    }

    fun isRunning(): Boolean = started.get()
}
