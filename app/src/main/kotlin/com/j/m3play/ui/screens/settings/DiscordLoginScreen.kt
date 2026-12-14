/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

package com.j.m3play.ui.screens.settings

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.JsResult
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavController
import com.j.m3play.BuildConfig
import com.j.m3play.LocalPlayerAwareWindowInsets
import com.j.m3play.R
import com.j.m3play.constants.DiscordTokenKey
import com.j.m3play.ui.component.IconButton
import com.j.m3play.ui.utils.backToMain
import com.j.m3play.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import timber.log.Timber

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscordLoginScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var discordToken by rememberPreference(DiscordTokenKey, "")
    var isCompleting by remember { mutableStateOf(false) }
    var canGoBack by remember { mutableStateOf(false) }

    val webViewHolder = remember { arrayOfNulls<WebView>(1) }

    fun completeLogin(token: String) {
        if (isCompleting) return
        val trimmed = token.trim().removeSurrounding("\"")
        if (trimmed.isEmpty() || trimmed == "null" || trimmed == "error") return
        isCompleting = true
        discordToken = trimmed
        runCatching {
            webViewHolder[0]?.stopLoading()
            webViewHolder[0]?.loadUrl("about:blank")
        }
        navController.navigateUp()
    }

    val webView = remember(context) {
        runCatching {
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )

                if (BuildConfig.DEBUG) {
                    WebView.setWebContentsDebuggingEnabled(true)
                }

                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.databaseEnabled = true
                settings.setSupportZoom(true)
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                settings.userAgentString =
                    "Mozilla/5.0 (Linux; Android ${Build.VERSION.RELEASE}; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onRetrieveToken(token: String) {
                            if (token.isBlank() || token.length > 8192) return
                            scope.launch(Dispatchers.Main) { completeLogin(token) }
                        }
                    },
                    "Android",
                )

                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String) {
                        canGoBack = view.canGoBack()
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
                        request: WebResourceRequest,
                    ): Boolean {
                        if (isCompleting) return true
                        return !isTrustedDiscordUrl(request.url.toString())
                    }

                    override fun onRenderProcessGone(
                        view: WebView,
                        detail: RenderProcessGoneDetail,
                    ): Boolean {
                        Timber.tag("DiscordLogin").e("WebView render process gone (didCrash=%s)", detail.didCrash())
                        webViewHolder[0] = null
                        runCatching {
                            (view.parent as? ViewGroup)?.removeView(view)
                            view.destroy()
                        }
                        if (!isCompleting) {
                            navController.navigateUp()
                        }
                        return true
                    }
                }

                webChromeClient = object : WebChromeClient() {
                    override fun onJsAlert(
                        view: WebView,
                        url: String,
                        message: String,
                        result: JsResult,
                    ): Boolean {
                        scope.launch(Dispatchers.Main) { completeLogin(message) }
                        result.confirm()
                        return true
                    }
                }

                loadUrl("https://discord.com/login")
            }
        }.onFailure {
            Timber.tag("DiscordLogin").e(it, "Failed to initialize Discord login WebView")
        }.getOrNull()
    }

    webViewHolder[0] = webView

    DisposableEffect(webView) {
        onDispose {
            webViewHolder[0] = null
            runCatching {
                webView?.stopLoading()
                webView?.removeJavascriptInterface("Android")
                webView?.destroy()
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.action_login), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(
                        onClick = navController::navigateUp,
                        onLongClick = navController::backToMain,
                    ) {
                        Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        if (webView != null) {
            AndroidView(
                modifier = Modifier
                    .padding(top = padding.calculateTopPadding())
                    .windowInsetsPadding(
                        LocalPlayerAwareWindowInsets.current.only(
                            WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                        )
                    )
                    .fillMaxSize(),
                factory = { webView },
            )
        } else {
            Box(
                modifier = Modifier
                    .padding(top = padding.calculateTopPadding())
                    .fillMaxSize(),
            )
        }
    }

    BackHandler(enabled = canGoBack) {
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
