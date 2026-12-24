/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

package com.j.m3play.ui.screens.search.suggestions

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.j.m3play.innertube.YouTube
import com.j.m3play.innertube.models.AlbumItem
import com.j.m3play.innertube.models.ArtistItem
import com.j.m3play.innertube.models.SongItem
import com.j.m3play.innertube.models.WatchEndpoint
import com.j.m3play.models.toMediaMetadata
import com.j.m3play.playback.PlayerConnection
import com.j.m3play.playback.queues.YouTubeQueue
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class SuggestionsViewModel @Inject constructor() : ViewModel() {
    private var hasLoadedOnce = false

    private val _suggestionTracks = MutableStateFlow<List<SuggestionTrack>?>(null)
    val suggestionTracks: StateFlow<List<SuggestionTrack>?> = _suggestionTracks.asStateFlow()

    private val _suggestionArtists = MutableStateFlow<List<SuggestionArtist>?>(null)
    val suggestionArtists: StateFlow<List<SuggestionArtist>?> = _suggestionArtists.asStateFlow()

    private val _suggestionAlbums = MutableStateFlow<List<SuggestionAlbum>?>(null)
    val suggestionAlbums: StateFlow<List<SuggestionAlbum>?> = _suggestionAlbums.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun refresh(force: Boolean = false) {
        if (_isLoading.value && !force) return
        if (hasLoadedOnce && !force && !_suggestionTracks.value.isNullOrEmpty()) return

        viewModelScope.launch(Dispatchers.IO) {
            _isLoading.value = true
            _error.value = null
            if (force) {
                _suggestionTracks.value = null
                _suggestionArtists.value = null
                _suggestionAlbums.value = null
            }

            try {
                coroutineScope {
                    val chartsDeferred = async { YouTube.getChartsPage().getOrNull() }
                    val newReleasesDeferred = async { YouTube.newReleaseAlbums().getOrNull().orEmpty() }
                    val exploreDeferred = async { YouTube.exploreSections().getOrNull().orEmpty() }

                    val chartsPage = chartsDeferred.await()
                    val newReleaseAlbums = newReleasesDeferred.await()
                    val exploreSections = exploreDeferred.await()

                    // 1. Collect Top Songs from YouTube Music Charts + Explore fallback
                    val songPool = LinkedHashMap<String, SongItem>()
                    chartsPage?.sections
                        ?.sortedByDescending { section ->
                            when {
                                section.title.contains("Top", ignoreCase = true) &&
                                    section.title.contains("song", ignoreCase = true) -> 3
                                section.title.contains("Trending", ignoreCase = true) -> 2
                                else -> 1
                            }
                        }
                        ?.forEach { section ->
                            section.items.filterIsInstance<SongItem>().forEach { song ->
                                songPool.putIfAbsent(song.id, song)
                            }
                        }

                    if (songPool.size < 20) {
                        exploreSections.forEach { section ->
                            section.items.filterIsInstance<SongItem>().forEach { song ->
                                songPool.putIfAbsent(song.id, song)
                            }
                        }
                    }

                    val tracks = songPool.values.take(30).mapIndexed { index, song ->
                        val artistLabel = song.artists
                            .map { it.name.trim() }
                            .filter { it.isNotBlank() }
                            .joinToString(", ")
                            .ifBlank { "YouTube Music" }
                        SuggestionTrack(
                            rank = song.chartPosition ?: (index + 1),
                            title = song.title,
                            artist = artistLabel,
                            thumbnailUrl = song.thumbnail.takeIf { it.isNotBlank() },
                            videoId = song.id,
                            chartChange = song.chartChange?.takeIf { it.isNotBlank() },
                            explicit = song.explicit,
                            songItem = song,
                        )
                    }
                    if (tracks.isNotEmpty()) {
                        _suggestionTracks.value = tracks
                    }

                    // 2. Collect Trending Albums from YouTube Music New Releases + Charts + Explore
                    val albumPool = LinkedHashMap<String, AlbumItem>()
                    newReleaseAlbums.forEach { album ->
                        albumPool.putIfAbsent(album.browseId, album)
                    }
                    chartsPage?.sections?.forEach { section ->
                        section.items.filterIsInstance<AlbumItem>().forEach { album ->
                            albumPool.putIfAbsent(album.browseId, album)
                        }
                    }
                    exploreSections.forEach { section ->
                        section.items.filterIsInstance<AlbumItem>().forEach { album ->
                            albumPool.putIfAbsent(album.browseId, album)
                        }
                    }
                    if (albumPool.isEmpty()) {
                        YouTube.explore().getOrNull()?.newReleaseAlbums.orEmpty().forEach { album ->
                            albumPool.putIfAbsent(album.browseId, album)
                        }
                    }

                    val albums = albumPool.values.take(20).mapIndexed { index, album ->
                        val artistLabel = album.artists
                            .orEmpty()
                            .map { it.name.trim() }
                            .filter { it.isNotBlank() }
                            .joinToString(", ")
                            .ifBlank { "Album" }
                        SuggestionAlbum(
                            rank = index + 1,
                            title = album.title,
                            artist = artistLabel,
                            thumbnailUrl = album.thumbnail.takeIf { it.isNotBlank() },
                            browseId = album.browseId,
                            year = album.year,
                            explicit = album.explicit,
                            albumItem = album,
                        )
                    }
                    if (albums.isNotEmpty()) {
                        _suggestionAlbums.value = albums
                    }

                    // 3. Collect Trending Artists (real YouTube Music ArtistItems first, then resolve portraits if needed)
                    val artistPool = LinkedHashMap<String, ArtistItem>()
                    chartsPage?.sections?.forEach { section ->
                        section.items.filterIsInstance<ArtistItem>().forEach { artist ->
                            artistPool.putIfAbsent(artist.id, artist)
                        }
                    }
                    exploreSections.forEach { section ->
                        section.items.filterIsInstance<ArtistItem>().forEach { artist ->
                            artistPool.putIfAbsent(artist.id, artist)
                        }
                    }

                    val finalArtists = if (artistPool.isNotEmpty()) {
                        artistPool.values.take(15).mapIndexed { index, artist ->
                            SuggestionArtist(
                                rank = index + 1,
                                name = artist.title,
                                thumbnailUrl = artist.thumbnail?.takeIf { it.isNotBlank() },
                                artistId = artist.id,
                                artistItem = artist,
                            )
                        }
                    } else {
                        deriveAndResolveArtists(songPool.values.toList())
                    }

                    if (finalArtists.isNotEmpty()) {
                        _suggestionArtists.value = finalArtists
                    }

                    if (tracks.isEmpty() && albums.isEmpty() && finalArtists.isEmpty()) {
                        _error.value = "Could not load YouTube Music charts right now."
                    } else {
                        hasLoadedOnce = true
                    }
                }
            } catch (e: Exception) {
                Log.e("SuggestionsViewModel", "Failed to load YouTube Music suggestions", e)
                if (_suggestionTracks.value.isNullOrEmpty()) {
                    _error.value = e.message ?: "Failed to load YouTube Music charts"
                }
            } finally {
                _isLoading.value = false
            }
        }
    }

    private suspend fun deriveAndResolveArtists(songs: List<SongItem>): List<SuggestionArtist> = coroutineScope {
        if (songs.isEmpty()) return@coroutineScope emptyList()

        data class ArtistSeed(val name: String, val id: String?, var count: Int, val fallbackThumb: String?)
        val seeds = LinkedHashMap<String, ArtistSeed>()
        songs.forEach { song ->
            song.artists.forEach { artist ->
                val cleanName = artist.name.trim()
                if (cleanName.isBlank()) return@forEach
                val key = artist.id?.takeIf { it.isNotBlank() } ?: cleanName.lowercase()
                val existing = seeds[key]
                if (existing == null) {
                    seeds[key] = ArtistSeed(
                        name = cleanName,
                        id = artist.id?.takeIf { it.isNotBlank() },
                        count = 1,
                        fallbackThumb = song.thumbnail.takeIf { it.isNotBlank() },
                    )
                } else {
                    existing.count++
                }
            }
        }

        val rankedSeeds = seeds.values.sortedByDescending { it.count }.take(12)
        val semaphore = Semaphore(permits = 4)

        rankedSeeds.mapIndexed { index, seed ->
            async {
                val resolved = semaphore.withPermit {
                    YouTube.search(seed.name, YouTube.SearchFilter.FILTER_ARTIST)
                        .getOrNull()
                        ?.items
                        ?.filterIsInstance<ArtistItem>()
                        ?.firstOrNull { item ->
                            (seed.id != null && item.id == seed.id) ||
                                item.title.equals(seed.name, ignoreCase = true)
                        }
                        ?: YouTube.search(seed.name, YouTube.SearchFilter.FILTER_ARTIST)
                            .getOrNull()
                            ?.items
                            ?.filterIsInstance<ArtistItem>()
                            ?.firstOrNull()
                }
                SuggestionArtist(
                    rank = index + 1,
                    name = resolved?.title ?: seed.name,
                    thumbnailUrl = resolved?.thumbnail?.takeIf { it.isNotBlank() } ?: seed.fallbackThumb,
                    artistId = resolved?.id ?: seed.id,
                    artistItem = resolved,
                )
            }
        }.awaitAll()
    }

    fun playTrack(track: SuggestionTrack, playerConnection: PlayerConnection?) {
        if (playerConnection == null) return
        val directSong = track.songItem
        if (directSong != null) {
            playerConnection.playQueue(
                YouTubeQueue(
                    endpoint = directSong.endpoint ?: WatchEndpoint(videoId = directSong.id),
                    preloadItem = directSong.toMediaMetadata(),
                )
            )
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            val query = "${track.title} ${track.artist}"
            YouTube.search(query, YouTube.SearchFilter.FILTER_SONG).onSuccess { searchResult ->
                val bestMatch = searchResult.items.filterIsInstance<SongItem>().firstOrNull()
                if (bestMatch != null) {
                    withContext(Dispatchers.Main) {
                        playerConnection.playQueue(
                            YouTubeQueue(
                                endpoint = WatchEndpoint(videoId = bestMatch.id),
                                preloadItem = bestMatch.toMediaMetadata(),
                            )
                        )
                    }
                }
            }
        }
    }

    fun navigateToArtist(artist: SuggestionArtist, navController: NavController) {
        val directId = artist.artistId?.takeIf { it.isNotBlank() }
        if (directId != null) {
            navController.navigate("artist/$directId")
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            YouTube.search(artist.name, YouTube.SearchFilter.FILTER_ARTIST).onSuccess { searchResult ->
                val firstArtist = searchResult.items.filterIsInstance<ArtistItem>().firstOrNull()
                if (firstArtist != null) {
                    withContext(Dispatchers.Main) {
                        navController.navigate("artist/${firstArtist.id}")
                    }
                }
            }
        }
    }

    fun navigateToAlbum(album: SuggestionAlbum, navController: NavController) {
        if (album.browseId.isNotBlank()) {
            navController.navigate("album/${album.browseId}")
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            val query = "${album.title} ${album.artist}"
            YouTube.search(query, YouTube.SearchFilter.FILTER_ALBUM).onSuccess { searchResult ->
                val firstAlbum = searchResult.items.filterIsInstance<AlbumItem>().firstOrNull()
                if (firstAlbum != null) {
                    withContext(Dispatchers.Main) {
                        navController.navigate("album/${firstAlbum.browseId}")
                    }
                }
            }
        }
    }
}
