/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.utils

import android.content.Context
import com.j.m3play.innertube.models.SongItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class RecognizedTrackEntry(
    val id: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val thumbnailUrl: String? = null,
    val videoId: String? = null,
    val duration: Int? = null,
    val recognizedAt: Long = System.currentTimeMillis(),
)

object RecognitionHistoryStore {
    private const val PREFS_NAME = "m3play_recognition_history"
    private const val KEY_ENTRIES = "entries_v1"
    private const val MAX_ENTRIES = 30

    @Volatile
    private var loaded = false
    private val _items = MutableStateFlow<List<RecognizedTrackEntry>>(emptyList())
    val items: StateFlow<List<RecognizedTrackEntry>> = _items.asStateFlow()

    private fun dedupeKey(title: String, artist: String): String =
        "${title.trim().lowercase()}|${artist.trim().lowercase()}"

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_ENTRIES, null)
            _items.value = if (!raw.isNullOrBlank()) decode(raw) else emptyList()
            loaded = true
        }
    }

    fun record(
        context: Context,
        title: String,
        artist: String,
        album: String? = null,
        thumbnailUrl: String? = null,
        videoId: String? = null,
        duration: Int? = null,
    ) {
        ensureLoaded(context)
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        if (cleanTitle.isEmpty()) return

        val key = dedupeKey(cleanTitle, cleanArtist)
        val existing = _items.value.firstOrNull { dedupeKey(it.title, it.artist) == key }
        val entry = RecognizedTrackEntry(
            id = key,
            title = cleanTitle,
            artist = cleanArtist,
            album = album?.takeIf { it.isNotBlank() } ?: existing?.album,
            thumbnailUrl = thumbnailUrl?.takeIf { it.isNotBlank() } ?: existing?.thumbnailUrl,
            videoId = videoId?.takeIf { it.isNotBlank() } ?: existing?.videoId,
            duration = duration?.takeIf { it > 0 } ?: existing?.duration,
            recognizedAt = System.currentTimeMillis(),
        )
        val updated = (listOf(entry) + _items.value.filterNot { dedupeKey(it.title, it.artist) == key })
            .take(MAX_ENTRIES)
        persist(context, updated)
    }

    fun attachMatchedSong(
        context: Context,
        title: String,
        artist: String,
        song: SongItem,
    ) {
        ensureLoaded(context)
        val key = dedupeKey(title, artist)
        val current = _items.value
        val idx = current.indexOfFirst { dedupeKey(it.title, it.artist) == key }
        if (idx == -1) return
        val old = current[idx]
        val patched = old.copy(
            videoId = song.id,
            thumbnailUrl = old.thumbnailUrl?.takeIf { it.isNotBlank() } ?: song.thumbnail.takeIf { it.isNotBlank() },
            duration = song.duration?.takeIf { it > 0 } ?: old.duration,
        )
        val mutable = current.toMutableList()
        mutable[idx] = patched
        persist(context, mutable)
    }

    fun remove(context: Context, id: String) {
        ensureLoaded(context)
        persist(context, _items.value.filterNot { it.id == id })
    }

    fun clear(context: Context) {
        ensureLoaded(context)
        persist(context, emptyList())
    }

    private fun persist(context: Context, list: List<RecognizedTrackEntry>) {
        _items.value = list
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_ENTRIES, encode(list)).apply()
    }

    private fun encode(list: List<RecognizedTrackEntry>): String {
        val arr = JSONArray()
        list.forEach { e ->
            val obj = JSONObject()
            obj.put("id", e.id)
            obj.put("title", e.title)
            obj.put("artist", e.artist)
            if (e.album != null) obj.put("album", e.album)
            if (e.thumbnailUrl != null) obj.put("thumbnailUrl", e.thumbnailUrl)
            if (e.videoId != null) obj.put("videoId", e.videoId)
            if (e.duration != null) obj.put("duration", e.duration)
            obj.put("recognizedAt", e.recognizedAt)
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun decode(raw: String): List<RecognizedTrackEntry> = runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val title = obj.optString("title")
                val artist = obj.optString("artist")
                if (title.isBlank()) continue
                val id = obj.optString("id").ifBlank { dedupeKey(title, artist) }
                add(
                    RecognizedTrackEntry(
                        id = id,
                        title = title,
                        artist = artist,
                        album = obj.optString("album").takeIf { it.isNotBlank() },
                        thumbnailUrl = obj.optString("thumbnailUrl").takeIf { it.isNotBlank() },
                        videoId = obj.optString("videoId").takeIf { it.isNotBlank() },
                        duration = obj.optInt("duration", -1).takeIf { it > 0 },
                        recognizedAt = obj.optLong("recognizedAt", System.currentTimeMillis()),
                    )
                )
            }
        }
    }.getOrDefault(emptyList())
}
