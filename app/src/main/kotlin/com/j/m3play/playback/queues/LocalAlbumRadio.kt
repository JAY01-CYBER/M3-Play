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

package com.j.m3play.playback.queues

import androidx.media3.common.MediaItem
import com.j.m3play.db.entities.AlbumWithSongs
import com.j.m3play.extensions.toMediaItem
import com.j.m3play.innertube.YouTube
import com.j.m3play.innertube.models.WatchEndpoint
import com.j.m3play.models.MediaMetadata
import com.j.m3play.models.toMediaMetadata
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.withContext

class LocalAlbumRadio(
    private val albumId: String,
    private val albumTitle: String,
    private val songs: List<MediaMetadata>,
    private val startIndex: Int = 0,
    initialPlaylistId: String? = null,
    private var continuation: String? = null,
    private var firstTimeLoaded: Boolean = false,
) : Queue {
    constructor(
        albumWithSongs: AlbumWithSongs,
        startIndex: Int = 0,
    ) : this(
        albumId = albumWithSongs.album.id,
        albumTitle = albumWithSongs.album.title,
        songs = albumWithSongs.songs.map { it.toMediaMetadata() },
        startIndex = startIndex,
    )

    override val preloadItem: MediaMetadata? = null

    private var playlistId: String? = initialPlaylistId

    internal val currentAlbumId: String
        get() = albumId

    internal val currentStartIndex: Int
        get() = startIndex

    internal val currentPlaylistId: String?
        get() = playlistId

    internal val currentContinuation: String?
        get() = continuation

    internal val isFirstTimeLoaded: Boolean
        get() = firstTimeLoaded

    private val endpoint: WatchEndpoint
        get() = WatchEndpoint(
            playlistId = requireNotNull(playlistId),
            params = "wAEB"
        )

    override suspend fun getInitialStatus(): Queue.Status = withContext(IO) {
        Queue.Status(
            title = albumTitle,
            items = songs.map { it.toMediaItem() },
            mediaItemIndex = startIndex
        )
    }

    override fun hasNextPage(): Boolean = !firstTimeLoaded || continuation != null

    override suspend fun nextPage(): List<MediaItem> = withContext(IO) {
        if (!firstTimeLoaded) {
            if (playlistId.isNullOrBlank()) {
                playlistId = YouTube.album(albumId).getOrThrow().album.playlistId
            }
            val nextResult = YouTube.next(endpoint, continuation).getOrThrow()
            continuation = nextResult.continuation
            firstTimeLoaded = true
            return@withContext nextResult.items.drop(songs.size).map { it.toMediaItem() }
        }
        val nextResult = YouTube.next(endpoint, continuation).getOrThrow()
        continuation = nextResult.continuation
        nextResult.items.map { it.toMediaItem() }
    }
}
