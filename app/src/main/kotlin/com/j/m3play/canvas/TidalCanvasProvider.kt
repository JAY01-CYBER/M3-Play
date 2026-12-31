/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.canvas

import com.j.m3play.spotify.CanvasLookupUnavailable
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object TidalCanvasProvider {
    private const val BASE_URL = "https://api.tidal.com/v1/"
    private const val TIDAL_TOKEN = "vNVdglQOjFJJGG2U"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }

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

    private data class CacheEntry(val value: CanvasArtwork?, val expiresAtMs: Long)
    private val cache = ConcurrentHashMap<String, CacheEntry>()
    private const val CACHE_TTL_MS = 1000L * 60L * 60L * 12L

    private val countryCode by lazy {
        val country = Locale.getDefault().country
        if (country.length == 2) country.uppercase(Locale.ROOT) else "US"
    }

    suspend fun getBySongArtist(song: String, artist: String, album: String? = null): CanvasArtwork? {
        if (song.isBlank() || artist.isBlank()) return null
        val key = "$song|$artist|${album ?: ""}".lowercase(Locale.ROOT)
        cache[key]?.takeIf { it.expiresAtMs > System.currentTimeMillis() }?.let { return it.value }

        val query = if (!album.isNullOrBlank()) "$album $artist $song" else "$artist $song"
        val result = searchOnTidal(query, "TRACKS", song, artist)
        if (result != null) {
            if (cache.size > 256) cache.clear()
            cache[key] = CacheEntry(result, System.currentTimeMillis() + CACHE_TTL_MS)
        }
        return result
    }

    private suspend fun searchOnTidal(
        query: String,
        types: String,
        songValidation: String?,
        artistValidation: String?,
    ): CanvasArtwork? {
        try {
            val response = client.get("${BASE_URL}search") {
                header("X-Tidal-Token", TIDAL_TOKEN)
                parameter("query", query)
                parameter("limit", "10")
                parameter("types", types)
                parameter("countryCode", countryCode)
            }
            if (response.status != HttpStatusCode.OK) {
                throw CanvasLookupUnavailable("Tidal answered HTTP ${response.status.value}")
            }

            val root = json.parseToJsonElement(response.bodyAsText()).jsonObject
            val items = findSearchSection(root, types.lowercase(Locale.ROOT))
                ?.jsonObject?.get("items")?.jsonArray ?: return null

            for (item in items) {
                val obj = item.jsonObject
                val resultTitle = obj["title"]?.jsonPrimitive?.contentOrNull
                if (songValidation != null && resultTitle != null && !resultTitle.contains(songValidation, true)) continue

                val artists = obj["artists"]?.jsonArray
                val primaryArtist = obj["artist"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
                    ?: artists?.firstOrNull()?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
                val creditedArtists = buildList {
                    primaryArtist?.let { add(it) }
                    artists?.forEach { credited ->
                        credited.jsonObject["name"]?.jsonPrimitive?.contentOrNull?.let { add(it) }
                    }
                }
                if (!artistValidation.isNullOrBlank() &&
                    creditedArtists.none { it.contains(artistValidation, true) }
                ) continue

                val albumObj = if (types == "TRACKS") obj["album"]?.jsonObject else obj
                val videoCover = albumObj?.get("videoCover")?.jsonPrimitive?.contentOrNull
                if (!videoCover.isNullOrBlank()) {
                    formatVideoUrl(videoCover)?.let { videoUrl ->
                        return CanvasArtwork(
                            name = resultTitle ?: songValidation,
                            artist = primaryArtist ?: artistValidation,
                            animated = videoUrl,
                            videoUrl = videoUrl,
                            albumName = albumObj?.get("title")?.jsonPrimitive?.contentOrNull,
                        )
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: CanvasLookupUnavailable) {
            throw e
        } catch (e: Exception) {
            throw CanvasLookupUnavailable("Tidal lookup failed", e)
        }
        return null
    }

    private fun findSearchSection(source: JsonElement, key: String): JsonElement? {
        if (source is JsonObject) {
            if (source.containsKey("items") && source["items"] is JsonArray) return source
            if (source.containsKey(key)) return findSearchSection(source[key]!!, key)
            for (value in source.values) {
                findSearchSection(value, key)?.let { return it }
            }
        } else if (source is JsonArray) {
            for (element in source) {
                findSearchSection(element, key)?.let { return it }
            }
        }
        return null
    }

    private fun formatVideoUrl(id: String): String? {
        val parts = id.split("-")
        if (parts.size != 5) return null
        return "https://resources.tidal.com/videos/${parts[0]}/${parts[1]}/${parts[2]}/${parts[3]}/${parts[4]}/1280x1280.mp4"
    }
}
