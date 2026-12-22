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
import com.j.m3play.innertube.models.PlaylistItem
import com.j.m3play.innertube.models.SongItem
import com.j.m3play.innertube.models.WatchEndpoint
import com.j.m3play.innertube.models.YTItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

object RecentSearchItemsStore {
    private const val PREFS_NAME = "m3play_recent_search_items"
    private const val KEY_ITEMS = "items_v1"
    private const val MAX_ITEMS = 12

    @Volatile
    private var loaded = false
    private val _items = MutableStateFlow<List<YTItem>>(emptyList())
    val items: StateFlow<List<YTItem>> = _items.asStateFlow()

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_ITEMS, null)
            _items.value = if (!raw.isNullOrBlank()) decode(raw) else emptyList()
            loaded = true
        }
    }

    fun add(context: Context, item: YTItem) {
        ensureLoaded(context)
        val updated = (listOf(item) + _items.value.filterNot { it.id == item.id }).take(MAX_ITEMS)
        persist(context, updated)
    }

    fun remove(context: Context, itemId: String) {
        ensureLoaded(context)
        persist(context, _items.value.filterNot { it.id == itemId })
    }

    fun clear(context: Context) {
        ensureLoaded(context)
        persist(context, emptyList())
    }

    private fun persist(context: Context, list: List<YTItem>) {
        _items.value = list
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_ITEMS, encode(list)).apply()
    }

    private fun encode(list: List<YTItem>): String {
        val arr = JSONArray()
        list.forEach { item ->
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("title", item.title)
            obj.put("thumbnail", item.thumbnail)
            obj.put("explicit", item.explicit)
            when (item) {
                is SongItem -> {
                    obj.put("type", "song")
                    obj.put("duration", item.duration ?: -1)
                    obj.put("isEpisode", item.isEpisode)
                    item.album?.let { alb ->
                        obj.put("albumName", alb.name)
                        obj.put("albumId", alb.id)
                    }
                    val artistsArr = JSONArray()
                    item.artists.forEach { a ->
                        artistsArr.put(JSONObject().apply {
                            put("name", a.name)
                            if (a.id != null) put("id", a.id)
                        })
                    }
                    obj.put("artists", artistsArr)
                }
                is AlbumItem -> {
                    obj.put("type", "album")
                    obj.put("browseId", item.browseId)
                    obj.put("playlistId", item.playlistId)
                    obj.put("year", item.year ?: -1)
                    val artistsArr = JSONArray()
                    item.artists.orEmpty().forEach { a ->
                        artistsArr.put(JSONObject().apply {
                            put("name", a.name)
                            if (a.id != null) put("id", a.id)
                        })
                    }
                    obj.put("artists", artistsArr)
                }
                is ArtistItem -> {
                    obj.put("type", "artist")
                    item.shuffleEndpoint?.playlistId?.let { obj.put("shufflePlaylistId", it) }
                    item.radioEndpoint?.playlistId?.let { obj.put("radioPlaylistId", it) }
                }
                is PlaylistItem -> {
                    obj.put("type", "playlist")
                    item.author?.let { a ->
                        obj.put("authorName", a.name)
                        if (a.id != null) obj.put("authorId", a.id)
                    }
                    if (item.songCountText != null) obj.put("songCountText", item.songCountText)
                    obj.put("isPodcast", item.isPodcast)
                }
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun decode(raw: String): List<YTItem> = runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val type = obj.optString("type")
                val id = obj.optString("id")
                val title = obj.optString("title")
                val thumbnail = obj.optString("thumbnail")
                if (id.isBlank() || title.isBlank()) continue
                val explicit = obj.optBoolean("explicit", false)

                fun parseArtists(): List<Artist> {
                    val aArr = obj.optJSONArray("artists") ?: return emptyList()
                    return buildList {
                        for (j in 0 until aArr.length()) {
                            val ao = aArr.optJSONObject(j) ?: continue
                            val name = ao.optString("name")
                            if (name.isNotBlank()) {
                                add(Artist(name = name, id = ao.optString("id").takeIf { it.isNotBlank() }))
                            }
                        }
                    }
                }

                when (type) {
                    "song" -> {
                        val dur = obj.optInt("duration", -1).takeIf { it > 0 }
                        val albName = obj.optString("albumName").takeIf { it.isNotBlank() }
                        val albId = obj.optString("albumId").takeIf { it.isNotBlank() }
                        add(
                            SongItem(
                                id = id,
                                title = title,
                                artists = parseArtists(),
                                album = if (albName != null && albId != null) Album(name = albName, id = albId) else null,
                                duration = dur,
                                thumbnail = thumbnail,
                                explicit = explicit,
                                endpoint = WatchEndpoint(videoId = id),
                                isEpisode = obj.optBoolean("isEpisode", false),
                            )
                        )
                    }
                    "album" -> {
                        val browseId = obj.optString("browseId").ifBlank { id }
                        val year = obj.optInt("year", -1).takeIf { it > 0 }
                        add(
                            AlbumItem(
                                browseId = browseId,
                                playlistId = obj.optString("playlistId"),
                                title = title,
                                artists = parseArtists(),
                                year = year,
                                thumbnail = thumbnail,
                                explicit = explicit,
                            )
                        )
                    }
                    "artist" -> {
                        val shufflePid = obj.optString("shufflePlaylistId").takeIf { it.isNotBlank() }
                        val radioPid = obj.optString("radioPlaylistId").takeIf { it.isNotBlank() }
                        add(
                            ArtistItem(
                                id = id,
                                title = title,
                                thumbnail = thumbnail,
                                shuffleEndpoint = shufflePid?.let { WatchEndpoint(playlistId = it) },
                                radioEndpoint = radioPid?.let { WatchEndpoint(playlistId = it) },
                            )
                        )
                    }
                    "playlist" -> {
                        val authorName = obj.optString("authorName").takeIf { it.isNotBlank() }
                        val authorId = obj.optString("authorId").takeIf { it.isNotBlank() }
                        add(
                            PlaylistItem(
                                id = id,
                                title = title,
                                author = authorName?.let { Artist(name = it, id = authorId) },
                                songCountText = obj.optString("songCountText").takeIf { it.isNotBlank() },
                                thumbnail = thumbnail,
                                playEndpoint = WatchEndpoint(playlistId = id),
                                shuffleEndpoint = null,
                                radioEndpoint = null,
                                isPodcast = obj.optBoolean("isPodcast", false),
                            )
                        )
                    }
                }
            }
        }
    }.getOrDefault(emptyList())
}
