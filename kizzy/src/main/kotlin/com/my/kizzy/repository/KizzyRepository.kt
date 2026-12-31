/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

package com.my.kizzy.repository

import com.my.kizzy.remote.ApiService
import com.my.kizzy.utils.toImageAsset

class KizzyRepository(
    private val tokenProvider: () -> String? = { globalToken },
    private val applicationId: String = ApiService.DEFAULT_APPLICATION_ID,
) {
    private val api = ApiService()

    private val imageCache = object {
        private val map = LinkedHashMap<String, String>(16, 0.75f, true)
        private val maxSize = 128

        @Synchronized
        fun get(key: String): String? = map[key]

        @Synchronized
        fun put(key: String, value: String) {
            map[key] = value
            if (map.size > maxSize) {
                val it = map.entries.iterator()
                if (it.hasNext()) {
                    it.next()
                    it.remove()
                }
            }
        }

        @Synchronized
        fun remove(key: String) {
            map.remove(key)
        }
    }

    @Synchronized
    fun putToCache(key: String?, value: String?) {
        if (key.isNullOrBlank() || value.isNullOrBlank()) return
        imageCache.put(key, value)
    }

    @Synchronized
    fun peekCache(key: String?): String? {
        if (key.isNullOrBlank()) return null
        return imageCache.get(key)
    }

    @Synchronized
    fun removeCache(key: String?) {
        if (key.isNullOrBlank()) return
        imageCache.remove(key)
    }

    suspend fun getImage(url: String): String? {
        if (url.startsWith("mp:")) return url
        if (url.startsWith("external/") || url.startsWith("attachments/")) return "mp:$url"
        imageCache.get(url)?.let { return it }

        val activeToken = tokenProvider()?.trim()?.removeSurrounding("\"")
        val directResult = if (!activeToken.isNullOrBlank()) {
            api.resolveDiscordExternalAsset(url, activeToken, applicationId)
        } else {
            null
        }
        val result = directResult ?: api.getImage(url).getOrNull()?.toImageAsset()
        if (result != null) {
            val normalized = if (result.startsWith("mp:")) result else "mp:$result"
            imageCache.put(url, normalized)
            return normalized
        }
        return null
    }

    suspend fun prefetchImage(url: String): String? = getImage(url)

    companion object {
        @Volatile
        private var globalToken: String? = null

        fun setGlobalToken(token: String?) {
            globalToken = token?.trim()?.removeSurrounding("\"")?.takeIf { it.isNotBlank() }
        }
    }
}
