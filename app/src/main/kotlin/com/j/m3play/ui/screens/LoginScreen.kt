/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

package com.j.m3play.ui.screens

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView
import androidx.datastore.preferences.core.edit
import androidx.navigation.NavController
import com.j.m3play.LocalPlayerAwareWindowInsets
import com.j.m3play.R
import com.j.m3play.constants.AccountChannelHandleKey
import com.j.m3play.constants.AccountEmailKey
import com.j.m3play.constants.AccountNameKey
import com.j.m3play.constants.DataSyncIdKey
import com.j.m3play.constants.InnerTubeCookieKey
import com.j.m3play.constants.PoTokenKey
import com.j.m3play.constants.VisitorDataKey
import com.j.m3play.innertube.YouTube
import com.j.m3play.innertube.utils.parseCookieString
import com.j.m3play.ui.component.IconButton
import com.j.m3play.ui.utils.backToMain
import com.j.m3play.utils.dataStore
import com.j.m3play.utils.reportException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

const val LOGIN_ROUTE = "login"
const val LOGIN_URL_ARGUMENT = "url"

fun buildLoginRoute(startUrl: String? = null): String {
    val resolvedUrl = startUrl?.trim().takeUnless { it.isNullOrBlank() } ?: return LOGIN_ROUTE
    return "$LOGIN_ROUTE?$LOGIN_URL_ARGUMENT=${Uri.encode(resolvedUrl)}"
}

private const val DEFAULT_LOGIN_URL = "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com"

private const val EXTRACT_YT_TOKENS_JS = """
(function() {
    try {
        var cfg = window.ytcfg;
        var legacy = (window.yt && window.yt.config_) ? window.yt.config_ : null;
        var visitor = (cfg && cfg.get && cfg.get('VISITOR_DATA')) || (legacy && legacy.VISITOR_DATA) || '';
        if (visitor) { Android.onRetrieveVisitorData(String(visitor)); }
        var dataSync = (cfg && cfg.get && cfg.get('DATASYNC_ID')) || (legacy && legacy.DATASYNC_ID) || '';
        if (dataSync) { Android.onRetrieveDataSyncId(String(dataSync)); }
        var po = (cfg && cfg.get && cfg.get('PO_TOKEN')) || '';
        if (!po) {
            var scripts = document.querySelectorAll('script');
            for (var i = 0; i < scripts.length; i++) {
                var txt = scripts[i].textContent;
                if (txt) {
                    var m = txt.match(/"PO_TOKEN":"([^"]+)"/);
                    if (m && m[1]) { po = m[1]; break; }
                }
            }
        }
        if (po) { Android.onRetrievePoToken(String(po)); }
    } catch (e) {}
})();
"""

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    navController: NavController,
    startUrl: String? = null,
) {
    val coroutineScope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val loginHandled = remember { AtomicBoolean(false) }
    val capturedVisitorData = remember { AtomicReference<String?>(null) }
    val capturedDataSyncId = remember { AtomicReference<String?>(null) }
    val capturedPoToken = remember { AtomicReference<String?>(null) }

    var webView by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            webView?.let { view ->
                runCatching {
                    view.stopLoading()
                    view.webViewClient = WebViewClient()
                    view.removeJavascriptInterface("Android")
                    (view.parent as? ViewGroup)?.removeView(view)
                    view.destroy()
                }
            }
            webView = null
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.login), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(
                        onClick = navController::navigateUp,
                        onLongClick = navController::backToMain
                    ) {
                        Icon(
                            painterResource(R.drawable.arrow_back),
                            contentDescription = null
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        AndroidView(
            modifier = Modifier
                .padding(top = padding.calculateTopPadding())
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .fillMaxSize(),
            factory = { context ->
                val appContext = context.applicationContext
                WebView(context).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    val cookieManager = CookieManager.getInstance()
                    cookieManager.setAcceptCookie(true)
                    runCatching { cookieManager.setAcceptThirdPartyCookies(this, true) }

                    fun completeLogin(view: WebView, mergedCookie: String) {
                        if (!loginHandled.compareAndSet(false, true)) return

                        runCatching { cookieManager.flush() }

                        // Persist tokens & fetch account info on an independent IO scope so it
                        // finishes cleanly even after LoginScreen pops off the back stack.
                        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                            delay(650L)
                            try {
                                appContext.dataStore.edit { prefs ->
                                    prefs[InnerTubeCookieKey] = mergedCookie
                                    capturedVisitorData.get()?.takeIf { it.isNotBlank() }?.let {
                                        prefs[VisitorDataKey] = it
                                    }
                                    capturedDataSyncId.get()?.takeIf { it.isNotBlank() }?.let {
                                        prefs[DataSyncIdKey] = it
                                    }
                                    capturedPoToken.get()?.takeIf { it.isNotBlank() }?.let {
                                        prefs[PoTokenKey] = it
                                    }
                                }
                                runCatching { YouTube.cookie = mergedCookie }

                                withTimeoutOrNull(5000L) {
                                    YouTube.accountInfo()
                                }?.onSuccess { info ->
                                    appContext.dataStore.edit { prefs ->
                                        prefs[AccountNameKey] = info.name
                                        prefs[AccountEmailKey] = info.email.orEmpty()
                                        prefs[AccountChannelHandleKey] = info.channelHandle.orEmpty()
                                    }
                                }?.onFailure { err ->
                                    reportException(err)
                                }
                            } catch (e: Exception) {
                                Timber.e(e, "Failed saving login credentials")
                                reportException(e)
                            }
                        }

                        // Return cleanly back to the app on the main thread
                        coroutineScope.launch(Dispatchers.Main) {
                            delay(700L)
                            runCatching { view.stopLoading() }
                            navController.navigateUp()
                        }
                    }

                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val url = request?.url?.toString().orEmpty()
                            // Keep all http/https auth & YouTube Music redirects inside WebView;
                            // block intent:// or external app schemes that would hijack/close login.
                            if (url.startsWith("http://", ignoreCase = true) ||
                                url.startsWith("https://", ignoreCase = true)
                            ) {
                                return false
                            }
                            return true
                        }

                        override fun onPageFinished(view: WebView, url: String?) {
                            val currentUrl = url.orEmpty()
                            val isAuthPage = currentUrl.contains("accounts.google.", ignoreCase = true) ||
                                currentUrl.contains("accounts.youtube.", ignoreCase = true)
                            val isYouTubePage = !isAuthPage &&
                                (currentUrl.contains("music.youtube.com", ignoreCase = true) ||
                                    currentUrl.contains("youtube.com", ignoreCase = true))

                            if (isYouTubePage) {
                                runCatching { view.evaluateJavascript(EXTRACT_YT_TOKENS_JS, null) }

                                val mergedCookie = mergeYouTubeCookies(cookieManager)
                                val hasSapisid = !mergedCookie.isNullOrBlank() &&
                                    "SAPISID" in parseCookieString(mergedCookie)
                                if (hasSapisid && mergedCookie != null) {
                                    completeLogin(view, mergedCookie)
                                }
                            }
                        }

                        override fun onRenderProcessGone(
                            view: WebView?,
                            detail: RenderProcessGoneDetail?
                        ): Boolean {
                            Timber.e("Login WebView renderer gone (didCrash=%s)", detail?.didCrash())
                            mainHandler.post {
                                runCatching {
                                    if (view != null) {
                                        (view.parent as? ViewGroup)?.removeView(view)
                                        view.destroy()
                                    }
                                }
                                webView = null
                                // If cookies were already captured before renderer crashed, finish login
                                val mergedCookie = mergeYouTubeCookies(cookieManager)
                                if (!mergedCookie.isNullOrBlank() && "SAPISID" in parseCookieString(mergedCookie)) {
                                    if (loginHandled.compareAndSet(false, true)) {
                                        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                                            runCatching {
                                                appContext.dataStore.edit { it[InnerTubeCookieKey] = mergedCookie }
                                                YouTube.cookie = mergedCookie
                                            }
                                        }
                                    }
                                }
                                navController.navigateUp()
                            }
                            // Returning true prevents Android from terminating the entire app process.
                            return true
                        }
                    }

                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        javaScriptCanOpenWindowsAutomatically = false
                        setSupportZoom(true)
                        builtInZoomControls = true
                        displayZoomControls = false
                    }

                    addJavascriptInterface(object {
                        @JavascriptInterface
                        fun onRetrieveVisitorData(newVisitorData: String?) {
                            if (!newVisitorData.isNullOrBlank()) {
                                capturedVisitorData.set(newVisitorData.trim())
                            }
                        }

                        @JavascriptInterface
                        fun onRetrieveDataSyncId(newDataSyncId: String?) {
                            if (!newDataSyncId.isNullOrBlank()) {
                                capturedDataSyncId.set(newDataSyncId.substringBefore("||").trim())
                            }
                        }

                        @JavascriptInterface
                        fun onRetrievePoToken(newPoToken: String?) {
                            if (!newPoToken.isNullOrBlank()) {
                                capturedPoToken.set(newPoToken.trim())
                            }
                        }
                    }, "Android")

                    webView = this
                    loadUrl(startUrl?.takeIf { it.isNotBlank() } ?: DEFAULT_LOGIN_URL)
                }
            }
        )
    }

    BackHandler(enabled = webView?.canGoBack() == true) {
        webView?.goBack()
    }
}

private fun mergeYouTubeCookies(cookieManager: CookieManager): String? {
    val cookieParts = linkedMapOf<String, String>()

    listOf(
        "https://music.youtube.com",
        "https://www.youtube.com",
        "https://youtube.com",
    ).forEach { url ->
        runCatching { cookieManager.getCookie(url) }.getOrNull()
            ?.split(";")
            ?.map(String::trim)
            ?.filter(String::isNotBlank)
            ?.forEach { part ->
                val separatorIndex = part.indexOf('=')
                if (separatorIndex <= 0) return@forEach

                val key = part.substring(0, separatorIndex).trim()
                val value = part.substring(separatorIndex + 1).trim()
                if (key.isNotEmpty()) {
                    cookieParts[key] = value
                }
            }
    }

    return cookieParts.takeIf { it.isNotEmpty() }
        ?.entries
        ?.joinToString(separator = "; ") { (key, value) -> "$key=$value" }
}
