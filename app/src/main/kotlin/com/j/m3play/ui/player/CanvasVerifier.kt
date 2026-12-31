/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.ui.player

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections
import java.util.Locale

internal enum class CanvasMatch {
    MATCHED,
    UNVERIFIED,
    MISMATCH,
}

enum class CanvasUrlHealth {
    UNKNOWN,
    PLAYABLE,
    UNPLAYABLE,
}

data class CanvasProbe(
    val health: CanvasUrlHealth,
    val contentLengthBytes: Long? = null,
)

internal object CanvasVerifier {
    private const val TITLE_THRESHOLD = 0.55f
    private const val ARTIST_THRESHOLD = 0.35f
    private const val PLAYABLE_TTL_MS = 6L * 60L * 60L * 1000L
    private const val UNPLAYABLE_TTL_MS = 5L * 60L * 1000L
    private const val HEALTH_LIMIT = 256
    private const val PROBE_CONNECT_TIMEOUT_MS = 3_000
    private const val PROBE_READ_TIMEOUT_MS = 4_000

    private val stopWords = setOf(
        "the", "a", "an", "of", "and", "to", "in", "on", "for", "with",
        "feat", "ft", "featuring", "prod", "by", "official", "video",
        "audio", "lyrics", "visualizer",
    )

    private data class HealthEntry(
        val health: CanvasUrlHealth,
        val expiresAtMillis: Long,
        val contentLengthBytes: Long? = null,
    )

    private val healthCache = Collections.synchronizedMap(LinkedHashMap<String, HealthEntry>())

    fun match(
        songTitle: String,
        artistName: String,
        answerTitle: String?,
        answerArtist: String?,
        alternativeTitle: String? = null,
    ): CanvasMatch {
        val ansName = answerTitle.orEmpty().trim()
        val ansArtist = answerArtist.orEmpty().trim()
        if (ansName.isBlank() && ansArtist.isBlank()) return CanvasMatch.UNVERIFIED

        val titleOk = if (ansName.isBlank()) true else {
            overlap(songTitle, ansName) >= TITLE_THRESHOLD ||
                (!alternativeTitle.isNullOrBlank() && overlap(alternativeTitle, ansName) >= TITLE_THRESHOLD)
        }
        val artistOk = if (ansArtist.isBlank() || artistName.isBlank()) true else {
            overlap(artistName, ansArtist) >= ARTIST_THRESHOLD
        }
        return if (titleOk && artistOk) CanvasMatch.MATCHED else CanvasMatch.MISMATCH
    }

    fun health(url: String): CanvasUrlHealth {
        val entry = synchronized(healthCache) { healthCache[url] } ?: return CanvasUrlHealth.UNKNOWN
        if (entry.expiresAtMillis > System.currentTimeMillis()) return entry.health
        synchronized(healthCache) { healthCache.remove(url) }
        return CanvasUrlHealth.UNKNOWN
    }

    fun contentLength(url: String): Long? {
        val entry = synchronized(healthCache) { healthCache[url] } ?: return null
        return if (entry.expiresAtMillis > System.currentTimeMillis()) entry.contentLengthBytes else null
    }

    fun markUnplayable(url: String) {
        recordHealth(url, CanvasUrlHealth.UNPLAYABLE, null)
    }

    fun markPlayable(url: String, bytes: Long? = null) {
        recordHealth(url, CanvasUrlHealth.PLAYABLE, bytes)
    }

    suspend fun probe(url: String): CanvasProbe = withContext(Dispatchers.IO) {
        val existing = synchronized(healthCache) { healthCache[url] }
        if (existing != null && existing.expiresAtMillis > System.currentTimeMillis()) {
            return@withContext CanvasProbe(existing.health, existing.contentLengthBytes)
        }
        val result = runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = PROBE_CONNECT_TIMEOUT_MS
                readTimeout = PROBE_READ_TIMEOUT_MS
                instanceFollowRedirects = true
            }
            try {
                val code = conn.responseCode
                val len = conn.contentLengthLong.takeIf { it > 0L }
                val cType = conn.contentType.orEmpty().lowercase(Locale.ROOT)
                val looksPlayable = code in 200..299 &&
                    (cType.isBlank() || cType.contains("video") || cType.contains("mpegurl") || cType.contains("octet-stream"))
                if (looksPlayable) CanvasProbe(CanvasUrlHealth.PLAYABLE, len)
                else if (code == 404 || code == 410 || code == 403) CanvasProbe(CanvasUrlHealth.UNPLAYABLE, null)
                else CanvasProbe(CanvasUrlHealth.UNKNOWN, len)
            } finally {
                conn.disconnect()
            }
        }.getOrElse { CanvasProbe(CanvasUrlHealth.UNKNOWN, null) }

        if (result.health != CanvasUrlHealth.UNKNOWN) {
            recordHealth(url, result.health, result.contentLengthBytes)
        }
        result
    }

    private fun recordHealth(url: String, health: CanvasUrlHealth, bytes: Long?) {
        val ttl = if (health == CanvasUrlHealth.PLAYABLE) PLAYABLE_TTL_MS else UNPLAYABLE_TTL_MS
        synchronized(healthCache) {
            if (healthCache.size >= HEALTH_LIMIT) healthCache.clear()
            healthCache[url] = HealthEntry(health, System.currentTimeMillis() + ttl, bytes)
        }
    }

    private fun tokenize(raw: String): Set<String> =
        raw.lowercase(Locale.ROOT)
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 2 && it !in stopWords }
            .toSet()

    private fun overlap(left: String, right: String): Float {
        if (left.equals(right, ignoreCase = true)) return 1f
        if (left.contains(right, true) || right.contains(left, true)) return 0.9f
        val a = tokenize(left)
        val b = tokenize(right)
        if (a.isEmpty() || b.isEmpty()) return 0.8f
        val common = a.intersect(b).size
        return (2f * common) / (a.size + b.size)
    }
}
