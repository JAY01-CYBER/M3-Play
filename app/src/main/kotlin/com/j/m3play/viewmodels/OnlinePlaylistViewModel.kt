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

package com.j.m3play.viewmodels

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.j.m3play.db.MusicDatabase
import com.j.m3play.innertube.YouTube
import com.j.m3play.innertube.models.PlaylistItem
import com.j.m3play.innertube.models.SongItem
import java.util.Collections
import com.j.m3play.utils.LocalPodcastStore
import com.j.m3play.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import javax.inject.Inject

@HiltViewModel
class OnlinePlaylistViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    savedStateHandle: SavedStateHandle,
    database: MusicDatabase,
) : ViewModel() {
    private val playlistId = savedStateHandle.get<String>("playlistId")!!
    private val cleanPlaylistId = playlistId.removePrefix("VL")
    private val isSavedEpisodesList = cleanPlaylistId == "SE"
    private val isNewEpisodesList = cleanPlaylistId == "RDPN"
    private val isRssShow = playlistId.startsWith("rss_")

    val playlist = MutableStateFlow<PlaylistItem?>(null)
    val playlistSongs = MutableStateFlow<List<SongItem>>(emptyList())

    private val _isLoading = MutableStateFlow(true)
    val isLoading = _isLoading.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing = _isRefreshing.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore = _isLoadingMore.asStateFlow()

    val dbPlaylist = database.playlistByBrowseId(playlistId)
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    private val _viewCounts = MutableStateFlow(emptyMap<String, Int>())
    val viewCounts = _viewCounts.asStateFlow()

    private val viewCountsMutex = Mutex()
    private val viewCountsInFlight = mutableSetOf<String>()
    private val viewCountsSemaphore = Semaphore(permits = 4)

    private var remoteSongs: List<SongItem> = emptyList()
    @Volatile
    private var loadInFlight = false

    var continuation: String? = null
        private set

    private val seenContinuations = Collections.synchronizedSet(mutableSetOf<String>())

    init {
        if (isSavedEpisodesList) {
            LocalPodcastStore.init(context)
            val initialLocal = LocalPodcastStore.savedEpisodes.value
            if (initialLocal.isNotEmpty()) {
                playlistSongs.value = initialLocal
                playlist.value = buildBuiltinPodcastPlaylist("VLSE", "Episodes for Later", initialLocal)
                _isLoading.value = false
            }
            viewModelScope.launch {
                LocalPodcastStore.savedEpisodes.collect { localEps ->
                    val merged = (localEps + remoteSongs).distinctBy { it.id }
                    playlistSongs.value = merged
                    val cur = playlist.value
                    playlist.value = if (cur == null) {
                        buildBuiltinPodcastPlaylist("VLSE", "Episodes for Later", merged)
                    } else {
                        cur.copy(
                            thumbnail = cur.thumbnail ?: merged.firstOrNull()?.thumbnail,
                            songCountText = "${merged.size} episodes",
                        )
                    }
                    if (merged.isNotEmpty()) {
                        _isLoading.value = false
                    }
                }
            }
        }
        load(initial = true)
    }

    private fun buildBuiltinPodcastPlaylist(
        id: String,
        title: String,
        episodes: List<SongItem>,
    ): PlaylistItem = PlaylistItem(
        id = id,
        title = title,
        author = null,
        songCountText = "${episodes.size} episodes",
        thumbnail = episodes.firstOrNull()?.thumbnail,
        playEndpoint = episodes.firstOrNull()?.endpoint,
        shuffleEndpoint = null,
        radioEndpoint = null,
        isPodcast = true,
    )

    fun refresh() {
        load(initial = false)
    }

    fun loadMoreSongs() {
        if (_isLoadingMore.value) return
        val token = continuation ?: return
        if (!seenContinuations.add(token)) {
            continuation = null
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            _isLoadingMore.value = true
            YouTube.playlistContinuation(token)
                .onSuccess { playlistContinuationPage ->
                    val existingIds = playlistSongs.value.asSequence().map { it.id }.toHashSet()
                    val newSongs = playlistContinuationPage.songs.filter { it.id !in existingIds }
                    if (newSongs.isNotEmpty()) {
                        playlistSongs.value = playlistSongs.value + newSongs
                        prefetchViewCounts(newSongs.map { song -> song.id })
                    }
                    val nextToken = playlistContinuationPage.continuation
                    continuation = if (nextToken.isNullOrBlank() || nextToken in seenContinuations) {
                        null
                    } else {
                        nextToken
                    }
                    _isLoadingMore.value = false
                }.onFailure { throwable ->
                    seenContinuations.remove(token)
                    _isLoadingMore.value = false
                    reportException(throwable)
                }
        }
    }

    fun retry() {
        load(initial = true)
    }

    private fun load(initial: Boolean) {
        if (loadInFlight) return
        loadInFlight = true

        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (initial) {
                    if (playlist.value == null) _isLoading.value = true
                } else {
                    _isRefreshing.value = true
                }
                _error.value = null

                if (isRssShow) {
                    val rssData = LocalPodcastStore.getRssShow(context, playlistId)
                    if (rssData != null) {
                        playlist.value = rssData.first
                        playlistSongs.value = rssData.second
                    } else {
                        _error.value = "RSS podcast not found"
                    }
                    return@launch
                }

                seenContinuations.clear()
                val result = YouTube.playlist(playlistId)

                result
                    .onSuccess { playlistPage ->
                        remoteSongs = playlistPage.songs
                        val localEps = if (isSavedEpisodesList) LocalPodcastStore.savedEpisodes.value else emptyList()
                        val mergedSongs = (localEps + playlistPage.songs).distinctBy { it.id }
                        playlist.value = playlistPage.playlist.copy(
                            thumbnail = playlistPage.playlist.thumbnail ?: mergedSongs.firstOrNull()?.thumbnail,
                            songCountText = playlistPage.playlist.songCountText
                                ?: if (isSavedEpisodesList || isNewEpisodesList) "${mergedSongs.size} episodes" else null,
                        )
                        playlistSongs.value = mergedSongs
                        continuation = playlistPage.songsContinuation
                        prefetchViewCounts(mergedSongs.map { song -> song.id })
                    }.onFailure { throwable ->
                        if (isSavedEpisodesList || isNewEpisodesList) {
                            val localEps = if (isSavedEpisodesList) LocalPodcastStore.savedEpisodes.value else emptyList()
                            playlist.value = buildBuiltinPodcastPlaylist(
                                id = if (isSavedEpisodesList) "VLSE" else "VLRDPN",
                                title = if (isSavedEpisodesList) "Episodes for Later" else "New Episodes",
                                episodes = localEps,
                            )
                            playlistSongs.value = localEps
                            _error.value = null
                        } else {
                            _error.value = throwable.message ?: "Failed to load playlist"
                            reportException(throwable)
                        }
                    }
            } finally {
                loadInFlight = false
                _isLoading.value = false
                _isRefreshing.value = false
            }
        }
    }

    private fun prefetchViewCounts(videoIds: List<String>) {
        val uniqueIds = videoIds.distinct().filter { it.isNotBlank() }
        if (uniqueIds.isEmpty()) return

        viewModelScope.launch(Dispatchers.IO) {
            coroutineScope {
                uniqueIds.map { videoId ->
                    async {
                        val shouldFetch =
                            viewCountsMutex.withLock {
                                if (_viewCounts.value.containsKey(videoId) || viewCountsInFlight.contains(videoId)) {
                                    false
                                } else {
                                    viewCountsInFlight.add(videoId)
                                    true
                                }
                            }

                        if (!shouldFetch) return@async

                        try {
                            viewCountsSemaphore.withPermit {
                                val count = YouTube.getMediaInfo(videoId).getOrNull()?.viewCount
                                if (count != null && count >= 0) {
                                    _viewCounts.update { current -> current + (videoId to count) }
                                }
                            }
                        } finally {
                            viewCountsMutex.withLock { viewCountsInFlight.remove(videoId) }
                        }
                    }
                }.awaitAll()
            }
        }
    }
}
