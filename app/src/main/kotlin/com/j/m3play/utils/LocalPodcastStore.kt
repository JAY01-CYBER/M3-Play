/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.utils

import android.content.Context
import android.util.Xml
import com.j.m3play.innertube.models.Album
import com.j.m3play.innertube.models.Artist
import com.j.m3play.innertube.models.PlaylistItem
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
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

object LocalPodcastStore {
    private const val EPISODES_FILE = "saved_podcast_episodes_v1.json"
    private const val PLAYED_FILE = "played_podcast_episodes_v1.json"
    private const val SHOWS_FILE = "saved_podcast_shows_v1.json"
    private const val RSS_EPISODES_PREFIX = "rss_episodes_"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val initialized = AtomicBoolean(false)

    private val _savedEpisodes = MutableStateFlow<List<SongItem>>(emptyList())
    val savedEpisodes: StateFlow<List<SongItem>> = _savedEpisodes.asStateFlow()

    private val _playedEpisodeIds = MutableStateFlow<Set<String>>(emptySet())
    val playedEpisodeIds: StateFlow<Set<String>> = _playedEpisodeIds.asStateFlow()

    private val _savedShows = MutableStateFlow<List<PlaylistItem>>(emptyList())
    val savedShows: StateFlow<List<PlaylistItem>> = _savedShows.asStateFlow()

    fun init(context: Context) {
        if (!initialized.compareAndSet(false, true)) return
        val appCtx = context.applicationContext
        _savedEpisodes.value = readEpisodes(File(appCtx.filesDir, EPISODES_FILE))
        _playedEpisodeIds.value = readStringSet(File(appCtx.filesDir, PLAYED_FILE))
        _savedShows.value = readShows(File(appCtx.filesDir, SHOWS_FILE))
    }

    fun isSaved(episodeId: String): Boolean = _savedEpisodes.value.any { it.id == episodeId }
    fun isPlayed(episodeId: String): Boolean = episodeId in _playedEpisodeIds.value
    fun isShowSaved(showId: String): Boolean = _savedShows.value.any { it.id == showId }

    @Synchronized
    fun toggle(context: Context, song: SongItem): Boolean {
        val appCtx = context.applicationContext
        init(appCtx)
        val current = _savedEpisodes.value
        val exists = current.any { it.id == song.id }
        val updated = if (exists) {
            current.filterNot { it.id == song.id }
        } else {
            listOf(song.copy(isEpisode = true)) + current.filterNot { it.id == song.id }
        }
        _savedEpisodes.value = updated
        writeEpisodes(File(appCtx.filesDir, EPISODES_FILE), updated)
        return !exists
    }

    @Synchronized
    fun togglePlayed(context: Context, episodeId: String): Boolean {
        val appCtx = context.applicationContext
        init(appCtx)
        val current = _playedEpisodeIds.value
        val nowPlayed = episodeId !in current
        val updated = if (nowPlayed) current + episodeId else current - episodeId
        _playedEpisodeIds.value = updated
        writeStringSet(File(appCtx.filesDir, PLAYED_FILE), updated)
        return nowPlayed
    }

    @Synchronized
    fun setShowSaved(context: Context, show: PlaylistItem, saved: Boolean) {
        val appCtx = context.applicationContext
        init(appCtx)
        val current = _savedShows.value
        val updated = if (saved) {
            listOf(show.copy(isPodcast = true)) + current.filterNot { it.id == show.id }
        } else {
            current.filterNot { it.id == show.id }
        }
        _savedShows.value = updated
        writeShows(File(appCtx.filesDir, SHOWS_FILE), updated)
    }

    @Synchronized
    fun toggleShow(context: Context, show: PlaylistItem): Boolean {
        val nowSaved = !isShowSaved(show.id)
        setShowSaved(context, show, nowSaved)
        return nowSaved
    }

    fun getRssShow(context: Context, showId: String): Pair<PlaylistItem, List<SongItem>>? {
        init(context.applicationContext)
        val show = _savedShows.value.firstOrNull { it.id == showId } ?: return null
        val eps = readEpisodes(rssEpisodesFile(context.applicationContext, showId))
        return show to eps
    }

    fun addRssFeed(context: Context, rawUrl: String): Result<PlaylistItem> = runCatching {
        val url = rawUrl.trim()
        require(url.startsWith("http://") || url.startsWith("https://")) { "Enter a valid http(s) RSS URL" }
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", "M3Play/1.0")
        }
        val xmlText = conn.inputStream.bufferedReader().use { it.readText() }
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(StringReader(xmlText))
        }

        val showId = "rss_${url.hashCode().toUInt().toString(16)}"
        var inItem = false
        var inImage = false
        var showTitle = ""
        var showAuthor = ""
        var showDesc = ""
        var showThumb = ""

        var itemTitle = ""
        var itemAudioUrl = ""
        var itemThumb = ""
        var itemPubDate = ""
        var itemDuration = ""
        val episodes = mutableListOf<SongItem>()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.orEmpty().lowercase()
                    when (tag) {
                        "item" -> {
                            inItem = true
                            itemTitle = ""
                            itemAudioUrl = ""
                            itemThumb = ""
                            itemPubDate = ""
                            itemDuration = ""
                        }
                        "image" -> if (!inItem) inImage = true
                        "enclosure" -> if (inItem) {
                            val encUrl = parser.getAttributeValue(null, "url").orEmpty()
                            if (encUrl.isNotBlank()) itemAudioUrl = encUrl
                        }
                        "itunes:image" -> {
                            val href = parser.getAttributeValue(null, "href").orEmpty()
                            if (href.isNotBlank()) {
                                if (inItem) itemThumb = href else if (showThumb.isBlank()) showThumb = href
                            }
                        }
                        "title" -> {
                            val txt = runCatching { parser.nextText() }.getOrDefault("").trim()
                            if (inItem) {
                                if (itemTitle.isBlank()) itemTitle = txt
                            } else if (!inImage && showTitle.isBlank()) {
                                showTitle = txt
                            }
                        }
                        "url" -> if (inImage && showThumb.isBlank()) {
                            showThumb = runCatching { parser.nextText() }.getOrDefault("").trim()
                        }
                        "itunes:author", "author", "managingeditor" -> if (!inItem && showAuthor.isBlank()) {
                            showAuthor = runCatching { parser.nextText() }.getOrDefault("").trim()
                        }
                        "description", "itunes:summary" -> if (!inItem && showDesc.isBlank()) {
                            showDesc = runCatching { parser.nextText() }.getOrDefault("")
                                .replace(Regex("<[^>]*>"), " ")
                                .replace(Regex("""\s+"""), " ")
                                .trim()
                                .take(280)
                        }
                        "pubdate" -> if (inItem && itemPubDate.isBlank()) {
                            itemPubDate = runCatching { parser.nextText() }.getOrDefault("").trim().take(16)
                        }
                        "itunes:duration" -> if (inItem && itemDuration.isBlank()) {
                            itemDuration = runCatching { parser.nextText() }.getOrDefault("").trim()
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name.orEmpty().lowercase()
                    if (tag == "image") inImage = false
                    if (tag == "item" && inItem) {
                        inItem = false
                        if (itemTitle.isNotBlank() && itemAudioUrl.isNotBlank()) {
                            episodes.add(
                                SongItem(
                                    id = itemAudioUrl,
                                    title = itemTitle,
                                    artists = if (showAuthor.isNotBlank()) listOf(Artist(showAuthor, null)) else emptyList(),
                                    album = Album(name = showTitle.ifBlank { "RSS Podcast" }, id = showId),
                                    duration = null,
                                    thumbnail = itemThumb.ifBlank { showThumb },
                                    explicit = false,
                                    endpoint = WatchEndpoint(videoId = itemAudioUrl),
                                    isEpisode = true,
                                    episodeSubtitle = itemPubDate.takeIf { it.isNotBlank() },
                                    durationText = itemDuration.takeIf { it.isNotBlank() },
                                )
                            )
                        }
                    }
                }
            }
            event = parser.next()
        }

        require(showTitle.isNotBlank() || episodes.isNotEmpty()) { "Invalid RSS podcast feed" }
        val show = PlaylistItem(
            id = showId,
            title = showTitle.ifBlank { "RSS Podcast" },
            author = showAuthor.takeIf { it.isNotBlank() }?.let { Artist(name = it, id = null) },
            songCountText = "${episodes.size} episodes",
            thumbnail = showThumb.takeIf { it.isNotBlank() },
            playEndpoint = null,
            shuffleEndpoint = null,
            radioEndpoint = null,
            isPodcast = true,
            description = showDesc.takeIf { it.isNotBlank() },
        )
        val appCtx = context.applicationContext
        writeEpisodes(rssEpisodesFile(appCtx, showId), episodes)
        setShowSaved(appCtx, show, true)
        show
    }

    private fun rssEpisodesFile(context: Context, showId: String): File =
        File(context.filesDir, "${RSS_EPISODES_PREFIX}${showId}.json")

    @Synchronized
    private fun writeAtomic(file: File, content: String) {
        runCatching {
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(content)
            if (!tmp.renameTo(file)) {
                file.writeText(content)
                tmp.delete()
            }
        }
    }

    private fun writeStringSet(file: File, items: Set<String>) {
        val arr = buildJsonArray { items.forEach { add(JsonPrimitive(it)) } }
        writeAtomic(file, arr.toString())
    }

    private fun readStringSet(file: File): Set<String> = runCatching {
        if (!file.exists()) return emptySet()
        val arr = json.parseToJsonElement(file.readText()) as? JsonArray ?: return emptySet()
        arr.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.toSet()
    }.getOrDefault(emptySet())

    private fun writeShows(file: File, shows: List<PlaylistItem>) {
        val arr = buildJsonArray {
            shows.forEach { s ->
                add(buildJsonObject {
                    put("id", s.id)
                    put("title", s.title)
                    s.author?.name?.let { put("authorName", it) }
                    s.author?.id?.let { put("authorId", it) }
                    s.songCountText?.let { put("songCountText", it) }
                    s.thumbnail?.let { put("thumbnail", it) }
                    s.description?.let { put("description", it) }
                })
            }
        }
        writeAtomic(file, arr.toString())
    }

    private fun readShows(file: File): List<PlaylistItem> = runCatching {
        if (!file.exists()) return emptyList()
        val arr = json.parseToJsonElement(file.readText()) as? JsonArray ?: return emptyList()
        arr.mapNotNull { elem ->
            val o = elem as? JsonObject ?: return@mapNotNull null
            val id = o.str("id") ?: return@mapNotNull null
            val title = o.str("title") ?: return@mapNotNull null
            PlaylistItem(
                id = id,
                title = title,
                author = o.str("authorName")?.let { Artist(name = it, id = o.str("authorId")) },
                songCountText = o.str("songCountText"),
                thumbnail = o.str("thumbnail"),
                playEndpoint = WatchEndpoint(playlistId = id),
                shuffleEndpoint = null,
                radioEndpoint = null,
                isPodcast = true,
                description = o.str("description"),
            )
        }
    }.getOrDefault(emptyList())

    private fun writeEpisodes(file: File, episodes: List<SongItem>) {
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
        writeAtomic(file, arr.toString())
    }

    private fun readEpisodes(file: File): List<SongItem> = runCatching {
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
