/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.utils

import android.content.Context
import com.j.m3play.innertube.models.Album
import com.j.m3play.innertube.models.Artist
import com.j.m3play.innertube.models.SongItem
import com.j.m3play.innertube.models.WatchEndpoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

object LocalPodcastStore {
    private const val STORE_FILE = "saved_podcast_episodes_v1.json"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val initialized = AtomicBoolean(false)

    private val _savedEpisodes = MutableStateFlow<List<SongItem>>(emptyList())
    val savedEpisodes: StateFlow<List<SongItem>> = _savedEpisodes.asStateFlow()

    fun init(context: Context) {
        if (!initialized.compareAndSet(false, true)) return
        _savedEpisodes.value = readFromDisk(context.applicationContext)
    }

    fun isSaved(episodeId: String): Boolean =
        _savedEpisodes.value.any { it.id == episodeId }

    @Synchronized
    fun toggle(context: Context, song: SongItem): Boolean {
        val appCtx = context.applicationContext
        init(appCtx)
        val current = _savedEpisodes.value
        val exists = current.any { it.id == song.id }
        val updated = if (exists) {
            current.filterNot { it.id == song.id }
        } else {
            val normalized = song.copy(isEpisode = true)
            listOf(normalized) + current.filterNot { it.id == song.id }
        }
        _savedEpisodes.value = updated
        writeToDisk(appCtx, updated)
        return !exists
    }

    @Synchronized
    private fun writeToDisk(context: Context, episodes: List<SongItem>) {
        runCatching {
            val arr = buildJsonArray {
                episodes.forEach { item ->
                    add(buildJsonObject {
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
                        item.setVideoId?.let { put("setVideoId", it) }
                        item.episodeSubtitle?.let { put("episodeSubtitle", it) }
                        item.durationText?.let { put("durationText", it) }
                        item.playbackProgressPercent?.let { put("progressPercent", it) }
                    })
                }
            }
            val file = File(context.filesDir, STORE_FILE)
            val tmp = File(context.filesDir, "$STORE_FILE.tmp")
            tmp.writeText(arr.toString())
            if (!tmp.renameTo(file)) {
                file.writeText(tmp.readText())
                tmp.delete()
            }
        }
    }

    @Synchronized
    private fun readFromDisk(context: Context): List<SongItem> = runCatching {
        val file = File(context.filesDir, STORE_FILE)
        if (!file.exists()) return emptyList()
        val arr = json.parseToJsonElement(file.readText()) as? JsonArray ?: return emptyList()
        arr.mapNotNull { elem ->
            val o = elem as? JsonObject ?: return@mapNotNull null
            val id = o.str("id") ?: return@mapNotNull null
            val title = o.str("title") ?: return@mapNotNull null
            val thumb = o.str("thumbnail").orEmpty()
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
                setVideoId = o.str("setVideoId"),
                isEpisode = true,
                episodeSubtitle = o.str("episodeSubtitle"),
                durationText = o.str("durationText"),
                playbackProgressPercent = (o["progressPercent"] as? JsonPrimitive)?.intOrNull,
            )
        }
    }.getOrDefault(emptyList())

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull
}
