/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.discord

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.util.Base64
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.datastore.preferences.core.edit
import com.j.m3play.BuildConfig
import com.j.m3play.constants.DiscordTokenKey
import com.j.m3play.constants.EnableDiscordRPCKey
import com.j.m3play.utils.dataStore
import com.my.kizzy.repository.KizzyRepository
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.parameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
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
    class OAuthCallbackError(val errorCode: String, detail: String) : DiscordAuthException("Discord OAuth error ($detail)")
    class NetworkFailure(cause: Throwable) : DiscordAuthException("Network failure: ${cause.message}", cause)
    class InvalidGrant(message: String = "Invalid or expired grant") : DiscordAuthException(message)
    class StateMismatch : DiscordAuthException("OAuth state mismatch")
    class NoBrowser(message: String = "No browser available") : DiscordAuthException(message)
}

object DiscordAuthManager {
    private const val TAG = "DiscordAuthManager"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _isAuthorizing = MutableStateFlow(false)
    val isAuthorizing: StateFlow<Boolean> = _isAuthorizing.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun clearError() {
        _lastError.value = null
    }

    fun startLogin(context: Context, onSuccess: (() -> Unit)? = null) {
        if (_isAuthorizing.value) return
        val activity = context.findActivity()
        if (activity == null) {
            _lastError.value = "Unable to open browser from current screen."
            return
        }
        val appContext = context.applicationContext
        _lastError.value = null
        _isAuthorizing.value = true

        scope.launch {
            try {
                val result = DiscordAuth().authorize(activity)
                val cleanToken = result.accessToken.trim().removeSurrounding("\"")
                KizzyRepository.setGlobalToken(cleanToken)
                appContext.dataStore.edit { prefs ->
                    prefs[DiscordTokenKey] = cleanToken
                    if (prefs[EnableDiscordRPCKey] == null) {
                        prefs[EnableDiscordRPCKey] = true
                    }
                }
                Timber.tag(TAG).i("Discord OAuth succeeded and token saved (len=%d)", cleanToken.length)
                onSuccess?.invoke()
            } catch (e: DiscordAuthException.OAuthCallbackError) {
                Timber.tag(TAG).w(e, "Discord OAuth callback returned error")
                _lastError.value = if (e.errorCode == "invalid_scope") {
                    "Discord returned invalid_scope: Enable 'Discord Social SDK -> Getting Started' in Discord Developer Portal for app ${BuildConfig.DISCORD_APP_ID}."
                } else {
                    e.message
                }
            } catch (_: DiscordAuthException.UserCancelled) {
                Timber.tag(TAG).i("Discord OAuth cancelled by user")
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "Discord OAuth failed")
                _lastError.value = e.message ?: "Discord authorization failed"
            } finally {
                _isAuthorizing.value = false
            }
        }
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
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

        val uri = authUrl.toUri()
        try {
            val customTabsIntent = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
            customTabsIntent.launchUrl(activity, uri)
        } catch (_: ActivityNotFoundException) {
            try {
                activity.startActivity(Intent(Intent.ACTION_VIEW, uri))
            } catch (e: ActivityNotFoundException) {
                Timber.tag(TAG).w(e, "authorize: no browser available")
                throw DiscordAuthException.NoBrowser()
            }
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

        val errorDesc = runCatching {
            val errObj = JSONObject(body)
            val err = errObj.optString("error", "")
            val desc = errObj.optString("error_description", "")
            listOf(err, desc).filter { it.isNotBlank() }.joinToString(": ")
        }.getOrDefault("")

        if (status == HttpStatusCode.BadRequest && errorDesc.startsWith("invalid_grant")) {
            throw DiscordAuthException.InvalidGrant(errorDesc.ifBlank { "Invalid or expired grant" })
        }
        throw DiscordAuthException.NetworkFailure(
            IOException("Discord OAuth HTTP ${status.value}${if (errorDesc.isNotBlank()) " ($errorDesc)" else ""}")
        )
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
        const val REDIRECT_URI = "m3playdiscord://oauth2/callback"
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

        private fun defaultClient(): HttpClient = HttpClient(OkHttp) {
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
