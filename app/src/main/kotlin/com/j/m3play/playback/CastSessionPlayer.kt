package com.j.m3play.playback

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.DeviceInfo
import androidx.media3.common.FlagSet
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Metadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Routes MediaSession (lock screen, notification shade, Bluetooth/AVRCP) state
 * and commands to [CastConnectionHandler] while casting, while keeping the
 * underlying local [ExoPlayer] intact for queues, lyrics, and local playback.
 */
@OptIn(UnstableApi::class)
class CastSessionPlayer(
    private val localPlayer: Player,
    private val castHandler: CastConnectionHandler,
) : ForwardingPlayer(localPlayer) {

    private val listenerWrappers = ConcurrentHashMap<Player.Listener, Player.Listener>()
    private var observeJob: Job? = null
    private var deviceNameWatchJob: Job? = null
    private var positionWatchJob: Job? = null

    private val isCasting: Boolean
        get() = castHandler.isCasting.value

    private var lastIsCasting = castHandler.isCasting.value
    private var lastPlayWhenReady = localPlayer.playWhenReady
    private var lastPlaybackState = localPlayer.playbackState
    private var lastIsPlaying = localPlayer.isPlaying
    private var lastIsLoading = localPlayer.isLoading
    private var lastDeviceVolume = localPlayer.deviceVolume
    private var lastDeviceMuted = localPlayer.isDeviceMuted
    private var lastDeviceName = castHandler.castDeviceName.value
    private var lastNonZeroVolume = castHandler.castVolume.value.coerceIn(0.05f, 1f)
    private var lastReportedPosMs = 0L
    private var lastReportedElapsedMs = SystemClock.elapsedRealtime()

    private class CastSnapshot(
        val isCasting: Boolean,
        val isPlaying: Boolean,
        val isBuffering: Boolean,
        val duration: Long,
        val volume: Float,
    )

    /**
     * Explicit Player.Listener forwarding (avoids Kotlin `by delegate` bug KT-18324
     * where Java interface default methods like onTimelineChanged are silently dropped).
     */
    private inner class CastFilteredListener(
        private val delegate: Player.Listener,
    ) : Player.Listener {

        override fun onEvents(player: Player, events: Player.Events) {
            if (!isCasting) {
                delegate.onEvents(this@CastSessionPlayer, events)
                return
            }
            val builder = FlagSet.Builder()
            for (i in 0 until events.size()) {
                val event = events.get(i)
                if (event !in SUPPRESSED_LOCAL_EVENTS) {
                    builder.add(event)
                }
            }
            val filtered = builder.build()
            if (filtered.size() > 0) {
                delegate.onEvents(this@CastSessionPlayer, Player.Events(filtered))
            }
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            delegate.onTimelineChanged(timeline, reason)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            delegate.onMediaItemTransition(mediaItem, reason)
        }

        override fun onTracksChanged(tracks: Tracks) {
            delegate.onTracksChanged(tracks)
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            delegate.onMediaMetadataChanged(mediaMetadata)
        }

        override fun onPlaylistMetadataChanged(mediaMetadata: MediaMetadata) {
            delegate.onPlaylistMetadataChanged(mediaMetadata)
        }

        override fun onIsLoadingChanged(isLoading: Boolean) {
            if (!isCasting) delegate.onIsLoadingChanged(isLoading)
        }

        override fun onAvailableCommandsChanged(availableCommands: Player.Commands) {
            delegate.onAvailableCommandsChanged(this@CastSessionPlayer.availableCommands)
        }

        override fun onTrackSelectionParametersChanged(parameters: TrackSelectionParameters) {
            delegate.onTrackSelectionParametersChanged(parameters)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (!isCasting) delegate.onPlaybackStateChanged(playbackState)
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!isCasting) delegate.onPlayWhenReadyChanged(playWhenReady, reason)
        }

        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
            if (!isCasting) delegate.onPlaybackSuppressionReasonChanged(playbackSuppressionReason)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isCasting) delegate.onIsPlayingChanged(isPlaying)
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            delegate.onRepeatModeChanged(repeatMode)
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            delegate.onShuffleModeEnabledChanged(shuffleModeEnabled)
        }

        override fun onPlayerError(error: PlaybackException) {
            if (!isCasting) delegate.onPlayerError(error)
        }

        override fun onPlayerErrorChanged(error: PlaybackException?) {
            if (!isCasting) delegate.onPlayerErrorChanged(error)
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (!isCasting) delegate.onPositionDiscontinuity(oldPosition, newPosition, reason)
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            delegate.onPlaybackParametersChanged(playbackParameters)
        }

        override fun onSeekBackIncrementChanged(seekBackIncrementMs: Long) {
            delegate.onSeekBackIncrementChanged(seekBackIncrementMs)
        }

        override fun onSeekForwardIncrementChanged(seekForwardIncrementMs: Long) {
            delegate.onSeekForwardIncrementChanged(seekForwardIncrementMs)
        }

        override fun onMaxSeekToPreviousPositionChanged(maxSeekToPreviousPositionMs: Long) {
            delegate.onMaxSeekToPreviousPositionChanged(maxSeekToPreviousPositionMs)
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            delegate.onAudioSessionIdChanged(audioSessionId)
        }

        override fun onAudioAttributesChanged(audioAttributes: AudioAttributes) {
            delegate.onAudioAttributesChanged(audioAttributes)
        }

        override fun onVolumeChanged(volume: Float) {
            if (!isCasting) delegate.onVolumeChanged(volume)
        }

        override fun onSkipSilenceEnabledChanged(skipSilenceEnabled: Boolean) {
            delegate.onSkipSilenceEnabledChanged(skipSilenceEnabled)
        }

        override fun onDeviceInfoChanged(deviceInfo: DeviceInfo) {
            if (!isCasting) delegate.onDeviceInfoChanged(deviceInfo)
        }

        override fun onDeviceVolumeChanged(volume: Int, muted: Boolean) {
            if (!isCasting) delegate.onDeviceVolumeChanged(volume, muted)
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            delegate.onVideoSizeChanged(videoSize)
        }

        override fun onSurfaceSizeChanged(width: Int, height: Int) {
            delegate.onSurfaceSizeChanged(width, height)
        }

        override fun onRenderedFirstFrame() {
            delegate.onRenderedFirstFrame()
        }

        override fun onCues(cueGroup: CueGroup) {
            delegate.onCues(cueGroup)
        }

        override fun onMetadata(metadata: Metadata) {
            delegate.onMetadata(metadata)
        }
    }

    override fun addListener(listener: Player.Listener) {
        if (listenerWrappers.containsKey(listener)) return
        val wrapped = CastFilteredListener(listener)
        listenerWrappers[listener] = wrapped
        localPlayer.addListener(wrapped)
    }

    override fun removeListener(listener: Player.Listener) {
        listenerWrappers.remove(listener)?.let { localPlayer.removeListener(it) }
    }

    fun observeCastState(scope: CoroutineScope) {
        observeJob?.cancel()
        observeJob = scope.launch(Dispatchers.Main) {
            combine(
                castHandler.isCasting,
                castHandler.castIsPlaying,
                castHandler.castIsBuffering,
                castHandler.castDuration,
                castHandler.castVolume,
            ) { casting, playing, buffering, duration, volume ->
                CastSnapshot(casting, playing, buffering, duration, volume)
            }.collect {
                syncFromCastState()
            }
        }
        deviceNameWatchJob?.cancel()
        deviceNameWatchJob = scope.launch(Dispatchers.Main) {
            castHandler.castDeviceName.collect {
                syncFromCastState()
            }
        }
        // Snap lock screen seekbar if Cast jumps externally (e.g. Google Home / TV remote)
        positionWatchJob?.cancel()
        positionWatchJob = scope.launch(Dispatchers.Main) {
            castHandler.castPosition.collect { pos ->
                if (!isCasting) return@collect
                val now = SystemClock.elapsedRealtime()
                val elapsed = if (lastIsPlaying) (now - lastReportedElapsedMs).coerceAtLeast(0L) else 0L
                val predicted = lastReportedPosMs + elapsed
                if (abs(pos - predicted) > EXTERNAL_SEEK_THRESHOLD_MS) {
                    val oldInfo = currentPositionInfo(predicted)
                    lastReportedPosMs = pos.coerceAtLeast(0L)
                    lastReportedElapsedMs = now
                    notifyPositionDiscontinuity(oldInfo, currentPositionInfo(lastReportedPosMs))
                }
            }
        }
    }

    fun detach() {
        observeJob?.cancel()
        observeJob = null
        deviceNameWatchJob?.cancel()
        deviceNameWatchJob = null
        positionWatchJob?.cancel()
        positionWatchJob = null
        listenerWrappers.values.forEach { localPlayer.removeListener(it) }
        listenerWrappers.clear()
    }

    private fun syncFromCastState() {
        val casting = isCasting
        val castingChanged = casting != lastIsCasting
        val newPlayWhenReady = playWhenReady
        val newPlaybackState = playbackState
        val newIsPlaying = isPlaying
        val newIsLoading = isLoading
        val newDeviceVolume = deviceVolume
        val newDeviceMuted = isDeviceMuted
        val newDeviceName = castHandler.castDeviceName.value

        if (casting && castHandler.castVolume.value > 0.001f) {
            lastNonZeroVolume = castHandler.castVolume.value.coerceIn(0.05f, 1f)
        }

        val eventFlags = FlagSet.Builder()
        val listeners = listenerWrappers.keys.toList()

        if (castingChanged || newDeviceName != lastDeviceName) {
            val info = deviceInfo
            listeners.forEach { it.onDeviceInfoChanged(info) }
            eventFlags.add(Player.EVENT_DEVICE_INFO_CHANGED)
        }

        if (castingChanged) {
            val cmds = availableCommands
            listeners.forEach { it.onAvailableCommandsChanged(cmds) }
            eventFlags.add(Player.EVENT_AVAILABLE_COMMANDS_CHANGED)
        }

        if (castingChanged || newDeviceVolume != lastDeviceVolume || newDeviceMuted != lastDeviceMuted) {
            listeners.forEach { it.onDeviceVolumeChanged(newDeviceVolume, newDeviceMuted) }
            eventFlags.add(Player.EVENT_DEVICE_VOLUME_CHANGED)
        }

        if (castingChanged || newPlaybackState != lastPlaybackState) {
            listeners.forEach { it.onPlaybackStateChanged(newPlaybackState) }
            eventFlags.add(Player.EVENT_PLAYBACK_STATE_CHANGED)
        }

        if (castingChanged || newPlayWhenReady != lastPlayWhenReady) {
            val reason = if (casting) {
                Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE
            } else {
                Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST
            }
            listeners.forEach { it.onPlayWhenReadyChanged(newPlayWhenReady, reason) }
            eventFlags.add(Player.EVENT_PLAY_WHEN_READY_CHANGED)
        }

        if (castingChanged || newIsLoading != lastIsLoading) {
            listeners.forEach { it.onIsLoadingChanged(newIsLoading) }
            eventFlags.add(Player.EVENT_IS_LOADING_CHANGED)
        }

        if (castingChanged || newIsPlaying != lastIsPlaying) {
            lastReportedPosMs = currentPosition
            lastReportedElapsedMs = SystemClock.elapsedRealtime()
            listeners.forEach { it.onIsPlayingChanged(newIsPlaying) }
            eventFlags.add(Player.EVENT_IS_PLAYING_CHANGED)
        }

        if (castingChanged) {
            val oldInfo = currentPositionInfo(lastReportedPosMs)
            val curPos = currentPosition
            lastReportedPosMs = curPos
            lastReportedElapsedMs = SystemClock.elapsedRealtime()
            val newInfo = currentPositionInfo(curPos)
            listeners.forEach {
                it.onPositionDiscontinuity(oldInfo, newInfo, Player.DISCONTINUITY_REASON_SEEK)
            }
            eventFlags.add(Player.EVENT_POSITION_DISCONTINUITY)
        }

        lastIsCasting = casting
        lastPlayWhenReady = newPlayWhenReady
        lastPlaybackState = newPlaybackState
        lastIsPlaying = newIsPlaying
        lastIsLoading = newIsLoading
        lastDeviceVolume = newDeviceVolume
        lastDeviceMuted = newDeviceMuted
        lastDeviceName = newDeviceName

        val built = eventFlags.build()
        if (built.size() > 0) {
            val events = Player.Events(built)
            listeners.forEach { it.onEvents(this, events) }
        }
    }

    private fun notifyPositionDiscontinuity(oldPos: Player.PositionInfo, newPos: Player.PositionInfo) {
        val listeners = listenerWrappers.keys.toList()
        listeners.forEach {
            it.onPositionDiscontinuity(oldPos, newPos, Player.DISCONTINUITY_REASON_SEEK)
        }
        val events = Player.Events(FlagSet.Builder().add(Player.EVENT_POSITION_DISCONTINUITY).build())
        listeners.forEach { it.onEvents(this, events) }
    }

    private fun currentPositionInfo(posMs: Long): Player.PositionInfo {
        val index = localPlayer.currentMediaItemIndex
        return Player.PositionInfo(
            null,
            index,
            localPlayer.currentMediaItem,
            null,
            index,
            posMs.coerceAtLeast(0L),
            posMs.coerceAtLeast(0L),
            C.INDEX_UNSET,
            C.INDEX_UNSET,
        )
    }

    private fun clampToDuration(positionMs: Long): Long {
        val dur = duration
        return if (dur > 0L && dur != C.TIME_UNSET) {
            positionMs.coerceIn(0L, dur)
        } else {
            positionMs.coerceAtLeast(0L)
        }
    }

    override fun getAvailableCommands(): Player.Commands {
        val base = super.getAvailableCommands()
        if (!isCasting) return base
        return base.buildUpon()
            .add(Player.COMMAND_PLAY_PAUSE)
            .add(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
            .add(Player.COMMAND_SEEK_BACK)
            .add(Player.COMMAND_SEEK_FORWARD)
            .add(Player.COMMAND_SEEK_TO_NEXT)
            .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            .add(Player.COMMAND_SEEK_TO_PREVIOUS)
            .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            .add(Player.COMMAND_GET_DEVICE_VOLUME)
            .add(Player.COMMAND_SET_DEVICE_VOLUME_WITH_FLAGS)
            .add(Player.COMMAND_ADJUST_DEVICE_VOLUME_WITH_FLAGS)
            .build()
    }

    override fun isCommandAvailable(command: Int): Boolean =
        if (isCasting) availableCommands.contains(command) else super.isCommandAvailable(command)

    override fun getPlaybackState(): Int =
        if (isCasting) {
            if (castHandler.castIsBuffering.value) Player.STATE_BUFFERING else Player.STATE_READY
        } else {
            super.getPlaybackState()
        }

    override fun getPlayWhenReady(): Boolean =
        if (isCasting) castHandler.castIsPlaying.value else super.getPlayWhenReady()

    override fun getPlaybackSuppressionReason(): Int =
        if (isCasting) Player.PLAYBACK_SUPPRESSION_REASON_NONE else super.getPlaybackSuppressionReason()

    override fun isPlaying(): Boolean =
        if (isCasting) {
            castHandler.castIsPlaying.value && !castHandler.castIsBuffering.value
        } else {
            super.isPlaying()
        }

    override fun isLoading(): Boolean =
        if (isCasting) castHandler.castIsBuffering.value else super.isLoading()

    override fun getCurrentPosition(): Long =
        if (isCasting) castHandler.castPosition.value.coerceAtLeast(0L) else super.getCurrentPosition()

    override fun getContentPosition(): Long =
        if (isCasting) currentPosition else super.getContentPosition()

    override fun getBufferedPosition(): Long =
        if (isCasting) currentPosition else super.getBufferedPosition()

    override fun getContentBufferedPosition(): Long =
        if (isCasting) currentPosition else super.getContentBufferedPosition()

    override fun getDuration(): Long {
        if (!isCasting) return super.getDuration()
        val castDur = castHandler.castDuration.value
        return if (castDur > 0L && castDur != C.TIME_UNSET) castDur else super.getDuration()
    }

    override fun getContentDuration(): Long =
        if (isCasting) duration else super.getContentDuration()

    override fun play() {
        if (isCasting) castHandler.play() else super.play()
    }

    override fun pause() {
        if (isCasting) castHandler.pause() else super.pause()
    }

    override fun stop() {
        if (isCasting) castHandler.pause() else super.stop()
    }

    override fun setPlayWhenReady(playWhenReady: Boolean) {
        if (isCasting) {
            if (playWhenReady) castHandler.play() else castHandler.pause()
        } else {
            super.setPlayWhenReady(playWhenReady)
        }
    }

    override fun seekTo(positionMs: Long) {
        if (!isCasting) {
            super.seekTo(positionMs)
            return
        }
        val target = clampToDuration(positionMs)
        val oldInfo = currentPositionInfo(lastReportedPosMs)
        castHandler.seekTo(target)
        lastReportedPosMs = target
        lastReportedElapsedMs = SystemClock.elapsedRealtime()
        notifyPositionDiscontinuity(oldInfo, currentPositionInfo(target))
    }

    override fun seekTo(mediaItemIndex: Int, positionMs: Long) {
        if (!isCasting) {
            super.seekTo(mediaItemIndex, positionMs)
            return
        }
        if (mediaItemIndex == localPlayer.currentMediaItemIndex) {
            seekTo(positionMs)
        } else {
            super.seekTo(mediaItemIndex, positionMs)
        }
    }

    override fun seekToDefaultPosition() {
        if (isCasting) seekTo(0L) else super.seekToDefaultPosition()
    }

    override fun seekBack() {
        if (isCasting) seekTo(currentPosition - seekBackIncrement) else super.seekBack()
    }

    override fun seekForward() {
        if (isCasting) seekTo(currentPosition + seekForwardIncrement) else super.seekForward()
    }

    override fun seekToNext() {
        if (isCasting) castHandler.skipToNext() else super.seekToNext()
    }

    override fun seekToNextMediaItem() {
        if (isCasting) castHandler.skipToNext() else super.seekToNextMediaItem()
    }

    override fun seekToPrevious() {
        if (isCasting) castHandler.skipToPrevious() else super.seekToPrevious()
    }

    override fun seekToPreviousMediaItem() {
        if (isCasting) castHandler.skipToPrevious() else super.seekToPreviousMediaItem()
    }

    override fun getDeviceInfo(): DeviceInfo {
        if (!isCasting) return super.getDeviceInfo()
        return DeviceInfo.Builder(DeviceInfo.PLAYBACK_TYPE_REMOTE)
            .setMinVolume(0)
            .setMaxVolume(100)
            .apply {
                castHandler.castDeviceName.value?.takeIf { it.isNotBlank() }?.let {
                    setRoutingControllerId(it)
                }
            }
            .build()
    }

    override fun getDeviceVolume(): Int =
        if (isCasting) {
            (castHandler.castVolume.value.coerceIn(0f, 1f) * 100f).roundToInt()
        } else {
            super.getDeviceVolume()
        }

    override fun isDeviceMuted(): Boolean =
        if (isCasting) castHandler.castVolume.value <= 0.001f else super.isDeviceMuted()

    override fun setDeviceVolume(volume: Int, flags: Int) {
        if (!isCasting) {
            super.setDeviceVolume(volume, flags)
            return
        }
        val normalized = (volume.coerceIn(0, 100) / 100f)
        if (normalized > 0.001f) lastNonZeroVolume = normalized
        castHandler.setVolume(normalized)
    }

    override fun increaseDeviceVolume(flags: Int) {
        if (!isCasting) {
            super.increaseDeviceVolume(flags)
            return
        }
        val next = (castHandler.castVolume.value + VOLUME_STEP).coerceIn(0f, 1f)
        if (next > 0.001f) lastNonZeroVolume = next
        castHandler.setVolume(next)
    }

    override fun decreaseDeviceVolume(flags: Int) {
        if (!isCasting) {
            super.decreaseDeviceVolume(flags)
            return
        }
        val next = (castHandler.castVolume.value - VOLUME_STEP).coerceIn(0f, 1f)
        if (next > 0.001f) lastNonZeroVolume = next
        castHandler.setVolume(next)
    }

    override fun setDeviceMuted(muted: Boolean, flags: Int) {
        if (!isCasting) {
            super.setDeviceMuted(muted, flags)
            return
        }
        if (muted) {
            val cur = castHandler.castVolume.value
            if (cur > 0.001f) lastNonZeroVolume = cur
            castHandler.setVolume(0f)
        } else {
            castHandler.setVolume(lastNonZeroVolume.coerceIn(0.05f, 1f))
        }
    }

    private companion object {
        const val VOLUME_STEP = 0.05f
        const val EXTERNAL_SEEK_THRESHOLD_MS = 3_000L
        val SUPPRESSED_LOCAL_EVENTS = setOf(
            Player.EVENT_PLAYBACK_STATE_CHANGED,
            Player.EVENT_PLAY_WHEN_READY_CHANGED,
            Player.EVENT_IS_PLAYING_CHANGED,
            Player.EVENT_IS_LOADING_CHANGED,
            Player.EVENT_DEVICE_INFO_CHANGED,
            Player.EVENT_DEVICE_VOLUME_CHANGED,
            Player.EVENT_POSITION_DISCONTINUITY,
            Player.EVENT_PLAYBACK_SUPPRESSION_REASON_CHANGED,
            Player.EVENT_PLAYER_ERROR,
            Player.EVENT_VOLUME_CHANGED,
        )
    }
}
