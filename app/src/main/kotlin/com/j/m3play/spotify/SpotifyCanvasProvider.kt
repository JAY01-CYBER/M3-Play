/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.spotify

import com.j.m3play.canvas.CanvasArtwork
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.content.TextContent
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.ByteArrayOutputStream

class CanvasLookupUnavailable(
    message: String? = null,
    cause: Throwable? = null,
) : Exception(message, cause)

object SpotifyCanvasProvider {
    private const val SEARCH_URL = "https://api.spotify.com/v1/search"
    private const val PATHFINDER_URL = "https://api-partner.spotify.com/pathfinder/v2/query"
    private const val CANVAS_URL = "https://spclient.wg.spotify.com/canvaz-cache/v0/canvases"
    private const val SEARCH_OPERATION = "searchDesktop"
    private const val SPOTIFY_APP_UA = "Spotify/9.0.34.593 iOS/18.4 (iPhone15,3)"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val client by lazy {
        HttpClient(OkHttp) {
            install(HttpTimeout) {
                connectTimeoutMillis = 8_000
                requestTimeoutMillis = 12_000
                socketTimeoutMillis = 12_000
            }
            expectSuccess = false
        }
    }
    private val CANVAS_URL_REGEX = Regex("""https://[^"'\s\u0000-\u001f]+\.cnvs\.mp4""")

    private inline fun <T> runSuspend(block: () -> T): T? =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

    suspend fun getBySongArtist(
        song: String,
        artist: String,
        accessToken: String? = null,
        clientToken: String? = null,
    ): CanvasArtwork? {
        val token = accessToken?.takeIf { it.isNotBlank() }
            ?: Spotify.accessToken?.takeIf { it.isNotBlank() }
            ?: return null

        val matched = resolveTrackUri(song, artist, token, clientToken) ?: return null
        val canvasUrl = fetchCanvasUrl(matched.uri, token, clientToken) ?: return null
        return CanvasArtwork(
            name = matched.name ?: song,
            artist = matched.artist ?: artist,
            animated = canvasUrl,
            videoUrl = canvasUrl,
        )
    }

    private data class ResolvedTrack(val uri: String, val name: String?, val artist: String?)

    private suspend fun resolveTrackUri(
        song: String,
        artist: String,
        token: String,
        clientToken: String?,
    ): ResolvedTrack? =
        searchViaPathfinder(song, artist, token, clientToken)
            ?: searchViaRest(song, artist, token, clientToken)

    private fun searchHashes(): List<String> {
        val primary = runCatching { SpotifyHashProvider.getHash(SEARCH_OPERATION) }.getOrNull()
            ?: return emptyList()
        val previous = SpotifyHashProvider.getPreviousHash(SEARCH_OPERATION)
        return if (previous != null && previous != primary) listOf(primary, previous) else listOf(primary)
    }

    private suspend fun searchViaPathfinder(
        song: String,
        artist: String,
        token: String,
        clientToken: String?,
    ): ResolvedTrack? {
        val variables = buildJsonObject {
            put("searchTerm", "$song $artist")
            put("offset", 0)
            put("limit", 10)
            put("numberOfTopResults", 5)
            put("includeAudiobooks", false)
            put("includeArtistHasConcertsField", false)
            put("includePreReleases", false)
            put("includeLocalConcertsField", false)
            put("includeAuthors", false)
        }

        for (sha256Hash in searchHashes()) {
            val body = buildJsonObject {
                put("variables", variables)
                put("operationName", SEARCH_OPERATION)
                putJsonObject("extensions") {
                    putJsonObject("persistedQuery") {
                        put("version", 1)
                        put("sha256Hash", sha256Hash)
                    }
                }
            }.toString()

            val response = runSuspend {
                client.post(PATHFINDER_URL) {
                    header("Authorization", "Bearer $token")
                    clientToken?.let { header("Client-Token", it) }
                    header("App-platform", "WebPlayer")
                    header("User-Agent", SPOTIFY_APP_UA)
                    header("Accept", "application/json")
                    setBody(
                        TextContent(
                            body,
                            ContentType.Application.Json.withParameter("charset", "UTF-8"),
                        ),
                    )
                }
            } ?: continue
            if (response.status.value !in 200..299) {
                throwUnavailableForTransient(response.status.value)
                continue
            }
            val text = runSuspend { response.bodyAsText() } ?: continue
            findTrackUri(text, song, artist)?.let { return it }
        }
        return null
    }

    private fun findTrackUri(body: String, song: String, artist: String): ResolvedTrack? = runCatching {
        val items = json.parseToJsonElement(body).jsonObject["data"]?.jsonObject
            ?.get("searchV2")?.jsonObject
            ?.get("tracksV2")?.jsonObject
            ?.get("items")?.jsonArray
            ?: return@runCatching null

        var fallback: ResolvedTrack? = null
        for (element in items) {
            val wrapper = element.jsonObject["item"]?.jsonObject ?: continue
            val data = wrapper["data"]?.jsonObject ?: continue
            val uri = data["uri"]?.jsonPrimitive?.contentOrNull
                ?: wrapper["_uri"]?.jsonPrimitive?.contentOrNull
                ?: wrapper["uri"]?.jsonPrimitive?.contentOrNull
                ?: data["id"]?.jsonPrimitive?.contentOrNull?.let { "spotify:track:$it" }
                ?: continue
            val name = data["name"]?.jsonPrimitive?.contentOrNull ?: continue
            val artistNames = data["artists"]?.jsonObject?.get("items")?.jsonArray
                ?.mapNotNull { it.jsonObject["profile"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull }
                .orEmpty()
            val candidate = ResolvedTrack(uri, name, artistNames.firstOrNull())
            if (fallback == null) fallback = candidate
            val titleMatches = name.contains(song, ignoreCase = true) || song.contains(name, ignoreCase = true)
            val artistMatches = artistNames.isEmpty() || artistNames.any {
                it.contains(artist, ignoreCase = true) || artist.contains(it, ignoreCase = true)
            }
            if (titleMatches && artistMatches) return@runCatching candidate
        }
        fallback
    }.getOrNull()

    private suspend fun searchViaRest(
        song: String,
        artist: String,
        token: String,
        clientToken: String?,
    ): ResolvedTrack? {
        val response = runSuspend {
            client.get(SEARCH_URL) {
                header("Authorization", "Bearer $token")
                clientToken?.let { header("Client-Token", it) }
                header("User-Agent", SPOTIFY_APP_UA)
                parameter("q", "$song $artist")
                parameter("type", "track")
                parameter("limit", "10")
            }
        } ?: return null
        if (response.status.value !in 200..299) {
            throwUnavailableForTransient(response.status.value)
            return null
        }
        val body = runSuspend { response.bodyAsText() } ?: return null

        return runCatching {
            val tracks = json.parseToJsonElement(body).jsonObject["tracks"]?.jsonObject?.get("items")
                ?.jsonArray.orEmpty()
            for (item in tracks) {
                val track = item.jsonObject
                val title = track["name"]?.jsonPrimitive?.contentOrNull ?: continue
                val artists = track["artists"]?.jsonArray
                    ?.mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull }.orEmpty()
                if (!title.contains(song, true) || artists.none { it.contains(artist, true) }) continue
                val uri = track["uri"]?.jsonPrimitive?.contentOrNull ?: continue
                return@runCatching ResolvedTrack(uri, title, artists.firstOrNull())
            }
            null
        }.getOrNull()
    }

    private data class CanvasHit(val url: String, val trackUri: String?)

    private suspend fun fetchCanvasUrl(trackUri: String, token: String, clientToken: String?): String? {
        val requestBytes = encodeEntityCanvazRequest(trackUri)
        val response = runSuspend {
            client.post(CANVAS_URL) {
                header("Authorization", "Bearer $token")
                clientToken?.let { header("Client-Token", it) }
                header("Accept", "application/protobuf")
                header("Accept-Language", "en")
                header("Content-Type", "application/protobuf")
                header("User-Agent", SPOTIFY_APP_UA)
                setBody(requestBytes)
            }
        } ?: return null
        if (response.status.value !in 200..299) {
            throwUnavailableForTransient(response.status.value)
            return null
        }
        val bytes = runSuspend { response.body<ByteArray>() } ?: return null

        val hits = decodeCanvasResponse(bytes)
        hits.firstOrNull { it.trackUri == trackUri }?.let { return it.url }
        if (hits.any { !it.trackUri.isNullOrBlank() }) return null
        hits.firstOrNull()?.url?.let { return it }
        return CANVAS_URL_REGEX.findAll(String(bytes, Charsets.ISO_8859_1))
            .map { it.value }
            .distinct()
            .singleOrNull()
    }

    private fun throwUnavailableForTransient(statusCode: Int) {
        if (statusCode == 429 || statusCode in 500..599) {
            throw CanvasLookupUnavailable("Spotify answered HTTP $statusCode")
        }
    }

    private fun writeVarint(out: ByteArrayOutputStream, value: Int) {
        var v = value
        while ((v and 0x7F.inv()) != 0) {
            out.write((v and 0x7F) or 0x80)
            v = v ushr 7
        }
        out.write(v and 0x7F)
    }

    private fun encodeEntityCanvazRequest(trackUri: String): ByteArray {
        val uriBytes = trackUri.toByteArray(Charsets.UTF_8)
        val entity = ByteArrayOutputStream().apply {
            write(0x0A)
            writeVarint(this, uriBytes.size)
            write(uriBytes)
        }.toByteArray()
        return ByteArrayOutputStream().apply {
            write(0x0A)
            writeVarint(this, entity.size)
            write(entity)
        }.toByteArray()
    }

    private class WireReader(private val data: ByteArray, private var pos: Int = 0, private val end: Int = data.size) {
        val hasMore: Boolean get() = pos < end

        fun readVarint(): Long {
            var result = 0L
            var shift = 0
            while (pos < end && shift < 64) {
                val b = data[pos++].toInt() and 0xFF
                result = result or ((b and 0x7F).toLong() shl shift)
                if ((b and 0x80) == 0) return result
                shift += 7
            }
            return result
        }

        fun readBytes(): ByteArray {
            val len = readVarint().toInt().coerceAtLeast(0)
            val safeEnd = (pos + len).coerceAtMost(end)
            val slice = data.copyOfRange(pos, safeEnd)
            pos = safeEnd
            return slice
        }

        fun skipField(wireType: Int) {
            when (wireType) {
                0 -> readVarint()
                1 -> pos = (pos + 8).coerceAtMost(end)
                2 -> {
                    val len = readVarint().toInt().coerceAtLeast(0)
                    pos = (pos + len).coerceAtMost(end)
                }
                5 -> pos = (pos + 4).coerceAtMost(end)
                else -> pos = end
            }
        }
    }

    private fun decodeCanvasResponse(bytes: ByteArray): List<CanvasHit> = runCatching {
        val parsed = mutableListOf<CanvasHit>()
        val outer = WireReader(bytes)
        while (outer.hasMore) {
            val tag = outer.readVarint().toInt()
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07
            if (fieldNum != 1 || wireType != 2) {
                outer.skipField(wireType)
                continue
            }
            val inner = WireReader(outer.readBytes())
            var canvasUrl: String? = null
            var canvasTrackUri: String? = null
            while (inner.hasMore) {
                val cTag = inner.readVarint().toInt()
                val cField = cTag ushr 3
                val cWire = cTag and 0x07
                when {
                    cField == 2 && cWire == 2 -> canvasUrl = String(inner.readBytes(), Charsets.UTF_8)
                    cField == 5 && cWire == 2 -> canvasTrackUri = String(inner.readBytes(), Charsets.UTF_8)
                    else -> inner.skipField(cWire)
                }
            }
            if (!canvasUrl.isNullOrBlank()) {
                parsed += CanvasHit(canvasUrl, canvasTrackUri)
            }
        }
        parsed
    }.getOrElse { emptyList() }
}
