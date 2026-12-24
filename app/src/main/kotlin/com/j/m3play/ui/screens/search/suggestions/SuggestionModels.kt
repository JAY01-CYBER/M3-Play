/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

/*
 * ╭────────────────────────────────────────────╮
 * │             M3Play UI System               │
 * │--------------------------------------------│
 * │  Crafted for expressive music experience   │
 * │                                            │
 * │  Signature: M3PLAY::UI::EXPRESSIVE::V2     │
 * ╰────────────────────────────────────────────╯
 */

package com.j.m3play.ui.screens.search.suggestions

import com.j.m3play.innertube.models.AlbumItem
import com.j.m3play.innertube.models.ArtistItem
import com.j.m3play.innertube.models.SongItem

data class SuggestionTrack(
    val rank: Int,
    val title: String,
    val artist: String,
    val thumbnailUrl: String?,
    val videoId: String,
    val chartChange: String? = null,
    val explicit: Boolean = false,
    val songItem: SongItem? = null,
)

data class SuggestionArtist(
    val rank: Int,
    val name: String,
    val thumbnailUrl: String?,
    val artistId: String? = null,
    val artistItem: ArtistItem? = null,
)

data class SuggestionAlbum(
    val rank: Int,
    val title: String,
    val artist: String,
    val thumbnailUrl: String?,
    val browseId: String,
    val year: Int? = null,
    val explicit: Boolean = false,
    val albumItem: AlbumItem? = null,
)
