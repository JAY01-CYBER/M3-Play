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

import com.j.m3play.constants.ShowHomeEndlessMoodFeedsKey
import com.j.m3play.utils.HomeFeedCache

import com.j.m3play.innertube.pages.ChartsPage

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.j.m3play.innertube.YouTube
import com.j.m3play.innertube.models.AlbumItem
import com.j.m3play.innertube.models.ArtistItem
import com.j.m3play.innertube.models.PlaylistItem
import com.j.m3play.innertube.models.SongItem
import com.j.m3play.innertube.models.WatchEndpoint
import com.j.m3play.innertube.models.YTItem
import com.j.m3play.innertube.models.filterExplicit
import com.j.m3play.innertube.models.filterVideo
import com.j.m3play.innertube.pages.ExplorePage
import com.j.m3play.innertube.pages.HomePage
import com.j.m3play.innertube.utils.completed
import com.j.m3play.innertube.utils.parseCookieString
import com.j.m3play.constants.HideExplicitKey
import com.j.m3play.constants.HideVideoKey
import com.j.m3play.constants.InnerTubeCookieKey
import com.j.m3play.constants.QuickPicks
import com.j.m3play.constants.QuickPicksKey
import com.j.m3play.constants.YtmSyncKey
import com.j.m3play.db.MusicDatabase
import com.j.m3play.db.entities.*
import com.j.m3play.db.entities.SpeedDialItem
import com.j.m3play.extensions.toEnum
import com.j.m3play.models.SimilarRecommendation
import com.j.m3play.utils.dataStore
import com.j.m3play.utils.get
import com.j.m3play.utils.SyncUtils
import com.j.m3play.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import timber.log.Timber
import javax.inject.Inject
import kotlin.random.Random

data class HomeChipFeed(
    val chip: HomePage.Chip,
    val stripeColor: Long? = null,
    val sections: List<HomePage.Section>,
    val continuation: String? = null,
    val requestedContinuations: Set<String> = emptySet(),
)

data class CommunityPlaylistItem(
    val playlist: PlaylistItem,
    val songs: List<SongItem>
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    @ApplicationContext val context: Context,
    val database: MusicDatabase,
    val syncUtils: SyncUtils,
) : ViewModel() {
    val isRefreshing = MutableStateFlow(false)
    val isLoading = MutableStateFlow(false)
    private val isInitialLoadComplete = MutableStateFlow(false)

    private val quickPicksEnum = context.dataStore.data.map {
        it[QuickPicksKey].toEnum(QuickPicks.QUICK_PICKS)
    }.distinctUntilChanged()

    val quickPicks = MutableStateFlow<List<Song>?>(null)
    val forgottenFavorites = MutableStateFlow<List<Song>?>(null)
    val keepListening = MutableStateFlow<List<LocalItem>?>(null)
    val similarRecommendations = MutableStateFlow<List<SimilarRecommendation>?>(null)
    val speedDialSongs = MutableStateFlow<List<Song>>(emptyList())
    val isRandomizing = MutableStateFlow(false)
    val homeOrderSeed = MutableStateFlow(System.currentTimeMillis())
    val pinnedSpeedDialItems: StateFlow<List<SpeedDialItem>> =
        database.speedDialDao.getAll().stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    val metroSpeedDialItems: StateFlow<List<YTItem>> =
        combine(
            database.speedDialDao.getAll(),
            keepListening,
            quickPicks,
        ) { pinned, keepListeningItems, quickPickSongs ->
            val pinnedItems = pinned.map { it.toYTItem() }
            val filled = pinnedItems.toMutableList()
            val targetSize = 27

            if (filled.size < targetSize) {
                keepListeningItems?.let { localItems ->
                    val needed = targetSize - filled.size
                    val available = localItems.filter { item ->
                        filled.none { existing -> existing.id == item.id }
                    }.mapNotNull { item ->
                        when (item) {
                            is Song -> SongItem(
                                id = item.id,
                                title = item.title,
                                artists = item.artists.map { com.j.m3play.innertube.models.Artist(name = it.name, id = it.id) },
                                thumbnail = item.thumbnailUrl ?: "",
                                explicit = item.song.explicit,
                            )
                            is Album -> AlbumItem(
                                browseId = item.id,
                                playlistId = item.album.playlistId ?: "",
                                title = item.title,
                                artists = item.artists.map { com.j.m3play.innertube.models.Artist(name = it.name, id = it.id) },
                                year = item.album.year,
                                thumbnail = item.thumbnailUrl ?: "",
                            )
                            is Artist -> ArtistItem(
                                id = item.id,
                                title = item.title,
                                thumbnail = item.thumbnailUrl,
                                channelId = item.artist.channelId,
                                playEndpoint = null,
                                shuffleEndpoint = null,
                                radioEndpoint = null,
                            )
                            else -> null
                        }
                    }
                    filled.addAll(available.take(needed))
                }
            }
if (filled.size < targetSize) {
    quickPickSongs?.let { songs ->
        val needed = targetSize - filled.size

        val available = songs
            .filter { song ->
                filled.none { existing -> existing.id == song.id }
            }
            .map { song ->
                SongItem(
                    id = song.id,
                    title = song.title,
                    artists = song.artists.map {
                        com.j.m3play.innertube.models.Artist(
                            name = it.name,
                            id = it.id
                        )
                    },
                    thumbnail = song.thumbnailUrl ?: "",
                    explicit = song.song.explicit,
                )
            }

        filled.addAll(available.take(needed))
    }
}

            filled.take(targetSize)
        }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    val accountPlaylists = MutableStateFlow<List<PlaylistItem>?>(null)
    val homePage = MutableStateFlow<HomePage?>(null)
    val explorePage = MutableStateFlow<ExplorePage?>(null)
    val exploreHomeSections = MutableStateFlow<List<HomePage.Section>>(emptyList())
    val chartsPage = MutableStateFlow<ChartsPage?>(null)
    private val requestedContinuations = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private var preloadJob: kotlinx.coroutines.Job? = null
    val chipFeeds = MutableStateFlow<List<HomeChipFeed>>(emptyList())
    private val usedChipKeys = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val usedChipTitles = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    val communityPlaylists = MutableStateFlow<List<CommunityPlaylistItem>?>(null)
    val selectedChip = MutableStateFlow<HomePage.Chip?>(null)
    private val previousHomePage = MutableStateFlow<HomePage?>(null)

    val recentActivity = MutableStateFlow<List<YTItem>?>(null)
    val recentPlaylistsDb = MutableStateFlow<List<Playlist>?>(null)

    val allLocalItems = MutableStateFlow<List<LocalItem>>(emptyList())
    val allYtItems = MutableStateFlow<List<YTItem>>(emptyList())

    // Account display info
    val accountName = MutableStateFlow("Guest")
    val accountImageUrl = MutableStateFlow<String?>(null)
    
    // Track last processed cookie to avoid unnecessary updates
    private var lastProcessedCookie: String? = null
    
    // Track if we're currently processing account data
    private var isProcessingAccountData = false
    private var wasLoggedIn = false

    private fun normalizePlaylistId(id: String): String = id.removePrefix("VL").trim()

    private fun filterHomeChips(chips: List<HomePage.Chip>?): List<HomePage.Chip>? {
        return chips
    }

    private fun deduplicateSectionItems(items: List<YTItem>): List<YTItem> {
        val seenKeys = HashSet<String>(items.size)
        return items.filter { item ->
            val key = if (item is PlaylistItem) {
                "playlist_${normalizePlaylistId(item.id)}"
            } else {
                "item_${item.id}"
            }
            seenKeys.add(key)
        }
    }

    private fun filterHomeSections(
        sections: List<HomePage.Section>,
        hideExplicit: Boolean,
        hideVideo: Boolean,
    ): List<HomePage.Section> {
        return sections
            .filterNot { it.title.contains("listen together", ignoreCase = true) }
            .map { section ->
                val filteredItems = deduplicateSectionItems(
                    section.items.filterExplicit(hideExplicit).filterVideo(hideVideo)
                )
                section.copy(items = filteredItems)
            }
            .filter { it.items.isNotEmpty() }
    }

    private suspend fun loadAllAccountPlaylists(remoteOverride: List<PlaylistItem>? = null) {
        val remoteLists = remoteOverride ?: run {
            val cookie = context.dataStore.get(InnerTubeCookieKey, "")
            if (cookie.isNotEmpty() && "SAPISID" in parseCookieString(cookie)) {
                YouTube.library("FEmusic_liked_playlists").completed().getOrNull()
                    ?.items
                    ?.filterIsInstance<PlaylistItem>()
                    .orEmpty()
            } else {
                emptyList()
            }
        }

        val localPlaylists = runCatching { database.playlistsByCustomOrderAsc().first() }.getOrDefault(emptyList())
        val seenIds = HashSet<String>()
        val seenTitles = HashSet<String>()
        val merged = mutableListOf<PlaylistItem>()

        for (item in remoteLists) {
            val normId = normalizePlaylistId(item.id)
            if (normId.isEmpty() || normId == "SE" || normId == "LM") continue
            val titleKey = "${item.title.trim().lowercase()}|${item.author?.name?.trim()?.lowercase().orEmpty()}"
            if (seenIds.add(normId) && seenTitles.add(titleKey)) {
                merged.add(item.copy(id = normId))
            }
        }

        for (local in localPlaylists) {
            val rawBrowseId = local.playlist.browseId ?: continue
            val normId = normalizePlaylistId(rawBrowseId)
            if (normId.isEmpty() || normId == "SE" || normId == "LM") continue
            val titleKey = "${local.playlist.name.trim().lowercase()}|"
            if (seenIds.add(normId) && seenTitles.add(titleKey)) {
                merged.add(
                    PlaylistItem(
                        id = normId,
                        title = local.playlist.name,
                        author = null,
                        songCountText = local.songCount.takeIf { it > 0 }?.let { "$it songs" },
                        thumbnail = local.playlist.thumbnailUrl,
                        playEndpoint = WatchEndpoint(playlistId = normId),
                        shuffleEndpoint = null,
                        radioEndpoint = null
                    )
                )
            }
        }

        accountPlaylists.value = merged.takeIf { it.isNotEmpty() }
    }

    private suspend fun getQuickPicks(){
        when (quickPicksEnum.first()) {
            QuickPicks.QUICK_PICKS -> quickPicks.value = database.quickPicks().first().shuffled().take(20)
            QuickPicks.LAST_LISTEN -> songLoad()
        }
    }

    private suspend fun loadSpeedDialSongs() {
        val pinned = database.speedDialDao.getAll().first()
        val pinnedSongIds = pinned.filter { it.type == "SONG" }.map { it.id }.distinct().take(24)
        if (pinnedSongIds.isEmpty()) {
            speedDialSongs.value = emptyList()
        } else {
            val songsById = database.getSongsByIds(pinnedSongIds).associateBy { it.id }
            speedDialSongs.value = pinnedSongIds.mapNotNull { songsById[it] }
        }
    }

    suspend fun getRandomItem(): YTItem? {
        try {
            isRandomizing.value = true
            kotlinx.coroutines.delay(1000)

            val userSongs = mutableListOf<YTItem>()
            val otherSources = mutableListOf<YTItem>()

            quickPicks.value?.let { songs ->
                userSongs.addAll(songs.map { song ->
                    SongItem(
                        id = song.id,
                        title = song.title,
                        artists = song.artists.map { com.j.m3play.innertube.models.Artist(name = it.name, id = it.id) },
                        thumbnail = song.thumbnailUrl ?: "",
                        explicit = song.song.explicit,
                    )
                })
            }

            keepListening.value?.let { items ->
                items.forEach { item ->
                    when (item) {
                        is Song -> userSongs.add(
                            SongItem(
                                id = item.id,
                                title = item.title,
                                artists = item.artists.map { com.j.m3play.innertube.models.Artist(name = it.name, id = it.id) },
                                thumbnail = item.thumbnailUrl ?: "",
                                explicit = item.song.explicit,
                            )
                        )
                        is Album -> otherSources.add(
                            AlbumItem(
                                browseId = item.id,
                                playlistId = item.album.playlistId ?: "",
                                title = item.title,
                                artists = item.artists.map { com.j.m3play.innertube.models.Artist(name = it.name, id = it.id) },
                                year = item.album.year,
                                thumbnail = item.thumbnailUrl ?: "",
                            )
                        )
                        is Artist -> otherSources.add(
                            ArtistItem(
                                id = item.id,
                                title = item.title,
                                thumbnail = item.thumbnailUrl,
                                channelId = item.artist.channelId,
                                playEndpoint = null,
                                shuffleEndpoint = null,
                                radioEndpoint = null,
                            )
                        )
                        else -> Unit
                    }
                }
            }

            otherSources.addAll(allYtItems.value)

            return if (userSongs.isNotEmpty() && (otherSources.isEmpty() || Random.nextFloat() < 0.8f)) {
                userSongs.distinctBy { it.id }.shuffled().firstOrNull()
            } else {
                otherSources.distinctBy { it.id }.shuffled().firstOrNull()
            } ?: userSongs.firstOrNull() ?: otherSources.firstOrNull()
        } finally {
            isRandomizing.value = false
        }
    }

    fun togglePin(item: YTItem) {
        viewModelScope.launch(Dispatchers.IO) {
            val speedDialItem = SpeedDialItem.fromYTItem(item)
            val isPinned = database.speedDialDao.isPinned(speedDialItem.id).first()
            if (isPinned) {
                database.speedDialDao.delete(speedDialItem.id)
            } else {
                database.speedDialDao.insert(speedDialItem)
            }
        }
    }

    private suspend fun getCommunityPlaylists() {

        val fromTimeStamp = System.currentTimeMillis() - 86400000L * 7 * 4
        val artistSeeds = database.mostPlayedArtists(fromTimeStamp, limit = 10).first()
            .filter { it.artist.isYouTubeArtist }
            .shuffled()
            .take(3)
        val songSeeds = database.mostPlayedSongs(fromTimeStamp, limit = 5).first()
            .shuffled()
            .take(2)

        val candidatePlaylists = java.util.Collections.synchronizedList(mutableListOf<PlaylistItem>())

        kotlinx.coroutines.coroutineScope {
            artistSeeds.map { seed ->
                launch(Dispatchers.IO) {
                    YouTube.artist(seed.id).onSuccess { page ->
                        page.sections.forEach { section ->
                            section.items.filterIsInstance<PlaylistItem>().forEach { playlist ->
                                if (playlist.author?.name != "YouTube Music" &&
                                    playlist.author?.name != "YouTube" &&
                                    playlist.author?.name != "Playlist" &&
                                    playlist.author?.name != seed.artist.name &&
                                    !playlist.id.startsWith("RD") &&
                                    !playlist.id.startsWith("OLAK")
                                ) {
                                    candidatePlaylists.add(playlist)
                                }
                            }
                        }
                    }.onFailure { reportException(it) }
                }
            }

            songSeeds.map { seed ->
                launch(Dispatchers.IO) {
                    val endpoint = YouTube.next(WatchEndpoint(videoId = seed.id)).getOrNull()?.relatedEndpoint
                    if (endpoint != null) {
                        YouTube.related(endpoint).onSuccess { page ->
                            page.playlists.forEach { playlist ->
                                if (playlist.author?.name != "YouTube Music" &&
                                    playlist.author?.name != "YouTube" &&
                                    playlist.author?.name != "Playlist" &&
                                    !playlist.id.startsWith("RD") &&
                                    !playlist.id.startsWith("OLAK")
                                ) {
                                    candidatePlaylists.add(playlist)
                                }
                            }
                        }.onFailure { reportException(it) }
                    }
                }
            }.forEach { it.join() }
        }

        val existingAccountPlaylistIds = accountPlaylists.value.orEmpty()
            .map { normalizePlaylistId(it.id) }
            .toSet()
        val seenCommunityTitles = HashSet<String>()
        val uniqueCandidates = candidatePlaylists
            .map { it.copy(id = normalizePlaylistId(it.id)) }
            .filter { it.id.isNotEmpty() && it.id != "LM" && it.id != "SE" && it.id !in existingAccountPlaylistIds }
            .distinctBy { it.id }
            .filter { seenCommunityTitles.add(it.title.trim().lowercase()) }
            .shuffled()
            .take(12)
        val playlists = java.util.Collections.synchronizedList(mutableListOf<CommunityPlaylistItem>())

        kotlinx.coroutines.coroutineScope {
            uniqueCandidates.map { playlist ->
                launch(Dispatchers.IO) {
                    YouTube.playlist(playlist.id).onSuccess { page ->
                        val songs = page.songs.take(4)
                        if (songs.isNotEmpty()) {
                            val updatedPlaylist = playlist.copy(
                                songCountText = page.playlist.songCountText ?: playlist.songCountText
                            )
                            playlists.add(CommunityPlaylistItem(updatedPlaylist, songs))
                        }
                    }.onFailure { reportException(it) }
                }
            }.forEach { it.join() }
        }

        communityPlaylists.value = playlists.shuffled()
    }

    private suspend fun load() {
        if (isLoading.value) return
        isLoading.value = true
        requestedContinuations.clear()
        usedChipKeys.clear()
        usedChipTitles.clear()
        chipFeeds.value = emptyList()
        
        try {
            supervisorScope {
                val hideExplicit = context.dataStore.get(HideExplicitKey, false)
                val hideVideo = context.dataStore.get(HideVideoKey, false)
                val fromTimeStamp = System.currentTimeMillis() - 86400000 * 7 * 2

                launch { getQuickPicks() }
                launch { loadSpeedDialSongs() }
                launch { forgottenFavorites.value = database.forgottenFavorites().first().shuffled().take(20) }
                launch {
                    loadAllAccountPlaylists()
                    getCommunityPlaylists()
                }
                
                launch {
                    val keepListeningSongs = database.mostPlayedSongs(fromTimeStamp, limit = 15, offset = 5)
                        .first().shuffled().take(10)
                    val keepListeningAlbums = database.mostPlayedAlbums(fromTimeStamp, limit = 8, offset = 2)
                        .first().filter { it.album.thumbnailUrl != null }.shuffled().take(5)
                    val keepListeningArtists = database.mostPlayedArtists(fromTimeStamp)
                        .first().filter { it.artist.isYouTubeArtist && it.artist.thumbnailUrl != null }
                        .shuffled().take(5)
                    keepListening.value = (keepListeningSongs + keepListeningAlbums + keepListeningArtists).shuffled()
                    loadSpeedDialSongs()
                }

                launch {
                    YouTube.home().onSuccess { page ->
                        val initialChips = filterHomeChips(page.chips)
                        val initialSections = filterHomeSections(page.sections, hideExplicit, hideVideo)
                        homePage.value = page.copy(
                            chips = initialChips,
                            sections = initialSections,
                            continuation = page.continuation,
                        )
                        persistHomeCache()
                        startPreloadContinuations(
                            startToken = page.continuation,
                            chips = initialChips,
                            hideExplicit = hideExplicit,
                            hideVideo = hideVideo,
                            maxPages = 10,
                        )
                    }.onFailure { reportException(it) }
                }

                launch {
                    YouTube.getChartsPage().onSuccess { page ->
                        chartsPage.value = page.copy(
                            sections = page.sections.map { section ->
                                section.copy(
                                    items = deduplicateSectionItems(
                                        section.items.filterExplicit(hideExplicit).filterVideo(hideVideo)
                                    )
                                )
                            }.filter { it.items.isNotEmpty() }
                        )
                        persistHomeCache()
                    }.onFailure { reportException(it) }
                }

                launch {
                    YouTube.exploreSections().onSuccess { sections ->
                        exploreHomeSections.value = filterHomeSections(sections, hideExplicit, hideVideo)
                    }.onFailure { reportException(it) }
                }

                launch {
                    YouTube.explore().onSuccess { page ->
                        val artists: MutableMap<Int, String> = mutableMapOf()
                        val favouriteArtists: MutableMap<Int, String> = mutableMapOf()
                        database.allArtistsByPlayTime().first().let { list ->
                            var favIndex = 0
                            for ((artistsIndex, artist) in list.withIndex()) {
                                artists[artistsIndex] = artist.id
                                if (artist.artist.bookmarkedAt != null) {
                                    favouriteArtists[favIndex] = artist.id
                                    favIndex++
                                }
                            }
                        }
                        explorePage.value = page.copy(
                            newReleaseAlbums = page.newReleaseAlbums
                                .sortedBy { album ->
                                    val artistIds = album.artists.orEmpty().mapNotNull { it.id }
                                    val firstArtistKey = artistIds.firstNotNullOfOrNull { artistId ->
                                        if (artistId in favouriteArtists.values) {
                                            favouriteArtists.entries.firstOrNull { it.value == artistId }?.key
                                        } else {
                                            artists.entries.firstOrNull { it.value == artistId }?.key
                                        }
                                    } ?: Int.MAX_VALUE
                                    firstArtistKey
                                }.filterExplicit(hideExplicit)
                        )
                        persistHomeCache()
                    }.onFailure { reportException(it) }
                }
            }

            loadSpeedDialSongs()

            allLocalItems.value = (quickPicks.value.orEmpty() + forgottenFavorites.value.orEmpty() + keepListening.value.orEmpty())
                .filter { it is Song || it is Album }

            viewModelScope.launch(Dispatchers.IO) {
                loadSimilarRecommendations()
            }

            allYtItems.value = similarRecommendations.value?.flatMap { it.items }.orEmpty() +
                    communityPlaylists.value.orEmpty().flatMap { listOf(it.playlist) + it.songs } +
                    homePage.value?.sections?.flatMap { it.items }.orEmpty()
                    
            isInitialLoadComplete.value = true
        } catch (e: Exception) {
            reportException(e)
        } finally {
            isLoading.value = false
        }
    }

    private suspend fun loadSimilarRecommendations() {
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val hideVideo = context.dataStore.get(HideVideoKey, false)
        val fromTimeStamp = System.currentTimeMillis() - 86400000 * 7 * 2
        
        val artistRecommendations = database.mostPlayedArtists(fromTimeStamp, limit = 10).first()
            .filter { it.artist.isYouTubeArtist }
            .shuffled().take(5)
            .mapNotNull {
                val items = mutableListOf<YTItem>()
                YouTube.artist(it.id).onSuccess { page ->
                    items += page.sections.getOrNull(page.sections.size - 2)?.items.orEmpty()
                    items += page.sections.lastOrNull()?.items.orEmpty()
                }
                SimilarRecommendation(
                    title = it,
                    items = items.filterExplicit(hideExplicit).filterVideo(hideVideo).shuffled().ifEmpty { return@mapNotNull null }
                )
            }

        val songRecommendations = database.mostPlayedSongs(fromTimeStamp, limit = 10).first()
            .filter { it.album != null }
            .shuffled().take(4)
            .mapNotNull { song ->
                val endpoint = YouTube.next(WatchEndpoint(videoId = song.id)).getOrNull()?.relatedEndpoint
                    ?: return@mapNotNull null
                val page = YouTube.related(endpoint).getOrNull() ?: return@mapNotNull null
                SimilarRecommendation(
                    title = song,
                    items = (page.songs.shuffled().take(8) +
                            page.albums.shuffled().take(4) +
                            page.artists.shuffled().take(4) +
                            page.playlists.shuffled().take(4))
                        .filterExplicit(hideExplicit).filterVideo(hideVideo)
                        .shuffled()
                        .ifEmpty { return@mapNotNull null }
                )
            }

        similarRecommendations.value = (artistRecommendations + songRecommendations).shuffled()
        
        allYtItems.value = similarRecommendations.value?.flatMap { it.items }.orEmpty() +
                communityPlaylists.value.orEmpty().flatMap { listOf(it.playlist) + it.songs } +
                homePage.value?.sections?.flatMap { it.items }.orEmpty()
    }

    private suspend fun songLoad() {
        val song = database.events().first().firstOrNull()?.song
        if (song != null) {
            if (database.hasRelatedSongs(song.id)) {
                val relatedSongs = database.getRelatedSongs(song.id).first().shuffled().take(20)
                quickPicks.value = relatedSongs
            }
        }
    }

    private fun currentAccountCacheKey(): String =
        HomeFeedCache.accountKeyFor(context.dataStore.get(InnerTubeCookieKey, ""))

    private fun persistHomeCache() {
        if (selectedChip.value != null) return
        HomeFeedCache.saveSnapshot(
            context = context,
            accountKey = currentAccountCacheKey(),
            homePage = homePage.value,
            explorePage = explorePage.value,
            chartsPage = chartsPage.value,
        )
    }

    private fun chipFeedKey(browseId: String?, params: String?): String =
        "${browseId ?: "FEmusic_home"}|${params.orEmpty()}"

    private fun remainingFeedCandidates(): List<Pair<HomePage.Chip, Long?>> {
        if (selectedChip.value != null) return emptyList()
        val topChips = homePage.value?.chips.orEmpty().mapNotNull { chip ->
            val ep = chip.endpoint ?: return@mapNotNull null
            val bid = ep.browseId ?: "FEmusic_home"
            val isFiltered = !ep.params.isNullOrBlank() || bid != "FEmusic_home"
            if (!isFiltered) return@mapNotNull null
            val key = chipFeedKey(bid, ep.params)
            val titleKey = chip.title.trim().lowercase()
            if (key in usedChipKeys || titleKey in usedChipTitles) null else (chip to null)
        }
        if (topChips.isNotEmpty()) return topChips

        return explorePage.value?.moodAndGenres.orEmpty().mapNotNull { mood ->
            val key = chipFeedKey(mood.endpoint.browseId, mood.endpoint.params)
            val titleKey = mood.title.trim().lowercase()
            if (key in usedChipKeys || titleKey in usedChipTitles) {
                null
            } else {
                HomePage.Chip(
                    title = mood.title,
                    endpoint = mood.endpoint,
                    deselectEndPoint = null,
                ) to mood.stripeColor
            }
        }
    }

    private fun filterUniqueChipSections(
        newSections: List<HomePage.Section>,
        hideExplicit: Boolean,
        hideVideo: Boolean,
    ): List<HomePage.Section> {
        val cleaned = filterHomeSections(newSections, hideExplicit, hideVideo)
            .filterNot { it.title.equals("Quick picks", ignoreCase = true) }
        if (cleaned.isEmpty()) return emptyList()

        val existingItemSets = HashSet<Set<String>>()
        fun register(sections: List<HomePage.Section>) {
            sections.forEach { sec ->
                val ids = sec.items.mapTo(HashSet()) { item ->
                    if (item is PlaylistItem) "pl_${normalizePlaylistId(item.id)}" else item.id
                }
                if (ids.isNotEmpty()) existingItemSets.add(ids)
            }
        }
        register(homePage.value?.sections.orEmpty())
        register(exploreHomeSections.value)
        chipFeeds.value.forEach { register(it.sections) }

        return cleaned.filter { sec ->
            val ids = sec.items.mapTo(HashSet()) { item ->
                if (item is PlaylistItem) "pl_${normalizePlaylistId(item.id)}" else item.id
            }
            ids.isNotEmpty() && existingItemSets.add(ids)
        }
    }

    private suspend fun loadNextChipFeedInternal(
        hideExplicit: Boolean,
        hideVideo: Boolean,
    ): Boolean {
        if (selectedChip.value != null) return false

        // 1. Continue active chip feed if it still has a continuation token
        val currentFeeds = chipFeeds.value
        val activeIndex = currentFeeds.indexOfLast { it.continuation != null }
        if (activeIndex >= 0) {
            val active = currentFeeds[activeIndex]
            val token = active.continuation
            if (token != null && token !in active.requestedContinuations) {
                val updatedRequested = active.requestedContinuations + token
                val page = YouTube.home(continuation = token).getOrNull()
                val unique = page?.let { filterUniqueChipSections(it.sections, hideExplicit, hideVideo) }.orEmpty()
                val nextCont = page?.continuation?.takeUnless { it in updatedRequested }
                val updatedFeed = active.copy(
                    sections = active.sections + unique,
                    continuation = nextCont,
                    requestedContinuations = updatedRequested,
                )
                val nextList = chipFeeds.value.toMutableList()
                if (activeIndex < nextList.size) {
                    nextList[activeIndex] = updatedFeed
                    chipFeeds.value = nextList
                }
                if (unique.isNotEmpty()) return true
            }
        }

        // 2. Pick next unused Home Chip or Mood & Genre category (up to 3 attempts to avoid empty pages)
        repeat(3) {
            val candidates = remainingFeedCandidates()
            if (candidates.isEmpty()) return false
            val (chip, stripeColor) = candidates.random()
            val ep = chip.endpoint ?: return@repeat
            val key = chipFeedKey(ep.browseId, ep.params)
            val titleKey = chip.title.trim().lowercase()
            usedChipKeys.add(key)
            usedChipTitles.add(titleKey)

            val page = YouTube.home(
                params = ep.params,
                browseId = ep.browseId ?: "FEmusic_home",
            ).getOrNull() ?: return@repeat

            val unique = filterUniqueChipSections(page.sections, hideExplicit, hideVideo)
            if (unique.isNotEmpty() || page.continuation != null) {
                chipFeeds.value = chipFeeds.value + HomeChipFeed(
                    chip = chip,
                    stripeColor = stripeColor,
                    sections = unique,
                    continuation = page.continuation,
                )
                if (unique.isNotEmpty()) return true
            }
        }
        return false
    }

    private fun startPreloadContinuations(
        startToken: String?,
        chips: List<HomePage.Chip>?,
        hideExplicit: Boolean,
        hideVideo: Boolean,
        maxPages: Int = 6,
    ) {
        preloadJob?.cancel()
        preloadJob = viewModelScope.launch(Dispatchers.IO) {
            var nextToken: String? = startToken
            var loaded = 0
            while (nextToken != null && loaded < maxPages && requestedContinuations.add(nextToken)) {
                val nextPage = YouTube.home(nextToken).getOrNull() ?: break
                val currentSections = homePage.value?.sections.orEmpty()
                val merged = filterHomeSections(currentSections + nextPage.sections, hideExplicit, hideVideo)
                nextToken = nextPage.continuation
                homePage.value = nextPage.copy(
                    chips = chips ?: homePage.value?.chips,
                    sections = merged,
                    continuation = nextToken,
                )
                loaded++
            }
            // Once main Home continuations finish, immediately preload 3 Mood/Genre & Chip feeds
            val endlessEnabled = context.dataStore.get(ShowHomeEndlessMoodFeedsKey, true)
            if (endlessEnabled && selectedChip.value == null && nextToken == null) {
                var preloadedChips = 0
                while (preloadedChips < 3 && selectedChip.value == null) {
                    if (!loadNextChipFeedInternal(hideExplicit, hideVideo)) break
                    preloadedChips++
                }
            }
        }
    }

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> get() = _isLoadingMore
    fun loadMoreYouTubeItems(continuation: String?) {
        if (_isLoadingMore.value) return
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val hideVideo = context.dataStore.get(HideVideoKey, false)

        if (continuation != null) {
            if (!requestedContinuations.add(continuation)) return
            viewModelScope.launch(Dispatchers.IO) {
                _isLoadingMore.value = true
                try {
                    val nextSections = YouTube.home(continuation).getOrNull() ?: return@launch
                    homePage.value = nextSections.copy(
                        chips = homePage.value?.chips,
                        sections = filterHomeSections(
                            homePage.value?.sections.orEmpty() + nextSections.sections,
                            hideExplicit,
                            hideVideo,
                        ),
                    )
                } finally {
                    _isLoadingMore.value = false
                }
            }
            return
        }

        // Main continuations exhausted -> stream Home Chips & Moods/Genres endlessly
        if (!context.dataStore.get(ShowHomeEndlessMoodFeedsKey, true)) return
        if (selectedChip.value != null) return
        val hasMoreChipWork = chipFeeds.value.any { it.continuation != null } || remainingFeedCandidates().isNotEmpty()
        if (!hasMoreChipWork) return

        viewModelScope.launch(Dispatchers.IO) {
            _isLoadingMore.value = true
            try {
                loadNextChipFeedInternal(hideExplicit, hideVideo)
            } finally {
                _isLoadingMore.value = false
            }
        }
    }

    fun toggleChip(chip: HomePage.Chip?) {
        if (chip == null || chip == selectedChip.value && previousHomePage.value != null) {
            homePage.value = previousHomePage.value
            previousHomePage.value = null
            selectedChip.value = null
            return
        }

        if (selectedChip.value == null) {
            previousHomePage.value = homePage.value
        }

        viewModelScope.launch(Dispatchers.IO) {
            val hideExplicit = context.dataStore.get(HideExplicitKey, false)
            val hideVideo = context.dataStore.get(HideVideoKey, false)
            preloadJob?.cancel()
            requestedContinuations.clear()
            val nextSections = YouTube.home(
                params = chip?.endpoint?.params,
                browseId = chip?.endpoint?.browseId ?: "FEmusic_home",
            ).getOrNull() ?: return@launch

            homePage.value = nextSections.copy(
                chips = homePage.value?.chips,
                sections = filterHomeSections(nextSections.sections, hideExplicit, hideVideo)
            )
            selectedChip.value = chip
            startPreloadContinuations(
                startToken = nextSections.continuation,
                chips = homePage.value?.chips,
                hideExplicit = hideExplicit,
                hideVideo = hideVideo,
                maxPages = 6,
            )
        }
    }

    fun refresh() {
        homeOrderSeed.value = System.currentTimeMillis()
        if (isRefreshing.value) return
        viewModelScope.launch(Dispatchers.IO) {
            isRefreshing.value = true
            load()
            isRefreshing.value = false
        }
    }

    fun refreshAccountData() {
        viewModelScope.launch(Dispatchers.IO) {
            if (isProcessingAccountData) return@launch
            
            isProcessingAccountData = true
            try {
                val cookie = context.dataStore.get(InnerTubeCookieKey, "")
                if (cookie.isNotEmpty()) {
                    YouTube.cookie = cookie
                    
                    YouTube.accountInfo().onSuccess { info ->
                        accountName.value = info.name
                        accountImageUrl.value = info.thumbnailUrl
                    }.onFailure {
                        timber.log.Timber.w(it, "Failed to fetch account info")
                    }

                    launch {
                        loadAllAccountPlaylists()
                    }
                } else {
                    accountName.value = "Guest"
                    accountImageUrl.value = null
                    accountPlaylists.value = null
                }
            } finally {
                isProcessingAccountData = false
            }
        }
    }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            if (homePage.value == null) {
                HomeFeedCache.loadSnapshot(context, currentAccountCacheKey())?.let { snapshot ->
                    if (homePage.value == null && snapshot.homePage != null) {
                        homePage.value = snapshot.homePage
                    }
                    if (explorePage.value == null && snapshot.explorePage != null) {
                        explorePage.value = snapshot.explorePage
                    }
                    if (chartsPage.value == null && snapshot.chartsPage != null) {
                        chartsPage.value = snapshot.chartsPage
                    }
                }
            }
            load()
        }

        viewModelScope.launch(Dispatchers.IO) {
            database.speedDialDao.getAll()
                .collect {
                    loadSpeedDialSongs()
                }
        }

        viewModelScope.launch(Dispatchers.IO) {
            kotlinx.coroutines.delay(3000)
            
            syncUtils.cleanupDuplicatePlaylists()
        }
        
        viewModelScope.launch(Dispatchers.IO) {
            context.dataStore.data
                .map { it[InnerTubeCookieKey] }
                .distinctUntilChanged()
                .collect { cookie ->
                    if (isProcessingAccountData) return@collect
                    
                    val previousCookie = lastProcessedCookie
                    lastProcessedCookie = cookie
                    if (previousCookie != null && previousCookie != cookie) {
                        HomeFeedCache.clear(context)
                    }
                    isProcessingAccountData = true
                    
                    try {
                        val isLoggedIn = cookie?.let { "SAPISID" in parseCookieString(it) } ?: false
                        val loginTransition = isLoggedIn && !wasLoggedIn
                        wasLoggedIn = isLoggedIn
                        
                        if (isLoggedIn && cookie != null && cookie.isNotEmpty()) {
                            try {
                                YouTube.cookie = cookie
                            } catch (e: Exception) {
                                timber.log.Timber.e(e, "Failed to set YouTube cookie")
                                return@collect
                            }

                            if (loginTransition) {
                                launch {
                                    try {
                                        if (context.dataStore.get(YtmSyncKey, true)) {
                                            syncUtils.performFullSync()
                                        }
                                    } catch (e: Exception) {
                                        Timber.e(e, "Error during login-triggered sync")
                                        reportException(e)
                                    }
                                }
                            }
                            
                            kotlinx.coroutines.delay(100)
                            
                            try {
                                YouTube.accountInfo().onSuccess { info ->
                                    accountName.value = info.name
                                    accountImageUrl.value = info.thumbnailUrl
                                }.onFailure { e ->
                                    timber.log.Timber.w(e, "Failed to fetch account info")
                                }
                            } catch (e: Exception) {
                                timber.log.Timber.e(e, "Exception fetching account info")
                            }

                            launch {
                                try {
                                    loadAllAccountPlaylists()
                                } catch (e: Exception) {
                                    timber.log.Timber.e(e, "Exception fetching account playlists")
                                }
                            }
                        } else {
                            accountName.value = "Guest"
                            accountImageUrl.value = null
                            accountPlaylists.value = null
                        }
                    } catch (e: Exception) {
                        timber.log.Timber.e(e, "Error processing cookie change")
                        accountName.value = "Guest"
                        accountImageUrl.value = null
                        accountPlaylists.value = null
                    } finally {
                        isProcessingAccountData = false
                    }
                }
        }
    }
}
