/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

/*
 * M3Play Data Layer
 *
 * Handles data, network & storage
 * Signature: M3PLAY::DATA::CORE::V1
 */

package com.j.m3play.innertube

import com.j.m3play.innertube.pages.HomeJsonParser

import com.j.m3play.innertube.pages.searchSections

import com.j.m3play.innertube.models.AccountInfo
import com.j.m3play.innertube.models.Album
import com.j.m3play.innertube.models.AlbumItem
import com.j.m3play.innertube.models.Artist
import com.j.m3play.innertube.models.ArtistItem
import com.j.m3play.innertube.models.BrowseEndpoint
import com.j.m3play.innertube.models.GridRenderer
import com.j.m3play.innertube.models.MediaInfo
import com.j.m3play.innertube.models.MusicResponsiveListItemRenderer
import com.j.m3play.innertube.models.MusicTwoRowItemRenderer
import com.j.m3play.innertube.models.MusicCarouselShelfRenderer
import com.j.m3play.innertube.models.MusicShelfRenderer
import com.j.m3play.innertube.models.PlaylistItem
import com.j.m3play.innertube.models.SearchSuggestions
import com.j.m3play.innertube.models.Run
import com.j.m3play.innertube.models.Runs
import com.j.m3play.innertube.models.SongItem
import com.j.m3play.innertube.models.WatchEndpoint
import com.j.m3play.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_ATV
import com.j.m3play.innertube.models.YTItem
import com.j.m3play.innertube.models.YouTubeClient
import com.j.m3play.innertube.models.YouTubeClient.Companion.WEB
import com.j.m3play.innertube.models.YouTubeClient.Companion.WEB_REMIX
import com.j.m3play.innertube.models.YouTubeLocale
import com.j.m3play.innertube.models.getContinuation
import com.j.m3play.innertube.models.getItems
import com.j.m3play.innertube.models.oddElements
import com.j.m3play.innertube.models.splitBySeparator
import com.j.m3play.innertube.models.response.AccountMenuResponse
import com.j.m3play.innertube.models.response.BrowseResponse
import com.j.m3play.innertube.models.response.CreatePlaylistResponse
import com.j.m3play.innertube.models.response.GetQueueResponse
import com.j.m3play.innertube.models.response.GetSearchSuggestionsResponse
import com.j.m3play.innertube.models.response.GetTranscriptResponse
import com.j.m3play.innertube.models.response.NextResponse
import com.j.m3play.innertube.models.response.PlayerResponse
import com.j.m3play.innertube.models.response.SearchResponse
import com.j.m3play.innertube.pages.AlbumPage
import com.j.m3play.innertube.pages.ArtistItemsContinuationPage
import com.j.m3play.innertube.pages.ArtistItemsPage
import com.j.m3play.innertube.pages.ArtistPage
import com.j.m3play.innertube.pages.ChartsPage
import com.j.m3play.innertube.pages.BrowseResult
import com.j.m3play.innertube.pages.ExplorePage
import com.j.m3play.innertube.pages.HistoryPage
import com.j.m3play.innertube.pages.HomePage
import com.j.m3play.innertube.pages.LibraryContinuationPage
import com.j.m3play.innertube.pages.LibraryPage
import com.j.m3play.innertube.pages.MoodAndGenres
import com.j.m3play.innertube.pages.NewReleaseAlbumPage
import com.j.m3play.innertube.pages.NextPage
import com.j.m3play.innertube.pages.NextResult
import com.j.m3play.innertube.pages.PlaylistContinuationPage
import com.j.m3play.innertube.pages.PlaylistPage
import com.j.m3play.innertube.pages.RelatedPage
import com.j.m3play.innertube.pages.SearchPage
import com.j.m3play.innertube.pages.SearchResult
import com.j.m3play.innertube.pages.SearchSuggestionPage
import com.j.m3play.innertube.pages.SearchSummary
import com.j.m3play.innertube.pages.SearchSummaryPage
import com.j.m3play.innertube.utils.PoTokenGenerator
import com.j.m3play.innertube.utils.parseTime
import io.ktor.client.call.body
import io.ktor.client.statement.bodyAsText

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.net.Proxy
import java.util.Locale
import kotlin.random.Random
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

object YouTube {
    private val innerTube = InnerTube()

    var locale: YouTubeLocale
        get() = innerTube.locale
        set(value) {
            innerTube.locale = value
        }
    var visitorData: String?
        get() = innerTube.visitorData
        set(value) {
            innerTube.visitorData = value
        }
    var dataSyncId: String?
        get() = innerTube.dataSyncId
        set(value) {
            innerTube.dataSyncId = value
        }
    var cookie: String?
        get() = innerTube.cookie
        set(value) {
            innerTube.cookie = value
        }
    var poToken: String?
        get() = innerTube.poToken
        set(value) {
            innerTube.poToken = value
        }
    var webClientPoTokenEnabled: Boolean = false
    var poTokenGvs: String? = null
    var poTokenPlayer: String? = null
    var proxy: Proxy?
        get() = innerTube.proxy
        set(value) {
            innerTube.proxy = value
        }
    var streamBypassProxy: Boolean = false
    val streamProxy: Proxy?
        get() = if (streamBypassProxy) null else proxy
    var useLoginForBrowse: Boolean
        get() = innerTube.useLoginForBrowse
        set(value) {
            innerTube.useLoginForBrowse = value
        }

    private fun needsServiceIntegrity(client: YouTubeClient): Boolean {
        val name = client.clientName.uppercase(Locale.US)
        return name == "WEB" ||
            name == "WEB_REMIX" ||
            name == "WEB_CREATOR" ||
            name == "MWEB" ||
            name == "WEB_EMBEDDED_PLAYER" ||
            name == "TVHTML5" ||
            name == "TVHTML5_SIMPLY_EMBEDDED_PLAYER" ||
            name == "TVHTML5_SIMPLY"
    }

    private fun resolvePlayerPoToken(client: YouTubeClient, videoId: String, explicitPoToken: String?): String? {
        val explicit = explicitPoToken?.takeIf { it.isNotBlank() }
        if (explicit != null) return explicit
        if (!webClientPoTokenEnabled) return null
        if (!needsServiceIntegrity(client)) return null

        val userExtracted = poTokenPlayer?.takeIf { it.isNotBlank() }
        if (userExtracted != null) return userExtracted

        val webFallback = poToken?.takeIf { it.isNotBlank() }
        if (webFallback != null) return webFallback

        return null
    }

    internal fun resolveGvsPoToken(): String? {
        if (!webClientPoTokenEnabled) return null
        return poTokenGvs?.takeIf { it.isNotBlank() }
            ?: poToken?.takeIf { it.isNotBlank() }
    }

    internal fun appendGvsPoToken(url: String, client: YouTubeClient? = null): String {
        val token = resolveGvsPoToken() ?: return url
        if (url.contains("pot=")) return url

        val separator = if (url.contains("?")) "&" else "?"
        return "$url${separator}pot=$token"
    }

    suspend fun searchSuggestions(query: String): Result<SearchSuggestions> = runCatching {
        val raw = innerTube.getSearchSuggestions(WEB_REMIX, query).bodyAsText()
        HomeJsonParser.parseSearchSuggestions(raw)
    }

    // --- METROLIST FIX: Group items manually if title is missing ---
    private fun groupItemsByType(items: List<YTItem>): List<SearchSummary> {
        val grouped = items.groupBy { item ->
            when (item) {
                is AlbumItem -> "Albums"
                is ArtistItem -> "Artists"
                is PlaylistItem -> "Playlists"
                is SongItem -> "Songs"
                else -> "Other"
            }
        }

        val sectionOrder = listOf("Songs", "Videos", "Albums", "Artists", "Playlists", "Other")

        return sectionOrder.mapNotNull { sectionName ->
            grouped[sectionName]?.takeIf { it.isNotEmpty() }?.let { groupItems ->
                SearchSummary(title = sectionName, items = groupItems)
            }
        }
    }

    // --- FAIL-SAFE PARSER: Gets data even if Innertube drops tags ---
    private fun safeParseYTItem(renderer: MusicResponsiveListItemRenderer): YTItem? {
        val videoId = renderer.playlistItemData?.videoId 
            ?: renderer.navigationEndpoint?.watchEndpoint?.videoId
            ?: renderer.overlay?.musicItemThumbnailOverlayRenderer?.content?.musicPlayButtonRenderer?.playNavigationEndpoint?.watchEndpoint?.videoId
            ?: renderer.flexColumns.firstOrNull()?.musicResponsiveListItemFlexColumnRenderer?.text?.runs?.firstOrNull()?.navigationEndpoint?.watchEndpoint?.videoId
        
        val browseId = renderer.navigationEndpoint?.browseEndpoint?.browseId
        
        val titleObj = renderer.flexColumns.firstOrNull()?.musicResponsiveListItemFlexColumnRenderer?.text
        val title = titleObj?.runs?.firstOrNull()?.text ?: "Unknown"
        val thumbnail = renderer.thumbnail?.musicThumbnailRenderer?.getThumbnailUrl() ?: ""
        
        val secondaryLine = renderer.flexColumns.getOrNull(1)?.musicResponsiveListItemFlexColumnRenderer?.text?.runs?.splitBySeparator() ?: emptyList()
        val isExplicit = renderer.badges?.any { it.musicInlineBadgeRenderer?.icon?.iconType == "MUSIC_EXPLICIT_BADGE" } == true

        if (videoId != null) {
            return SongItem(
                id = videoId,
                title = title,
                artists = secondaryLine.firstOrNull()?.oddElements()?.map {
                    Artist(name = it.text, id = it.navigationEndpoint?.browseEndpoint?.browseId)
                } ?: listOf(Artist(name = "Unknown", id = null)),
                album = secondaryLine.getOrNull(1)?.firstOrNull()?.let {
                    Album(name = it.text, id = it.navigationEndpoint?.browseEndpoint?.browseId ?: "")
                },
                duration = secondaryLine.lastOrNull()?.firstOrNull()?.text?.parseTime(),
                thumbnail = thumbnail,
                explicit = isExplicit
            )
        } else if (browseId != null) {
            if (browseId.startsWith("UC") || browseId.startsWith("HC")) {
                return ArtistItem(
                    id = browseId, 
                    title = title, 
                    thumbnail = thumbnail,
                    shuffleEndpoint = renderer.menu?.menuRenderer?.items?.find { it.menuNavigationItemRenderer?.icon?.iconType == "MUSIC_SHUFFLE" }?.menuNavigationItemRenderer?.navigationEndpoint?.watchPlaylistEndpoint,
                    radioEndpoint = renderer.menu?.menuRenderer?.items?.find { it.menuNavigationItemRenderer?.icon?.iconType == "MIX" }?.menuNavigationItemRenderer?.navigationEndpoint?.watchPlaylistEndpoint
                )
            } else if (browseId.startsWith("MPRE") || browseId.startsWith("release_detail")) {
                return AlbumItem(
                    browseId = browseId, 
                    playlistId = renderer.overlay?.musicItemThumbnailOverlayRenderer?.content?.musicPlayButtonRenderer?.playNavigationEndpoint?.watchPlaylistEndpoint?.playlistId ?: "", 
                    title = title, 
                    artists = secondaryLine.firstOrNull()?.oddElements()?.map {
                        Artist(name = it.text, id = it.navigationEndpoint?.browseEndpoint?.browseId)
                    } ?: listOf(Artist(name = "Unknown", id = null)), 
                    year = null, 
                    thumbnail = thumbnail,
                    explicit = isExplicit
                )
            } else if (browseId.startsWith("VL")) {
                return PlaylistItem(
                    id = browseId.removePrefix("VL"), 
                    title = title, 
                    author = Artist(name = secondaryLine.firstOrNull()?.firstOrNull()?.text ?: "Unknown", id = null), 
                    songCountText = null, 
                    thumbnail = thumbnail,
                    playEndpoint = renderer.overlay?.musicItemThumbnailOverlayRenderer?.content?.musicPlayButtonRenderer?.playNavigationEndpoint?.watchPlaylistEndpoint,
                    shuffleEndpoint = renderer.menu?.menuRenderer?.items?.find { it.menuNavigationItemRenderer?.icon?.iconType == "MUSIC_SHUFFLE" }?.menuNavigationItemRenderer?.navigationEndpoint?.watchPlaylistEndpoint,
                    radioEndpoint = null
                )
            }
        }
        return null
    }

    suspend fun searchSummary(query: String): Result<SearchSummaryPage> = runCatching {
        // guest catalog search avoids signed-in omission of original studio recordings
        val raw = runCatching {
            innerTube.search(WEB_REMIX, query = query, setLogin = false).bodyAsText()
        }.getOrElse {
            innerTube.search(WEB_REMIX, query = query, setLogin = useLoginForBrowse).bodyAsText()
        }
        HomeJsonParser.parseSearchSummary(raw)
    }

    suspend fun search(query: String, filter: SearchFilter): Result<SearchResult> = runCatching {
        val preferGuest = filter == SearchFilter.FILTER_SONG ||
            filter == SearchFilter.FILTER_COMMUNITY_PLAYLIST ||
            filter == SearchFilter.FILTER_FEATURED_PLAYLIST
        val primaryLogin = if (preferGuest) false else useLoginForBrowse
        val fallbackLogin = !primaryLogin

        val primary = runCatching {
            val raw = innerTube.search(WEB_REMIX, query = query, params = filter.value, setLogin = primaryLogin).bodyAsText()
            HomeJsonParser.parseSearchResult(raw)
        }.getOrNull()

        if (primary != null && primary.items.isNotEmpty()) {
            return@runCatching primary
        }

        val fallback = runCatching {
            val raw = innerTube.search(WEB_REMIX, query = query, params = filter.value, setLogin = fallbackLogin).bodyAsText()
            HomeJsonParser.parseSearchResult(raw)
        }.getOrNull()

        fallback ?: primary ?: SearchResult(emptyList(), null)
    }

    suspend fun searchContinuation(continuation: String): Result<SearchResult> = runCatching {
        val raw = runCatching {
            innerTube.search(WEB_REMIX, continuation = continuation, setLogin = false).bodyAsText()
        }.getOrElse {
            innerTube.search(WEB_REMIX, continuation = continuation, setLogin = useLoginForBrowse).bodyAsText()
        }
        HomeJsonParser.parseSearchResult(raw)
    }

    suspend fun album(browseId: String, withSongs: Boolean = true): Result<AlbumPage> = runCatching {
        val raw = innerTube.browse(WEB_REMIX, browseId).bodyAsText()
        val parsed = HomeJsonParser.parseAlbumPage(browseId, raw)
            ?: throw IllegalStateException("Failed to parse album $browseId")
        when {
            !withSongs -> parsed.copy(songs = emptyList())
            parsed.songs.isEmpty() && parsed.album.playlistId.isNotBlank() -> {
                val fetchedSongs = albumSongs(parsed.album.playlistId, parsed.album).getOrDefault(emptyList())
                parsed.copy(songs = fetchedSongs)
            }
            else -> parsed
        }
    }

    suspend fun albumSongs(playlistId: String, album: AlbumItem? = null): Result<List<SongItem>> = runCatching {
        val targetBrowseId = if (playlistId.startsWith("VL")) playlistId else "VL$playlistId"
        val raw = innerTube.browse(WEB_REMIX, targetBrowseId).bodyAsText()
        val firstPage = HomeJsonParser.parsePlaylistOrPodcast(playlistId, raw)
        val enrich: (SongItem) -> SongItem = { song ->
            if (album == null) {
                song
            } else {
                song.copy(
                    artists = song.artists.ifEmpty { album.artists.orEmpty() },
                    album = song.album ?: Album(name = album.title, id = album.browseId),
                    thumbnail = song.thumbnail.ifBlank { album.thumbnail },
                )
            }
        }
        val songs = firstPage?.songs.orEmpty().map(enrich).toMutableList()
        var continuation = firstPage?.songsContinuation
        val seenContinuations = mutableSetOf<String>()
        var requestCount = 0
        val maxRequests = 50
        var consecutiveEmptyResponses = 0
        while (continuation != null && requestCount < maxRequests) {
            if (!seenContinuations.add(continuation)) break
            requestCount++
            val contRaw = innerTube.browse(
                client = WEB_REMIX,
                continuation = continuation,
                browseId = "",
            ).bodyAsText()
            val (newSongs, nextCont) = HomeJsonParser.parsePlaylistContinuation(contRaw)
            if (newSongs.isEmpty()) {
                consecutiveEmptyResponses++
                if (consecutiveEmptyResponses >= 2) break
            } else {
                consecutiveEmptyResponses = 0
                songs += newSongs.map(enrich)
            }
            continuation = nextCont
        }
        songs.distinctBy { it.id }
    }

    suspend fun artist(browseId: String): Result<ArtistPage> = runCatching {
        val raw = innerTube.browse(WEB_REMIX, browseId).bodyAsText()
        HomeJsonParser.parseArtistPage(browseId, raw)
            ?: throw IllegalStateException("Failed to parse artist $browseId")
    }

    suspend fun artistItems(endpoint: BrowseEndpoint): Result<ArtistItemsPage> = runCatching {
        val response = innerTube.browse(WEB_REMIX, endpoint.browseId, endpoint.params).body<BrowseResponse>()
        val gridRenderer = response.contents?.singleColumnBrowseResultsRenderer?.tabs?.firstOrNull()
            ?.tabRenderer?.content?.sectionListRenderer?.contents?.firstOrNull()
            ?.gridRenderer
        if (gridRenderer != null) {
            ArtistItemsPage(
                title = gridRenderer.header?.gridHeaderRenderer?.title?.runs?.firstOrNull()?.text.orEmpty(),
                items = gridRenderer.items.mapNotNull {
                    it.musicTwoRowItemRenderer?.let { renderer ->
                        ArtistItemsPage.fromMusicTwoRowItemRenderer(renderer)
                    }
                },
                continuation = gridRenderer.continuations?.getContinuation()
            )
        } else {
            val musicPlaylistShelfRenderer = response.contents?.singleColumnBrowseResultsRenderer?.tabs?.firstOrNull()
                ?.tabRenderer?.content?.sectionListRenderer?.contents?.firstOrNull()
                ?.musicPlaylistShelfRenderer
            ArtistItemsPage(
                title = response.header?.musicHeaderRenderer?.title?.runs?.firstOrNull()?.text!!,
                items = musicPlaylistShelfRenderer?.contents?.getItems()?.mapNotNull {
                        ArtistItemsPage.fromMusicResponsiveListItemRenderer(it)
                    } ?: emptyList(),
                continuation = musicPlaylistShelfRenderer?.contents?.getContinuation()
            )
        }
    }

    suspend fun artistItemsContinuation(continuation: String): Result<ArtistItemsContinuationPage> = runCatching {
        val response = innerTube.browse(WEB_REMIX, continuation = continuation, setLogin = true).body<BrowseResponse>()

        when {
            response.continuationContents?.gridContinuation != null -> {
                val gridContinuation = response.continuationContents.gridContinuation
                val items = gridContinuation.items.mapNotNull {
                    it.musicTwoRowItemRenderer?.let { renderer ->
                        ArtistItemsPage.fromMusicTwoRowItemRenderer(renderer)
                    }
                }
                ArtistItemsContinuationPage(
                    items = items,
                    continuation = if (items.isEmpty()) null else gridContinuation.continuations?.getContinuation()
                )
            }

            response.continuationContents?.musicPlaylistShelfContinuation != null -> {
                val musicPlaylistShelfContinuation = response.continuationContents.musicPlaylistShelfContinuation
                val items = musicPlaylistShelfContinuation.contents.getItems().mapNotNull {
                    ArtistItemsPage.fromMusicResponsiveListItemRenderer(it)
                }
                ArtistItemsContinuationPage(
                    items = items,
                    continuation = if (items.isEmpty()) null else musicPlaylistShelfContinuation.continuations?.getContinuation()
                )
            }

            else -> {
                val continuationItems = response.onResponseReceivedActions?.firstOrNull()
                    ?.appendContinuationItemsAction?.continuationItems
                val items = continuationItems?.getItems()?.mapNotNull {
                    ArtistItemsPage.fromMusicResponsiveListItemRenderer(it)
                } ?: emptyList()
                ArtistItemsContinuationPage(
                    items = items,
                    continuation = if (items.isEmpty()) null else continuationItems?.getContinuation()
                )
            }
        }
    }

    suspend fun playlist(playlistId: String): Result<PlaylistPage> = runCatching {
        val targetBrowseId = if (playlistId.startsWith("VL") || playlistId.startsWith("MPSP")) {
            playlistId
        } else {
            "VL$playlistId"
        }
        val raw = innerTube.browse(
            client = WEB_REMIX,
            browseId = targetBrowseId,
            setLogin = true,
        ).bodyAsText()
        HomeJsonParser.parsePlaylistOrPodcast(playlistId, raw)
            ?: throw IllegalStateException("PLAYLIST_PRIVATE")
    }

    suspend fun playlistContinuation(continuation: String): Result<PlaylistContinuationPage> = runCatching {
        val raw = innerTube.browse(
            client = WEB_REMIX,
            continuation = continuation,
            browseId = "",
            setLogin = true,
        ).bodyAsText()
        val (songs, nextCont) = HomeJsonParser.parsePlaylistContinuation(raw)
        PlaylistContinuationPage(
            songs = songs,
            continuation = nextCont,
        )
    }

    suspend fun home(
        continuation: String? = null,
        params: String? = null,
        browseId: String = "FEmusic_home",
    ): Result<HomePage> = runCatching {
        if (continuation != null) {
            return@runCatching homeContinuation(continuation).getOrThrow()
        }
        val raw = innerTube.browse(
            WEB_REMIX,
            browseId = browseId,
            params = params,
            setLogin = true,
        ).bodyAsText()
        val parsed = HomeJsonParser.parseHomePage(raw)
        if (innerTube.visitorData.isNullOrBlank() && !parsed.visitorData.isNullOrBlank()) {
            innerTube.visitorData = parsed.visitorData
        }
        parsed.page
    }

    private suspend fun homeContinuation(continuation: String): Result<HomePage> = runCatching {
        val raw = innerTube.browse(
            WEB_REMIX,
            continuation = continuation,
            setLogin = true,
        ).bodyAsText()
        HomeJsonParser.parseHomeContinuation(raw)
    }

    suspend fun exploreSections(): Result<List<HomePage.Section>> = runCatching {
        val raw = innerTube.browse(
            WEB_REMIX,
            browseId = "FEmusic_explore",
            setLogin = true,
        ).bodyAsText()
        HomeJsonParser.parseHomePage(raw).page.sections
    }

    suspend fun explore(): Result<ExplorePage> = runCatching {
        val raw = innerTube.browse(WEB_REMIX, browseId = "FEmusic_explore").bodyAsText()
        HomeJsonParser.parseExplorePage(raw)
    }

    suspend fun newReleaseAlbums(): Result<List<AlbumItem>> = runCatching {
        val raw = innerTube.browse(WEB_REMIX, browseId = "FEmusic_new_releases_albums").bodyAsText()
        HomeJsonParser.parseNewReleaseAlbums(raw)
    }

    suspend fun moodAndGenres(): Result<List<MoodAndGenres>> = runCatching {
        val raw = innerTube.browse(WEB_REMIX, browseId = "FEmusic_moods_and_genres").bodyAsText()
        HomeJsonParser.parseMoodAndGenres(raw)
    }

    suspend fun browse(browseId: String, params: String?): Result<BrowseResult> = runCatching {
        val raw = innerTube.browse(WEB_REMIX, browseId = browseId, params = params).bodyAsText()
        HomeJsonParser.parseBrowseResult(raw)
    }

    suspend fun library(browseId: String, tabIndex: Int = 0) = runCatching {
        val raw = innerTube.browse(
            client = WEB_REMIX,
            browseId = browseId,
            setLogin = true,
        ).bodyAsText()
        HomeJsonParser.parseLibrary(raw, tabIndex)
    }

    suspend fun libraryPodcasts(): Result<List<PlaylistItem>> = runCatching {
        val primary = runCatching {
            val raw = innerTube.browse(
                client = WEB_REMIX,
                browseId = "FEmusic_library_non_music_audio_list",
                setLogin = true,
            ).bodyAsText()
            HomeJsonParser.parseLibrary(raw).items
        }.getOrDefault(emptyList())

        val fallback = if (primary.isEmpty()) {
            runCatching {
                val raw = innerTube.browse(
                    client = WEB_REMIX,
                    browseId = "FEmusic_library_podcasts",
                    setLogin = true,
                ).bodyAsText()
                HomeJsonParser.parseLibrary(raw).items
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        (primary + fallback)
            .filterIsInstance<PlaylistItem>()
            .filterNot { item ->
                val cid = item.id.removePrefix("VL")
                cid.equals("RDPN", ignoreCase = true) || cid.equals("SE", ignoreCase = true)
            }
            .map { if (it.isPodcast) it else it.copy(isPodcast = true) }
            .distinctBy { it.id }
    }

    suspend fun newEpisodes(): Result<List<SongItem>> = runCatching {
        val raw = innerTube.browse(
            client = WEB_REMIX,
            browseId = "VLRDPN",
            setLogin = true,
        ).bodyAsText()
        HomeJsonParser.parsePlaylistOrPodcast("VLRDPN", raw)
            ?.songs
            ?.map { if (it.isEpisode) it else it.copy(isEpisode = true) }
            .orEmpty()
    }

    suspend fun savedEpisodes(): Result<List<SongItem>> = runCatching {
        val raw = innerTube.browse(
            client = WEB_REMIX,
            browseId = "VLSE",
            setLogin = true,
        ).bodyAsText()
        HomeJsonParser.parsePlaylistOrPodcast("VLSE", raw)
            ?.songs
            ?.map { if (it.isEpisode) it else it.copy(isEpisode = true) }
            .orEmpty()
    }

    suspend fun libraryContinuation(continuation: String) = runCatching {
        val raw = innerTube.browse(
            client = WEB_REMIX,
            continuation = continuation,
            setLogin = true,
        ).bodyAsText()
        HomeJsonParser.parseLibraryContinuation(raw)
    }

    suspend fun libraryRecentActivity(): Result<LibraryPage> = runCatching {
        val continuation = LibraryFilter.FILTER_RECENT_ACTIVITY.value

        val response = innerTube.browse(
            client = WEB_REMIX,
            continuation = continuation,
            setLogin = true
        ).body<BrowseResponse>()

        val gridItems = response.continuationContents?.sectionListContinuation?.contents?.firstOrNull()
            ?.gridRenderer?.items
        
        if (gridItems == null) {
            return@runCatching LibraryPage(
                items = emptyList(),
                continuation = null
            )
        }
        
        val items = gridItems.mapNotNull {
            it.musicTwoRowItemRenderer?.let { renderer ->
                LibraryPage.fromMusicTwoRowItemRenderer(renderer)
            }
        }.toMutableList()

        items.forEachIndexed { index, item ->
            if (item is ArtistItem) {
                artist(item.id).getOrNull()?.artist?.let { fetchedArtist ->
                    items[index] = fetchedArtist.copy(thumbnail = item.thumbnail)
                }
            }
        }

        LibraryPage(
            items = items,
            continuation = null
        )
    }

    suspend fun getChartsPage(continuation: String? = null): Result<ChartsPage> = runCatching {
        val raw = innerTube.browse(
            client = WEB_REMIX,
            browseId = "FEmusic_charts",
            params = null,
            continuation = continuation,
        ).bodyAsText()
        val parsed = HomeJsonParser.parseChartsPage(raw)
        if (parsed.sections.isNotEmpty() || continuation != null) {
            parsed
        } else {
            val fallbackRaw = innerTube.browse(
                client = WEB_REMIX,
                browseId = "FEmusic_charts",
                params = "ggMGCgQIgAQ=",
            ).bodyAsText()
            HomeJsonParser.parseChartsPage(fallbackRaw)
        }
    }

    private fun determineChartType(title: String): ChartsPage.ChartType {
        return when {
            title.contains("Trending", ignoreCase = true) -> ChartsPage.ChartType.TRENDING
            title.contains("Top", ignoreCase = true) -> ChartsPage.ChartType.TOP
            else -> ChartsPage.ChartType.GENRE
        }
    }

    private fun convertToChartItem(renderer: MusicResponsiveListItemRenderer): YTItem? {
        return try {
            val chartVideoId = renderer.playlistItemData?.videoId 
                ?: renderer.navigationEndpoint?.watchEndpoint?.videoId
                ?: renderer.overlay?.musicItemThumbnailOverlayRenderer?.content?.musicPlayButtonRenderer?.playNavigationEndpoint?.watchEndpoint?.videoId

            when {
                renderer.flexColumns.size >= 3 && chartVideoId != null -> {
                    val firstColumn = renderer.flexColumns.getOrNull(0)
                        ?.musicResponsiveListItemFlexColumnRenderer
                        ?.text ?: return null
                
                    val secondColumn = renderer.flexColumns.getOrNull(1)
                        ?.musicResponsiveListItemFlexColumnRenderer
                        ?.text ?: return null

                    val titleRun = firstColumn.runs?.firstOrNull() ?: return null
                    val title = titleRun.text.takeIf { it.isNotBlank() } ?: return null

                    val artists = secondColumn.runs?.mapNotNull { run ->
                        run.text.takeIf { it.isNotBlank() }?.let { name ->
                            Artist(
                                name = name,
                                id = run.navigationEndpoint?.browseEndpoint?.browseId
                            )
                        }
                    } ?: emptyList()

                    val thirdColumn = renderer.flexColumns.getOrNull(2)
                        ?.musicResponsiveListItemFlexColumnRenderer
                        ?.text

                    SongItem(
                        id = chartVideoId,
                        title = title,
                        artists = artists,
                        thumbnail = renderer.thumbnail?.musicThumbnailRenderer?.getThumbnailUrl() ?: return null,
                        explicit = renderer.badges?.any { 
                            it.musicInlineBadgeRenderer?.icon?.iconType == "MUSIC_EXPLICIT_BADGE" 
                        } == true,
                        chartPosition = thirdColumn?.runs?.firstOrNull()?.text?.toIntOrNull(),
                        chartChange = thirdColumn?.runs?.getOrNull(1)?.text
                    )
                }
                else -> null
            }
        } catch (e: Exception) {
            println("Error converting chart item: ${e.message}\n${Json.encodeToString(renderer)}")
            null
        }
    }

    private fun convertMusicTwoRowItem(renderer: MusicTwoRowItemRenderer): YTItem? {
        return try {
            when {
                renderer.isSong -> {
                    val subtitle = renderer.subtitle?.runs ?: return null
                    SongItem(
                        id = renderer.navigationEndpoint.watchEndpoint?.videoId ?: return null,
                        title = renderer.title.runs?.firstOrNull()?.text ?: return null,
                        artists = subtitle.mapNotNull {
                            it.navigationEndpoint?.browseEndpoint?.browseId?.let { id ->
                                Artist(name = it.text, id = id)
                            }
                        },
                        thumbnail = renderer.thumbnailRenderer.musicThumbnailRenderer?.getThumbnailUrl() ?: return null,
                        explicit = renderer.subtitleBadges?.any {
                            it.musicInlineBadgeRenderer?.icon?.iconType == "MUSIC_EXPLICIT_BADGE"
                        } == true
                    )
                }
                renderer.isAlbum -> {
                    AlbumItem(
                        browseId = renderer.navigationEndpoint.browseEndpoint?.browseId ?: return null,
                        playlistId = renderer.thumbnailOverlay?.musicItemThumbnailOverlayRenderer?.content
                            ?.musicPlayButtonRenderer?.playNavigationEndpoint
                            ?.watchPlaylistEndpoint?.playlistId ?: return null,
                        title = renderer.title.runs?.firstOrNull()?.text ?: return null,
                        artists = renderer.subtitle?.runs?.oddElements()?.drop(1)?.mapNotNull {
                            it.navigationEndpoint?.browseEndpoint?.browseId?.let { id ->
                                Artist(name = it.text, id = id)
                            }
                        },
                        year = renderer.subtitle?.runs?.lastOrNull()?.text?.toIntOrNull(),
                        thumbnail = renderer.thumbnailRenderer.musicThumbnailRenderer?.getThumbnailUrl() ?: return null,
                        explicit = renderer.subtitleBadges?.any {
                            it.musicInlineBadgeRenderer?.icon?.iconType == "MUSIC_EXPLICIT_BADGE"
                        } == true
                    )
                }
                else -> null
            }
        } catch (e: Exception) {
            println("Error converting two row item: ${e.message}\n${Json.encodeToString(renderer)}")
            null
        }
    }

    suspend fun musicHistory() = runCatching {
        val raw = innerTube.browse(
            client = WEB_REMIX,
            browseId = "FEmusic_history",
            setLogin = true,
        ).bodyAsText()
        HomeJsonParser.parseMusicHistory(raw)
    }

    suspend fun likeVideo(videoId: String, like: Boolean) = runCatching {
        if (like)
            innerTube.likeVideo(WEB_REMIX, videoId)
        else
            innerTube.unlikeVideo(WEB_REMIX, videoId)
    }

    suspend fun likePlaylist(playlistId: String, like: Boolean) = runCatching {
        if (like)
            innerTube.likePlaylist(WEB_REMIX, playlistId)
        else
            innerTube.unlikePlaylist(WEB_REMIX, playlistId)
    }

    suspend fun subscribeChannel(channelId: String, subscribe: Boolean) = runCatching {
        if (subscribe)
            innerTube.subscribeChannel(WEB_REMIX, channelId)
        else
            innerTube.unsubscribeChannel(WEB_REMIX, channelId)
    }

    suspend fun getChannelId(browseId: String): String {
        artist(browseId).onSuccess {
            return it.artist.channelId ?: ""
        }
        return ""
    }

    suspend fun addToPlaylist(playlistId: String, videoId: String) = runCatching {
        innerTube.addToPlaylist(WEB_REMIX, playlistId, videoId)
    }

    suspend fun addToPlaylist(playlistId: String, videoIds: List<String>) = runCatching {
        if (videoIds.isEmpty()) return@runCatching
        videoIds.chunked(50).forEach { chunk ->
            innerTube.addToPlaylist(WEB_REMIX, playlistId, chunk)
        }
    }

    suspend fun addPlaylistToPlaylist(playlistId: String, addPlaylistId: String) = runCatching {
        innerTube.addPlaylistToPlaylist(WEB_REMIX, playlistId, addPlaylistId)
    }

    suspend fun removeFromPlaylist(playlistId: String, videoId: String, setVideoId: String) = runCatching {
        innerTube.removeFromPlaylist(WEB_REMIX, playlistId, videoId, setVideoId)
    }

    suspend fun moveSongPlaylist(playlistId: String, setVideoId: String, successorSetVideoId: String?) = runCatching {
        innerTube.moveSongPlaylist(WEB_REMIX, playlistId, setVideoId, successorSetVideoId)
    }

    suspend fun createPlaylist(title: String) = runCatching {
        innerTube.createPlaylist(WEB_REMIX, title).body<CreatePlaylistResponse>().playlistId
    }

    suspend fun renamePlaylist(playlistId: String, name: String) = runCatching {
        innerTube.renamePlaylist(WEB_REMIX, playlistId, name)
    }

    suspend fun deletePlaylist(playlistId: String) = runCatching {
        innerTube.deletePlaylist(WEB_REMIX, playlistId)
    }

    suspend fun player(videoId: String, playlistId: String? = null, client: YouTubeClient, signatureTimestamp: Int? = null, poToken: String? = null): Result<PlayerResponse> = runCatching {
        val resolvedPoToken = resolvePlayerPoToken(client, videoId, poToken)
        innerTube.player(client, videoId, playlistId, signatureTimestamp, resolvedPoToken).body<PlayerResponse>()
    }

    suspend fun registerPlayback(playlistId: String? = null, playbackTracking: String) = runCatching {
        val cpn = (1..16).map {
            "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_"[Random.Default.nextInt(0, 64)]
        }.joinToString("")

        val playbackUrl = playbackTracking.replace(
            "https://s.youtube.com",
            "https://music.youtube.com",
        )

        innerTube.registerPlayback(
            url = playbackUrl,
            playlistId = playlistId,
            cpn = cpn,
            poToken = resolveGvsPoToken()
        )
    }

    suspend fun next(endpoint: WatchEndpoint, continuation: String? = null): Result<NextResult> = runCatching {
        val response = innerTube.next(
            WEB_REMIX,
            endpoint.videoId,
            endpoint.playlistId,
            endpoint.playlistSetVideoId,
            endpoint.index,
            endpoint.params,
            continuation).body<NextResponse>()
        val playlistPanelRenderer = response.continuationContents?.playlistPanelContinuation
            ?: response.contents.singleColumnMusicWatchNextResultsRenderer?.tabbedRenderer
                ?.watchNextTabbedResultsRenderer?.tabs?.get(0)?.tabRenderer?.content?.musicQueueRenderer
                ?.content?.playlistPanelRenderer!!
        val title = response.contents.singleColumnMusicWatchNextResultsRenderer?.tabbedRenderer
            ?.watchNextTabbedResultsRenderer?.tabs?.get(0)?.tabRenderer?.content?.musicQueueRenderer
            ?.header?.musicQueueHeaderRenderer?.subtitle?.runs?.firstOrNull()?.text
        val items = playlistPanelRenderer.contents.mapNotNull { content ->
            content.playlistPanelVideoRenderer
                ?.let(NextPage::fromPlaylistPanelVideoRenderer)
                ?.let { it to content.playlistPanelVideoRenderer.selected }
        }
        val songs = items.map { it.first }
        val currentIndex = items.indexOfFirst { it.second }.takeIf { it != -1 }

        playlistPanelRenderer.contents.lastOrNull()?.automixPreviewVideoRenderer?.content?.automixPlaylistVideoRenderer?.navigationEndpoint?.watchPlaylistEndpoint?.let { watchPlaylistEndpoint ->
            return@runCatching next(watchPlaylistEndpoint).getOrThrow().let { result ->
                result.copy(
                    title = title,
                    items = songs + result.items,
                    lyricsEndpoint = response.contents.singleColumnMusicWatchNextResultsRenderer?.tabbedRenderer?.watchNextTabbedResultsRenderer?.tabs?.getOrNull(1)?.tabRenderer?.endpoint?.browseEndpoint,
                    relatedEndpoint = response.contents.singleColumnMusicWatchNextResultsRenderer?.tabbedRenderer?.watchNextTabbedResultsRenderer?.tabs?.getOrNull(2)?.tabRenderer?.endpoint?.browseEndpoint,
                    currentIndex = currentIndex,
                    endpoint = watchPlaylistEndpoint
                )
            }
        }
        NextResult(
            title = title,
            items = songs,
            currentIndex = currentIndex,
            lyricsEndpoint = response.contents.singleColumnMusicWatchNextResultsRenderer?.tabbedRenderer?.watchNextTabbedResultsRenderer?.tabs?.getOrNull(1)?.tabRenderer?.endpoint?.browseEndpoint,
            relatedEndpoint = response.contents.singleColumnMusicWatchNextResultsRenderer?.tabbedRenderer?.watchNextTabbedResultsRenderer?.tabs?.getOrNull(2)?.tabRenderer?.endpoint?.browseEndpoint,
            continuation = playlistPanelRenderer.continuations?.getContinuation(),
            endpoint = endpoint
        )
    }

    suspend fun lyrics(endpoint: BrowseEndpoint): Result<String?> = runCatching {
        val response = innerTube.browse(WEB_REMIX, endpoint.browseId, endpoint.params).body<BrowseResponse>()
        response.contents?.sectionListRenderer?.contents?.firstOrNull()?.musicDescriptionShelfRenderer?.description?.runs?.firstOrNull()?.text
    }

    suspend fun related(endpoint: BrowseEndpoint): Result<RelatedPage> = runCatching {
        val raw = innerTube.browse(WEB_REMIX, endpoint.browseId).bodyAsText()
        HomeJsonParser.parseRelatedPage(raw)
    }

    suspend fun queue(videoIds: List<String>? = null, playlistId: String? = null): Result<List<SongItem>> = runCatching {
        if (videoIds != null) {
            assert(videoIds.size <= MAX_GET_QUEUE_SIZE)
        }
        innerTube.getQueue(WEB_REMIX, videoIds, playlistId).body<GetQueueResponse>().queueDatas
            .mapNotNull {
                it.content.playlistPanelVideoRenderer?.let { renderer ->
                    NextPage.fromPlaylistPanelVideoRenderer(renderer)
                }
            }
    }

    private val CAPTION_FMT_REGEX = Regex("""([?&])fmt=[^&]*""")
    private val CAPTION_WHITESPACE_REGEX = Regex("""\s+""")
    private val CAPTION_NOISE_REGEX = Regex(
        """^[\[(]\s*(?:music|applause|laughter|instrumental|cheering|singing)\s*[\])]$""",
        RegexOption.IGNORE_CASE,
    )
    private val CAPTION_XML_TEXT_REGEX = Regex(
        """<text\b[^>]*\bstart="([0-9.]+)"[^>]*>(.*?)</text>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )
    private val CAPTION_XML_P_REGEX = Regex(
        """<p\b[^>]*\bt="([0-9]+)"[^>]*>(.*?)</p>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )
    private val CAPTION_XML_TAG_REGEX = Regex("""<[^>]+>""")
    private val CAPTION_NUM_ENTITY_REGEX = Regex("""&#(\d+);""")
    private val CAPTION_HEX_ENTITY_REGEX = Regex("""&#x([0-9a-fA-F]+);""")

    suspend fun transcript(videoId: String): Result<String> = runCatching {
        fetchCaptionTracksTranscript(videoId)
            ?: fetchLegacyTranscript(videoId)
            ?: error("No YouTube captions available for $videoId")
    }

    private suspend fun fetchCaptionTracksTranscript(videoId: String): String? {
        val preferredLang = Locale.getDefault().language.lowercase(Locale.US)
        for (client in listOf(WEB, WEB_REMIX)) {
            val player = runCatching {
                innerTube.player(client, videoId, null, null).body<PlayerResponse>()
            }.getOrNull() ?: continue

            val tracks = player.captions?.playerCaptionsTracklistRenderer?.captionTracks
                .orEmpty()
                .filter { it.baseUrl.isNotBlank() }
            if (tracks.isEmpty()) continue

            val rankedTracks = tracks.sortedWith(
                compareBy<PlayerResponse.Captions.PlayerCaptionsTracklistRenderer.CaptionTrack>(
                    { if (it.kind.equals("asr", ignoreCase = true)) 1 else 0 },
                    { track ->
                        val lang = track.languageCode?.lowercase(Locale.US).orEmpty()
                        when {
                            preferredLang.isNotEmpty() && (lang == preferredLang || lang.startsWith("$preferredLang-")) -> 0
                            lang == "en" || lang.startsWith("en-") -> 1
                            else -> 2
                        }
                    },
                )
            )

            for (track in rankedTracks.take(3)) {
                val json3Url = if (CAPTION_FMT_REGEX.containsMatchIn(track.baseUrl)) {
                    CAPTION_FMT_REGEX.replace(track.baseUrl, "$1fmt=json3")
                } else {
                    val sep = if ('?' in track.baseUrl) "&" else "?"
                    "${track.baseUrl}${sep}fmt=json3"
                }

                val json3Body = runCatching {
                    innerTube.getCaptionTrack(json3Url).bodyAsText()
                }.getOrNull()
                parseJson3Captions(json3Body)?.let { return it }

                val xmlBody = runCatching {
                    innerTube.getCaptionTrack(track.baseUrl).bodyAsText()
                }.getOrNull()
                parseXmlCaptions(xmlBody)?.let { return it }
            }
        }
        return null
    }

    private suspend fun fetchLegacyTranscript(videoId: String): String? {
        val response = runCatching {
            innerTube.getTranscript(WEB, videoId).body<GetTranscriptResponse>()
        }.getOrNull() ?: return null

        val cueGroups = response.actions?.firstOrNull()
            ?.updateEngagementPanelAction?.content?.transcriptRenderer
            ?.body?.transcriptBodyRenderer?.cueGroups
            ?: return null

        val lines = cueGroups.mapNotNull { group ->
            val cue = group.transcriptCueGroupRenderer.cues.firstOrNull()?.transcriptCueRenderer ?: return@mapNotNull null
            val text = cleanCaptionLine(cue.cue.simpleText) ?: return@mapNotNull null
            formatLrcLine(cue.startOffsetMs, text)
        }
        return lines.takeIf { it.size >= 2 }?.joinToString("\n")
    }

    private fun parseJson3Captions(raw: String?): String? {
        if (raw.isNullOrBlank() || !raw.trimStart().startsWith("{")) return null
        val root = runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return null
        val events = root["events"]?.jsonArray ?: return null
        val lines = mutableListOf<String>()
        var lastLine: String? = null
        for (eventEl in events) {
            val event = runCatching { eventEl.jsonObject }.getOrNull() ?: continue
            val startMs = event["tStartMs"]?.jsonPrimitive?.longOrNull ?: continue
            val segs = event["segs"]?.jsonArray ?: continue
            val rawText = segs.mapNotNull { segEl ->
                runCatching { segEl.jsonObject["utf8"]?.jsonPrimitive?.contentOrNull }.getOrNull()
            }.joinToString("")
            val text = cleanCaptionLine(rawText) ?: continue
            if (text == lastLine) continue
            lastLine = text
            lines += formatLrcLine(startMs, text)
        }
        return lines.takeIf { it.size >= 2 }?.joinToString("\n")
    }

    private fun parseXmlCaptions(raw: String?): String? {
        if (raw.isNullOrBlank() || !raw.trimStart().startsWith("<")) return null
        val lines = mutableListOf<String>()
        var lastLine: String? = null
        val textMatches = CAPTION_XML_TEXT_REGEX.findAll(raw).toList()
        if (textMatches.isNotEmpty()) {
            for (match in textMatches) {
                val startSec = match.groupValues[1].toDoubleOrNull() ?: continue
                val text = cleanCaptionLine(decodeHtmlEntities(match.groupValues[2])) ?: continue
                if (text == lastLine) continue
                lastLine = text
                lines += formatLrcLine((startSec * 1000.0).toLong(), text)
            }
        } else {
            for (match in CAPTION_XML_P_REGEX.findAll(raw)) {
                val startMs = match.groupValues[1].toLongOrNull() ?: continue
                val inner = CAPTION_XML_TAG_REGEX.replace(match.groupValues[2], "")
                val text = cleanCaptionLine(decodeHtmlEntities(inner)) ?: continue
                if (text == lastLine) continue
                lastLine = text
                lines += formatLrcLine(startMs, text)
            }
        }
        return lines.takeIf { it.size >= 2 }?.joinToString("\n")
    }

    private fun cleanCaptionLine(raw: String): String? {
        val collapsed = raw
            .replace('\r', ' ')
            .replace('\n', ' ')
            .replace(CAPTION_WHITESPACE_REGEX, " ")
            .trim()
            .trim('♪', '♫', ' ')
        if (collapsed.isEmpty()) return null
        if (CAPTION_NOISE_REGEX.matches(collapsed)) return null
        return collapsed
    }

    private fun decodeHtmlEntities(input: String): String {
        var out = input
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
        out = CAPTION_NUM_ENTITY_REGEX.replace(out) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null && code in 32..0x10FFFF) {
                runCatching { String(Character.toChars(code)) }.getOrDefault(m.value)
            } else m.value
        }
        out = CAPTION_HEX_ENTITY_REGEX.replace(out) { m ->
            val code = m.groupValues[1].toIntOrNull(16)
            if (code != null && code in 32..0x10FFFF) {
                runCatching { String(Character.toChars(code)) }.getOrDefault(m.value)
            } else m.value
        }
        return out
    }

    private fun formatLrcLine(timeMs: Long, text: String): String {
        val safeMs = timeMs.coerceAtLeast(0L)
        return String.format(
            Locale.US,
            "[%02d:%02d.%03d]%s",
            safeMs / 60000,
            (safeMs / 1000) % 60,
            safeMs % 1000,
            text,
        )
    }

    suspend fun visitorData(): Result<String> = runCatching {
        Json.parseToJsonElement(innerTube.getSwJsData().bodyAsText().substring(5))
            .jsonArray[0]
            .jsonArray[2]
            .jsonArray.first {
                (it as? JsonPrimitive)?.contentOrNull?.let { candidate ->
                    VISITOR_DATA_REGEX.containsMatchIn(candidate)
                } ?: false
            }
            .jsonPrimitive.content
    }

    suspend fun accountInfo(): Result<AccountInfo> = runCatching {
        val response = innerTube.accountMenu(WEB_REMIX).body<AccountMenuResponse>()
        val accountInfo = response.actions.firstOrNull()
            ?.openPopupAction?.popup?.multiPageMenuRenderer
            ?.header?.activeAccountHeaderRenderer
            ?.toAccountInfo()
        accountInfo ?: throw IllegalStateException("Failed to get account info - user may not be logged in")
    }

    suspend fun getMediaInfo(videoId: String): Result<MediaInfo> = runCatching {
        return innerTube.getMediaInfo(videoId)
    }

    @JvmInline
    value class SearchFilter(val value: String) {
        companion object {
            val FILTER_SONG = SearchFilter("EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D")
            val FILTER_VIDEO = SearchFilter("EgWKAQIQAWoKEAkQChAFEAMQBA%3D%3D")
            val FILTER_ALBUM = SearchFilter("EgWKAQIYAWoKEAkQChAFEAMQBA%3D%3D")
            val FILTER_ARTIST = SearchFilter("EgWKAQIgAWoKEAkQChAFEAMQBA%3D%3D")
            val FILTER_FEATURED_PLAYLIST = SearchFilter("EgeKAQQoADgBagwQDhAKEAMQBRAJEAQ%3D")
            val FILTER_COMMUNITY_PLAYLIST = SearchFilter("EgeKAQQoAEABagoQAxAEEAoQCRAF")
            val FILTER_PODCAST = SearchFilter("EgWKAQJQAWoKEAkQChAFEAMQBA%3D%3D")
            val FILTER_EPISODE = SearchFilter("EgWKAQJIAWoKEAkQChAFEAMQBA%3D%3D")
        }
    }

    @JvmInline
    value class LibraryFilter(val value: String) {
        companion object {
            val FILTER_RECENT_ACTIVITY = LibraryFilter("4qmFsgIrEhdGRW11c2ljX2xpYnJhcnlfbGFuZGluZxoQZ2dNR0tnUUlCaEFCb0FZQg%3D%3D")
            val FILTER_RECENTLY_PLAYED = LibraryFilter("4qmFsgIrEhdGRW11c2ljX2xpYnJhcnlfbGFuZGluZxoQZ2dNR0tnUUlCUkFCb0FZQg%3D%3D")
            val FILTER_PLAYLISTS_ALPHABETICAL = LibraryFilter("4qmFsgIrEhdGRW11c2ljX2xpa2VkX3BsYXlsaXN0cxoQZ2dNR0tnUUlBUkFBb0FZQg%3D%3D")
            val FILTER_PLAYLISTS_RECENTLY_SAVED = LibraryFilter("4qmFsgIrEhdGRW11c2ljX2xpa2VkX3BsYXlsaXN0cxoQZ2dNR0tnUUlBQkFCb0FZQg%3D%3D")
        }
    }

    const val MAX_GET_QUEUE_SIZE = 1000
    private val VISITOR_DATA_REGEX = Regex("^Cg[t|s]")
}
