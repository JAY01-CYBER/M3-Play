/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

package com.my.kizzy.remote

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.cache.HttpCache
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class ApiService {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val client = HttpClient {
        install(ContentNegotiation) {
            json(json)
        }
        install(HttpTimeout) {
            connectTimeoutMillis = 10_000
            requestTimeoutMillis = 10_000
            socketTimeoutMillis = 10_000
        }
        install(HttpCache)
        expectSuccess = false
    }

    suspend fun resolveDiscordExternalAsset(
        imageUrl: String,
        token: String,
        applicationId: String = DEFAULT_APPLICATION_ID,
    ): String? = runCatching {
        val cleanToken = token.trim().removeSurrounding("\"").let { raw ->
            if (raw.startsWith("Bearer ", ignoreCase = true) || raw.count { it == '.' } >= 2) raw else "Bearer $raw"
        }
        if (cleanToken.isBlank() || imageUrl.isBlank()) return@runCatching null

        val response = client.post("https://discord.com/api/v9/applications/$applicationId/external-assets") {
            header("Authorization", cleanToken)
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(ExternalAssetRequest(listOf(imageUrl))))
        }
        val body = response.bodyAsText()
        if (response.status.value in 200..299 && body.isNotBlank()) {
            val parsed = json.decodeFromString<List<ExternalAssetResponse>>(body)
            val path = parsed.firstOrNull()?.externalAssetPath?.takeIf { it.isNotBlank() }
            if (path != null) {
                return@runCatching if (path.startsWith("mp:")) path else "mp:$path"
            }
        }
        null
    }.getOrNull()

    suspend fun getImage(url: String) = runCatching {
        client.get {
            url("$BASE_URL/image")
            parameter("url", url)
        }
    }

    @Serializable
    private data class ExternalAssetRequest(
        val urls: List<String>,
    )

    @Serializable
    private data class ExternalAssetResponse(
        val url: String? = null,
        @SerialName("external_asset_path")
        val externalAssetPath: String? = null,
    )

    companion object {
        const val DEFAULT_APPLICATION_ID = "1447278780795064401"
        const val BASE_URL = "https://metrolist-discord-rpc-api.fullerbread2032.workers.dev"
    }
}
