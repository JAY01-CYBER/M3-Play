/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * Ported from Glossy Discord OAuth PKCE architecture.
 */

package com.j.m3play.discord

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.util.Base64
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.content.edit
import androidx.core.net.toUri
import com.j.m3play.BuildConfig
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.parameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import org.json.JSONObject
import timber.log.Timber
import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom

data class DiscordAuthResult(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSec: Long,
    val scope: String,
)

data class PkcePair(val verifier: String, val challenge: String)

sealed class DiscordAuthException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class UserCancelled(message: String = "User cancelled authorization") : DiscordAuthException(message)
    class NetworkFailure(cause: Throwable) : DiscordAuthException("Network failure: ${cause.message}", cause)
    class InvalidGrant(message: String = "Invalid or expired grant") : DiscordAuthException(message)
    class StateMismatch : DiscordAuthException("OAuth state mismatch")
    class NoBrowser(message: String = "No browser available") : DiscordAuthException(message)
}

class DiscordAuth(
    private val httpClient: HttpClient = defaultClient(),
) {
    suspend fun authorize(activity: Activity): DiscordAuthResult {
        val pkce = generatePkcePair()
        val state = generateState()
        DiscordOAuthActivity.newDeferred()

        val authUrl = buildAuthorizeUrl(
            clientId = BuildConfig.DISCORD_APP_ID,
            redirectUri = REDIRECT_URI,
            state = state,
            challenge = pkce.challenge,
        )

        Timber.tag(TAG).i("authorize: launching Custom Tab (clientId=%d)", BuildConfig.DISCORD_APP_ID)

        val customTabsIntent = CustomTabsIntent.Builder()
            .setShowTitle(true)
            .build()
        val intent = customTabsIntent.intent.apply {
            data = authUrl.toUri()
            addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        try {
            activity.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Timber.tag(TAG).w(e, "authorize: no browser available")
            throw DiscordAuthException.NoBrowser()
        }

        val callback = try {
            DiscordOAuthActivity.awaitCode(timeoutMs = 120_000L)
        } catch (_: TimeoutCancellationException) {
            throw DiscordAuthException.UserCancelled()
        } catch (_: CancellationException) {
            throw DiscordAuthException.UserCancelled()
        }

        if (callback.state != state) {
            Timber.tag(TAG).w("authorize: state mismatch")
            throw DiscordAuthException.StateMismatch()
        }

        val result = exchangeAuthorizationCode(
            code = callback.code,
            verifier = pkce.verifier,
            redirectUri = REDIRECT_URI,
        )
        saveOAuthMeta(activity.applicationContext, result)
        return result
    }

    fun cancel() {
        DiscordOAuthActivity.cancelPending()
    }

    suspend fun refresh(refreshToken: String): DiscordAuthResult =
        performTokenExchange(
            grantType = "refresh_token",
            extraParams = parameters {
                append("refresh_token", refreshToken)
            },
        )

    private suspend fun exchangeAuthorizationCode(
        code: String,
        verifier: String,
        redirectUri: String,
    ): DiscordAuthResult = performTokenExchange(
        grantType = "authorization_code",
        extraParams = parameters {
            append("code", code)
            append("redirect_uri", redirectUri)
            append("code_verifier", verifier)
        },
    )

    private suspend fun performTokenExchange(
        grantType: String,
        extraParams: io.ktor.http.Parameters,
    ): DiscordAuthResult {
        val response: HttpResponse = try {
            httpClient.submitForm(
                url = DISCORD_OAUTH_TOKEN,
                formParameters = parameters {
                    append("client_id", BuildConfig.DISCORD_APP_ID.toString())
                    append("grant_type", grantType)
                    extraParams.forEach { name, values ->
                        values.forEach { value -> append(name, value) }
                    }
                },
            )
        } catch (e: Exception) {
            throw DiscordAuthException.NetworkFailure(e)
        }

        val status = response.status
        val body = response.bodyAsText()

        if (status.value in 200..299) {
            val json = JSONObject(body)
            val accessToken = json.getString("access_token")
            val refreshToken = json.optString("refresh_token", "")
            val expiresIn = json.optLong("expires_in", 0L)
            val scope = json.optString("scope", DISCORD_SCOPES)
            return DiscordAuthResult(
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresInSec = expiresIn,
                scope = scope,
            )
        }

        val errorCode = runCatching { JSONObject(body).optString("error", "") }.getOrDefault("")
        if (status == HttpStatusCode.BadRequest && errorCode == "invalid_grant") {
            throw DiscordAuthException.InvalidGrant()
        }
        throw DiscordAuthException.NetworkFailure(IOException("HTTP ${status.value}: $body"))
    }

    private fun buildAuthorizeUrl(
        clientId: Long,
        redirectUri: String,
        state: String,
        challenge: String,
    ): String {
        val encodedRedirect = URLEncoder.encode(redirectUri, StandardCharsets.UTF_8.name())
        val encodedScope = URLEncoder.encode(DISCORD_SCOPES, StandardCharsets.UTF_8.name())
        return buildString {
            append(DISCORD_OAUTH_AUTHORIZE)
            append("?client_id=").append(clientId)
            append("&response_type=code")
            append("&redirect_uri=").append(encodedRedirect)
            append("&scope=").append(encodedScope)
            append("&state=").append(state)
            append("&code_challenge_method=S256")
            append("&code_challenge=").append(challenge)
        }
    }

    companion object {
        private const val TAG = "DiscordOAuth"
        const val DISCORD_OAUTH_AUTHORIZE = "https://discord.com/oauth2/authorize"
        const val DISCORD_OAUTH_TOKEN = "https://discord.com/api/v10/oauth2/token"
        const val DISCORD_SCOPES = "openid sdk.social_layer_presence"
        const val REDIRECT_URI = "metrolistdiscord://oauth2/callback"
        private const val PREFS_NAME = "discord_oauth_meta"

        fun saveOAuthMeta(context: Context, result: DiscordAuthResult) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit {
                if (result.refreshToken.isNotBlank()) {
                    putString("refresh_token", result.refreshToken)
                }
                if (result.expiresInSec > 0L) {
                    putLong("expires_at", (System.currentTimeMillis() / 1000L) + result.expiresInSec)
                }
            }
        }

        fun clearOAuthMeta(context: Context) {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
                clear()
            }
        }

        private fun defaultClient(): HttpClient = HttpClient(CIO) {
            install(HttpTimeout) {
                requestTimeoutMillis = 15_000L
                connectTimeoutMillis = 10_000L
                socketTimeoutMillis = 15_000L
            }
            expectSuccess = false
        }

        fun generatePkcePair(): PkcePair {
            val bytes = ByteArray(64)
            SecureRandom().nextBytes(bytes)
            val verifier = Base64.encodeToString(
                bytes,
                Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP,
            )
            val challenge = Base64.encodeToString(
                MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(StandardCharsets.UTF_8)),
                Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP,
            )
            return PkcePair(verifier = verifier, challenge = challenge)
        }

        private fun generateState(): String {
            val bytes = ByteArray(16)
            SecureRandom().nextBytes(bytes)
            return Base64.encodeToString(
                bytes,
                Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP,
            )
        }
    }
}
