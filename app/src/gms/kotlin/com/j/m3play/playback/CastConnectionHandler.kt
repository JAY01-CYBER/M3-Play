package com.j.m3play.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaQueueItem
import com.google.android.gms.cast.MediaSeekOptions
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManager
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.media.RemoteMediaClient
import com.google.android.gms.common.images.WebImage
import com.j.m3play.extensions.metadata
import com.j.m3play.models.MediaMetadata as AppMediaMetadata
import com.j.m3play.ui.utils.resize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import timber.log.Timber

class CastConnectionHandler(
    private val context: Context,
    private val scope: CoroutineScope,
    private val musicService: MusicService,
) {
    private var castContext: CastContext? = null
    private var sessionManager: SessionManager? = null
    private var mediaRouter: MediaRouter? = null
    private var routeSelector: MediaRouteSelector? = null
    private var remoteMediaClient: RemoteMediaClient? = null
    private var castSession: CastSession? = null

    private val _isCasting = MutableStateFlow(false)
    val isCasting: StateFlow<Boolean> = _isCasting.asStateFlow()

    private val _isConnecting = MutableStateFlow(false)
    val isConnecting: StateFlow<Boolean> = _isConnecting.asStateFlow()

    private val _castDeviceName = MutableStateFlow<String?>(null)
    val castDeviceName: StateFlow<String?> = _castDeviceName.asStateFlow()

    private val _castPosition = MutableStateFlow(0L)
    val castPosition: StateFlow<Long> = _castPosition.asStateFlow()

    private val _castDuration = MutableStateFlow(0L)
    val castDuration: StateFlow<Long> = _castDuration.asStateFlow()

    private val _castIsPlaying = MutableStateFlow(false)
    val castIsPlaying: StateFlow<Boolean> = _castIsPlaying.asStateFlow()

    private val _castIsBuffering = MutableStateFlow(false)
    val castIsBuffering: StateFlow<Boolean> = _castIsBuffering.asStateFlow()

    private val _castVolume = MutableStateFlow(1.0f)
    val castVolume: StateFlow<Float> = _castVolume.asStateFlow()

    private val _availableRoutes = MutableStateFlow<List<MediaRouter.RouteInfo>>(emptyList())
    val availableRoutes: StateFlow<List<MediaRouter.RouteInfo>> = _availableRoutes.asStateFlow()

    private var discoveryCallback: MediaRouter.Callback? = null
    private var discoveryTimeoutJob: Job? = null
    private var initialized = false

    private var positionUpdateJob: Job? = null
    private var currentMediaId: String? = null
    private var lastFinishedMediaId: String? = null
    private var lastCastItemId: Int = -1
    private var isReloadingQueue: Boolean = false
    private var syncResetJob: Job? = null

    private val castVolumeListener = object : com.google.android.gms.cast.Cast.Listener() {
        override fun onVolumeChanged() {
            castSession?.let { session ->
                _castVolume.value = session.volume.toFloat().coerceIn(0f, 1f)
            }
        }
    }

    var isSyncingFromCast: Boolean = false
        private set

    private val remoteMediaClientCallback = object : RemoteMediaClient.Callback() {
        override fun onStatusUpdated() {
            remoteMediaClient?.let { client ->
                val mediaStatus = client.mediaStatus
                val playerState = mediaStatus?.playerState
                _castIsPlaying.value = playerState == MediaStatus.PLAYER_STATE_PLAYING ||
                    playerState == MediaStatus.PLAYER_STATE_BUFFERING ||
                    playerState == MediaStatus.PLAYER_STATE_LOADING
                _castIsBuffering.value = playerState == MediaStatus.PLAYER_STATE_BUFFERING ||
                    playerState == MediaStatus.PLAYER_STATE_LOADING
                _castDuration.value = client.streamDuration

                if (playerState == MediaStatus.PLAYER_STATE_PLAYING ||
                    playerState == MediaStatus.PLAYER_STATE_BUFFERING
                ) {
                    lastFinishedMediaId = null
                }

                val currentItemId = mediaStatus?.currentItemId ?: -1
                if (currentItemId != -1 && currentItemId != lastCastItemId && lastCastItemId != -1 && !isReloadingQueue && mediaStatus != null) {
                    handleCastItemChanged(mediaStatus)
                }
                lastCastItemId = currentItemId

                // Background auto-next when Cast queue finishes while phone screen is off
                val idleReason = mediaStatus?.idleReason
                if (playerState == MediaStatus.PLAYER_STATE_IDLE &&
                    idleReason == MediaStatus.IDLE_REASON_FINISHED &&
                    !isReloadingQueue &&
                    !isSyncingFromCast &&
                    mediaStatus.loadingItemId == MediaQueueItem.INVALID_ITEM_ID
                ) {
                    val finishedId = currentMediaId
                    if (finishedId != null && finishedId != lastFinishedMediaId) {
                        lastFinishedMediaId = finishedId
                        val player = musicService.player
                        if (player.repeatMode == Player.REPEAT_MODE_ONE) {
                            musicService.currentMediaMetadata.value?.let { loadMedia(it) }
                        } else if (player.hasNextMediaItem()) {
                            player.pause()
                            player.seekToNextMediaItem()
                        }
                    }
                }
            }
        }

        override fun onMediaError(error: com.google.android.gms.cast.MediaError) {
            Timber.e("Cast media error: ${error.reason}")
        }
    }

    private fun handleCastItemChanged(mediaStatus: MediaStatus) {
        val queueItems = mediaStatus.queueItems
        if (queueItems.isEmpty()) return
        val currentIndex = queueItems.indexOfFirst { it.itemId == mediaStatus.currentItemId }
        if (currentIndex < 0) return

        val castMediaId = queueItems[currentIndex].media?.customData?.optString("mediaId")
        if (castMediaId != null && castMediaId != currentMediaId) {
            currentMediaId = castMediaId
            syncResetJob?.cancel()
            isSyncingFromCast = true

            val player = musicService.player
            val playerItemCount = player.mediaItemCount
            for (i in 0 until playerItemCount) {
                val mediaItem = player.getMediaItemAt(i)
                if (mediaItem.mediaId == castMediaId) {
                    player.pause()
                    player.seekTo(i, 0)
                    player.pause()
                    if (queueItems.size - 1 - currentIndex < 2 || currentIndex < 2) {
                        scope.launch {
                            if (mediaItem.metadata != null) {
                                extendQueueIfNeeded(playerItemCount, queueItems)
                            }
                        }
                    }
                    break
                }
            }

            syncResetJob = scope.launch {
                delay(300)
                isSyncingFromCast = false
            }
        }
    }

    private suspend fun extendQueueIfNeeded(playerItemCount: Int, currentCastQueue: List<MediaQueueItem>) {
        if (isReloadingQueue) return
        val client = remoteMediaClient ?: return
        val currentCastIndex = currentCastQueue.indexOfFirst {
            it.media?.customData?.optString("mediaId") == currentMediaId
        }
        if (currentCastIndex < 0) return

        isReloadingQueue = true
        try {
            if (currentCastQueue.size - 1 - currentCastIndex < 2) {
                val lastMediaId = currentCastQueue.lastOrNull()?.media?.customData?.optString("mediaId")
                var lastLocalIndex = -1
                for (i in 0 until playerItemCount) {
                    if (musicService.player.getMediaItemAt(i).mediaId == lastMediaId) {
                        lastLocalIndex = i
                        break
                    }
                }
                if (lastLocalIndex >= 0 && lastLocalIndex < playerItemCount - 1) {
                    val itemsToAdd = mutableListOf<MediaQueueItem>()
                    val addCount = minOf(2, playerItemCount - lastLocalIndex - 1)
                    for (i in 1..addCount) {
                        val nextItem = musicService.player.getMediaItemAt(lastLocalIndex + i)
                        nextItem.metadata?.let { metadata ->
                            buildMediaInfo(metadata)?.let { mediaInfo ->
                                itemsToAdd.add(MediaQueueItem.Builder(mediaInfo).build())
                            }
                        }
                    }
                    if (itemsToAdd.isNotEmpty()) {
                        withContext(Dispatchers.Main) {
                            itemsToAdd.forEach { item ->
                                client.queueAppendItem(item, null)
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to extend Cast queue")
        } finally {
            delay(500)
            isReloadingQueue = false
        }
    }

    private val sessionManagerListener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarting(session: CastSession) {
            _isConnecting.value = true
        }

        override fun onSessionStarted(session: CastSession, sessionId: String) {
            _isCasting.value = true
            _isConnecting.value = false
            _castDeviceName.value = session.castDevice?.friendlyName
            castSession = session
            runCatching { session.addCastListener(castVolumeListener) }
            remoteMediaClient = session.remoteMediaClient
            remoteMediaClient?.registerCallback(remoteMediaClientCallback)
            _castVolume.value = session.volume.toFloat().coerceIn(0f, 1f)
            startPositionUpdates()
            loadCurrentMedia()
        }

        override fun onSessionStartFailed(session: CastSession, error: Int) {
            _isCasting.value = false
            _isConnecting.value = false
        }

        override fun onSessionEnding(session: CastSession) {
            val castPosition = remoteMediaClient?.approximateStreamPosition ?: _castPosition.value
            if (castPosition > 0) {
                musicService.player.seekTo(castPosition)
            }
        }

        override fun onSessionEnded(session: CastSession, error: Int) {
            _isCasting.value = false
            _isConnecting.value = false
            _castDeviceName.value = null
            runCatching { castSession?.removeCastListener(castVolumeListener) }
            castSession = null
            remoteMediaClient?.unregisterCallback(remoteMediaClientCallback)
            remoteMediaClient = null
            stopPositionUpdates()
            musicService.player.pause()
        }

        override fun onSessionResuming(session: CastSession, sessionId: String) {
            _isConnecting.value = true
        }

        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) {
            _isCasting.value = true
            _isConnecting.value = false
            _castDeviceName.value = session.castDevice?.friendlyName
            castSession = session
            runCatching { session.addCastListener(castVolumeListener) }
            _castVolume.value = session.volume.toFloat().coerceIn(0f, 1f)
            remoteMediaClient = session.remoteMediaClient
            remoteMediaClient?.registerCallback(remoteMediaClientCallback)
            startPositionUpdates()
        }

        override fun onSessionResumeFailed(session: CastSession, error: Int) {
            _isConnecting.value = false
        }

        override fun onSessionSuspended(session: CastSession, reason: Int) {}
    }

    fun initialize(): Boolean {
        if (initialized) {
            refreshDiscovery()
            return true
        }
        return try {
            castContext = CastContext.getSharedInstance(context)
            sessionManager = castContext?.sessionManager
            mediaRouter = MediaRouter.getInstance(context)
            routeSelector = castContext?.mergedSelector ?: MediaRouteSelector.Builder()
                .addControlCategory(CastMediaControlIntent.categoryForCast(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID))
                .build()

            refreshDiscovery()
            sessionManager?.addSessionManagerListener(sessionManagerListener, CastSession::class.java)

            sessionManager?.currentCastSession?.let { session ->
                _isCasting.value = true
                _castDeviceName.value = session.castDevice?.friendlyName
                remoteMediaClient = session.remoteMediaClient
                remoteMediaClient?.registerCallback(remoteMediaClientCallback)
                startPositionUpdates()
            }

            initialized = true
            true
        } catch (e: Exception) {
            Timber.e(e, "Failed to initialize Cast")
            false
        }
    }

    val selectedRoute: MediaRouter.RouteInfo?
        get() {
            val router = mediaRouter ?: return null
            val selector = routeSelector ?: return null
            return router.routes.firstOrNull { route ->
                route.matchesSelector(selector) && route.isSelected
            }
        }

    fun refreshDiscovery() {
        val router = mediaRouter ?: return
        val selector = routeSelector ?: return

        discoveryCallback?.let { router.removeCallback(it) }
        val callback = object : MediaRouter.Callback() {
            override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) = publishRoutes()
            override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) = publishRoutes()
            override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = publishRoutes()
            override fun onRoutePresentationDisplayChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = publishRoutes()
        }
        discoveryCallback = callback
        router.addCallback(selector, callback, MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY)
        publishRoutes()

        discoveryTimeoutJob?.cancel()
        discoveryTimeoutJob = scope.launch {
            delay(DISCOVERY_WINDOW_MS)
            stopDiscovery()
            _availableRoutes.value = emptyList()
        }
    }

    fun stopDiscovery() {
        discoveryCallback?.let { mediaRouter?.removeCallback(it) }
        discoveryCallback = null
    }

    private fun publishRoutes() {
        val router = mediaRouter ?: return
        val selector = routeSelector ?: return
        _availableRoutes.value = router.routes.filter { route ->
            route.matchesSelector(selector) && !route.isDefault
        }
    }

    fun connectToRoute(route: MediaRouter.RouteInfo) {
        if (mediaRouter == null) initialize()
        _isConnecting.value = true
        mediaRouter?.selectRoute(route)
    }

    fun disconnect() {
        sessionManager?.endCurrentSession(true)
    }

    fun loadCurrentMedia() {
        val metadata = musicService.currentMediaMetadata.value ?: return
        loadMediaWithQueue(metadata)
    }

    fun loadMedia(metadata: AppMediaMetadata) {
        loadMediaWithQueue(metadata)
    }

    private suspend fun buildMediaInfo(metadata: AppMediaMetadata): MediaInfo? {
        val streamUrl = musicService.resolveCastStreamUrl(metadata.id) ?: return null
        val castMetadata = MediaMetadata(MediaMetadata.MEDIA_TYPE_MUSIC_TRACK).apply {
            putString(MediaMetadata.KEY_TITLE, metadata.title)
            putString(MediaMetadata.KEY_ARTIST, metadata.artists.joinToString(", ") { it.name })
            metadata.album?.title?.let { putString(MediaMetadata.KEY_ALBUM_TITLE, it) }
            metadata.thumbnailUrl?.let { thumbUrl ->
                addImage(WebImage(Uri.parse(thumbUrl.resize(1080, 1080))))
            }
        }
        return MediaInfo.Builder(streamUrl)
            .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType("audio/mp4")
            .setMetadata(castMetadata)
            .setCustomData(JSONObject().put("mediaId", metadata.id))
            .build()
    }

    private fun loadMediaWithQueue(metadata: AppMediaMetadata) {
        if (!_isCasting.value) return
        isReloadingQueue = true
        scope.launch {
            try {
                currentMediaId = metadata.id
                _castIsBuffering.value = true
                lastCastItemId = -1

                val player = musicService.player
                val currentIndex = player.currentMediaItemIndex
                val shuffleEnabled = player.shuffleModeEnabled
                val timeline = player.currentTimeline
                val queueItems = mutableListOf<MediaQueueItem>()

                val prevItems = mutableListOf<androidx.media3.common.MediaItem>()
                if (!timeline.isEmpty) {
                    var prevIdx = currentIndex
                    for (i in 0 until 2) {
                        prevIdx = timeline.getPreviousWindowIndex(prevIdx, Player.REPEAT_MODE_OFF, shuffleEnabled)
                        if (prevIdx == C.INDEX_UNSET) break
                        prevItems.add(0, player.getMediaItemAt(prevIdx))
                    }
                }
                for (prevItem in prevItems) {
                    prevItem.metadata?.let { prevMetadata ->
                        buildMediaInfo(prevMetadata)?.let { queueItems.add(MediaQueueItem.Builder(it).build()) }
                    }
                }
                val startIndex = queueItems.size

                val currentMediaInfo = buildMediaInfo(metadata)
                if (currentMediaInfo == null) {
                    _castIsBuffering.value = false
                    return@launch
                }
                queueItems.add(MediaQueueItem.Builder(currentMediaInfo).build())

                if (!timeline.isEmpty) {
                    var nextIdx = currentIndex
                    for (i in 0 until 2) {
                        nextIdx = timeline.getNextWindowIndex(nextIdx, Player.REPEAT_MODE_OFF, shuffleEnabled)
                        if (nextIdx == C.INDEX_UNSET) break
                        player.getMediaItemAt(nextIdx).metadata?.let { nextMetadata ->
                            buildMediaInfo(nextMetadata)?.let { queueItems.add(MediaQueueItem.Builder(it).build()) }
                        }
                    }
                }

                val startPosition = if (player.currentMediaItem?.mediaId == metadata.id) player.currentPosition else 0L
                withContext(Dispatchers.Main) {
                    remoteMediaClient?.queueLoad(
                        queueItems.toTypedArray(),
                        startIndex,
                        MediaStatus.REPEAT_MODE_REPEAT_OFF,
                        startPosition,
                        JSONObject(),
                    )
                    musicService.player.pause()
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to load media on Cast")
                _castIsBuffering.value = false
            } finally {
                delay(1500)
                isReloadingQueue = false
            }
        }
    }

    fun play() { remoteMediaClient?.play() }
    fun pause() { remoteMediaClient?.pause() }

    fun seekTo(position: Long) {
        val seekOptions = MediaSeekOptions.Builder().setPosition(position).build()
        remoteMediaClient?.seek(seekOptions)
    }

    fun setVolume(volume: Float) {
        try {
            val clamped = volume.coerceIn(0f, 1f)
            castSession?.volume = clamped.toDouble()
            _castVolume.value = clamped
        } catch (e: Exception) {
            Timber.e(e, "Failed to set Cast volume")
        }
    }

    fun navigateToMediaIfInQueue(mediaId: String): Boolean {
        val client = remoteMediaClient ?: return false
        val mediaStatus = client.mediaStatus ?: return false
        val queueItems = mediaStatus.queueItems
        if (queueItems.isEmpty()) return false

        val targetIndex = queueItems.indexOfFirst { it.media?.customData?.optString("mediaId") == mediaId }
        if (targetIndex < 0) return false

        val currentIndex = queueItems.indexOfFirst { it.itemId == mediaStatus.currentItemId }
        if (targetIndex == currentIndex) {
            currentMediaId = mediaId
            musicService.player.pause()
            return true
        }

        isSyncingFromCast = true
        val player = musicService.player
        for (i in 0 until player.mediaItemCount) {
            if (player.getMediaItemAt(i).mediaId == mediaId) {
                player.seekTo(i, 0)
                break
            }
        }
        player.pause()
        client.queueJumpToItem(queueItems[targetIndex].itemId, JSONObject())
        currentMediaId = mediaId
        scope.launch {
            delay(300)
            isSyncingFromCast = false
        }
        return true
    }

    fun skipToNext() {
        val client = remoteMediaClient
        val mediaStatus = client?.mediaStatus
        if (mediaStatus != null && mediaStatus.queueItemCount > 0) {
            val queueItems = mediaStatus.queueItems
            val currentIndex = queueItems.indexOfFirst { it.itemId == mediaStatus.currentItemId }
            if (currentIndex >= 0 && currentIndex < queueItems.size - 1) {
                client.queueNext(JSONObject())
                musicService.player.pause()
                return
            }
        }
        val player = musicService.player
        if (player.hasNextMediaItem()) {
            player.pause()
            player.seekToNextMediaItem()
        }
    }

    fun skipToPrevious() {
        val client = remoteMediaClient
        val mediaStatus = client?.mediaStatus
        if (mediaStatus != null && mediaStatus.queueItemCount > 0) {
            val queueItems = mediaStatus.queueItems
            val currentIndex = queueItems.indexOfFirst { it.itemId == mediaStatus.currentItemId }
            if (currentIndex > 0) {
                client.queuePrev(JSONObject())
                musicService.player.pause()
                return
            }
        }
        val player = musicService.player
        if (player.hasPreviousMediaItem()) {
            player.pause()
            player.seekToPreviousMediaItem()
        }
    }

    private fun startPositionUpdates() {
        positionUpdateJob?.cancel()
        positionUpdateJob = scope.launch {
            while (isActive && _isCasting.value) {
                remoteMediaClient?.let { _castPosition.value = it.approximateStreamPosition }
                delay(500)
            }
        }
    }

    private fun stopPositionUpdates() {
        positionUpdateJob?.cancel()
        positionUpdateJob = null
    }

    fun release() {
        stopPositionUpdates()
        discoveryTimeoutJob?.cancel()
        discoveryTimeoutJob = null
        stopDiscovery()
        _availableRoutes.value = emptyList()
        remoteMediaClient?.unregisterCallback(remoteMediaClientCallback)
        sessionManager?.removeSessionManagerListener(sessionManagerListener, CastSession::class.java)
        sessionManager = null
        castContext = null
        mediaRouter = null
        routeSelector = null
        initialized = false
    }

    private companion object {
        const val DISCOVERY_WINDOW_MS = 120_000L
    }
}
