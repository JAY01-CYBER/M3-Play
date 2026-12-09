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

package com.j.m3play.extensions

import com.j.m3play.innertube.models.WatchEndpoint
import com.j.m3play.models.MediaMetadata
import com.j.m3play.models.PersistQueue
import com.j.m3play.models.QueueData
import com.j.m3play.models.QueueType
import com.j.m3play.playback.queues.ListQueue
import com.j.m3play.playback.queues.LocalAlbumRadio
import com.j.m3play.playback.queues.Queue
import com.j.m3play.playback.queues.YouTubeAlbumRadio
import com.j.m3play.playback.queues.YouTubeQueue

fun Queue.toPersistQueue(
    title: String?,
    items: List<MediaMetadata>,
    mediaItemIndex: Int,
    position: Long
): PersistQueue {
    return when (this) {
        is ListQueue -> PersistQueue(
            title = title,
            items = items,
            mediaItemIndex = mediaItemIndex,
            position = position,
            queueType = QueueType.LIST
        )
        is YouTubeQueue -> {
            val ep = currentEndpoint
            PersistQueue(
                title = title,
                items = items,
                mediaItemIndex = mediaItemIndex,
                position = position,
                queueType = QueueType.YOUTUBE,
                queueData = QueueData.YouTubeData(
                    endpoint = ep.videoId ?: ep.playlistId ?: "youtube_queue",
                    continuation = currentContinuation,
                    videoId = ep.videoId,
                    playlistId = ep.playlistId,
                    playlistSetVideoId = ep.playlistSetVideoId,
                    params = ep.params,
                    index = ep.index,
                )
            )
        }
        is YouTubeAlbumRadio -> PersistQueue(
            title = title,
            items = items,
            mediaItemIndex = mediaItemIndex,
            position = position,
            queueType = QueueType.YOUTUBE_ALBUM_RADIO,
            queueData = QueueData.YouTubeAlbumRadioData(
                playlistId = currentPlaylistId,
                albumSongCount = currentAlbumSongCount,
                continuation = currentContinuation,
                firstTimeLoaded = isFirstTimeLoaded,
            )
        )
        is LocalAlbumRadio -> PersistQueue(
            title = title,
            items = items,
            mediaItemIndex = mediaItemIndex,
            position = position,
            queueType = QueueType.LOCAL_ALBUM_RADIO,
            queueData = QueueData.LocalAlbumRadioData(
                albumId = currentAlbumId,
                startIndex = currentStartIndex,
                playlistId = currentPlaylistId,
                continuation = currentContinuation,
                firstTimeLoaded = isFirstTimeLoaded,
            )
        )
        else -> PersistQueue(
            title = title,
            items = items,
            mediaItemIndex = mediaItemIndex,
            position = position,
            queueType = QueueType.LIST
        )
    }
}

fun PersistQueue.toQueue(): Queue {
    return when (queueType) {
        is QueueType.LIST -> ListQueue(
            title = title,
            items = items.map { it.toMediaItem() },
            startIndex = mediaItemIndex,
            position = position
        )
        is QueueType.YOUTUBE -> {
            val data = queueData as? QueueData.YouTubeData
            val seedVideoId = data?.videoId ?: items.getOrNull(mediaItemIndex)?.id ?: items.lastOrNull()?.id
            val watchEndpoint = if (data != null && (!data.videoId.isNullOrBlank() || !data.playlistId.isNullOrBlank())) {
                WatchEndpoint(
                    videoId = data.videoId,
                    playlistId = data.playlistId,
                    playlistSetVideoId = data.playlistSetVideoId,
                    params = data.params,
                    index = data.index,
                )
            } else if (!seedVideoId.isNullOrBlank()) {
                WatchEndpoint(videoId = seedVideoId)
            } else {
                null
            }
            if (watchEndpoint != null) {
                YouTubeQueue(
                    endpoint = watchEndpoint,
                    preloadItem = items.getOrNull(mediaItemIndex),
                    continuation = data?.continuation,
                )
            } else {
                ListQueue(
                    title = title,
                    items = items.map { it.toMediaItem() },
                    startIndex = mediaItemIndex,
                    position = position
                )
            }
        }
        is QueueType.YOUTUBE_ALBUM_RADIO -> {
            val data = queueData as? QueueData.YouTubeAlbumRadioData
            if (data != null && data.playlistId.isNotBlank() && data.playlistId != "youtube_album_radio") {
                YouTubeAlbumRadio(
                    playlistId = data.playlistId,
                    albumSongCount = data.albumSongCount.takeIf { it > 0 } ?: items.size,
                    continuation = data.continuation,
                    firstTimeLoaded = data.firstTimeLoaded,
                )
            } else {
                ListQueue(
                    title = title,
                    items = items.map { it.toMediaItem() },
                    startIndex = mediaItemIndex,
                    position = position
                )
            }
        }
        is QueueType.LOCAL_ALBUM_RADIO -> {
            val data = queueData as? QueueData.LocalAlbumRadioData
            if (data != null && data.albumId.isNotBlank() && data.albumId != "local_album_radio") {
                LocalAlbumRadio(
                    albumId = data.albumId,
                    albumTitle = title.orEmpty(),
                    songs = items,
                    startIndex = mediaItemIndex,
                    initialPlaylistId = data.playlistId,
                    continuation = data.continuation,
                    firstTimeLoaded = data.firstTimeLoaded,
                )
            } else {
                ListQueue(
                    title = title,
                    items = items.map { it.toMediaItem() },
                    startIndex = mediaItemIndex,
                    position = position
                )
            }
        }
    }
}
