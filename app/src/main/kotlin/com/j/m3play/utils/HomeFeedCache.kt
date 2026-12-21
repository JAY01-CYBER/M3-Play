/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.utils

import android.content.Context
import com.j.m3play.innertube.models.Album
import com.j.m3play.innertube.models.AlbumItem
import com.j.m3play.innertube.models.Artist
import com.j.m3play.innertube.models.ArtistItem
import com.j.m3play.innertube.models.BrowseEndpoint
import com.j.m3play.innertube.models.PlaylistItem
import com.j.m3play.innertube.models.SongItem
import com.j.m3play.innertube.models.WatchEndpoint
import com.j.m3play.innertube.models.YTItem
import com.j.m3play.innertube.pages.HomePage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.io.File

object HomeFeedCache {
    private const val CACHE_FILE = "home_feed_cache_v1.json"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun save(context: Context, page: HomePage) {
        runCatching {
            val obj = buildJsonObject {
                put("chips", buildJsonArray {
                    page.chips.orEmpty().forEach { chip ->
                        add(buildJsonObject {
                            put("title", chip.title)
                            chip.endpoint?.let { ep ->
                                put("browseId", ep.browseId)
                                ep.params?.let { put("params", it) }
                            }
                        })
                    }
                })
                put("sections", buildJsonArray {
                    page.sections.take(18).forEach { sec ->
                        add(buildJsonObject {
                            put("title", sec.title)
                            sec.label?.let { put("label", it) }
                            sec.thumbnail?.let { put("thumbnail", it) }
                            sec.endpoint?.let { ep ->
                                put("browseId", ep.browseId)
                                ep.params?.let { put("params", it) }
                            }
                            put("items", buildJsonArray {
                                sec.items.take(24).forEach { item ->
                                    encodeItem(item)?.let { add(it) }
                                }
                            })
                        })
                    }
                })
            }
            val file = File(context.cacheDir, CACHE_FILE)
            val tmp = File(context.cacheDir, "$CACHE_FILE.tmp")
            tmp.writeText(obj.toString())
            tmp.renameTo(file)
        }
    }

    fun load(context: Context): HomePage? = runCatching {
        val file = File(context.cacheDir, CACHE_FILE)
        if (!file.exists()) return null
        val root = json.parseToJsonElement(file.readText()) as? JsonObject ?: return null
        val chips = (root["chips"] as? JsonArray)?.mapNotNull { elem ->
            val o = elem as? JsonObject ?: return@mapNotNull null
            val title = o.str("title") ?: return@mapNotNull null
            val bid = o.str("browseId")
            val ep = bid?.let { BrowseEndpoint(browseId = it, params = o.str("params")) }
            HomePage.Chip(title = title, endpoint = ep, deselectEndPoint = null)
        }?.takeIf { it.isNotEmpty() }

        val sections = (root["sections"] as? JsonArray)?.mapNotNull { elem ->
            val o = elem as? JsonObject ?: return@mapNotNull null
            val title = o.str("title") ?: return@mapNotNull null
            val bid = o.str("browseId")
            val ep = bid?.let { BrowseEndpoint(browseId = it, params = o.str("params")) }
            val items = (o["items"] as? JsonArray)?.mapNotNull { decodeItem(it as? JsonObject) }.orEmpty()
            if (items.isEmpty()) null else HomePage.Section(
                title = title,
                label = o.str("label"),
                thumbnail = o.str("thumbnail"),
                endpoint = ep,
                items = items,
            )
        }.orEmpty()

        if (sections.isEmpty()) null else HomePage(chips = chips, sections = sections, continuation = null)
    }.getOrNull()

    private fun encodeItem(item: YTItem): JsonObject? = when (item) {
        is SongItem -> buildJsonObject {
            put("type", "song")
            put("id", item.id)
            put("title", item.title)
            put("thumbnail", item.thumbnail)
            put("explicit", item.explicit)
            item.duration?.let { put("duration", it) }
            put("artists", buildJsonArray {
                item.artists.forEach { a ->
                    add(buildJsonObject {
                        put("name", a.name)
                        a.id?.let { put("id", it) }
                    })
                }
            })
            item.album?.let { al ->
                put("albumName", al.name)
                put("albumId", al.id)
            }
            item.endpoint?.playlistId?.let { put("playlistId", it) }
            if (item.isEpisode) put("isEpisode", true)
            item.episodeSubtitle?.let { put("episodeSubtitle", it) }
            item.durationText?.let { put("durationText", it) }
            item.playbackProgressPercent?.let { put("progressPercent", it) }
        }
        is AlbumItem -> buildJsonObject {
            put("type", "album")
            put("browseId", item.browseId)
            put("playlistId", item.playlistId)
            put("title", item.title)
            put("thumbnail", item.thumbnail)
            put("explicit", item.explicit)
            item.year?.let { put("year", it) }
            put("artists", buildJsonArray {
                item.artists.orEmpty().forEach { a ->
                    add(buildJsonObject {
                        put("name", a.name)
                        a.id?.let { put("id", it) }
                    })
                }
            })
        }
        is PlaylistItem -> buildJsonObject {
            put("type", "playlist")
            put("id", item.id)
            put("title", item.title)
            item.thumbnail?.let { put("thumbnail", it) }
            item.author?.let { put("authorName", it.name); it.id?.let { id -> put("authorId", id) } }
            item.songCountText?.let { put("songCount", it) }
            item.playEndpoint?.playlistId?.let { put("playPlaylistId", it) }
            if (item.isPodcast) put("isPodcast", true)
        }
        is ArtistItem -> buildJsonObject {
            put("type", "artist")
            put("id", item.id)
            put("title", item.title)
            item.thumbnail?.let { put("thumbnail", it) }
        }
    }

    private fun decodeItem(o: JsonObject?): YTItem? {
        if (o == null) return null
        return when (o.str("type")) {
            "song" -> {
                val id = o.str("id") ?: return null
                val title = o.str("title") ?: return null
                val thumb = o.str("thumbnail") ?: return null
                val artists = (o["artists"] as? JsonArray)?.mapNotNull { a ->
                    val ao = a as? JsonObject ?: return@mapNotNull null
                    ao.str("name")?.let { Artist(name = it, id = ao.str("id")) }
                }.orEmpty()
                val album = o.str("albumId")?.let { aid ->
                    o.str("albumName")?.let { an -> Album(name = an, id = aid) }
                }
                SongItem(
                    id = id,
                    title = title,
                    artists = artists,
                    album = album,
                    duration = (o["duration"] as? JsonPrimitive)?.intOrNull,
                    thumbnail = thumb,
                    explicit = (o["explicit"] as? JsonPrimitive)?.booleanOrNull == true,
                    endpoint = WatchEndpoint(videoId = id, playlistId = o.str("playlistId")),
                    isEpisode = (o["isEpisode"] as? JsonPrimitive)?.booleanOrNull == true,
                    episodeSubtitle = o.str("episodeSubtitle"),
                    durationText = o.str("durationText"),
                    playbackProgressPercent = (o["progressPercent"] as? JsonPrimitive)?.intOrNull,
                )
            }
            "album" -> {
                val bid = o.str("browseId") ?: return null
                val title = o.str("title") ?: return null
                val thumb = o.str("thumbnail") ?: return null
                val artists = (o["artists"] as? JsonArray)?.mapNotNull { a ->
                    val ao = a as? JsonObject ?: return@mapNotNull null
                    ao.str("name")?.let { Artist(name = it, id = ao.str("id")) }
                }
                AlbumItem(
                    browseId = bid,
                    playlistId = o.str("playlistId").orEmpty(),
                    title = title,
                    artists = artists,
                    year = (o["year"] as? JsonPrimitive)?.intOrNull,
                    thumbnail = thumb,
                    explicit = (o["explicit"] as? JsonPrimitive)?.booleanOrNull == true,
                )
            }
            "playlist" -> {
                val id = o.str("id") ?: return null
                val title = o.str("title") ?: return null
                val author = o.str("authorName")?.let { Artist(name = it, id = o.str("authorId")) }
                val playPid = o.str("playPlaylistId") ?: id
                PlaylistItem(
                    id = id,
                    title = title,
                    author = author,
                    songCountText = o.str("songCount"),
                    thumbnail = o.str("thumbnail"),
                    playEndpoint = WatchEndpoint(playlistId = playPid),
                    shuffleEndpoint = null,
                    radioEndpoint = null,
                    isPodcast = (o["isPodcast"] as? JsonPrimitive)?.booleanOrNull == true,
                )
            }
            "artist" -> {
                val id = o.str("id") ?: return null
                val title = o.str("title") ?: return null
                ArtistItem(
                    id = id,
                    title = title,
                    thumbnail = o.str("thumbnail"),
                    shuffleEndpoint = null,
                    radioEndpoint = null,
                )
            }
            else -> null
        }
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull
}
