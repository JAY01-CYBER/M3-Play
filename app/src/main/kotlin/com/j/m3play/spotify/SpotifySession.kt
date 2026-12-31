/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.spotify

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import com.j.m3play.constants.SpotifyAccessTokenExpiresAtKey
import com.j.m3play.constants.SpotifyAccessTokenKey
import com.j.m3play.constants.SpotifySpDcKey
import com.j.m3play.utils.dataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

object SpotifySession {
    private const val BRIDGE_NAME = "M3PlaySpotifyTokenBridge"
    private const val HARVEST_TIMEOUT_MS = 18_000L
    private const val DEFAULT_TOKEN_LIFETIME_MS = 3_600_000L

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val mutex = Mutex()
    private val clientTokenMutex = Mutex()
    private val warmUpScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var cached: Token? = null
    @Volatile private var cachedForCookie: String? = null
    @Volatile private var cachedSession: SessionInfo? = null
    @Volatile private var cachedClientToken: String? = null
    @Volatile private var clientTokenExpiresAtMs = 0L

    data class CanvasCredentials(val accessToken: String, val clientToken: String?)
    data class SessionInfo(val clientVersion: String, val deviceId: String)

    @Serializable
    data class Token(
        val accessToken: String,
        val accessTokenExpirationTimestampMs: Long,
        val clientId: String = "",
        val isAnonymous: Boolean = false,
    )

    suspend fun cookie(context: Context): String =
        runCatching { context.dataStore.data.first()[SpotifySpDcKey].orEmpty().trim() }.getOrDefault("")

    fun invalidate() {
        cached = null
        cachedForCookie = null
        cachedClientToken = null
        clientTokenExpiresAtMs = 0L
    }

    fun warmUp(context: Context) {
        val now = System.currentTimeMillis()
        val liveToken = cached?.accessTokenExpirationTimestampMs ?: 0L
        val liveClient = clientTokenExpiresAtMs
        if (liveToken > now + 60_000L && !cachedClientToken.isNullOrBlank() && liveClient > now + 60_000L) {
            return
        }
        val appContext = context.applicationContext
        warmUpScope.launch {
            try {
                val tok = token(appContext)
                if (tok != null) {
                    clientToken()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Best-effort warm-up; next lookup will retry cleanly.
            }
        }
    }

    suspend fun canvasCredentials(context: Context, allowHarvest: Boolean = true): CanvasCredentials? {
        val appCtx = context.applicationContext
        val now = System.currentTimeMillis()

        val spDc = cookie(appCtx)
        if (spDc.isNotBlank() && spDc != cachedForCookie) {
            invalidate()
        }

        cached?.takeIf { it.accessTokenExpirationTimestampMs > now + 30_000L }?.let { live ->
            val ct = cachedClientToken?.takeIf { now < clientTokenExpiresAtMs - 30_000L } ?: clientToken()
            return CanvasCredentials(live.accessToken, ct)
        }

        if (allowHarvest && spDc.isNotBlank()) {
            val harvested = token(appCtx)?.accessToken?.takeIf(String::isNotBlank)
            if (harvested != null) {
                return CanvasCredentials(harvested, clientToken())
            }
        } else if (spDc.isNotBlank()) {
            warmUp(appCtx)
        }

        val fallback = freshLibraryToken(appCtx) ?: return null
        val ct = cachedClientToken?.takeIf { now < clientTokenExpiresAtMs - 30_000L }
            ?: runCatching { clientToken() }.getOrNull()
        return CanvasCredentials(fallback, ct)
    }

    private suspend fun freshLibraryToken(context: Context): String? {
        val memToken = Spotify.accessToken?.takeIf(String::isNotBlank)
        val prefs = runCatching { context.dataStore.data.first() }.getOrNull()
        val expiresAt = prefs?.get(SpotifyAccessTokenExpiresAtKey) ?: 0L
        if (memToken != null && (expiresAt == 0L || expiresAt > System.currentTimeMillis() + 30_000L)) {
            return memToken
        }
        val stored = prefs?.get(SpotifyAccessTokenKey)?.takeIf(String::isNotBlank)
        if (stored != null && expiresAt > System.currentTimeMillis() + 30_000L) {
            return stored
        }
        return memToken
    }

    suspend fun token(context: Context): Token? = mutex.withLock {
        val spDc = cookie(context).takeIf(String::isNotBlank) ?: return@withLock null
        if (spDc != cachedForCookie) {
            cached = null
            cachedForCookie = spDc
        }
        cached?.takeIf { it.accessTokenExpirationTimestampMs > System.currentTimeMillis() + 30_000L }
            ?.let { return@withLock it }

        try {
            val appContext = context.applicationContext
            val harvested = withContext(Dispatchers.Main) { harvestViaWebView(appContext, spDc) }
            harvested?.also {
                cached = it
                cachedForCookie = spDc
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun harvestViaWebView(context: Context, cookie: String): Token? {
        val deferred = CompletableDeferred<Token?>()

        runCatching { WebStorage.getInstance().deleteAllData() }

        val cookieManager = CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setCookie("https://open.spotify.com/", "sp_dc=$cookie; Domain=.spotify.com; Path=/; Secure")
            setCookie("https://accounts.spotify.com/", "sp_dc=$cookie; Domain=.spotify.com; Path=/; Secure")
            flush()
        }

        var webView: WebView? = null
        return try {
            webView = WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.userAgentString = USER_AGENT
                cookieManager.setAcceptThirdPartyCookies(this, true)
                addJavascriptInterface(TokenBridge(deferred), BRIDGE_NAME)
                webViewClient = object : WebViewClient() {
                    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                        super.onPageStarted(view, url, favicon)
                        view.evaluateJavascript(HOOK_SCRIPT, null)
                    }

                    override fun onPageFinished(view: WebView, url: String?) {
                        super.onPageFinished(view, url)
                        view.evaluateJavascript(HOOK_SCRIPT, null)
                    }
                }
                loadUrl("https://open.spotify.com/")
            }
            withTimeoutOrNull(HARVEST_TIMEOUT_MS) { deferred.await() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } finally {
            runCatching {
                webView?.removeJavascriptInterface(BRIDGE_NAME)
                webView?.stopLoading()
                webView?.destroy()
            }
        }
    }

    private class TokenBridge(private val deferred: CompletableDeferred<Token?>) {
        @JavascriptInterface
        fun onTokenPayload(payload: String?) {
            if (payload.isNullOrBlank() || deferred.isCompleted) return
            runCatching {
                val root = json.parseToJsonElement(payload).jsonObject
                val token = root["accessToken"]?.jsonPrimitive?.contentOrNull
                val anonymous = root["isAnonymous"]?.jsonPrimitive?.contentOrNull
                    ?.toBooleanStrictOrNull() ?: false
                if (token.isNullOrBlank() || anonymous) return
                val expiresAt = root["accessTokenExpirationTimestampMs"]?.jsonPrimitive?.contentOrNull
                    ?.toLongOrNull()?.takeIf { it > System.currentTimeMillis() }
                    ?: (System.currentTimeMillis() + DEFAULT_TOKEN_LIFETIME_MS)
                val clientId = root["clientId"]?.jsonPrimitive?.contentOrNull.orEmpty()
                deferred.complete(Token(token, expiresAt, clientId, false))
            }
        }
    }

    suspend fun clientToken(): String? = clientTokenMutex.withLock {
        val now = System.currentTimeMillis()
        cachedClientToken?.takeIf { now < clientTokenExpiresAtMs - 30_000L }?.let { return@withLock it }

        val clientId = cached?.clientId?.takeIf(String::isNotBlank) ?: DEFAULT_WEB_CLIENT_ID
        val session = withContext(Dispatchers.IO) { session() } ?: return@withLock null

        val payload = buildJsonObject {
            putJsonObject("client_data") {
                put("client_version", session.clientVersion)
                put("client_id", clientId)
                putJsonObject("js_sdk_data") {
                    put("device_brand", "unknown")
                    put("device_model", "unknown")
                    put("os", "android")
                    put("os_version", Build.VERSION.RELEASE ?: "14")
                    put("device_id", session.deviceId)
                    put("device_type", "smartphone")
                }
            }
        }.toString()

        withContext(Dispatchers.IO) {
            runCatching {
                val connection = URL("https://clienttoken.spotify.com/v1/clienttoken").openConnection() as HttpURLConnection
                try {
                    connection.requestMethod = "POST"
                    connection.connectTimeout = 10_000
                    connection.readTimeout = 10_000
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.setRequestProperty("Accept", "application/json")
                    connection.setRequestProperty("User-Agent", USER_AGENT)
                    connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                    if (connection.responseCode !in 200..299) return@runCatching null
                    val body = connection.inputStream.bufferedReader().use { it.readText() }
                    val root = json.parseToJsonElement(body).jsonObject
                    if (root["response_type"]?.jsonPrimitive?.contentOrNull != "RESPONSE_GRANTED_TOKEN_RESPONSE") {
                        return@runCatching null
                    }
                    val granted = root["granted_token"]?.jsonObject ?: return@runCatching null
                    val tok = granted["token"]?.jsonPrimitive?.contentOrNull ?: return@runCatching null
                    val ttlSeconds = granted["expires_after_seconds"]?.jsonPrimitive?.contentOrNull
                        ?.toLongOrNull() ?: 3600L
                    clientTokenExpiresAtMs = System.currentTimeMillis() + ttlSeconds * 1000L
                    tok
                } finally {
                    connection.disconnect()
                }
            }.getOrNull()
        }?.also { cachedClientToken = it }
    }

    private fun session(): SessionInfo? {
        cachedSession?.let { return it }
        val result = runCatching {
            val connection = URL("https://open.spotify.com").openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 10_000
                connection.readTimeout = 10_000
                connection.setRequestProperty("User-Agent", USER_AGENT)
                if (connection.responseCode !in 200..299) return@runCatching null
                val html = connection.inputStream.bufferedReader().use { it.readText() }
                val deviceId = connection.headerFields.orEmpty()["Set-Cookie"].orEmpty()
                    .firstNotNullOfOrNull { header ->
                        Regex("sp_t=([^;]+)").find(header)?.groupValues?.get(1)
                    }
                val configB64 = Regex("""<script id="appServerConfig" type="text/plain">([^<]+)</script>""")
                    .find(html)?.groupValues?.get(1) ?: return@runCatching null
                val configJson = String(Base64.decode(configB64, Base64.DEFAULT), Charsets.UTF_8)
                val clientVersion = json.parseToJsonElement(configJson).jsonObject["clientVersion"]
                    ?.jsonPrimitive?.contentOrNull ?: return@runCatching null
                SessionInfo(clientVersion, deviceId ?: UUID.randomUUID().toString())
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
        return result?.also { cachedSession = it }
    }

    private const val DEFAULT_WEB_CLIENT_ID = "d8a5ed958d274c2e8ee717e6a4b0971d"
    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36"

    private val HOOK_SCRIPT = """
        (function () {
          if (window.__m3playTokenHook) return;
          window.__m3playTokenHook = true;
          var report = function (body) {
            try { $BRIDGE_NAME.onTokenPayload(body); } catch (e) {}
          };
          var isToken = function (u) {
            try { return String(u).indexOf('/api/token') !== -1; } catch (e) { return false; }
          };
          var origFetch = window.fetch;
          if (origFetch) {
            window.fetch = function (input, init) {
              var url = (input && input.url) ? input.url : input;
              var result = origFetch.apply(this, arguments);
              if (isToken(url)) {
                try {
                  result.then(function (res) {
                    res.clone().text().then(report).catch(function () {});
                  }).catch(function () {});
                } catch (e) {}
              }
              return result;
            };
          }
          var origOpen = XMLHttpRequest.prototype.open;
          XMLHttpRequest.prototype.open = function (method, url) {
            this.__m3playUrl = url;
            return origOpen.apply(this, arguments);
          };
          var origSend = XMLHttpRequest.prototype.send;
          XMLHttpRequest.prototype.send = function () {
            var xhr = this;
            try {
              xhr.addEventListener('load', function () {
                if (isToken(xhr.__m3playUrl)) {
                  try { report(xhr.responseText); } catch (e) {}
                }
              });
            } catch (e) {}
            return origSend.apply(this, arguments);
          };
        })();
    """.trimIndent()
}
