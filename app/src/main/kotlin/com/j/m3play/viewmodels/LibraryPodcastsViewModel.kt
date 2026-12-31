/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.viewmodels

import android.content.Context
import com.j.m3play.utils.LocalPodcastStore
import dagger.hilt.android.qualifiers.ApplicationContext

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.j.m3play.db.MusicDatabase
import com.j.m3play.innertube.YouTube
import com.j.m3play.innertube.models.PlaylistItem
import com.j.m3play.innertube.models.SongItem
import com.j.m3play.innertube.models.WatchEndpoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LibraryPodcastsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    database: MusicDatabase,
) : ViewModel() {
    val localSavedEpisodes = LocalPodcastStore.savedEpisodes
    val localSavedShows = LocalPodcastStore.savedShows
    val playedEpisodeIds = LocalPodcastStore.playedEpisodeIds

    private val _newEpisodes = MutableStateFlow<List<SongItem>>(emptyList())
    val newEpisodes = _newEpisodes.asStateFlow()

    private val _savedEpisodes = MutableStateFlow<List<SongItem>>(emptyList())
    val savedEpisodes = _savedEpisodes.asStateFlow()

    private val _remotePodcasts = MutableStateFlow<List<PlaylistItem>>(emptyList())
    val remotePodcasts = _remotePodcasts.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading = _isLoading.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing = _isRefreshing.asStateFlow()

    val bookmarkedPodcasts = database.playlistsByCreateDateAsc()
        .map { playlists ->
            playlists
                .filter { it.playlist.browseId?.startsWith("MPSP") == true }
                .mapNotNull { p ->
                    val bid = p.playlist.browseId ?: return@mapNotNull null
                    PlaylistItem(
                        id = bid,
                        title = p.playlist.name,
                        author = null,
                        songCountText = if (p.songCount > 0) "${p.songCount} episodes" else null,
                        thumbnail = p.playlist.thumbnailUrl ?: p.thumbnails.firstOrNull(),
                        playEndpoint = WatchEndpoint(playlistId = bid),
                        shuffleEndpoint = null,
                        radioEndpoint = null,
                        isPodcast = true,
                    )
                }
        }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    init {
        LocalPodcastStore.init(context)
        load(initial = true)
    }

    fun refresh() {
        load(initial = false)
    }

    private fun load(initial: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            if (initial) _isLoading.value = true else _isRefreshing.value = true
            try {
                coroutineScope {
                    val newEpDeferred = async { YouTube.newEpisodes().getOrDefault(emptyList()) }
                    val savedEpDeferred = async { YouTube.savedEpisodes().getOrDefault(emptyList()) }
                    val showsDeferred = async { YouTube.libraryPodcasts().getOrDefault(emptyList()) }

                    _newEpisodes.value = newEpDeferred.await()
                    _savedEpisodes.value = savedEpDeferred.await()
                    _remotePodcasts.value = showsDeferred.await()
                }
            } finally {
                _isLoading.value = false
                _isRefreshing.value = false
            }
        }
    }
}
