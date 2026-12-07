/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

/*
 * ╭────────────────────────────────────────────╮
 * │             M3Play UI System               │
 * │--------------------------------------------│
 * │  Crafted for expressive music experience   │
 * │  Style: ANDROID 17 (Ultra-Rounded, M3)     │
 * ╰────────────────────────────────────────────╯
 */

package com.j.m3play.ui.screens.settings

import com.j.m3play.ui.component.hazeTopBarGlass
import com.j.m3play.ui.component.hazeGlassTopBarColors
import com.j.m3play.ui.component.hazeGlassCenterTopBarColors
import com.j.m3play.ui.component.hazeTopBarSource
import dev.chrisbanes.haze.rememberHazeState

import android.annotation.SuppressLint
import android.view.View
import android.view.ViewGroup
import android.webkit.*
import android.net.Uri
import com.j.m3play.BuildConfig
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.*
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
import androidx.navigation.NavController
import com.j.m3play.LocalPlayerAwareWindowInsets
import com.j.m3play.R
import com.j.m3play.constants.DiscordTokenKey
import com.j.m3play.ui.component.IconButton
import com.j.m3play.ui.utils.backToMain
import com.j.m3play.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscordLoginScreen(navController: NavController) {
    val scope = rememberCoroutineScope()
    var discordToken by rememberPreference(DiscordTokenKey, "")
    var webView by remember { mutableStateOf<WebView?>(null) }
    var isCompleting by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            webView?.let { view ->
                view.stopLoading()
                view.removeJavascriptInterface("Android")
                view.destroy()
            }
            webView = null
        }
    }

    fun completeLogin(token: String) {
        if (isCompleting) return
        val trimmed = token.trim()
        if (trimmed.isEmpty() || trimmed == "null" || trimmed == "error") return
        isCompleting = true
        discordToken = trimmed
        webView?.stopLoading()
        webView?.loadUrl("about:blank")
        navController.navigateUp()
    }

    val topBarHazeState = rememberHazeState()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                modifier = Modifier.hazeTopBarGlass(topBarHazeState),
                title = { Text(stringResource(R.string.action_login), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(
                        onClick = navController::navigateUp,
                        onLongClick = navController::backToMain
                    ) {
                        Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
                    }
                },
                colors = hazeGlassTopBarColors()
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        AndroidView(
            modifier = Modifier
                .hazeTopBarSource(topBarHazeState)
                .padding(padding)
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current)
                .fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )

                    if (BuildConfig.DEBUG) {
                        WebView.setWebContentsDebuggingEnabled(true)
                    }

                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.setSupportZoom(true)
                    settings.builtInZoomControls = true

                    // Do not clear WebView cookies/storage globally: other sign-in sessions
                    // in this app may share the process-wide WebView data store.
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW

                    addJavascriptInterface(object {
                        @JavascriptInterface
                        fun onRetrieveToken(token: String) {
                            if (token.isBlank() || token.length > 8192) return
                            scope.launch(Dispatchers.Main) { completeLogin(token) }
                        }
                    }, "Android")

                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String) {
                            if (isCompleting || !isTrustedDiscordUrl(url)) return
                            if (Uri.parse(url).path.orEmpty().startsWith("/login")) return

                            val js = """
                                (function() {
                                    function cleanToken(t) {
                                        if (!t) return null;
                                        try {
                                            var s = String(t);
                                            if (s.length >= 2 && s[0] === '"' && s[s.length - 1] === '"') {
                                                s = s.slice(1, -1);
                                            }
                                            return s;
                                        } catch (e) { return null; }
                                    }

                                    function send(t) {
                                        var s = cleanToken(t);
                                        if (s && s !== "null" && s !== "error") {
                                            Android.onRetrieveToken(s);
                                            return true;
                                        }
                                        return false;
                                    }

                                    function tryLocalStorage() {
                                        try {
                                            return send(window.localStorage.getItem("token") || window.localStorage.token);
                                        } catch (e) { return false; }
                                    }

                                    function tryIframe() {
                                        try {
                                            var i = document.createElement('iframe');
                                            i.style.display = 'none';
                                            document.body.appendChild(i);
                                            var alt = i.contentWindow.localStorage.token || i.contentWindow.localStorage.getItem("token");
                                            return send(alt);
                                        } catch (e) { return false; }
                                    }

                                    function tryWebpack() {
                                        try {
                                            var w = window.webpackChunkdiscord_app;
                                            if (!w || !w.push) return false;
                                            var token = null;
                                            w.push([[Math.random()], {}, function(req) {
                                                try {
                                                    for (var k in req.c) {
                                                        var m = req.c[k];
                                                        var exp = m && m.exports && m.exports.default;
                                                        if (exp && typeof exp.getToken === "function") {
                                                            token = exp.getToken();
                                                            break;
                                                        }
                                                    }
                                                } catch (e) {}
                                            }]);
                                            return send(token);
                                        } catch (e) { return false; }
                                    }

                                    function run() {
                                        if (tryLocalStorage()) return;
                                        if (tryWebpack()) return;
                                        tryIframe();
                                    }

                                    run();
                                    setTimeout(run, 1200);
                                    setTimeout(run, 3000);
                                })();
                            """.trimIndent()

                            view.evaluateJavascript(js, null)
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView,
                            request: WebResourceRequest
                        ): Boolean {
                            if (isCompleting) return true
                            return !isTrustedDiscordUrl(request.url.toString())
                        }
                    }

                    webChromeClient = object : WebChromeClient() {
                        override fun onJsAlert(
                            view: WebView,
                            url: String,
                            message: String,
                            result: JsResult
                        ): Boolean {
                            scope.launch(Dispatchers.Main) { completeLogin(message) }
                            result.confirm()
                            return true
                        }
                    }

                    webView = this
                    loadUrl("https://discord.com/login")
                }
            }
        )
    }

    BackHandler(enabled = webView?.canGoBack() == true) {
        webView?.goBack()
    }
}


private fun isTrustedDiscordUrl(rawUrl: String): Boolean {
    val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return false
    val host = uri.host?.lowercase() ?: return false
    val trustedHost = host == "discord.com" || host.endsWith(".discord.com") ||
        host == "discordapp.com" || host.endsWith(".discordapp.com")
    return uri.scheme.equals("https", ignoreCase = true) && trustedHost
}
