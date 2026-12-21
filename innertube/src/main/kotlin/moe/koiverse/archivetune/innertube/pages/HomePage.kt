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

package com.j.m3play.innertube.pages

import com.j.m3play.innertube.models.MusicMultiRowListItemRenderer
import com.j.m3play.innertube.models.MusicShelfRenderer
import com.j.m3play.innertube.models.WatchEndpoint

import com.j.m3play.innertube.models.Album
import com.j.m3play.innertube.models.AlbumItem
import com.j.m3play.innertube.models.Artist
import com.j.m3play.innertube.models.ArtistItem
import com.j.m3play.innertube.models.BrowseEndpoint
import com.j.m3play.innertube.models.MusicCarouselShelfRenderer
import com.j.m3play.innertube.models.MusicResponsiveListItemRenderer 
import com.j.m3play.innertube.models.MusicTwoRowItemRenderer
import com.j.m3play.innertube.models.PlaylistItem
import com.j.m3play.innertube.models.SectionListRenderer
import com.j.m3play.innertube.models.SongItem
import com.j.m3play.innertube.models.YTItem
import com.j.m3play.innertube.models.oddElements
import com.j.m3play.innertube.models.filterExplicit

data class HomePage(
    val chips: List<Chip>?,
    val sections: List<Section>,
    val continuation: String? = null,
) {
    data class Chip(
        val title: String,
        val endpoint: BrowseEndpoint?,
        val deselectEndPoint: BrowseEndpoint?,
    ) {
        companion object {
            fun fromChipCloudChipRenderer(renderer: SectionListRenderer.Header.ChipCloudRenderer.Chip): Chip? {
                return Chip(
                    title = renderer.chipCloudChipRenderer.text?.runs?.firstOrNull()?.text ?: return null,
                    endpoint = renderer.chipCloudChipRenderer.navigationEndpoint.browseEndpoint,
                    deselectEndPoint = renderer.chipCloudChipRenderer.onDeselectedCommand?.browseEndpoint,
                )
            }
        }
    }

    data class Section(
        val title: String,
        val label: String?,
        val thumbnail: String?,
        val endpoint: BrowseEndpoint?,
        val items: List<YTItem>,
    ) {
        companion object {
            fun fromMusicCarouselShelfRenderer(renderer: MusicCarouselShelfRenderer): Section? {
                return Section(
                    title = renderer.header?.musicCarouselShelfBasicHeaderRenderer?.title?.runs?.firstOrNull()?.text ?: return null,
                    label = renderer.header.musicCarouselShelfBasicHeaderRenderer.strapline?.runs?.firstOrNull()?.text,
                    thumbnail = renderer.header.musicCarouselShelfBasicHeaderRenderer.thumbnail?.musicThumbnailRenderer?.getThumbnailUrl(),
                    endpoint = renderer.header.musicCarouselShelfBasicHeaderRenderer.moreContentButton?.buttonRenderer?.navigationEndpoint?.browseEndpoint,
                    
                    // FIX 1: Ab dono format (Grid aur List) ko read karke combine karega
                    items = renderer.contents.mapNotNull { content ->
                        content.musicTwoRowItemRenderer?.let { fromMusicTwoRowItemRenderer(it) }
                            ?: content.musicResponsiveListItemRenderer?.let { fromMusicResponsiveListItemRenderer(it) }
                            ?: content.musicMultiRowListItemRenderer?.let { fromMusicMultiRowListItemRenderer(it) }
                    }.ifEmpty {
                        return null
                    }
                )
            }

            fun fromMusicShelfRenderer(renderer: MusicShelfRenderer): Section? {
                val title = renderer.title?.runs?.firstOrNull()?.text ?: return null
                val items = renderer.contents.orEmpty().mapNotNull { content ->
                    content.musicResponsiveListItemRenderer?.let { fromMusicResponsiveListItemRenderer(it) }
                        ?: content.musicMultiRowListItemRenderer?.let { fromMusicMultiRowListItemRenderer(it) }
                }.ifEmpty {
                    return null
                }
                return Section(
                    title = title,
                    label = null,
                    thumbnail = null,
                    endpoint = renderer.moreContentButton?.buttonRenderer?.navigationEndpoint?.browseEndpoint
                        ?: renderer.bottomEndpoint?.browseEndpoint,
                    items = items,
                )
            }

            private fun fromMusicMultiRowListItemRenderer(renderer: MusicMultiRowListItemRenderer): SongItem? {
                val watchEndpoint = renderer.onTap?.watchEndpoint
                    ?: renderer.navigationEndpoint?.watchEndpoint
                    ?: renderer.playNavigationEndpoint?.watchEndpoint
                    ?: renderer.overlay?.musicItemThumbnailOverlayRenderer?.content?.musicPlayButtonRenderer?.playNavigationEndpoint?.watchEndpoint
                val videoId = watchEndpoint?.videoId ?: return null
                val title = renderer.title?.runs?.firstOrNull()?.text
                    ?: renderer.secondTitle?.runs?.firstOrNull()?.text
                    ?: return null
                val thumbnail = renderer.thumbnail?.musicThumbnailRenderer?.getThumbnailUrl() ?: return null
                val metaRuns = renderer.secondSubtitle?.runs
                    ?: renderer.secondarySubtitle?.runs
                    ?: renderer.subtitle?.runs
                    ?: renderer.secondTitle?.runs
                    ?: emptyList()
                val linkedArtists = metaRuns.filter { run ->
                    val browseId = run.navigationEndpoint?.browseEndpoint?.browseId
                    browseId != null && (browseId.startsWith("UC") || browseId.startsWith("MPSP"))
                }.map { run ->
                    Artist(
                        name = run.text,
                        id = run.navigationEndpoint?.browseEndpoint?.browseId,
                    )
                }
                val fallbackArtist = if (linkedArtists.isEmpty()) {
                    metaRuns.firstOrNull { run ->
                        val t = run.text.trim()
                        t.isNotEmpty() && t != "•" && t != "·" && t != "-" && t != ","
                    }?.let { listOf(Artist(name = it.text.trim(), id = null)) }.orEmpty()
                } else {
                    linkedArtists
                }
                return SongItem(
                    id = videoId,
                    title = title,
                    artists = fallbackArtist,
                    album = null,
                    duration = null,
                    thumbnail = thumbnail,
                    explicit = renderer.subtitleBadges?.any {
                        it.musicInlineBadgeRenderer?.icon?.iconType == "MUSIC_EXPLICIT_BADGE"
                    } == true,
                    endpoint = watchEndpoint,
                )
            }

            // FIX 2: Naya parser jo Quick Picks aur Speed Dial (Lists) ko handle karega
            private fun fromMusicResponsiveListItemRenderer(renderer: MusicResponsiveListItemRenderer): SongItem? {
                val videoId = renderer.playlistItemData?.videoId
                    ?: renderer.navigationEndpoint?.watchEndpoint?.videoId
                    ?: renderer.overlay?.musicItemThumbnailOverlayRenderer?.content?.musicPlayButtonRenderer?.playNavigationEndpoint?.watchEndpoint?.videoId
                    ?: return null

                return SongItem(
                    id = videoId,
                    title = renderer.flexColumns.firstOrNull()?.musicResponsiveListItemFlexColumnRenderer?.text?.runs?.firstOrNull()?.text ?: return null,
                    artists = renderer.flexColumns.getOrNull(1)?.musicResponsiveListItemFlexColumnRenderer?.text?.runs?.oddElements()?.map {
                        Artist(
                            name = it.text,
                            id = it.navigationEndpoint?.browseEndpoint?.browseId
                        )
                    }.orEmpty(),
                    album = renderer.flexColumns.getOrNull(2)?.musicResponsiveListItemFlexColumnRenderer?.text?.runs?.firstOrNull()?.let {
                        Album(
                            name = it.text,
                            id = it.navigationEndpoint?.browseEndpoint?.browseId ?: return@let null
                        )
                    },
                    duration = null,
                    thumbnail = renderer.thumbnail?.musicThumbnailRenderer?.getThumbnailUrl() ?: return null,
                    explicit = renderer.badges?.any { it.musicInlineBadgeRenderer?.icon?.iconType == "MUSIC_EXPLICIT_BADGE" } == true,
                    endpoint = renderer.overlay?.musicItemThumbnailOverlayRenderer?.content?.musicPlayButtonRenderer?.playNavigationEndpoint?.watchEndpoint
                )
            }

            private fun fromMusicTwoRowItemRenderer(renderer: MusicTwoRowItemRenderer): YTItem? {
                val thumbnail = renderer.thumbnailRenderer.musicThumbnailRenderer?.getThumbnailUrl() ?: return null
                val title = renderer.title.runs?.firstOrNull()?.text ?: return null
                val subtitleRuns = renderer.subtitle?.runs.orEmpty()
                val explicit = renderer.subtitleBadges?.any {
                    it.musicInlineBadgeRenderer?.icon?.iconType == "MUSIC_EXPLICIT_BADGE"
                } == true
                val menuItems = renderer.menu?.menuRenderer?.items.orEmpty()
                val shuffleEndpoint = menuItems.find {
                    it.menuNavigationItemRenderer?.icon?.iconType == "MUSIC_SHUFFLE"
                }?.menuNavigationItemRenderer?.navigationEndpoint?.watchPlaylistEndpoint
                val radioEndpoint = menuItems.find {
                    it.menuNavigationItemRenderer?.icon?.iconType == "MIX"
                }?.menuNavigationItemRenderer?.navigationEndpoint?.watchPlaylistEndpoint
                val overlayWatchEndpoint = renderer.thumbnailOverlay
                    ?.musicItemThumbnailOverlayRenderer?.content
                    ?.musicPlayButtonRenderer?.playNavigationEndpoint
                    ?.watchEndpoint
                val overlayPlaylistEndpoint = renderer.thumbnailOverlay
                    ?.musicItemThumbnailOverlayRenderer?.content
                    ?.musicPlayButtonRenderer?.playNavigationEndpoint
                    ?.watchPlaylistEndpoint

                fun buildSongItem(): SongItem? {
                    val watchEp = renderer.navigationEndpoint.watchEndpoint ?: overlayWatchEndpoint
                    val videoId = watchEp?.videoId ?: return null
                    val (artistRuns, albumRuns) = subtitleRuns.partition { run ->
                        val id = run.navigationEndpoint?.browseEndpoint?.browseId
                        id != null && (id.startsWith("UC") || id.startsWith("MPSP"))
                    }
                    val linkedArtists = artistRuns.map {
                        Artist(
                            name = it.text,
                            id = it.navigationEndpoint?.browseEndpoint?.browseId,
                        )
                    }
                    val artists = linkedArtists.ifEmpty {
                        subtitleRuns.firstOrNull { run ->
                            val t = run.text.trim()
                            t.isNotEmpty() && t != "•" && t != "·" && t != "-" && t != "," &&
                                !t.equals("Song", ignoreCase = true) &&
                                !t.equals("Video", ignoreCase = true) &&
                                !t.equals("Episode", ignoreCase = true)
                        }?.let { listOf(Artist(name = it.text.trim(), id = null)) }.orEmpty()
                    }
                    return SongItem(
                        id = videoId,
                        title = title,
                        artists = artists,
                        album = albumRuns.firstOrNull { run ->
                            run.navigationEndpoint?.browseEndpoint?.browseId?.startsWith("MPREb_") == true
                        }?.let { run ->
                            val endpoint = run.navigationEndpoint?.browseEndpoint ?: return@let null
                            Album(name = run.text, id = endpoint.browseId)
                        },
                        duration = null,
                        thumbnail = thumbnail,
                        explicit = explicit,
                        endpoint = watchEp,
                    )
                }

                fun buildPlaylistItem(rawId: String, watchPlaylistEp: WatchEndpoint?): PlaylistItem {
                    val cleanId = rawId.removePrefix("VL")
                    val subtitleText = subtitleRuns.joinToString("") { it.text }.trim()
                    val author = subtitleText.takeIf { it.isNotBlank() }?.let { Artist(name = it, id = null) }
                    val resolvedPlay = watchPlaylistEp
                        ?: overlayPlaylistEndpoint
                        ?: menuItems.firstNotNullOfOrNull {
                            it.menuNavigationItemRenderer?.navigationEndpoint?.watchPlaylistEndpoint
                        }
                        ?: WatchEndpoint(playlistId = cleanId)
                    return PlaylistItem(
                        id = cleanId,
                        title = title,
                        author = author,
                        songCountText = null,
                        thumbnail = thumbnail,
                        playEndpoint = resolvedPlay,
                        shuffleEndpoint = shuffleEndpoint,
                        radioEndpoint = radioEndpoint,
                    )
                }

                return when {
                    renderer.isWatchPlaylist -> {
                        val wp = renderer.navigationEndpoint.watchPlaylistEndpoint ?: return null
                        val pid = wp.playlistId ?: return null
                        buildPlaylistItem(pid, wp)
                    }

                    renderer.isSong || renderer.isEpisode -> buildSongItem()

                    renderer.isAlbum -> {
                        val browseId = renderer.navigationEndpoint.browseEndpoint?.browseId ?: return null
                        val playlistId = overlayPlaylistEndpoint?.playlistId
                            ?: menuItems.firstNotNullOfOrNull {
                                it.menuNavigationItemRenderer?.navigationEndpoint?.watchPlaylistEndpoint?.playlistId
                            }
                            ?: ""
                        val artists = subtitleRuns.oddElements().drop(1).map {
                            Artist(
                                name = it.text,
                                id = it.navigationEndpoint?.browseEndpoint?.browseId,
                            )
                        }.ifEmpty {
                            subtitleRuns.filter {
                                it.navigationEndpoint?.browseEndpoint?.browseId?.startsWith("UC") == true
                            }.map {
                                Artist(
                                    name = it.text,
                                    id = it.navigationEndpoint?.browseEndpoint?.browseId,
                                )
                            }
                        }
                        AlbumItem(
                            browseId = browseId,
                            playlistId = playlistId,
                            title = title,
                            artists = artists,
                            year = null,
                            thumbnail = thumbnail,
                            explicit = explicit,
                        )
                    }

                    renderer.isPlaylist || renderer.isPodcastShow -> {
                        val rawId = renderer.navigationEndpoint.browseEndpoint?.browseId
                            ?: overlayPlaylistEndpoint?.playlistId
                            ?: return null
                        buildPlaylistItem(rawId, overlayPlaylistEndpoint)
                    }

                    renderer.isArtist -> {
                        val id = renderer.navigationEndpoint.browseEndpoint?.browseId ?: return null
                        ArtistItem(
                            id = id,
                            title = renderer.title.runs?.lastOrNull()?.text ?: title,
                            thumbnail = thumbnail,
                            shuffleEndpoint = shuffleEndpoint,
                            radioEndpoint = radioEndpoint,
                        )
                    }

                    else -> {
                        val browseId = renderer.navigationEndpoint.browseEndpoint?.browseId
                        when {
                            renderer.navigationEndpoint.watchEndpoint?.videoId != null || overlayWatchEndpoint?.videoId != null -> buildSongItem()
                            renderer.navigationEndpoint.watchPlaylistEndpoint?.playlistId != null -> {
                                val wp = renderer.navigationEndpoint.watchPlaylistEndpoint
                                buildPlaylistItem(wp.playlistId!!, wp)
                            }
                            browseId == null -> null
                            browseId.startsWith("MPREb_") -> AlbumItem(
                                browseId = browseId,
                                playlistId = overlayPlaylistEndpoint?.playlistId ?: "",
                                title = title,
                                artists = emptyList(),
                                year = null,
                                thumbnail = thumbnail,
                                explicit = explicit,
                            )
                            browseId.startsWith("UC") -> ArtistItem(
                                id = browseId,
                                title = title,
                                thumbnail = thumbnail,
                                shuffleEndpoint = shuffleEndpoint,
                                radioEndpoint = radioEndpoint,
                            )
                            else -> buildPlaylistItem(browseId, overlayPlaylistEndpoint)
                        }
                    }
                }
            }
        }
    }

    fun filterExplicit(enabled: Boolean = true) =
        if (enabled) {
            copy(sections = sections.map {
                it.copy(items = it.items.filterExplicit())
            })
        } else this

}
