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

import kotlinx.serialization.json.longOrNull

import com.j.m3play.innertube.models.SearchSuggestions

import com.j.m3play.innertube.utils.parseTime

import kotlinx.serialization.json.intOrNull

import com.j.m3play.innertube.models.Album
import com.j.m3play.innertube.models.AlbumItem
import com.j.m3play.innertube.models.Artist
import com.j.m3play.innertube.models.ArtistItem
import com.j.m3play.innertube.models.BrowseEndpoint
import com.j.m3play.innertube.models.PlaylistItem
import com.j.m3play.innertube.models.SongItem
import com.j.m3play.innertube.models.WatchEndpoint
import com.j.m3play.innertube.models.YTItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull

/**
 * Resilient JsonObject parser for YouTube Music Home / Explore feeds and continuations.
 * Prevents single unknown/missing fields in new YouTube renderers (episodes, podcasts,
 * card shelves, immersive carousels) from aborting the entire feed or continuation chain.
 */
object HomeJsonParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    data class ParsedHomeResult(
        val page: HomePage,
        val visitorData: String?,
    )

    fun parseHomePage(rawJson: String): ParsedHomeResult {
        val root = json.parseToJsonElement(rawJson).asObj()
            ?: return ParsedHomeResult(HomePage(null, emptyList(), null), null)
        val visitorData = root["responseContext"].asObj()?.get("visitorData").asStr()?.takeIf { it.isNotBlank() }
        val sectionList = findSectionList(root)
        val chips = parseChips(sectionList)
        val sections = mutableListOf<HomePage.Section>()
        sectionList?.get("contents").asArr()?.forEach { elem ->
            elem.asObj()?.let { processShelf(it, sections) }
        }
        val continuation = extractContinuation(sectionList, root)
        return ParsedHomeResult(
            page = HomePage(
                chips = chips.takeIf { it.isNotEmpty() },
                sections = sections,
                continuation = continuation,
            ),
            visitorData = visitorData,
        )
    }

    fun parseHomeContinuation(rawJson: String): HomePage {
        val root = json.parseToJsonElement(rawJson).asObj()
            ?: return HomePage(null, emptyList(), null)
        val cont = root["continuationContents"].asObj()?.get("sectionListContinuation").asObj()
        val sections = mutableListOf<HomePage.Section>()
        cont?.get("contents").asArr()?.forEach { elem ->
            elem.asObj()?.let { processShelf(it, sections) }
        }
        root["onResponseReceivedActions"].asArr()?.forEach { actionElem ->
            val items = actionElem.asObj()
                ?.get("appendContinuationItemsAction").asObj()
                ?.get("continuationItems").asArr()
            items?.forEach { itemElem ->
                itemElem.asObj()?.let { processShelf(it, sections) }
            }
        }
        val nextContinuation = extractContinuation(cont, root)
        return HomePage(
            chips = null,
            sections = sections,
            continuation = nextContinuation,
        )
    }

    private fun findSectionList(root: JsonObject): JsonObject? {
        val contents = root["contents"].asObj()
        val tabs = contents?.get("singleColumnBrowseResultsRenderer").asObj()?.get("tabs").asArr()
            ?: contents?.get("twoColumnBrowseResultsRenderer").asObj()?.get("tabs").asArr()
        if (tabs != null) {
            val tabRenderers = tabs.mapNotNull { it.asObj()?.get("tabRenderer").asObj() }
            val selectedTab = tabRenderers.firstOrNull { it["selected"]?.let { p -> (p as? JsonPrimitive)?.booleanOrNull } == true }
                ?: tabRenderers.firstOrNull()
            selectedTab?.get("content").asObj()?.get("sectionListRenderer").asObj()?.let { return it }
        }
        contents?.get("twoColumnBrowseResultsRenderer").asObj()
            ?.get("secondaryContents").asObj()
            ?.get("sectionListRenderer").asObj()
            ?.let { return it }
        contents?.get("sectionListRenderer").asObj()?.let { return it }
        return root["continuationContents"].asObj()?.get("sectionListContinuation").asObj()
    }

    private fun extractContinuation(sectionList: JsonObject?, root: JsonObject): String? {
        sectionList?.get("continuations").asArr()?.forEach { cElem ->
            val cObj = cElem.asObj() ?: return@forEach
            val token = cObj["nextContinuationData"].asObj()?.get("continuation").asStr()
                ?: cObj["nextRadioContinuationData"].asObj()?.get("continuation").asStr()
            if (!token.isNullOrBlank()) return token
        }
        sectionList?.get("contents").asArr()?.forEach { elem ->
            val token = elem.asObj()
                ?.get("continuationItemRenderer").asObj()
                ?.get("continuationEndpoint").asObj()
                ?.get("continuationCommand").asObj()
                ?.get("token").asStr()
            if (!token.isNullOrBlank()) return token
        }
        root["onResponseReceivedActions"].asArr()?.forEach { actionElem ->
            actionElem.asObj()
                ?.get("appendContinuationItemsAction").asObj()
                ?.get("continuationItems").asArr()
                ?.forEach { itemElem ->
                    val token = itemElem.asObj()
                        ?.get("continuationItemRenderer").asObj()
                        ?.get("continuationEndpoint").asObj()
                        ?.get("continuationCommand").asObj()
                        ?.get("token").asStr()
                    if (!token.isNullOrBlank()) return token
                }
        }
        return null
    }

    private fun parseChips(sectionList: JsonObject?): List<HomePage.Chip> {
        val chipsArr = sectionList
            ?.get("header").asObj()
            ?.get("chipCloudRenderer").asObj()
            ?.get("chips").asArr()
            ?: return emptyList()
        return chipsArr.mapNotNull { elem ->
            val r = elem.asObj()?.get("chipCloudChipRenderer").asObj() ?: return@mapNotNull null
            val title = r["text"].asObj().firstRunText() ?: return@mapNotNull null
            val ep = r["navigationEndpoint"].asObj()?.get("browseEndpoint").asObj()?.toBrowseEndpoint()
            val deselectEp = r["onDeselectedCommand"].asObj()?.get("browseEndpoint").asObj()?.toBrowseEndpoint()
            HomePage.Chip(title = title, endpoint = ep, deselectEndPoint = deselectEp)
        }
    }

    private fun processShelf(shelfObj: JsonObject, sections: MutableList<HomePage.Section>) {
        val itemSection = shelfObj["itemSectionRenderer"].asObj()
        if (itemSection != null) {
            itemSection["contents"].asArr()?.forEach { child ->
                child.asObj()?.let { processShelf(it, sections) }
            }
            return
        }

        val card = shelfObj["musicCardShelfRenderer"].asObj()
        if (card != null) {
            val cardEndpoint = card["onTap"].asObj() ?: card["navigationEndpoint"].asObj()
            val parentObj = buildJsonObject {
                card.forEach { (k, v) -> put(k, v) }
                if (cardEndpoint != null && !card.containsKey("navigationEndpoint")) {
                    put("navigationEndpoint", cardEndpoint)
                }
            }
            val parentItem = parseItem(parentObj)
            val nestedItems = card["contents"].asArr().orEmpty().mapNotNull { it.asObj()?.let(::parseItem) }
            val items = (listOfNotNull(parentItem) + nestedItems).distinctBy { it.id }
            if (items.isNotEmpty()) {
                val header = card["header"].asObj()?.get("musicCardShelfHeaderBasicRenderer").asObj()
                val title = header?.get("title").asObj().runText() ?: parentItem?.title ?: return
                val label = header?.get("strapline").asObj().runText()
                val thumb = header?.extractThumbnail()
                val browseEp = cardEndpoint?.get("browseEndpoint").asObj()?.toBrowseEndpoint()
                sections.add(
                    HomePage.Section(
                        title = title,
                        label = label,
                        thumbnail = thumb,
                        endpoint = browseEp,
                        items = items,
                    )
                )
            }
            return
        }

        val shelf = shelfObj["musicCarouselShelfRenderer"].asObj()
            ?: shelfObj["musicImmersiveCarouselShelfRenderer"].asObj()
            ?: shelfObj["musicShelfRenderer"].asObj()
            ?: shelfObj["musicPlaylistShelfRenderer"].asObj()
            ?: shelfObj["gridRenderer"].asObj()
            ?: return

        val headerObj = shelf["header"].asObj()?.let { h ->
            h["musicCarouselShelfBasicHeaderRenderer"].asObj()
                ?: h["musicImmersiveHeaderRenderer"].asObj()
                ?: h["gridHeaderRenderer"].asObj()
                ?: h["musicHeaderRenderer"].asObj()
        }

        val title = headerObj?.get("title").asObj().runText()
            ?: shelf["title"].asObj().runText()
            ?: return

        val label = headerObj?.get("strapline").asObj().runText()
        val thumbnail = headerObj?.extractThumbnail()
        val endpoint = headerObj?.get("moreContentButton").asObj()
            ?.get("buttonRenderer").asObj()
            ?.get("navigationEndpoint").asObj()
            ?.get("browseEndpoint").asObj()
            ?.toBrowseEndpoint()
            ?: shelf["moreContentButton"].asObj()
                ?.get("buttonRenderer").asObj()
                ?.get("navigationEndpoint").asObj()
                ?.get("browseEndpoint").asObj()
                ?.toBrowseEndpoint()
            ?: shelf["bottomEndpoint"].asObj()?.get("browseEndpoint").asObj()?.toBrowseEndpoint()
            ?: headerObj?.get("title").asObj()?.get("runs").asArr()?.firstOrNull().asObj()
                ?.get("navigationEndpoint").asObj()?.get("browseEndpoint").asObj()?.toBrowseEndpoint()

        val rawItems = shelf["contents"].asArr() ?: shelf["items"].asArr() ?: return
        val items = rawItems.mapNotNull { elem ->
            elem.asObj()?.let(::parseItem)
        }
        if (items.isNotEmpty()) {
            sections.add(
                HomePage.Section(
                    title = title,
                    label = label,
                    thumbnail = thumbnail,
                    endpoint = endpoint,
                    items = items,
                )
            )
        }
    }

    private fun parseItem(wrapper: JsonObject): YTItem? {
        wrapper["musicTwoRowItemRenderer"].asObj()?.let { return parseTwoRow(it) }
        wrapper["musicResponsiveListItemRenderer"].asObj()?.let { return parseResponsive(it) }
        wrapper["musicMultiRowListItemRenderer"].asObj()?.let { return parseMultiRow(it) }
        if (wrapper.containsKey("playbackProgress") || wrapper.containsKey("secondTitle") || wrapper.containsKey("secondSubtitle")) {
            parseMultiRow(wrapper)?.let { return it }
        }
        if (wrapper.containsKey("flexColumns") || wrapper.containsKey("playlistItemData")) {
            parseResponsive(wrapper)?.let { return it }
        }
        if (wrapper.containsKey("title") && (wrapper.containsKey("thumbnailRenderer") || wrapper.containsKey("thumbnail"))) {
            parseTwoRow(wrapper)?.let { return it }
        }
        return null
    }

    private fun extractWatchEndpointObj(renderer: JsonObject): JsonObject? {
        fun unwrap(candidate: JsonElement?): JsonObject? {
            val obj = candidate.asObj() ?: return null
            obj["watchEndpoint"].asObj()?.takeIf { it["videoId"].asStr() != null }?.let { return it }
            obj["innertubeCommand"].asObj()?.get("watchEndpoint").asObj()?.takeIf { it["videoId"].asStr() != null }?.let { return it }
            val url = obj["commandMetadata"].asObj()?.get("webCommandMetadata").asObj()?.get("url").asStr()
            if (!url.isNullOrBlank() && url.contains("watch?v=")) {
                val vid = url.substringAfter("watch?v=").substringBefore('&')
                if (vid.isNotBlank()) return buildJsonObject { put("videoId", JsonPrimitive(vid)) }
            }
            return null
        }
        listOf(
            renderer["onTap"],
            renderer["navigationEndpoint"],
            renderer["playNavigationEndpoint"],
            renderer.overlayPlayEndpoint(),
            renderer["thumbnailOverlay"]?.asObj()?.get("musicItemThumbnailOverlayRenderer")?.asObj()?.get("content")?.asObj()?.get("musicPlayButtonRenderer")?.asObj()?.get("playNavigationEndpoint"),
        ).forEach { c -> unwrap(c)?.let { return it } }
        return null
    }

    private fun extractPodcastShowAlbum(renderer: JsonObject, runsList: List<JsonArray>): Album? {
        runsList.forEach { runs ->
            runs.forEach { elem ->
                val ro = elem.asObj() ?: return@forEach
                val be = ro["navigationEndpoint"].asObj()?.get("browseEndpoint").asObj() ?: return@forEach
                val bid = be["browseId"].asStr() ?: return@forEach
                val pt = be.pageType()
                if (bid.startsWith("MPSP") || pt == "MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE") {
                    val name = ro["text"].asStr()?.trim().orEmpty().ifBlank { "Podcast" }
                    return Album(name = name, id = bid)
                }
            }
        }
        renderer.menuItems().forEach { m ->
            val nav = m.asObj()?.get("menuNavigationItemRenderer").asObj()
                ?.get("navigationEndpoint").asObj()
                ?.get("browseEndpoint").asObj()
            val bid = nav?.get("browseId").asStr()
            val pt = nav.pageType()
            if (bid != null && (bid.startsWith("MPSP") || pt == "MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE")) {
                return Album(name = "Podcast", id = bid)
            }
        }
        return null
    }

    private fun parseMultiRow(item: JsonObject): SongItem? {
        val title = item["title"].asObj().runText()
            ?: item["secondTitle"].asObj().runText()
            ?: return null
        val watchObj = extractWatchEndpointObj(item)
        val playlistItemData = item["playlistItemData"].asObj()
        val videoId = watchObj?.get("videoId").asStr()
            ?: playlistItemData?.get("videoId").asStr()
            ?: item["videoId"].asStr()
            ?: return null
        val thumbnail = item.extractThumbnail().orEmpty()

        val progressObj = item["playbackProgress"].asObj()
            ?.get("musicPlaybackProgressRenderer").asObj()
        val durationText = progressObj?.get("durationText").asObj().runText()
            ?.trim { it.isWhitespace() || it == '•' || it == '·' }
            ?.takeIf { it.isNotBlank() }
        val progressPercent = (progressObj?.get("playbackProgressPercentage") as? JsonPrimitive)?.intOrNull
        val subtitleText = item["subtitle"].asObj().runText()?.trim()?.takeIf { it.isNotBlank() }

        val secondSubtitleRuns = item["secondSubtitle"].asObj()?.get("runs").asArr() ?: JsonArray(emptyList())
        val secondarySubtitleRuns = item["secondarySubtitle"].asObj()?.get("runs").asArr() ?: JsonArray(emptyList())
        val subtitleRuns = item["subtitle"].asObj()?.get("runs").asArr() ?: JsonArray(emptyList())
        val secondTitleRuns = item["secondTitle"].asObj()?.get("runs").asArr() ?: JsonArray(emptyList())

        val metaRuns = secondSubtitleRuns.takeIf { it.isNotEmpty() }
            ?: secondarySubtitleRuns.takeIf { it.isNotEmpty() }
            ?: subtitleRuns.takeIf { it.isNotEmpty() }
            ?: secondTitleRuns

        val artists = extractArtistsFromRuns(metaRuns)
        val podcastAlbum = extractPodcastShowAlbum(
            item,
            listOf(secondTitleRuns, subtitleRuns, secondSubtitleRuns, secondarySubtitleRuns),
        )
        val explicit = hasExplicitBadge(item["subtitleBadges"].asArr() ?: item["badges"].asArr())
        val watchEp = watchObj?.toWatchEndpoint() ?: WatchEndpoint(videoId = videoId)
        val setVideoId = watchObj?.get("playlistSetVideoId").asStr()
            ?: playlistItemData?.get("playlistSetVideoId").asStr()
        val rawStr = item.toString()
        val isExplicitMusicVideo =
            rawStr.contains("MUSIC_VIDEO_TYPE_ATV") ||
                rawStr.contains("MUSIC_VIDEO_TYPE_OMV") ||
                rawStr.contains("MUSIC_VIDEO_TYPE_UGC") ||
                rawStr.contains("MUSIC_VIDEO_TYPE_OFFICIAL_SOURCE_MUSIC")
        val isEpisode =
            rawStr.contains("MUSIC_VIDEO_TYPE_PODCAST_EPISODE") ||
                rawStr.contains("MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE") ||
                rawStr.contains("MUSIC_PAGE_TYPE_NON_MUSIC_AUDIO_TRACK_PAGE") ||
                (!isExplicitMusicVideo && (podcastAlbum != null || progressObj != null))

        return SongItem(
            id = videoId,
            title = title,
            artists = artists,
            album = podcastAlbum,
            duration = null,
            thumbnail = thumbnail,
            explicit = explicit,
            endpoint = watchEp,
            setVideoId = setVideoId,
            isEpisode = isEpisode,
            episodeSubtitle = subtitleText,
            durationText = durationText,
            playbackProgressPercent = progressPercent,
        )
    }

    private fun extractDurationFromRuns(runs: JsonArray): Int? {
        for (i in runs.size - 1 downTo 0) {
            val t = runs[i].asObj()?.get("text").asStr()?.trim().orEmpty()
            val sec = t.parseTime()
            if (sec != null && sec > 0) return sec
        }
        return null
    }

    private fun extractYearFromRuns(runs: JsonArray): Int? {
        for (i in runs.size - 1 downTo 0) {
            val t = runs[i].asObj()?.get("text").asStr()?.trim().orEmpty()
            if (t.matches(Regex("""^(19|20)\d{2}$"""))) return t.toIntOrNull()
        }
        return null
    }

    private fun extractCountTextFromRuns(runs: JsonArray): String? {
        for (i in runs.size - 1 downTo 0) {
            val t = runs[i].asObj()?.get("text").asStr()?.trim().orEmpty()
            val low = t.lowercase()
            if (low.contains("song") || low.contains("track") || low.contains("episode") || low.contains("view") || low.contains("play")) {
                return t
            }
        }
        return null
    }

    private fun parseResponsive(item: JsonObject): YTItem? {
        val flexColumns = item["flexColumns"].asArr().orEmpty()
        val col0Runs = flexColumns.getOrNull(0).asObj()
            ?.get("musicResponsiveListItemFlexColumnRenderer").asObj()
            ?.get("text").asObj()
            ?.get("runs").asArr()
            ?: JsonArray(emptyList())
        val col1Runs = flexColumns.getOrNull(1).asObj()
            ?.get("musicResponsiveListItemFlexColumnRenderer").asObj()
            ?.get("text").asObj()
            ?.get("runs").asArr()
            ?: JsonArray(emptyList())
        val col2Runs = flexColumns.getOrNull(2).asObj()
            ?.get("musicResponsiveListItemFlexColumnRenderer").asObj()
            ?.get("text").asObj()
            ?.get("runs").asArr()
            ?: JsonArray(emptyList())
        val fixedRuns = item["fixedColumns"].asArr()?.firstOrNull().asObj()
            ?.get("musicResponsiveListItemFixedColumnRenderer").asObj()
            ?.get("text").asObj()
            ?.get("runs").asArr()
            ?: JsonArray(emptyList())

        val title = col0Runs.firstOrNull().asObj()?.get("text").asStr()
            ?: item["title"].asObj().runText()
            ?: return null
        val rawThumbnail = item.extractThumbnail()
        val explicit = hasExplicitBadge(item["badges"].asArr() ?: item["subtitleBadges"].asArr())

        val watchObj = extractWatchEndpointObj(item)
            ?: col0Runs.firstOrNull().asObj()?.get("navigationEndpoint").asObj()?.get("watchEndpoint").asObj()
        val videoId = item["playlistItemData"].asObj()?.get("videoId").asStr()
            ?: watchObj?.get("videoId").asStr()

        if (!videoId.isNullOrBlank()) {
            val artists = extractArtistsFromRuns(col1Runs)
            val album = (col2Runs + col1Runs).firstNotNullOfOrNull { runElem ->
                val runObj = runElem.asObj() ?: return@firstNotNullOfOrNull null
                val bid = runObj["navigationEndpoint"].asObj()?.get("browseEndpoint").asObj()?.get("browseId").asStr()
                if (bid != null && bid.startsWith("MPREb_")) {
                    Album(name = runObj["text"].asStr().orEmpty(), id = bid)
                } else null
            }
            val podcastAlbum = album ?: extractPodcastShowAlbum(item, listOf(col1Runs, col2Runs, col0Runs))
            val duration = extractDurationFromRuns(fixedRuns)
                ?: extractDurationFromRuns(col2Runs)
                ?: extractDurationFromRuns(col1Runs)
            val watchEp = watchObj?.toWatchEndpoint() ?: WatchEndpoint(videoId = videoId)
            val setVid = item["playlistItemData"].asObj()?.get("playlistSetVideoId").asStr()
                ?: watchObj?.get("playlistSetVideoId").asStr()
            val watchVideoType = watchObj
                ?.get("watchEndpointMusicSupportedConfigs").asObj()
                ?.get("watchEndpointMusicConfig").asObj()
                ?.get("musicVideoType").asStr()
            val isExplicitMusicVideo =
                watchVideoType == "MUSIC_VIDEO_TYPE_ATV" ||
                    watchVideoType == "MUSIC_VIDEO_TYPE_OMV" ||
                    watchVideoType == "MUSIC_VIDEO_TYPE_UGC" ||
                    watchVideoType == "MUSIC_VIDEO_TYPE_OFFICIAL_SOURCE_MUSIC"
            val titlePageType = col0Runs.firstOrNull().asObj()
                ?.get("navigationEndpoint").asObj()
                ?.get("browseEndpoint").asObj()
                .pageType()
            val col1Text = col1Runs.mapNotNull { it.asObj()?.get("text").asStr()?.trim() }.joinToString(" ")
            val looksLikeRelativeTime = Regex("\\b\\d+\\s*(?:s|m|h|d|w|mo|y|sec|min|hr|day|week|month)s?\\s+ago\\b", RegexOption.IGNORE_CASE)
                .containsMatchIn(col1Text)
            val epFlag = !isExplicitMusicVideo && (
                podcastAlbum?.id?.startsWith("MPSP") == true ||
                    watchVideoType == "MUSIC_VIDEO_TYPE_PODCAST_EPISODE" ||
                    titlePageType == "MUSIC_PAGE_TYPE_NON_MUSIC_AUDIO_TRACK_PAGE" ||
                    (looksLikeRelativeTime && album == null && watchVideoType == null)
                )
            return SongItem(
                id = videoId,
                title = title,
                artists = artists,
                album = podcastAlbum,
                duration = duration,
                thumbnail = rawThumbnail.orEmpty(),
                explicit = explicit,
                endpoint = watchEp,
                setVideoId = setVid,
                isEpisode = epFlag,
            )
        }

        val thumbnail = rawThumbnail ?: return null

        val browseObj = item["navigationEndpoint"].asObj()?.get("browseEndpoint").asObj()
            ?: col0Runs.firstOrNull().asObj()?.get("navigationEndpoint").asObj()?.get("browseEndpoint").asObj()
        val browseId = browseObj?.get("browseId").asStr() ?: return null
        val pageType = browseObj.pageType()
        val menuItems = item.menuItems()
        val shuffleEp = findMenuWatchPlaylist(menuItems, "MUSIC_SHUFFLE")
        val radioEp = findMenuWatchPlaylist(menuItems, "MIX")
        val overlayPlaylistEp = item.overlayPlayEndpoint()?.get("watchPlaylistEndpoint").asObj()?.toWatchEndpoint()

        return when {
            pageType == "MUSIC_PAGE_TYPE_ARTIST" || pageType == "MUSIC_PAGE_TYPE_USER_CHANNEL" || browseId.startsWith("UC") -> ArtistItem(
                id = browseId,
                title = title,
                thumbnail = thumbnail,
                shuffleEndpoint = shuffleEp,
                radioEndpoint = radioEp,
            )
            pageType == "MUSIC_PAGE_TYPE_ALBUM" || pageType == "MUSIC_PAGE_TYPE_AUDIOBOOK" || browseId.startsWith("MPREb_") -> AlbumItem(
                browseId = browseId,
                playlistId = overlayPlaylistEp?.playlistId ?: "",
                title = title,
                artists = extractArtistsFromRuns(col1Runs),
                year = extractYearFromRuns(col1Runs) ?: extractYearFromRuns(col2Runs),
                thumbnail = thumbnail,
                explicit = explicit,
            )
            else -> {
                val cleanId = browseId.removePrefix("VL")
                val authorArtists = extractArtistsFromRuns(col1Runs)
                val countText = extractCountTextFromRuns(col1Runs) ?: extractCountTextFromRuns(col2Runs)
                val fallbackAuthor = col1Runs.mapNotNull { it.asObj()?.get("text").asStr()?.trim() }
                    .firstOrNull { t ->
                        t.isNotEmpty() && t != "•" && t != "·" &&
                            t.lowercase() !in setOf("playlist", "podcast", "community playlist", "featured playlist") &&
                            t != countText
                    }
                val resolvedAuthor = authorArtists.firstOrNull() ?: fallbackAuthor?.let { Artist(name = it, id = null) }
                PlaylistItem(
                    id = cleanId,
                    title = title,
                    author = resolvedAuthor,
                    songCountText = countText,
                    thumbnail = thumbnail,
                    playEndpoint = overlayPlaylistEp ?: WatchEndpoint(playlistId = cleanId),
                    shuffleEndpoint = shuffleEp,
                    radioEndpoint = radioEp,
                    isPodcast = pageType == "MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE" || cleanId.startsWith("MPSP") || browseId.startsWith("MPSP"),
                )
            }
        }
    }

    private fun parseTwoRow(item: JsonObject): YTItem? {
        val title = item["title"].asObj().runText() ?: return null
        val thumbnail = item.extractThumbnail() ?: return null
        val subtitleRuns = item["subtitle"].asObj()?.get("runs").asArr() ?: JsonArray(emptyList())
        val explicit = hasExplicitBadge(item["subtitleBadges"].asArr() ?: item["badges"].asArr())

        val navObj = item["navigationEndpoint"].asObj() ?: item["onTap"].asObj()
        val watchObj = navObj?.get("watchEndpoint").asObj()
        val watchPlaylistObj = navObj?.get("watchPlaylistEndpoint").asObj()
        val browseObj = navObj?.get("browseEndpoint").asObj()

        val overlayNav = item.overlayPlayEndpoint()
        val overlayWatchObj = overlayNav?.get("watchEndpoint").asObj()
        val overlayPlaylistObj = overlayNav?.get("watchPlaylistEndpoint").asObj()

        val menuItems = item.menuItems()
        val shuffleEp = findMenuWatchPlaylist(menuItems, "MUSIC_SHUFFLE")
        val radioEp = findMenuWatchPlaylist(menuItems, "MIX")
        val menuAnyPlaylistEp = menuItems.firstNotNullOfOrNull { m ->
            m.asObj()?.get("menuNavigationItemRenderer").asObj()
                ?.get("navigationEndpoint").asObj()
                ?.get("watchPlaylistEndpoint").asObj()
                ?.toWatchEndpoint()
        }

        val pageType = browseObj.pageType()
        val browseId = browseObj?.get("browseId").asStr()

        fun buildSong(): SongItem? {
            val epObj = watchObj ?: overlayWatchObj
            val videoId = epObj?.get("videoId").asStr() ?: return null
            val artists = extractArtistsFromRuns(subtitleRuns)
            val album = subtitleRuns.firstNotNullOfOrNull { runElem ->
                val runObj = runElem.asObj() ?: return@firstNotNullOfOrNull null
                val bid = runObj["navigationEndpoint"].asObj()?.get("browseEndpoint").asObj()?.get("browseId").asStr()
                if (bid != null && bid.startsWith("MPREb_")) {
                    Album(name = runObj["text"].asStr().orEmpty(), id = bid)
                } else null
            }
            val episodeFlag = pageType == "MUSIC_PAGE_TYPE_NON_MUSIC_AUDIO_TRACK_PAGE" ||
                pageType?.contains("PODCAST_EPISODE") == true
            val subText = subtitleRuns.mapNotNull { it.asObj()?.get("text").asStr() }.joinToString("").trim().takeIf { it.isNotBlank() }
            return SongItem(
                id = videoId,
                title = title,
                artists = artists,
                album = album,
                duration = null,
                thumbnail = thumbnail,
                explicit = explicit,
                endpoint = epObj?.toWatchEndpoint() ?: WatchEndpoint(videoId = videoId),
                isEpisode = episodeFlag,
                episodeSubtitle = if (episodeFlag) subText else null,
            )
        }

        fun buildPlaylist(rawId: String, directPlayEp: WatchEndpoint?, podcastFlag: Boolean = false): PlaylistItem {
            val cleanId = rawId.removePrefix("VL")
            val subtitleText = subtitleRuns.mapNotNull { it.asObj()?.get("text").asStr() }.joinToString("").trim()
            val resolvedPlay = directPlayEp
                ?: overlayPlaylistObj?.toWatchEndpoint()
                ?: menuAnyPlaylistEp
                ?: WatchEndpoint(playlistId = cleanId)
            return PlaylistItem(
                id = cleanId,
                title = title,
                author = subtitleText.takeIf { it.isNotBlank() }?.let { Artist(name = it, id = null) },
                songCountText = null,
                thumbnail = thumbnail,
                playEndpoint = resolvedPlay,
                shuffleEndpoint = shuffleEp,
                radioEndpoint = radioEp,
                isPodcast = podcastFlag || pageType == "MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE" || cleanId.startsWith("MPSP") || rawId.startsWith("MPSP"),
            )
        }

        return when {
            // Radio / Mix / Supermix cards with watchPlaylistEndpoint
            watchObj == null && watchPlaylistObj != null -> {
                val pid = watchPlaylistObj["playlistId"].asStr() ?: return null
                buildPlaylist(pid, watchPlaylistObj.toWatchEndpoint())
            }

            // Song, Video, or Podcast Episode with watchEndpoint
            watchObj != null ||
                pageType == "MUSIC_PAGE_TYPE_NON_MUSIC_AUDIO_TRACK_PAGE" ||
                pageType?.contains("PODCAST_EPISODE") == true -> buildSong()

            // Album or Audiobook
            pageType == "MUSIC_PAGE_TYPE_ALBUM" ||
                pageType == "MUSIC_PAGE_TYPE_AUDIOBOOK" ||
                browseId?.startsWith("MPREb_") == true -> {
                val bid = browseId ?: return null
                val pid = overlayPlaylistObj?.get("playlistId").asStr()
                    ?: menuAnyPlaylistEp?.playlistId
                    ?: ""
                AlbumItem(
                    browseId = bid,
                    playlistId = pid,
                    title = title,
                    artists = extractArtistsFromRuns(subtitleRuns),
                    year = null,
                    thumbnail = thumbnail,
                    explicit = explicit,
                )
            }

            // Artist or Channel
            pageType == "MUSIC_PAGE_TYPE_ARTIST" ||
                pageType == "MUSIC_PAGE_TYPE_USER_CHANNEL" ||
                browseId?.startsWith("UC") == true -> {
                val bid = browseId ?: return null
                ArtistItem(
                    id = bid,
                    title = title,
                    thumbnail = thumbnail,
                    shuffleEndpoint = shuffleEp,
                    radioEndpoint = radioEp,
                )
            }

            // Playlist, Podcast Show, Mix, Editorial collection
            pageType == "MUSIC_PAGE_TYPE_PLAYLIST" ||
                pageType == "MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE" ||
                browseId?.startsWith("MPSP") == true ||
                browseId != null -> {
                val rawId = browseId ?: overlayPlaylistObj?.get("playlistId").asStr() ?: return null
                buildPlaylist(rawId, overlayPlaylistObj?.toWatchEndpoint())
            }

            overlayWatchObj != null -> buildSong()

            overlayPlaylistObj != null -> {
                val pid = overlayPlaylistObj["playlistId"].asStr() ?: return null
                buildPlaylist(pid, overlayPlaylistObj.toWatchEndpoint())
            }

            else -> null
        }
    }

    private fun extractArtistsFromRuns(runs: JsonArray): List<Artist> {
        val linked = runs.mapNotNull { elem ->
            val r = elem.asObj() ?: return@mapNotNull null
            val bid = r["navigationEndpoint"].asObj()?.get("browseEndpoint").asObj()?.get("browseId").asStr()
            val text = r["text"].asStr()?.trim().orEmpty()
            if (text.isNotEmpty() && bid != null && (bid.startsWith("UC") || bid.startsWith("MPSP"))) {
                Artist(name = text, id = bid)
            } else null
        }
        if (linked.isNotEmpty()) return linked

        val skipLabels = setOf(
            "song", "video", "album", "single", "ep", "playlist", "community playlist",
            "featured playlist", "podcast", "episode", "artist", "audiobook", "explicit", "profile"
        )
        val sepTokens = setOf("•", "·", "-", "|")
        val segments = mutableListOf<MutableList<JsonObject>>()
        var currentSeg = mutableListOf<JsonObject>()
        runs.forEach { elem ->
            val obj = elem.asObj() ?: return@forEach
            val text = obj["text"].asStr()?.trim().orEmpty()
            if (text in sepTokens) {
                if (currentSeg.isNotEmpty()) {
                    segments.add(currentSeg)
                    currentSeg = mutableListOf()
                }
            } else if (text.isNotEmpty()) {
                currentSeg.add(obj)
            }
        }
        if (currentSeg.isNotEmpty()) segments.add(currentSeg)

        fun isMetadataToken(t: String): Boolean {
            val low = t.lowercase()
            return low in skipLabels ||
                t.matches(Regex("""^\d{1,2}:\d{2}(:\d{2})?$""")) ||
                t.matches(Regex("""^(19|20)\d{2}$""")) ||
                low.endsWith(" plays") || low.endsWith(" views") || low.endsWith(" songs") ||
                low.endsWith(" episodes") || low.endsWith(" subscribers") || low.endsWith(" listeners") ||
                low.contains("monthly audience")
        }

        for (seg in segments) {
            if (seg.size == 1 && isMetadataToken(seg[0]["text"].asStr()?.trim().orEmpty())) continue
            val hasAlbumLink = seg.any {
                it["navigationEndpoint"].asObj()?.get("browseEndpoint").asObj()?.get("browseId").asStr()?.startsWith("MPREb_") == true
            }
            if (hasAlbumLink) continue
            val names = seg.mapNotNull { o ->
                val t = o["text"].asStr()?.trim().orEmpty()
                if (t.isNotEmpty() && t != "," && t != "&" && !isMetadataToken(t)) {
                    Artist(name = t, id = o["navigationEndpoint"].asObj()?.get("browseEndpoint").asObj()?.get("browseId").asStr())
                } else null
            }
            if (names.isNotEmpty()) return names
        }
        return emptyList()
    }

    private fun hasExplicitBadge(badges: JsonArray?): Boolean =
        badges?.any { b ->
            val iconType = b.asObj()?.get("musicInlineBadgeRenderer").asObj()
                ?.get("icon").asObj()?.get("iconType").asStr()
            iconType == "MUSIC_EXPLICIT_BADGE"
        } == true

    private fun JsonObject.overlayPlayEndpoint(): JsonObject? =
        (this["thumbnailOverlay"].asObj() ?: this["overlay"].asObj())
            ?.get("musicItemThumbnailOverlayRenderer").asObj()
            ?.get("content").asObj()
            ?.get("musicPlayButtonRenderer").asObj()
            ?.get("playNavigationEndpoint").asObj()

    private fun JsonObject.menuItems(): JsonArray =
        this["menu"].asObj()?.get("menuRenderer").asObj()?.get("items").asArr()
            ?: JsonArray(emptyList())

    private fun findMenuWatchPlaylist(menuItems: JsonArray, iconType: String): WatchEndpoint? =
        menuItems.firstNotNullOfOrNull { elem ->
            val nav = elem.asObj()?.get("menuNavigationItemRenderer").asObj() ?: return@firstNotNullOfOrNull null
            val icon = nav["icon"].asObj()?.get("iconType").asStr()
            if (icon == iconType) {
                nav["navigationEndpoint"].asObj()?.get("watchPlaylistEndpoint").asObj()?.toWatchEndpoint()
            } else null
        }

    private fun JsonObject.extractThumbnail(): String? {
        val thumbContainer = this["thumbnailRenderer"].asObj() ?: this["thumbnail"].asObj() ?: return null
        val thumbs = thumbContainer["musicThumbnailRenderer"].asObj()
            ?.get("thumbnail").asObj()?.get("thumbnails").asArr()
            ?: thumbContainer["croppedSquareThumbnailRenderer"].asObj()
                ?.get("thumbnail").asObj()?.get("thumbnails").asArr()
            ?: thumbContainer["thumbnails"].asArr()
            ?: return null
        val candidates = thumbs.mapNotNull { elem ->
            val obj = elem.asObj() ?: return@mapNotNull null
            val url = obj["url"].asStr()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val width = (obj["width"] as? JsonPrimitive)?.intOrNull ?: 0
            url to width
        }
        if (candidates.isEmpty()) return null
        val optimal = candidates
            .filter { it.second >= 400 }
            .minByOrNull { it.second }
        return (optimal ?: candidates.maxByOrNull { it.second } ?: candidates.last()).first
    }

    private fun JsonObject?.pageType(): String? =
        this?.get("browseEndpointContextSupportedConfigs").asObj()
            ?.get("browseEndpointContextMusicConfig").asObj()
            ?.get("pageType").asStr()

    private fun JsonObject.toBrowseEndpoint(): BrowseEndpoint? {
        val browseId = this["browseId"].asStr() ?: return null
        val params = this["params"].asStr()
        return BrowseEndpoint(browseId = browseId, params = params)
    }

    private fun JsonObject.toWatchEndpoint(): WatchEndpoint? {
        val videoId = this["videoId"].asStr()
        val playlistId = this["playlistId"].asStr()
        val params = this["params"].asStr()
        val playlistSetVideoId = this["playlistSetVideoId"].asStr()
        if (videoId == null && playlistId == null) return null
        val musicVideoType = this["watchEndpointMusicSupportedConfigs"].asObj()
            ?.get("watchEndpointMusicConfig").asObj()
            ?.get("musicVideoType").asStr()
        val musicConfigs = musicVideoType?.let {
            WatchEndpoint.WatchEndpointMusicSupportedConfigs(
                watchEndpointMusicConfig = WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig(
                    musicVideoType = it,
                ),
            )
        }
        return WatchEndpoint(
            videoId = videoId,
            playlistId = playlistId,
            params = params,
            playlistSetVideoId = playlistSetVideoId,
            watchEndpointMusicSupportedConfigs = musicConfigs,
        )
    }

    private fun JsonObject?.runText(): String? {
        if (this == null) return null
        val runs = this["runs"].asArr()
        if (runs != null && runs.isNotEmpty()) {
            val joined = runs.mapNotNull { it.asObj()?.get("text").asStr() }.joinToString("").trim()
            if (joined.isNotEmpty()) return joined
        }
        return this["simpleText"].asStr()?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun JsonObject?.firstRunText(): String? {
        if (this == null) return null
        return this["runs"].asArr()?.firstOrNull().asObj()?.get("text").asStr()?.trim()?.takeIf { it.isNotEmpty() }
            ?: this["simpleText"].asStr()?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun JsonElement?.asObj(): JsonObject? = this as? JsonObject
    private fun JsonElement?.asArr(): JsonArray? = this as? JsonArray
    private fun JsonElement?.asStr(): String? = (this as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.withoutCardTypeLabel(): JsonObject {
        val runs = this["runs"].asArr() ?: return this
        val sepIdx = runs.indexOfFirst {
            val t = it.asObj()?.get("text").asStr().orEmpty()
            t.contains('•') || t.contains('·')
        }
        val prefix = if (sepIdx < 0) runs else runs.take(sepIdx + 1)
        if (prefix.any { it.asObj()?.get("navigationEndpoint") != null }) return this
        if (sepIdx < 0) return buildJsonObject { put("runs", JsonArray(emptyList())) }
        val boundary = runs[sepIdx].asObj() ?: return this
        val boundaryText = boundary["text"].asStr().orEmpty()
        val after = boundaryText.substringAfter('•', boundaryText.substringAfter('·', "")).trimStart()
        val remaining = buildList {
            if (after.isNotBlank()) {
                add(buildJsonObject {
                    boundary.forEach { (k, v) -> put(k, v) }
                    put("text", JsonPrimitive(after))
                })
            }
            addAll(runs.drop(sepIdx + 1))
        }
        return buildJsonObject { put("runs", JsonArray(remaining)) }
    }

    private fun parseCardShelfItem(card: JsonObject): YTItem? {
        val titleObj = card["title"].asObj() ?: return null
        val title = titleObj.runText() ?: return null
        val thumbnail = card.extractThumbnail() ?: return null
        val nav = card["onTap"].asObj()
            ?: titleObj["runs"].asArr()?.firstOrNull().asObj()?.get("navigationEndpoint").asObj()
        val buttonPlayEp = card["buttons"].asArr().orEmpty().firstNotNullOfOrNull { btn ->
            btn.asObj()?.get("buttonRenderer").asObj()?.get("command").asObj()
                ?: btn.asObj()?.get("buttonRenderer").asObj()?.get("navigationEndpoint").asObj()
        }
        val watchObj = nav?.get("watchEndpoint").asObj()
            ?: buttonPlayEp?.get("watchEndpoint").asObj()
        val browseObj = nav?.get("browseEndpoint").asObj()
        val browseId = browseObj?.get("browseId").asStr()
        val pageType = browseObj.pageType()

        val rawSubtitle = card["subtitle"].asObj()
        val cleanedSubtitle = if (watchObj != null || browseObj != null) rawSubtitle?.withoutCardTypeLabel() else rawSubtitle
        val subRuns = cleanedSubtitle?.get("runs").asArr() ?: rawSubtitle?.get("runs").asArr() ?: JsonArray(emptyList())
        val explicit = hasExplicitBadge(card["subtitleBadges"].asArr() ?: card["badges"].asArr())
        val menuItems = card.menuItems()
        val shuffleEp = findMenuWatchPlaylist(menuItems, "MUSIC_SHUFFLE")
        val radioEp = findMenuWatchPlaylist(menuItems, "MIX")

        if (watchObj != null) {
            val videoId = watchObj["videoId"].asStr() ?: return null
            val album = subRuns.firstNotNullOfOrNull { elem ->
                val r = elem.asObj() ?: return@firstNotNullOfOrNull null
                val bid = r["navigationEndpoint"].asObj()?.get("browseEndpoint").asObj()?.get("browseId").asStr()
                if (bid != null && bid.startsWith("MPREb_")) Album(name = r["text"].asStr().orEmpty(), id = bid) else null
            } ?: extractPodcastShowAlbum(card, listOf(subRuns))
            val rawStr = card.toString()
            val isEp = album?.id?.startsWith("MPSP") == true ||
                rawStr.contains("PODCAST_EPISODE") ||
                rawStr.contains("NON_MUSIC_AUDIO")
            return SongItem(
                id = videoId,
                title = title,
                artists = extractArtistsFromRuns(subRuns),
                album = album,
                duration = extractDurationFromRuns(subRuns),
                thumbnail = thumbnail,
                explicit = explicit,
                endpoint = watchObj.toWatchEndpoint() ?: WatchEndpoint(videoId = videoId),
                isEpisode = isEp,
            )
        }

        if (browseId != null) {
            val buttonPlaylistEp = buttonPlayEp?.get("watchPlaylistEndpoint").asObj()?.toWatchEndpoint()
            return when {
                pageType == "MUSIC_PAGE_TYPE_ARTIST" || pageType == "MUSIC_PAGE_TYPE_USER_CHANNEL" || browseId.startsWith("UC") -> ArtistItem(
                    id = browseId,
                    title = title,
                    thumbnail = thumbnail,
                    shuffleEndpoint = shuffleEp ?: buttonPlaylistEp,
                    radioEndpoint = radioEp,
                )
                pageType == "MUSIC_PAGE_TYPE_ALBUM" || pageType == "MUSIC_PAGE_TYPE_AUDIOBOOK" || browseId.startsWith("MPREb_") -> AlbumItem(
                    browseId = browseId,
                    playlistId = buttonPlaylistEp?.playlistId ?: findMenuWatchPlaylist(menuItems, "MUSIC_SHUFFLE")?.playlistId ?: "",
                    title = title,
                    artists = extractArtistsFromRuns(subRuns),
                    year = extractYearFromRuns(subRuns),
                    thumbnail = thumbnail,
                    explicit = explicit,
                )
                else -> {
                    val cleanId = browseId.removePrefix("VL")
                    PlaylistItem(
                        id = cleanId,
                        title = title,
                        author = extractArtistsFromRuns(subRuns).firstOrNull(),
                        songCountText = extractCountTextFromRuns(subRuns),
                        thumbnail = thumbnail,
                        playEndpoint = buttonPlaylistEp ?: WatchEndpoint(playlistId = cleanId),
                        shuffleEndpoint = shuffleEp,
                        radioEndpoint = radioEp,
                        isPodcast = pageType == "MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE" || cleanId.startsWith("MPSP") || browseId.startsWith("MPSP"),
                    )
                }
            }
        }

        return null
    }

    fun parseSearchSuggestions(rawJson: String): SearchSuggestions {
        val root = runCatching { json.parseToJsonElement(rawJson).asObj() }.getOrNull()
            ?: return SearchSuggestions(emptyList(), emptyList())
        val queries = mutableListOf<String>()
        val recommended = mutableListOf<YTItem>()

        root["contents"].asArr()?.forEach { sectionElem ->
            val section = sectionElem.asObj()?.get("searchSuggestionsSectionRenderer").asObj() ?: return@forEach
            section["contents"].asArr()?.forEach { contentElem ->
                val contentObj = contentElem.asObj() ?: return@forEach
                val suggestionText = contentObj["searchSuggestionRenderer"].asObj()
                    ?.get("suggestion").asObj().runText()
                    ?: contentObj["historySuggestionRenderer"].asObj()
                        ?.get("suggestion").asObj().runText()
                if (!suggestionText.isNullOrBlank()) {
                    queries.add(suggestionText.trim())
                } else {
                    parseItem(contentObj)?.let { recommended.add(it) }
                }
            }
        }

        return SearchSuggestions(
            queries = queries.distinct(),
            recommendedItems = recommended.distinctBy { it.id },
        )
    }

    fun parseSearchResult(rawJson: String): SearchResult {
        val root = json.parseToJsonElement(rawJson).asObj()
            ?: return SearchResult(emptyList(), null)
        val items = mutableListOf<YTItem>()
        var continuation: String? = null

        val contShelf = root["continuationContents"].asObj()?.get("musicShelfContinuation").asObj()
            ?: root["continuationContents"].asObj()?.get("musicPlaylistShelfContinuation").asObj()
        if (contShelf != null) {
            contShelf["contents"].asArr()?.forEach { elem ->
                elem.asObj()?.let(::parseItem)?.let { items.add(it) }
            }
            continuation = extractContinuation(contShelf, root)
        }

        fun collectSearchObj(obj: JsonObject) {
            val itemSection = obj["itemSectionRenderer"].asObj()
            if (itemSection != null) {
                itemSection["contents"].asArr()?.forEach { c -> c.asObj()?.let(::collectSearchObj) }
                if (continuation == null) continuation = extractContinuation(itemSection, root)
                return
            }
            val card = obj["musicCardShelfRenderer"].asObj()
            if (card != null) {
                parseCardShelfItem(card)?.let { items.add(it) }
                card["contents"].asArr()?.forEach { c -> c.asObj()?.let(::parseItem)?.let { items.add(it) } }
                return
            }
            val shelf = obj["musicShelfRenderer"].asObj()
                ?: obj["musicPlaylistShelfRenderer"].asObj()
                ?: obj["musicCarouselShelfRenderer"].asObj()
                ?: obj["gridRenderer"].asObj()
            if (shelf != null) {
                val rawItems = shelf["contents"].asArr() ?: shelf["items"].asArr()
                rawItems?.forEach { c -> c.asObj()?.let(::parseItem)?.let { items.add(it) } }
                if (continuation == null) continuation = extractContinuation(shelf, root)
                return
            }
            parseItem(obj)?.let { items.add(it) }
        }

        val sectionList = findSearchSectionList(root)
        if (sectionList != null) {
            sectionList["contents"].asArr()?.forEach { elem ->
                elem.asObj()?.let(::collectSearchObj)
            }
            if (continuation == null) {
                continuation = extractContinuation(sectionList, root)
            }
        }

        if (items.isEmpty()) {
            fun collectNested(element: JsonElement) {
                when (element) {
                    is JsonObject -> {
                        if (element.containsKey("musicResponsiveListItemRenderer") ||
                            element.containsKey("musicTwoRowItemRenderer") ||
                            element.containsKey("musicMultiRowListItemRenderer")
                        ) {
                            parseItem(element)?.let { items.add(it) }
                        } else {
                            element.values.forEach(::collectNested)
                        }
                    }
                    is JsonArray -> element.forEach(::collectNested)
                    else -> Unit
                }
            }
            collectNested(root)
        }

        val deduped = items.distinctBy { it.id }
        return SearchResult(
            items = deduped,
            continuation = if (deduped.isEmpty()) null else continuation,
        )
    }

    fun parseSearchSummary(rawJson: String): SearchSummaryPage {
        val root = json.parseToJsonElement(rawJson).asObj()
            ?: return SearchSummaryPage(emptyList())
        val sectionList = findSearchSectionList(root)
            ?: return SearchSummaryPage(emptyList())

        val topItems = mutableListOf<YTItem>()
        val shelfSummaries = mutableListOf<Pair<String, List<YTItem>>>()
        val categoryItems = LinkedHashMap<String, MutableList<YTItem>>()
        val unlabeledItems = mutableListOf<YTItem>()

        fun extractInlineTypeLabel(contentObj: JsonObject): String? {
            return contentObj["musicResponsiveListItemRenderer"].asObj()
                ?.get("flexColumns").asArr()
                ?.getOrNull(1).asObj()
                ?.get("musicResponsiveListItemFlexColumnRenderer").asObj()
                ?.get("text").asObj()
                ?.get("runs").asArr()
                ?.firstOrNull().asObj()
                ?.get("text").asStr()
                ?.trim()
        }

        fun collectFromObj(obj: JsonObject) {
            val itemSection = obj["itemSectionRenderer"].asObj()
            if (itemSection != null) {
                itemSection["contents"].asArr()?.forEach { c ->
                    c.asObj()?.let(::collectFromObj)
                }
                return
            }

            val card = obj["musicCardShelfRenderer"].asObj()
            if (card != null) {
                val cardItem = parseCardShelfItem(card)
                if (cardItem != null) topItems.add(cardItem)
                card["contents"].asArr()?.forEach { c ->
                    val ytItem = c.asObj()?.let(::parseItem) ?: return@forEach
                    val enriched = if (ytItem is SongItem && ytItem.artists.isEmpty() && cardItem is ArtistItem) {
                        ytItem.copy(artists = listOf(Artist(name = cardItem.title, id = cardItem.id)))
                    } else {
                        ytItem
                    }
                    topItems.add(enriched)
                }
                return
            }

            val shelf = obj["musicShelfRenderer"].asObj()
                ?: obj["musicCarouselShelfRenderer"].asObj()
                ?: obj["gridRenderer"].asObj()
            if (shelf != null) {
                val rawItems = shelf["contents"].asArr() ?: shelf["items"].asArr() ?: return
                val items = rawItems.mapNotNull { it.asObj()?.let(::parseItem) }.distinctBy { it.id }
                if (items.isNotEmpty()) {
                    val title = shelf["title"].asObj().runText()
                        ?: shelf["header"].asObj()?.get("musicCarouselShelfBasicHeaderRenderer").asObj()?.get("title").asObj().runText()
                        ?: shelf["header"].asObj()?.get("gridHeaderRenderer").asObj()?.get("title").asObj().runText()
                    if (!title.isNullOrBlank()) {
                        if (!title.equals("Profiles", ignoreCase = true)) {
                            shelfSummaries.add(title to items)
                        }
                    } else {
                        unlabeledItems.addAll(items)
                    }
                }
                return
            }

            val typeLabel = extractInlineTypeLabel(obj)
            val ytItem = parseItem(obj)
            if (ytItem != null && !typeLabel.equals("Profile", ignoreCase = true)) {
                val mappedCategory = when (typeLabel?.lowercase()) {
                    "song" -> "Songs"
                    "video" -> "Videos"
                    "album", "single", "ep" -> "Albums"
                    "artist" -> "Artists"
                    "playlist", "community playlist", "featured playlist" -> "Playlists"
                    "podcast" -> "Podcasts"
                    "episode" -> "Episodes"
                    else -> null
                }
                if (mappedCategory != null) {
                    categoryItems.getOrPut(mappedCategory) { mutableListOf() }.add(ytItem)
                } else {
                    unlabeledItems.add(ytItem)
                }
            }
        }

        sectionList["contents"].asArr()?.forEach { elem ->
            elem.asObj()?.let(::collectFromObj)
        }

        val summaries = LinkedHashMap<String, MutableList<YTItem>>()
        fun mergeSection(title: String, items: List<YTItem>) {
            val cleaned = items.distinctBy { it.id }
            if (cleaned.isEmpty()) return
            val existing = summaries.getOrPut(title) { mutableListOf() }
            val existingIds = existing.mapTo(mutableSetOf()) { it.id }
            cleaned.forEach { if (existingIds.add(it.id)) existing.add(it) }
        }

        if (topItems.isNotEmpty()) {
            mergeSection("Top result", topItems)
        }
        shelfSummaries.forEach { (title, items) ->
            mergeSection(title, items)
        }
        if (unlabeledItems.isNotEmpty()) {
            groupSearchItems(unlabeledItems).forEach { mergeSection(it.title, it.items) }
        }
        listOf("Songs", "Videos", "Albums", "Artists", "Playlists", "Podcasts", "Episodes").forEach { cat ->
            categoryItems.remove(cat)?.let { mergeSection(cat, it) }
        }
        categoryItems.forEach { (cat, items) -> mergeSection(cat, items) }

        val ordered = summaries.entries
            .map { (title, list) -> SearchSummary(title = title, items = list) }
            .sortedBy { summary ->
                when (summary.title) {
                    "Top result" -> 0
                    "Songs" -> 1
                    "Videos" -> 2
                    "Albums" -> 3
                    "Artists" -> 4
                    "Playlists", "Featured playlists", "Community playlists" -> 5
                    "Podcasts" -> 6
                    "Episodes" -> 7
                    else -> 9
                }
            }

        return SearchSummaryPage(summaries = ordered)
    }

    private fun groupSearchItems(items: List<YTItem>): List<SearchSummary> =
        items.groupBy { item ->
            when (item) {
                is SongItem -> if (item.isEpisode) "Episodes" else "Songs"
                is AlbumItem -> "Albums"
                is ArtistItem -> "Artists"
                is PlaylistItem -> if (item.isPodcast) "Podcasts" else "Playlists"
            }
        }.map { (title, list) -> SearchSummary(title = title, items = list.distinctBy { it.id }) }

    private fun findSearchSectionList(root: JsonObject): JsonObject? {
        val contents = root["contents"].asObj()
        val tabs = contents?.get("tabbedSearchResultsRenderer").asObj()?.get("tabs").asArr()
            ?: contents?.get("singleColumnBrowseResultsRenderer").asObj()?.get("tabs").asArr()
        if (tabs != null) {
            val tabRenderers = tabs.mapNotNull { it.asObj()?.get("tabRenderer").asObj() }
            val selected = tabRenderers.firstOrNull { it["selected"]?.let { p -> (p as? JsonPrimitive)?.booleanOrNull } == true }
                ?: tabRenderers.firstOrNull()
            selected?.get("content").asObj()?.get("sectionListRenderer").asObj()?.let { return it }
        }
        return findSectionList(root)
    }

    fun parsePlaylistOrPodcast(playlistId: String, rawJson: String): PlaylistPage? {
        val root = json.parseToJsonElement(rawJson).asObj() ?: return null
        val cleanId = playlistId.removePrefix("VL")
        val isBuiltinPodcastList = cleanId == "RDPN" || cleanId == "SE"

        val contents = root["contents"].asObj()
        val twoCol = contents?.get("twoColumnBrowseResultsRenderer").asObj()

        val primarySectionList = twoCol?.get("tabs").asArr()?.firstOrNull().asObj()
            ?.get("tabRenderer").asObj()
            ?.get("content").asObj()
            ?.get("sectionListRenderer").asObj()
            ?: findSectionList(root)

        val firstContent = primarySectionList?.get("contents").asArr()?.firstOrNull().asObj()
        val editableHeader = firstContent?.get("musicEditablePlaylistDetailHeaderRenderer").asObj()
        val header = firstContent?.get("musicResponsiveHeaderRenderer").asObj()
            ?: editableHeader?.get("header").asObj()?.get("musicResponsiveHeaderRenderer").asObj()
            ?: firstContent?.get("musicDetailHeaderRenderer").asObj()
            ?: root["header"].asObj()?.get("musicDetailHeaderRenderer").asObj()
            ?: root["header"].asObj()?.get("musicResponsiveHeaderRenderer").asObj()
            ?: root["header"].asObj()?.get("musicVisualHeaderRenderer").asObj()
            ?: root["header"].asObj()?.get("musicHeaderRenderer").asObj()

        if (header == null && !isBuiltinPodcastList) return null

        val fallbackTitle = when (cleanId) {
            "RDPN" -> "New Episodes"
            "SE" -> "Episodes for Later"
            else -> null
        }
        val title = header?.get("title").asObj().runText() ?: fallbackTitle ?: return null
        val thumbnail = header?.extractThumbnail()
        val straplineRun = header?.get("straplineTextOne").asObj()?.get("runs").asArr()?.firstOrNull().asObj()
            ?: header?.get("subtitle").asObj()?.get("runs").asArr()?.firstOrNull().asObj()
        val author = straplineRun?.get("text").asStr()?.trim()?.takeIf { it.isNotBlank() }?.let { name ->
            Artist(
                name = name,
                id = straplineRun?.get("navigationEndpoint").asObj()?.get("browseEndpoint").asObj()?.get("browseId").asStr(),
            )
        }
        val songCountText = header?.get("secondSubtitle").asObj().runText()
            ?: header?.get("subtitle").asObj().runText()

        val buttons = header?.get("buttons").asArr().orEmpty()
        var shuffleEp: WatchEndpoint? = null
        var radioEp: WatchEndpoint? = null
        buttons.forEach { btnElem ->
            val btnObj = btnElem.asObj() ?: return@forEach
            val mItems = btnObj["menuRenderer"].asObj()?.get("items").asArr()
            if (mItems != null) {
                if (shuffleEp == null) shuffleEp = findMenuWatchPlaylist(mItems, "MUSIC_SHUFFLE")
                if (radioEp == null) radioEp = findMenuWatchPlaylist(mItems, "MIX")
            }
        }

        val secondarySectionList = twoCol?.get("secondaryContents").asObj()?.get("sectionListRenderer").asObj()
            ?: primarySectionList

        val songs = mutableListOf<SongItem>()
        var songsCont: String? = null
        val sectionCont = extractContinuation(secondarySectionList, root)

        fun addParsedTrack(itemObj: JsonObject) {
            val parsed = parseItem(itemObj)
            if (parsed is SongItem) {
                val setVideoId = itemObj["musicResponsiveListItemRenderer"].asObj()
                    ?.get("playlistItemData").asObj()?.get("playlistSetVideoId").asStr()
                    ?: itemObj["musicMultiRowListItemRenderer"].asObj()
                        ?.get("onTap").asObj()?.get("watchEndpoint").asObj()?.get("playlistSetVideoId").asStr()
                var track = if (setVideoId != null && parsed.setVideoId == null) parsed.copy(setVideoId = setVideoId) else parsed
                if ((isBuiltinPodcastList || cleanId.startsWith("MPSP")) && !track.isEpisode) {
                    track = track.copy(isEpisode = true)
                }
                songs.add(track)
            }
        }

        fun collectTracksFromShelf(shelfContainer: JsonObject) {
            val itemSec = shelfContainer["itemSectionRenderer"].asObj()
            if (itemSec != null) {
                itemSec["contents"].asArr()?.forEach { c -> c.asObj()?.let(::collectTracksFromShelf) }
                return
            }
            val grid = shelfContainer["gridRenderer"].asObj()
            if (grid != null) {
                grid["items"].asArr()?.forEach { elem -> elem.asObj()?.let(::addParsedTrack) }
                if (songsCont == null) songsCont = extractContinuation(grid, root)
                return
            }
            val shelf = shelfContainer["musicPlaylistShelfRenderer"].asObj()
                ?: shelfContainer["musicShelfRenderer"].asObj()
                ?: shelfContainer["musicCarouselShelfRenderer"].asObj()
                ?: return
            shelf["contents"].asArr()?.forEach { elem -> elem.asObj()?.let(::addParsedTrack) }
            if (songsCont == null) {
                songsCont = extractContinuation(shelf, root)
            }
        }

        secondarySectionList?.get("contents").asArr()?.forEach { elem ->
            elem.asObj()?.let(::collectTracksFromShelf)
        }
        if (songs.isEmpty() && primarySectionList != null && primarySectionList != secondarySectionList) {
            primarySectionList["contents"].asArr()?.forEach { elem ->
                elem.asObj()?.let(::collectTracksFromShelf)
            }
        }
        if (songs.isEmpty() && (isBuiltinPodcastList || cleanId.startsWith("MPSP")) && contents != null) {
            fun deepScan(el: JsonElement, depth: Int = 0) {
                if (depth > 14) return
                when (el) {
                    is JsonObject -> {
                        if (el.containsKey("musicMultiRowListItemRenderer") || el.containsKey("musicResponsiveListItemRenderer")) {
                            addParsedTrack(el)
                            return
                        }
                        el.values.forEach { v -> deepScan(v, depth + 1) }
                    }
                    is JsonArray -> el.forEach { v -> deepScan(v, depth + 1) }
                    else -> {}
                }
            }
            deepScan(contents)
        }

        val description = header?.get("description").asObj().runText()
            ?: header?.get("description").asObj()?.get("musicDescriptionShelfRenderer").asObj()?.get("description").asObj().runText()
            ?: secondarySectionList?.get("contents").asArr().orEmpty().firstNotNullOfOrNull { elem ->
                elem.asObj()?.get("musicDescriptionShelfRenderer").asObj()?.get("description").asObj().runText()
            }

        val headerStr = header?.toString().orEmpty()
        val hasMusicCountLabel =
            songCountText?.contains("song", ignoreCase = true) == true ||
                songCountText?.contains("track", ignoreCase = true) == true ||
                songCountText?.contains("mix", ignoreCase = true) == true ||
                songCountText?.contains("chart", ignoreCase = true) == true
        val isExplicitMusicListId =
            cleanId.startsWith("RDCLAK") ||
                cleanId.startsWith("RDTMAK") ||
                cleanId.startsWith("RDAMPL") ||
                cleanId.startsWith("RDAMVM") ||
                cleanId.startsWith("OLAK5uy_")
        val isPodcastShow = isBuiltinPodcastList ||
            cleanId.startsWith("MPSP") ||
            headerStr.contains("MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE") ||
            songCountText?.contains("episode", ignoreCase = true) == true ||
            (!isExplicitMusicListId && !hasMusicCountLabel && songs.isNotEmpty() && songs.all { it.isEpisode })
        val parentShowAlbum = if (cleanId.startsWith("MPSP")) Album(name = title, id = playlistId) else null
        val dedupedSongs = songs.distinctBy { it.id }.map { ep ->
            when {
                parentShowAlbum != null && ep.album == null -> ep.copy(album = parentShowAlbum, isEpisode = true)
                !isPodcastShow && ep.isEpisode -> ep.copy(isEpisode = false)
                else -> ep
            }
        }
        val effectiveThumb = thumbnail ?: dedupedSongs.firstOrNull()?.thumbnail

        return PlaylistPage(
            playlist = PlaylistItem(
                id = playlistId,
                title = title,
                author = author,
                songCountText = songCountText ?: if (isPodcastShow && dedupedSongs.isNotEmpty()) "${dedupedSongs.size} episodes" else null,
                thumbnail = effectiveThumb,
                playEndpoint = dedupedSongs.firstOrNull()?.endpoint ?: WatchEndpoint(playlistId = cleanId),
                shuffleEndpoint = shuffleEp,
                radioEndpoint = radioEp,
                isEditable = editableHeader != null,
                isPodcast = isPodcastShow,
                description = description,
            ),
            songs = dedupedSongs,
            songsContinuation = songsCont,
            continuation = sectionCont,
        )
    }

    fun parsePlaylistContinuation(rawJson: String): Pair<List<SongItem>, String?> {
        val root = json.parseToJsonElement(rawJson).asObj() ?: return emptyList<SongItem>() to null
        val songs = mutableListOf<SongItem>()
        var nextCont: String? = null

        fun parseTrackElem(elem: JsonElement) {
            val obj = elem.asObj() ?: return
            val parsed = parseItem(obj)
            if (parsed is SongItem) {
                val setVideoId = obj["musicResponsiveListItemRenderer"].asObj()
                    ?.get("playlistItemData").asObj()?.get("playlistSetVideoId").asStr()
                songs.add(
                    if (setVideoId != null && parsed.setVideoId == null) parsed.copy(setVideoId = setVideoId) else parsed
                )
            }
        }

        val contContents = root["continuationContents"].asObj()
        contContents?.get("sectionListContinuation").asObj()?.let { slc ->
            slc["contents"].asArr()?.forEach { secElem ->
                val secObj = secElem.asObj() ?: return@forEach
                val shelf = secObj["musicPlaylistShelfRenderer"].asObj() ?: secObj["musicShelfRenderer"].asObj()
                shelf?.get("contents").asArr()?.forEach(::parseTrackElem)
                if (nextCont == null && shelf != null) nextCont = extractContinuation(shelf, root)
            }
            if (nextCont == null) nextCont = extractContinuation(slc, root)
        }
        listOf("musicPlaylistShelfContinuation", "musicShelfContinuation").forEach { key ->
            contContents?.get(key).asObj()?.let { shelfCont ->
                shelfCont["contents"].asArr()?.forEach(::parseTrackElem)
                if (nextCont == null) nextCont = extractContinuation(shelfCont, root)
            }
        }
        root["onResponseReceivedActions"].asArr()?.forEach { actionElem ->
            actionElem.asObj()
                ?.get("appendContinuationItemsAction").asObj()
                ?.get("continuationItems").asArr()
                ?.forEach(::parseTrackElem)
        }
        if (nextCont == null) {
            nextCont = extractContinuation(null, root)
        }
        val deduped = songs.distinctBy { it.setVideoId ?: it.id }
        return deduped to (if (deduped.isEmpty()) null else nextCont)
    }


    fun parseLibrary(rawJson: String, tabIndex: Int = 0): LibraryPage {
        val root = json.parseToJsonElement(rawJson).asObj()
            ?: return LibraryPage(emptyList(), null)
        val contents = root["contents"].asObj()
        val tabs = contents?.get("singleColumnBrowseResultsRenderer").asObj()?.get("tabs").asArr()
            ?: contents?.get("twoColumnBrowseResultsRenderer").asObj()?.get("tabs").asArr()
        val tabObj = tabs?.getOrNull(tabIndex).asObj()?.get("tabRenderer").asObj()
            ?: tabs?.firstOrNull().asObj()?.get("tabRenderer").asObj()
        val sectionList = tabObj?.get("content").asObj()?.get("sectionListRenderer").asObj()
            ?: findSectionList(root)
            ?: return LibraryPage(emptyList(), null)

        val items = mutableListOf<YTItem>()
        var continuation: String? = null

        fun collectLibraryObj(obj: JsonObject) {
            val itemSec = obj["itemSectionRenderer"].asObj()
            if (itemSec != null) {
                itemSec["contents"].asArr()?.forEach { c -> c.asObj()?.let(::collectLibraryObj) }
                return
            }
            val grid = obj["gridRenderer"].asObj()
            if (grid != null) {
                grid["items"].asArr()?.forEach { c -> c.asObj()?.let(::parseItem)?.let(items::add) }
                if (continuation == null) continuation = extractContinuation(grid, root)
                return
            }
            val shelf = obj["musicShelfRenderer"].asObj()
                ?: obj["musicCarouselShelfRenderer"].asObj()
                ?: obj["musicPlaylistShelfRenderer"].asObj()
            if (shelf != null) {
                shelf["contents"].asArr()?.forEach { c -> c.asObj()?.let(::parseItem)?.let(items::add) }
                if (continuation == null) continuation = extractContinuation(shelf, root)
                return
            }
            parseItem(obj)?.let(items::add)
        }

        sectionList["contents"].asArr()?.forEach { elem ->
            elem.asObj()?.let(::collectLibraryObj)
        }
        if (continuation == null) {
            continuation = extractContinuation(sectionList, root)
        }
        if (items.isEmpty() && contents != null) {
            fun deepScanLibrary(el: JsonElement, depth: Int = 0) {
                if (depth > 14) return
                when (el) {
                    is JsonObject -> {
                        if (el.containsKey("musicTwoRowItemRenderer") ||
                            el.containsKey("musicResponsiveListItemRenderer") ||
                            el.containsKey("musicMultiRowListItemRenderer")
                        ) {
                            parseItem(el)?.let(items::add)
                            return
                        }
                        el.values.forEach { v -> deepScanLibrary(v, depth + 1) }
                    }
                    is JsonArray -> el.forEach { v -> deepScanLibrary(v, depth + 1) }
                    else -> {}
                }
            }
            deepScanLibrary(contents)
        }
        val deduped = items.distinctBy { it.id }
        return LibraryPage(
            items = deduped,
            continuation = if (deduped.isEmpty()) null else continuation,
        )
    }

    fun parseAlbumPage(browseId: String, rawJson: String): AlbumPage? {
        val root = json.parseToJsonElement(rawJson).asObj() ?: return null
        val contents = root["contents"].asObj()
        val twoCol = contents?.get("twoColumnBrowseResultsRenderer").asObj()
        val primarySectionList = twoCol?.get("tabs").asArr()?.firstOrNull().asObj()
            ?.get("tabRenderer").asObj()
            ?.get("content").asObj()
            ?.get("sectionListRenderer").asObj()
            ?: findSectionList(root)
        val firstContent = primarySectionList?.get("contents").asArr()?.firstOrNull().asObj()
        val header = firstContent?.get("musicResponsiveHeaderRenderer").asObj()
            ?: firstContent?.get("musicDetailHeaderRenderer").asObj()
            ?: root["header"].asObj()?.get("musicDetailHeaderRenderer").asObj()
            ?: root["header"].asObj()?.get("musicResponsiveHeaderRenderer").asObj()
            ?: return null

        val albumTitle = header["title"].asObj().runText() ?: return null
        val albumThumbnail = header.extractThumbnail() ?: return null
        val strapRuns = header["straplineTextOne"].asObj()?.get("runs").asArr()
            ?: header["subtitle"].asObj()?.get("runs").asArr()
        val albumArtists = strapRuns?.mapNotNull { elem ->
            val runObj = elem.asObj() ?: return@mapNotNull null
            val text = runObj["text"].asStr()?.trim()?.takeIf { it.isNotBlank() && it != "•" && it != "·" && it != "," && it != "&" }
                ?: return@mapNotNull null
            val navId = runObj["navigationEndpoint"].asObj()?.get("browseEndpoint").asObj()?.get("browseId").asStr()
            if (navId != null || strapRuns.size <= 3) Artist(name = text, id = navId) else null
        }.orEmpty()
        val albumYear = header["subtitle"].asObj()?.get("runs").asArr()
            ?.mapNotNull { it.asObj()?.get("text").asStr()?.trim()?.toIntOrNull() }
            ?.lastOrNull()
        val canonicalUrl = root["microformat"].asObj()
            ?.get("microformatDataRenderer").asObj()
            ?.get("urlCanonical").asStr()
        val playlistId = canonicalUrl?.substringAfterLast("list=", "")?.takeIf { it.isNotBlank() }
            ?: canonicalUrl?.substringAfterLast("=", "")?.takeIf { it.startsWith("OLAK") || it.startsWith("PL") }
            ?: header["buttons"].asArr().orEmpty().firstNotNullOfOrNull { btn ->
                val b = btn.asObj() ?: return@firstNotNullOfOrNull null
                b["musicPlayButtonRenderer"].asObj()
                    ?.get("playNavigationEndpoint").asObj()
                    ?.get("watchEndpoint").asObj()
                    ?.get("playlistId").asStr()
                    ?: b["musicPlayButtonRenderer"].asObj()
                        ?.get("playNavigationEndpoint").asObj()
                        ?.get("watchPlaylistEndpoint").asObj()
                        ?.get("playlistId").asStr()
            }
            ?: ""

        val albumItem = AlbumItem(
            browseId = browseId,
            playlistId = playlistId,
            title = albumTitle,
            artists = albumArtists.takeIf { it.isNotEmpty() },
            year = albumYear,
            thumbnail = albumThumbnail,
            explicit = hasExplicitBadge(header["subtitleBadges"].asArr()),
        )

        val secondarySectionList = twoCol?.get("secondaryContents").asObj()?.get("sectionListRenderer").asObj()
            ?: primarySectionList
        val songs = mutableListOf<SongItem>()
        val otherVersions = mutableListOf<AlbumItem>()

        secondarySectionList?.get("contents").asArr()?.forEach { elem ->
            val obj = elem.asObj() ?: return@forEach
            val shelf = obj["musicShelfRenderer"].asObj() ?: obj["musicPlaylistShelfRenderer"].asObj()
            if (shelf != null) {
                shelf["contents"].asArr()?.forEach { c ->
                    val parsed = c.asObj()?.let(::parseItem)
                    if (parsed is SongItem) {
                        songs.add(
                            parsed.copy(
                                artists = parsed.artists.ifEmpty { albumArtists },
                                album = parsed.album ?: Album(name = albumTitle, id = browseId),
                                thumbnail = parsed.thumbnail.ifBlank { albumThumbnail },
                            )
                        )
                    }
                }
            }
            val carousel = obj["musicCarouselShelfRenderer"].asObj()
            if (carousel != null) {
                carousel["contents"].asArr()?.forEach { c ->
                    val parsed = c.asObj()?.let(::parseItem)
                    if (parsed is AlbumItem) otherVersions.add(parsed)
                }
            }
        }

        if (songs.isEmpty() && primarySectionList != null && primarySectionList != secondarySectionList) {
            primarySectionList["contents"].asArr()?.forEach { elem ->
                val obj = elem.asObj() ?: return@forEach
                val shelf = obj["musicShelfRenderer"].asObj() ?: obj["musicPlaylistShelfRenderer"].asObj()
                shelf?.get("contents").asArr()?.forEach { c ->
                    val parsed = c.asObj()?.let(::parseItem)
                    if (parsed is SongItem) {
                        songs.add(
                            parsed.copy(
                                artists = parsed.artists.ifEmpty { albumArtists },
                                album = parsed.album ?: Album(name = albumTitle, id = browseId),
                                thumbnail = parsed.thumbnail.ifBlank { albumThumbnail },
                            )
                        )
                    }
                }
            }
        }

        val dedupedSongs = songs.distinctBy { it.id }
        val resolvedPlaylistId = albumItem.playlistId.ifBlank {
            dedupedSongs.firstOrNull()?.endpoint?.playlistId.orEmpty()
        }
        return AlbumPage(
            album = albumItem.copy(playlistId = resolvedPlaylistId),
            songs = dedupedSongs,
            otherVersions = otherVersions.distinctBy { it.id },
        )
    }

    fun parseArtistPage(browseId: String, rawJson: String): ArtistPage? {
        val root = json.parseToJsonElement(rawJson).asObj() ?: return null
        val headerContainer = root["header"].asObj()
        val header = headerContainer?.get("musicImmersiveHeaderRenderer").asObj()
            ?: headerContainer?.get("musicVisualHeaderRenderer").asObj()
            ?: headerContainer?.get("musicHeaderRenderer").asObj()
            ?: headerContainer?.get("musicDetailHeaderRenderer").asObj()
            ?: return null

        val title = header["title"].asObj().runText() ?: ""
        val thumbnail = header.extractThumbnail()
            ?: header["foregroundThumbnail"].asObj()?.get("musicThumbnailRenderer").asObj()
                ?.get("thumbnail").asObj()?.get("thumbnails").asArr()?.lastOrNull().asObj()?.get("url").asStr()
        val subRenderer = header["subscriptionButton"].asObj()
            ?.get("subscribeButtonRenderer").asObj()
        val channelId = subRenderer?.get("channelId").asStr()
        val subscriberCountText = subRenderer?.get("longSubscriberCountText").asObj().runText()
            ?: subRenderer?.get("shortSubscriberCountText").asObj().runText()
            ?: subRenderer?.get("subscriberCountText").asObj().runText()
        var monthlyListenerCount = header["monthlyListenerCount"].asObj().runText()
        val shuffleEndpoint = header["playButton"].asObj()
            ?.get("buttonRenderer").asObj()
            ?.get("navigationEndpoint").asObj()
            ?.get("watchEndpoint").asObj()?.toWatchEndpoint()
        val radioEndpoint = header["startRadioButton"].asObj()
            ?.get("buttonRenderer").asObj()
            ?.get("navigationEndpoint").asObj()
            ?.get("watchEndpoint").asObj()?.toWatchEndpoint()
        var description = header["description"].asObj().runText()

        val sectionList = findSectionList(root)
        val sections = mutableListOf<ArtistSection>()

        sectionList?.get("contents").asArr()?.forEach { elem ->
            val obj = elem.asObj() ?: return@forEach

            val descShelf = obj["musicDescriptionShelfRenderer"].asObj()
            if (descShelf != null) {
                val shelfDesc = descShelf["description"].asObj().runText()
                if (description.isNullOrBlank() && !shelfDesc.isNullOrBlank()) {
                    description = shelfDesc
                }
                val shelfSub = descShelf["subheader"].asObj().runText()
                if (monthlyListenerCount.isNullOrBlank() && !shelfSub.isNullOrBlank()) {
                    monthlyListenerCount = shelfSub
                }
                return@forEach
            }

            val cardShelf = obj["musicCardShelfRenderer"].asObj()
            if (cardShelf != null) {
                val secTitle = cardShelf["header"].asObj()
                    ?.get("musicCardShelfHeaderBasicRenderer").asObj()
                    ?.get("title").asObj().runText()
                    ?: "Latest release"
                val cardItem = parseCardShelfItem(cardShelf)
                if (cardItem != null) {
                    sections.add(ArtistSection(title = secTitle, items = listOf(cardItem), moreEndpoint = null))
                }
                return@forEach
            }

            val shelf = obj["musicShelfRenderer"].asObj()
            if (shelf != null) {
                val secTitle = shelf["title"].asObj().runText() ?: return@forEach
                val items = shelf["contents"].asArr().orEmpty().mapNotNull { it.asObj()?.let(::parseItem) }.distinctBy { it.id }
                val moreEp = shelf["bottomEndpoint"].asObj()?.get("browseEndpoint").asObj()?.toBrowseEndpoint()
                if (items.isNotEmpty()) {
                    sections.add(ArtistSection(title = secTitle, items = items, moreEndpoint = moreEp))
                }
                return@forEach
            }
            val carousel = obj["musicCarouselShelfRenderer"].asObj()
            if (carousel != null) {
                val hdr = carousel["header"].asObj()?.get("musicCarouselShelfBasicHeaderRenderer").asObj()
                val secTitle = hdr?.get("title").asObj().runText() ?: return@forEach
                val items = carousel["contents"].asArr().orEmpty().mapNotNull { it.asObj()?.let(::parseItem) }.distinctBy { it.id }
                val moreEp = hdr?.get("moreContentButton").asObj()
                    ?.get("buttonRenderer").asObj()
                    ?.get("navigationEndpoint").asObj()
                    ?.get("browseEndpoint").asObj()?.toBrowseEndpoint()
                if (items.isNotEmpty()) {
                    sections.add(ArtistSection(title = secTitle, items = items, moreEndpoint = moreEp))
                }
            }
        }

        val firstSongEndpoint = sections
            .firstOrNull { !it.title.contains("video", ignoreCase = true) && it.items.any { item -> item is SongItem } }
            ?.items
            ?.filterIsInstance<SongItem>()
            ?.firstOrNull()
            ?.endpoint
            ?: sections.firstOrNull()?.items?.filterIsInstance<SongItem>()?.firstOrNull()?.endpoint

        return ArtistPage(
            artist = ArtistItem(
                id = browseId,
                title = title,
                thumbnail = thumbnail,
                channelId = channelId,
                playEndpoint = firstSongEndpoint,
                shuffleEndpoint = shuffleEndpoint,
                radioEndpoint = radioEndpoint,
            ),
            sections = sections,
            description = description,
            subscriberCountText = subscriberCountText,
            monthlyListenerCount = monthlyListenerCount,
        )
    }


    private fun parseMoodNavigationButton(btn: JsonObject): MoodAndGenres.Item? {
        val title = btn["buttonText"].asObj().runText() ?: return null
        val stripeColor = (btn["solid"].asObj()?.get("leftStripeColor") as? JsonPrimitive)?.longOrNull ?: return null
        val endpoint = btn["clickCommand"].asObj()?.get("browseEndpoint").asObj()?.toBrowseEndpoint() ?: return null
        return MoodAndGenres.Item(
            title = title,
            stripeColor = stripeColor,
            endpoint = endpoint,
        )
    }

    fun parseLibraryContinuation(rawJson: String): LibraryContinuationPage {
        val root = json.parseToJsonElement(rawJson).asObj()
            ?: return LibraryContinuationPage(emptyList(), null)
        val items = mutableListOf<YTItem>()
        var continuation: String? = null

        val contContents = root["continuationContents"].asObj()
        val gridCont = contContents?.get("gridContinuation").asObj()
        if (gridCont != null) {
            gridCont["items"].asArr()?.forEach { elem ->
                elem.asObj()?.let(::parseItem)?.let(items::add)
            }
            continuation = extractContinuation(gridCont, root)
        }

        val shelfCont = contContents?.get("musicShelfContinuation").asObj()
        if (shelfCont != null) {
            shelfCont["contents"].asArr()?.forEach { elem ->
                elem.asObj()?.let(::parseItem)?.let(items::add)
            }
            if (continuation == null) continuation = extractContinuation(shelfCont, root)
        }

        if (items.isEmpty()) {
            val fallback = parseLibrary(rawJson)
            return LibraryContinuationPage(
                items = fallback.items,
                continuation = if (fallback.items.isEmpty()) null else fallback.continuation,
            )
        }

        val deduped = items.distinctBy { it.id }
        return LibraryContinuationPage(
            items = deduped,
            continuation = if (deduped.isEmpty()) null else continuation,
        )
    }

    fun parseExplorePage(rawJson: String): ExplorePage {
        val root = json.parseToJsonElement(rawJson).asObj()
            ?: return ExplorePage(emptyList(), emptyList())
        val sectionList = findSectionList(root)
        val newReleases = mutableListOf<AlbumItem>()
        val fallbackAlbums = mutableListOf<AlbumItem>()
        val moods = mutableListOf<MoodAndGenres.Item>()

        sectionList?.get("contents").asArr()?.forEach { elem ->
            val obj = elem.asObj() ?: return@forEach
            val carousel = obj["musicCarouselShelfRenderer"].asObj()
            if (carousel != null) {
                val moreBrowseId = carousel["header"].asObj()
                    ?.get("musicCarouselShelfBasicHeaderRenderer").asObj()
                    ?.get("moreContentButton").asObj()
                    ?.get("buttonRenderer").asObj()
                    ?.get("navigationEndpoint").asObj()
                    ?.get("browseEndpoint").asObj()
                    ?.get("browseId").asStr()

                carousel["contents"].asArr()?.forEach { c ->
                    val cObj = c.asObj() ?: return@forEach
                    val navBtn = cObj["musicNavigationButtonRenderer"].asObj()
                    if (navBtn != null) {
                        parseMoodNavigationButton(navBtn)?.let(moods::add)
                    } else {
                        val parsed = parseItem(cObj)
                        if (parsed is AlbumItem) {
                            if (moreBrowseId == "FEmusic_new_releases_albums") {
                                newReleases.add(parsed)
                            } else {
                                fallbackAlbums.add(parsed)
                            }
                        }
                    }
                }
            }
            val grid = obj["gridRenderer"].asObj()
            if (grid != null) {
                grid["items"].asArr()?.forEach { g ->
                    val gObj = g.asObj() ?: return@forEach
                    gObj["musicNavigationButtonRenderer"].asObj()?.let(::parseMoodNavigationButton)?.let(moods::add)
                    val parsed = parseItem(gObj)
                    if (parsed is AlbumItem) fallbackAlbums.add(parsed)
                }
            }
        }

        return ExplorePage(
            newReleaseAlbums = (newReleases.ifEmpty { fallbackAlbums }).distinctBy { it.browseId },
            moodAndGenres = moods,
        )
    }

    fun parseNewReleaseAlbums(rawJson: String): List<AlbumItem> {
        val root = json.parseToJsonElement(rawJson).asObj() ?: return emptyList()
        val sectionList = findSectionList(root)
        val albums = mutableListOf<AlbumItem>()

        sectionList?.get("contents").asArr()?.forEach { elem ->
            val obj = elem.asObj() ?: return@forEach
            obj["gridRenderer"].asObj()?.get("items").asArr()?.forEach { item ->
                val parsed = item.asObj()?.let(::parseItem)
                if (parsed is AlbumItem) albums.add(parsed)
            }
            obj["musicCarouselShelfRenderer"].asObj()?.get("contents").asArr()?.forEach { item ->
                val parsed = item.asObj()?.let(::parseItem)
                if (parsed is AlbumItem) albums.add(parsed)
            }
            obj["musicShelfRenderer"].asObj()?.get("contents").asArr()?.forEach { item ->
                val parsed = item.asObj()?.let(::parseItem)
                if (parsed is AlbumItem) albums.add(parsed)
            }
        }

        return albums.distinctBy { it.browseId }
    }

    fun parseMoodAndGenres(rawJson: String): List<MoodAndGenres> {
        val root = json.parseToJsonElement(rawJson).asObj() ?: return emptyList()
        val sectionList = findSectionList(root)
        val groups = mutableListOf<MoodAndGenres>()

        sectionList?.get("contents").asArr()?.forEach { elem ->
            val obj = elem.asObj() ?: return@forEach
            val grid = obj["gridRenderer"].asObj()
            if (grid != null) {
                val title = grid["header"].asObj()
                    ?.get("gridHeaderRenderer").asObj()
                    ?.get("title").asObj()
                    .runText()
                val items = grid["items"].asArr().orEmpty().mapNotNull {
                    it.asObj()?.get("musicNavigationButtonRenderer").asObj()?.let(::parseMoodNavigationButton)
                }
                if (title != null && items.isNotEmpty()) {
                    groups.add(MoodAndGenres(title = title, items = items))
                }
            }
            val carousel = obj["musicCarouselShelfRenderer"].asObj()
            if (carousel != null) {
                val title = carousel["header"].asObj()
                    ?.get("musicCarouselShelfBasicHeaderRenderer").asObj()
                    ?.get("title").asObj()
                    .runText()
                val items = carousel["contents"].asArr().orEmpty().mapNotNull {
                    it.asObj()?.get("musicNavigationButtonRenderer").asObj()?.let(::parseMoodNavigationButton)
                }
                if (title != null && items.isNotEmpty()) {
                    groups.add(MoodAndGenres(title = title, items = items))
                }
            }
        }

        return groups
    }

    fun parseBrowseResult(rawJson: String): BrowseResult {
        val root = json.parseToJsonElement(rawJson).asObj()
            ?: return BrowseResult(null, emptyList())
        val headerObj = root["header"].asObj()
        var pageTitle = headerObj?.get("musicHeaderRenderer").asObj()?.get("title").asObj().runText()
            ?: headerObj?.get("musicVisualHeaderRenderer").asObj()?.get("title").asObj().runText()
            ?: headerObj?.get("musicDetailHeaderRenderer").asObj()?.get("title").asObj().runText()
            ?: headerObj?.get("musicResponsiveHeaderRenderer").asObj()?.get("title").asObj().runText()

        val sectionLists = mutableListOf<JsonObject>()
        findSectionList(root)?.let { sectionLists.add(it) }
        val twoCol = root["contents"].asObj()?.get("twoColumnBrowseResultsRenderer").asObj()
        twoCol?.get("secondaryContents").asObj()
            ?.get("sectionListRenderer").asObj()
            ?.let { sec -> if (sectionLists.none { it === sec }) sectionLists.add(sec) }

        val sections = mutableListOf<BrowseResult.Item>()

        fun extractFromNode(obj: JsonObject) {
            if (pageTitle.isNullOrBlank()) {
                val respHeader = obj["musicResponsiveHeaderRenderer"].asObj()
                    ?: obj["musicDetailHeaderRenderer"].asObj()
                    ?: obj["musicEditablePlaylistDetailHeaderRenderer"].asObj()
                        ?.get("header").asObj()
                        ?.get("musicResponsiveHeaderRenderer").asObj()
                respHeader?.get("title").asObj().runText()?.takeIf { it.isNotBlank() }?.let {
                    pageTitle = it
                }
            }

            val grid = obj["gridRenderer"].asObj()
            if (grid != null) {
                val title = grid["header"].asObj()?.get("gridHeaderRenderer").asObj()?.get("title").asObj().runText()
                val items = grid["items"].asArr().orEmpty().mapNotNull { it.asObj()?.let(::parseItem) }
                if (items.isNotEmpty()) sections.add(BrowseResult.Item(title = title, items = items))
            }
            val carousel = obj["musicCarouselShelfRenderer"].asObj()
            if (carousel != null) {
                val title = carousel["header"].asObj()
                    ?.get("musicCarouselShelfBasicHeaderRenderer").asObj()
                    ?.get("title").asObj()
                    .runText()
                val items = carousel["contents"].asArr().orEmpty().mapNotNull { it.asObj()?.let(::parseItem) }
                if (items.isNotEmpty()) sections.add(BrowseResult.Item(title = title, items = items))
            }
            val shelf = obj["musicShelfRenderer"].asObj() ?: obj["musicPlaylistShelfRenderer"].asObj()
            if (shelf != null) {
                val title = shelf["title"].asObj().runText()
                val items = shelf["contents"].asArr().orEmpty().mapNotNull { it.asObj()?.let(::parseItem) }
                if (items.isNotEmpty()) sections.add(BrowseResult.Item(title = title, items = items))
            }
            val cardShelf = obj["musicCardShelfRenderer"].asObj()
            if (cardShelf != null) {
                val title = cardShelf["header"].asObj()
                    ?.get("musicCardShelfHeaderBasicRenderer").asObj()
                    ?.get("title").asObj()
                    .runText()
                parseCardShelfItem(cardShelf)?.let { cardItem ->
                    sections.add(BrowseResult.Item(title = title, items = listOf(cardItem)))
                }
            }
            val itemSection = obj["itemSectionRenderer"].asObj()
            if (itemSection != null) {
                itemSection["contents"].asArr()?.forEach { child ->
                    child.asObj()?.let(::extractFromNode)
                }
            }
        }

        sectionLists.forEach { sl ->
            sl["contents"].asArr()?.forEach { elem ->
                elem.asObj()?.let(::extractFromNode)
            }
        }

        return BrowseResult(title = pageTitle, items = sections)
    }

    fun parseChartsPage(rawJson: String): ChartsPage {
        val root = json.parseToJsonElement(rawJson).asObj()
            ?: return ChartsPage(emptyList(), null)
        val sectionList = findSectionList(root)
        val sections = mutableListOf<ChartsPage.ChartSection>()

        fun classifyChart(title: String): ChartsPage.ChartType = when {
            title.contains("Trending", ignoreCase = true) -> ChartsPage.ChartType.TRENDING
            title.contains("Top", ignoreCase = true) -> ChartsPage.ChartType.TOP
            else -> ChartsPage.ChartType.GENRE
        }

        fun enrichChartItem(wrapper: JsonObject): YTItem? {
            val parsed = parseItem(wrapper) ?: return null
            if (parsed !is SongItem) return parsed
            val responsive = wrapper["musicResponsiveListItemRenderer"].asObj() ?: return parsed
            val thirdRuns = responsive["flexColumns"].asArr()
                ?.getOrNull(2).asObj()
                ?.get("musicResponsiveListItemFlexColumnRenderer").asObj()
                ?.get("text").asObj()
                ?.get("runs").asArr()
            val indexText = responsive["customIndexColumn"].asObj()
                ?.get("musicCustomIndexColumnRenderer").asObj()
                ?.get("text").asObj()
                .runText()
            val pos = thirdRuns?.getOrNull(0).asObj()?.get("text").asStr()?.toIntOrNull()
                ?: indexText?.toIntOrNull()
            val change = thirdRuns?.getOrNull(1).asObj()?.get("text").asStr()
            return if (pos != null || change != null) {
                parsed.copy(chartPosition = pos, chartChange = change)
            } else {
                parsed
            }
        }

        sectionList?.get("contents").asArr()?.forEach { elem ->
            val obj = elem.asObj() ?: return@forEach
            val carousel = obj["musicCarouselShelfRenderer"].asObj()
            if (carousel != null) {
                val title = carousel["header"].asObj()
                    ?.get("musicCarouselShelfBasicHeaderRenderer").asObj()
                    ?.get("title").asObj()
                    .runText()
                if (title != null) {
                    val items = carousel["contents"].asArr().orEmpty().mapNotNull { it.asObj()?.let(::enrichChartItem) }
                    if (items.isNotEmpty()) {
                        sections.add(
                            ChartsPage.ChartSection(
                                title = title,
                                items = items,
                                chartType = classifyChart(title),
                            )
                        )
                    }
                }
            }
            val grid = obj["gridRenderer"].asObj()
            if (grid != null) {
                val title = grid["header"].asObj()?.get("gridHeaderRenderer").asObj()?.get("title").asObj().runText()
                if (title != null) {
                    val items = grid["items"].asArr().orEmpty().mapNotNull { it.asObj()?.let(::enrichChartItem) }
                    if (items.isNotEmpty()) {
                        sections.add(
                            ChartsPage.ChartSection(
                                title = title,
                                items = items,
                                chartType = ChartsPage.ChartType.NEW_RELEASES,
                            )
                        )
                    }
                }
            }
            val shelf = obj["musicShelfRenderer"].asObj()
            if (shelf != null) {
                val title = shelf["title"].asObj().runText()
                if (title != null) {
                    val items = shelf["contents"].asArr().orEmpty().mapNotNull { it.asObj()?.let(::enrichChartItem) }
                    if (items.isNotEmpty()) {
                        sections.add(
                            ChartsPage.ChartSection(
                                title = title,
                                items = items,
                                chartType = classifyChart(title),
                            )
                        )
                    }
                }
            }
        }

        return ChartsPage(
            sections = sections,
            continuation = extractContinuation(sectionList, root),
        )
    }

    fun parseMusicHistory(rawJson: String): HistoryPage {
        val root = json.parseToJsonElement(rawJson).asObj()
            ?: return HistoryPage(emptyList())
        val sectionList = findSectionList(root)
        val sections = mutableListOf<HistoryPage.HistorySection>()

        sectionList?.get("contents").asArr()?.forEach { elem ->
            val shelf = elem.asObj()?.get("musicShelfRenderer").asObj() ?: return@forEach
            val title = shelf["title"].asObj().runText() ?: return@forEach
            val songs = shelf["contents"].asArr().orEmpty().mapNotNull { c ->
                c.asObj()?.let(::parseItem) as? SongItem
            }
            if (songs.isNotEmpty()) {
                sections.add(HistoryPage.HistorySection(title = title, songs = songs))
            }
        }

        return HistoryPage(sections = sections)
    }

    fun parseRelatedPage(rawJson: String): RelatedPage {
        val root = json.parseToJsonElement(rawJson).asObj()
            ?: return RelatedPage(emptyList(), emptyList(), emptyList(), emptyList())
        val sectionList = findSectionList(root)
        val atvSongs = mutableListOf<SongItem>()
        val allSongs = mutableListOf<SongItem>()
        val albums = mutableListOf<AlbumItem>()
        val artists = mutableListOf<ArtistItem>()
        val playlists = mutableListOf<PlaylistItem>()

        fun processWrapper(cObj: JsonObject) {
            when (val item = parseItem(cObj)) {
                is SongItem -> {
                    allSongs.add(item)
                    val responsive = cObj["musicResponsiveListItemRenderer"].asObj()
                    val videoType = responsive?.overlayPlayEndpoint()
                        ?.get("watchEndpoint").asObj()
                        ?.get("watchEndpointMusicSupportedConfigs").asObj()
                        ?.get("watchEndpointMusicConfig").asObj()
                        ?.get("musicVideoType").asStr()
                        ?: responsive?.get("navigationEndpoint").asObj()
                            ?.get("watchEndpoint").asObj()
                            ?.get("watchEndpointMusicSupportedConfigs").asObj()
                            ?.get("watchEndpointMusicConfig").asObj()
                            ?.get("musicVideoType").asStr()
                    if (videoType == null || videoType == "MUSIC_VIDEO_TYPE_ATV") {
                        atvSongs.add(item)
                    }
                }
                is AlbumItem -> albums.add(item)
                is ArtistItem -> artists.add(item)
                is PlaylistItem -> playlists.add(item)
                null -> {}
            }
        }

        sectionList?.get("contents").asArr()?.forEach { secElem ->
            val secObj = secElem.asObj() ?: return@forEach
            secObj["musicCarouselShelfRenderer"].asObj()?.get("contents").asArr()?.forEach { c ->
                c.asObj()?.let(::processWrapper)
            }
            secObj["musicShelfRenderer"].asObj()?.get("contents").asArr()?.forEach { c ->
                c.asObj()?.let(::processWrapper)
            }
            secObj["gridRenderer"].asObj()?.get("items").asArr()?.forEach { c ->
                c.asObj()?.let(::processWrapper)
            }
        }

        val finalSongs = atvSongs.ifEmpty { allSongs }.distinctBy { it.id }
        return RelatedPage(
            songs = finalSongs,
            albums = albums.distinctBy { it.browseId },
            artists = artists.distinctBy { it.id },
            playlists = playlists.distinctBy { it.id },
        )
    }

}
