/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
)

package com.j.m3play.ui.screens.settings

import com.j.m3play.backup.ConnectedPlatformAccount

import androidx.compose.ui.unit.Dp

import androidx.compose.foundation.shape.CircleShape

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.j.m3play.R
import com.j.m3play.backup.ImportPlatform
import com.j.m3play.backup.PlatformAccountImporter
import com.j.m3play.backup.PlatformSession
import com.j.m3play.backup.RemotePlaylistItem
import com.j.m3play.viewmodels.PlatformPickerUiState
import kotlinx.coroutines.delay

@Composable
private fun MetrolistSheetHeader(
    title: String,
    supportingText: String? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (!supportingText.isNullOrBlank()) {
            Text(
                text = supportingText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun PlatformImportOptionsDialog(
    platform: ImportPlatform,
    accounts: List<ConnectedPlatformAccount>,
    onManageAccount: (ConnectedPlatformAccount) -> Unit,
    onRemoveAccount: (ConnectedPlatformAccount) -> Unit,
    onAddAccount: () -> Unit,
    onPasteLink: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MetrolistSheetHeader(
                title = platform.displayName,
                supportingText =
                    if (accounts.isNotEmpty()) {
                        "Manage playlists from your connected ${platform.displayName} accounts, add another account, or paste a link."
                    } else {
                        "Connect your ${platform.displayName} account to import private playlists and Liked Songs, or paste a public link."
                    },
            )

            if (accounts.isNotEmpty()) {
                Text(
                    text = if (accounts.size == 1) "Connected account" else "Connected accounts (${accounts.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp),
                )
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(accounts, key = { it.id }) { account ->
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    AccountAvatar(
                                        displayName = account.displayName,
                                        avatarUrl = account.avatarUrl,
                                        size = 44.dp,
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = account.displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val meta =
                                            buildList {
                                                account.subtitle?.takeIf(String::isNotBlank)?.let(::add)
                                                if (account.importedPlaylistIds.isNotEmpty()) {
                                                    add("${account.importedPlaylistIds.size} imported")
                                                }
                                            }.joinToString(" • ")
                                        if (meta.isNotBlank()) {
                                            Text(
                                                text = meta,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Button(
                                        onClick = { onManageAccount(account) },
                                        modifier = Modifier.weight(1f).height(42.dp),
                                        shape = RoundedCornerShape(14.dp),
                                        contentPadding = PaddingValues(horizontal = 14.dp),
                                    ) {
                                        Text("Manage playlists")
                                    }
                                    TextButton(
                                        onClick = { onRemoveAccount(account) },
                                        modifier = Modifier.height(42.dp),
                                    ) {
                                        Text("Remove", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(2.dp))
            if (accounts.isEmpty()) {
                Button(
                    onClick = onAddAccount,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text("Connect ${platform.displayName} account", style = MaterialTheme.typography.titleSmall)
                }
            } else {
                FilledTonalButton(
                    onClick = onAddAccount,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text("Add another ${platform.displayName} account", style = MaterialTheme.typography.titleSmall)
                }
            }
            OutlinedButton(
                onClick = onPasteLink,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text("Paste a ${platform.displayName} link", style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
private fun AccountAvatar(
    displayName: String,
    avatarUrl: String?,
    size: Dp = 42.dp,
) {
    val initial = displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    Box(
        modifier =
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
internal fun AmazonMarketplacePickerDialog(
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.75f)
                    .navigationBarsPadding(),
        ) {
            MetrolistSheetHeader(
                title = "Amazon Music region",
                supportingText = "Select the store region for your Amazon Music account.",
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            HorizontalDivider(modifier = Modifier.padding(top = 8.dp))
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(PlatformAccountImporter.amazonMarketplaces, key = { it.host }) { market ->
                    val shape = RoundedCornerShape(16.dp)
                    Surface(
                        shape = shape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .clickable { onSelect(market.host) },
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text(
                                text = market.label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = market.host,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlatformLinkImportSheet(
    platformName: String,
    placeholderUrl: String,
    linkUrl: String,
    onLinkUrlChange: (String) -> Unit,
    playlistName: String,
    onPlaylistNameChange: (String) -> Unit,
    enabled: Boolean,
    onImport: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MetrolistSheetHeader(
                title = "Import from $platformName",
                supportingText = "Paste a public $platformName playlist or album link.",
            )
            OutlinedTextField(
                value = linkUrl,
                onValueChange = onLinkUrlChange,
                label = { Text("$platformName link") },
                placeholder = { Text(placeholderUrl) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = playlistName,
                onValueChange = onPlaylistNameChange,
                label = { Text("Playlist name (optional)") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(stringResource(android.R.string.cancel))
                }
                Button(
                    enabled = enabled && linkUrl.isNotBlank(),
                    onClick = onImport,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text("Import")
                }
            }
        }
    }
}

@Composable
internal fun FileOrTextImportSheet(
    onChooseFile: () -> Unit,
    onPasteText: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MetrolistSheetHeader(
                title = "File or text",
                supportingText = "Import CSV, TSV, M3U, M3U8, JSON playlist files or paste a track list.",
            )
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onChooseFile,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text("Choose playlist file", style = MaterialTheme.typography.titleSmall)
            }
            FilledTonalButton(
                onClick = onPasteText,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text("Paste track list", style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
internal fun PasteTrackListSheet(
    playlistName: String,
    onPlaylistNameChange: (String) -> Unit,
    rawText: String,
    onRawTextChange: (String) -> Unit,
    enabled: Boolean,
    onImport: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MetrolistSheetHeader(
                title = "Paste track list",
                supportingText = "One track per line (Artist - Title) or YouTube links.",
            )
            OutlinedTextField(
                value = playlistName,
                onValueChange = onPlaylistNameChange,
                label = { Text("Playlist name") },
                placeholder = { Text("My imported playlist") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = rawText,
                onValueChange = onRawTextChange,
                label = { Text("Songs (one per line)") },
                placeholder = { Text("Artist - Song Title\nAnother Artist - Another Song") },
                minLines = 5,
                maxLines = 8,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 130.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(stringResource(android.R.string.cancel))
                }
                Button(
                    enabled = enabled && rawText.isNotBlank(),
                    onClick = onImport,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text("Import")
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun PlatformWebLoginDialog(
    platform: ImportPlatform,
    amazonHost: String = "music.amazon.in",
    clearExistingCookies: Boolean = false,
    onSessionCaptured: (PlatformSession) -> Unit,
    onDismiss: () -> Unit,
) {
    val loginUrl = remember(platform, amazonHost) { PlatformAccountImporter.loginUrlFor(platform, amazonHost) }
    val cookieUrls = remember(platform, amazonHost) { PlatformAccountImporter.cookieUrlsFor(platform, amazonHost) }
    val latestOnCaptured by rememberUpdatedState(onSessionCaptured)

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isPageLoading by remember { mutableStateOf(true) }
    var pageError by remember { mutableStateOf<String?>(null) }
    var captured by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var lastUrl by remember { mutableStateOf(loginUrl) }

    fun collectCookies(currentUrl: String?): String {
        val cm = CookieManager.getInstance()
        runCatching { cm.flush() }
        val urls = (listOfNotNull(currentUrl) + cookieUrls + loginUrl).distinct()
        val parts = linkedMapOf<String, String>()
        for (u in urls) {
            val header = runCatching { cm.getCookie(u) }.getOrNull().orEmpty()
            for (pair in header.split(';')) {
                val trimmed = pair.trim()
                val eq = trimmed.indexOf('=')
                if (eq > 0) {
                    val k = trimmed.substring(0, eq).trim()
                    val v = trimmed.substring(eq + 1).trim()
                    if (k.isNotEmpty() && v.isNotEmpty()) parts[k] = v
                }
            }
        }
        return parts.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    fun tryCapture(currentUrl: String?, allowLooseAmazon: Boolean): Boolean {
        if (captured) return true
        val mergedCookies = collectCookies(currentUrl)
        val session =
            PlatformAccountImporter.extractSessionFromCookies(
                platform = platform,
                cookieHeader = mergedCookies,
                amazonHost = amazonHost,
                allowLooseAmazon = allowLooseAmazon,
            )
        if (session != null) {
            captured = true
            latestOnCaptured(session)
            return true
        }
        return false
    }

    // Poll cookies for SPA logins that update cookies via JS without triggering a full navigation
    LaunchedEffect(platform, amazonHost, clearExistingCookies) {
        if (clearExistingCookies) delay(1500)
        while (!captured) {
            delay(1000)
            tryCapture(lastUrl, allowLooseAmazon = false)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.let { wv ->
                runCatching {
                    wv.stopLoading()
                    wv.removeAllViews()
                    wv.destroy()
                }
            }
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties =
            DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
                dismissOnClickOutside = false,
            ),
    ) {
        BackHandler {
            if (webViewRef?.canGoBack() == true && pageError == null) {
                webViewRef?.goBack()
            } else {
                onDismiss()
            }
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "Sign in to ${platform.displayName}",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(painter = painterResource(R.drawable.arrow_back), contentDescription = "Back")
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                statusMessage = null
                                pageError = null
                                webViewRef?.loadUrl(loginUrl)
                            },
                        ) {
                            Icon(painter = painterResource(R.drawable.sync), contentDescription = "Reload")
                        }
                        TextButton(
                            onClick = {
                                if (!tryCapture(lastUrl, allowLooseAmazon = true)) {
                                    statusMessage = "Finish signing in first — no active ${platform.displayName} session detected yet."
                                }
                            },
                        ) {
                            Text("Done")
                        }
                    },
                    colors =
                        TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                )
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (loadProgress in 1..99) {
                        val density = LocalDensity.current
                        val stroke = remember(density) {
                            Stroke(width = with(density) { 3.dp.toPx() }, cap = StrokeCap.Round)
                        }
                        LinearWavyProgressIndicator(
                            progress = { loadProgress / 100f },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            stroke = stroke,
                            trackStroke = stroke,
                        )
                    }
                    statusMessage?.let { msg ->
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                        }
                    }
                    AndroidView(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        factory = { ctx ->
                            WebView(ctx).apply webView@{
                                layoutParams =
                                    ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                    )
                                webViewRef = this
                                val cm = CookieManager.getInstance()
                                cm.setAcceptCookie(true)
                                cm.setAcceptThirdPartyCookies(this@webView, true)

                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    databaseEnabled = true
                                    javaScriptCanOpenWindowsAutomatically = true
                                    setSupportMultipleWindows(false)
                                    cacheMode = WebSettings.LOAD_DEFAULT
                                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                    // Strip "; wv" token so Spotify & Google OAuth render cleanly instead of blank/blocked
                                    val defaultUa = WebSettings.getDefaultUserAgent(ctx)
                                    userAgentString = defaultUa.replace("; wv)", ")").replace("; wv", "")
                                }

                                webChromeClient =
                                    object : WebChromeClient() {
                                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                            loadProgress = newProgress
                                            if (newProgress >= 90) isPageLoading = false
                                        }
                                    }

                                webViewClient =
                                    object : WebViewClient() {
                                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                            super.onPageStarted(view, url, favicon)
                                            isPageLoading = true
                                            pageError = null
                                            if (!url.isNullOrBlank()) lastUrl = url
                                            tryCapture(url, allowLooseAmazon = false)
                                        }

                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            super.onPageFinished(view, url)
                                            isPageLoading = false
                                            if (!url.isNullOrBlank()) lastUrl = url
                                            tryCapture(url, allowLooseAmazon = false)
                                        }

                                        override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                            super.doUpdateVisitedHistory(view, url, isReload)
                                            if (!url.isNullOrBlank()) lastUrl = url
                                            tryCapture(url, allowLooseAmazon = false)
                                        }

                                        override fun onReceivedError(
                                            view: WebView?,
                                            request: WebResourceRequest?,
                                            error: WebResourceError?,
                                        ) {
                                            super.onReceivedError(view, request, error)
                                            if (request?.isForMainFrame == true) {
                                                isPageLoading = false
                                                pageError =
                                                    error?.description?.toString()?.takeIf(String::isNotBlank)
                                                        ?: "Failed to load ${platform.displayName} sign-in page."
                                            }
                                        }
                                    }

                                if (clearExistingCookies) {
                                    cm.removeAllCookies {
                                        cm.flush()
                                        clearCache(true)
                                        post { loadUrl(loginUrl) }
                                    }
                                } else {
                                    loadUrl(loginUrl)
                                }
                            }
                        },
                    )
                }

                if (isPageLoading && pageError == null) {
                    ContainedLoadingIndicator(
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                pageError?.let { err ->
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.surface,
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.error,
                            )
                            Spacer(Modifier.height(16.dp))
                            Button(
                                onClick = {
                                    pageError = null
                                    isPageLoading = true
                                    webViewRef?.loadUrl(loginUrl)
                                },
                                shape = RoundedCornerShape(16.dp),
                            ) {
                                Text("Retry")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlatformPlaylistPickerDialog(
    state: PlatformPickerUiState,
    onRetry: () -> Unit,
    onImportSelected: (ConnectedPlatformAccount, List<RemotePlaylistItem>) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedIds by remember(state.playlists, state.account?.id) { mutableStateOf<Set<String>>(emptySet()) }
    var searchQuery by remember(state.account?.id) { mutableStateOf("") }

    val filtered =
        remember(state.playlists, searchQuery) {
            val q = searchQuery.trim()
            if (q.isBlank()) state.playlists else state.playlists.filter { it.name.contains(q, ignoreCase = true) }
        }
    val allVisibleSelected = filtered.isNotEmpty() && filtered.all { it.id in selectedIds }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.9f)
                    .navigationBarsPadding(),
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(top = 20.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Manage ${state.platform.displayName} playlists",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Choose playlists to import or sync into M3Play.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!state.isLoading && state.account != null) {
                        IconButton(onClick = onRetry) {
                            Icon(painter = painterResource(R.drawable.sync), contentDescription = "Refresh")
                        }
                    }
                }

                state.account?.let { acc ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AccountAvatar(displayName = acc.displayName, avatarUrl = acc.avatarUrl, size = 32.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = acc.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                acc.subtitle?.takeIf(String::isNotBlank)?.let { sub ->
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                if (!state.isLoading && state.error == null && state.playlists.size > 5) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search playlists...") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (!state.isLoading && state.error == null && state.playlists.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${selectedIds.size} of ${state.playlists.size} selected",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        TextButton(
                            onClick = {
                                val visibleIds = filtered.map { it.id }.toSet()
                                selectedIds = if (allVisibleSelected) selectedIds - visibleIds else selectedIds + visibleIds
                            },
                        ) {
                            Text(if (allVisibleSelected) "Clear" else "Select all")
                        }
                    }
                }
            }

            HorizontalDivider()

            when {
                state.isLoading -> {
                    Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            ContainedLoadingIndicator()
                            Text(
                                text = "Loading ${state.account?.displayName ?: state.platform.displayName} playlists...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                state.error != null -> {
                    Box(modifier = Modifier.fillMaxWidth().weight(1f).padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(state.error, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                            Button(onClick = onRetry, shape = RoundedCornerShape(16.dp)) { Text("Retry") }
                        }
                    }
                }
                filtered.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxWidth().weight(1f).padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (searchQuery.isNotBlank()) "No playlists match \"$searchQuery\"." else "No playlists found.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                else -> {
                    val importedIds = state.account?.importedPlaylistIds.orEmpty()
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(filtered, key = { it.id }) { pl ->
                            val selected = pl.id in selectedIds
                            val alreadyImported = pl.id in importedIds
                            val rowShape = MaterialTheme.shapes.large
                            Surface(
                                shape = rowShape,
                                color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(rowShape)
                                        .toggleable(value = selected, role = Role.Checkbox) {
                                            selectedIds = if (selected) selectedIds - pl.id else selectedIds + pl.id
                                        },
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier =
                                            Modifier
                                                .size(48.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = if (pl.isLikedSongs) "♥" else "♪",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        if (!pl.imageUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = pl.imageUrl,
                                                contentDescription = pl.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = pl.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            val subtitle =
                                                when {
                                                    pl.isLikedSongs -> "Saved tracks"
                                                    pl.trackCount > 0 -> "${pl.trackCount} tracks"
                                                    else -> state.platform.displayName
                                                }
                                            Text(
                                                text = subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                            )
                                            if (alreadyImported) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                                ) {
                                                    Text(
                                                        text = "Imported",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Checkbox(checked = selected, onCheckedChange = null)
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(stringResource(android.R.string.cancel))
                }
                Button(
                    enabled = !state.isLoading && state.account != null && selectedIds.isNotEmpty(),
                    onClick = {
                        val acc = state.account ?: return@Button
                        onImportSelected(acc, state.playlists.filter { it.id in selectedIds })
                    },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(if (selectedIds.size <= 1) "Import" else "Import (${selectedIds.size})")
                }
            }
        }
    }
}

@Composable
internal fun ExpressiveImportProgressSheet(
    isVisible: Boolean,
    value: Int,
    title: String?,
    stepText: String?,
    indeterminate: Boolean,
) {
    if (!isVisible) return

    val targetProgress = (value.coerceIn(0, 100)) / 100f
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "import_progress",
    )

    val density = LocalDensity.current
    val waveStroke = remember(density) {
        Stroke(width = with(density) { 4.dp.toPx() }, cap = StrokeCap.Round)
    }

    Dialog(
        onDismissRequest = {},
        properties =
            DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        Box(
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            AnimatedVisibility(
                visible = true,
                enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(),
            ) {
                Surface(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 20.dp),
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 6.dp,
                    shadowElevation = 12.dp,
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            ContainedLoadingIndicator(modifier = Modifier.size(44.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = title?.takeIf(String::isNotBlank) ?: "Working...",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                AnimatedContent(
                                    targetState = stepText?.takeIf(String::isNotBlank) ?: "Please wait...",
                                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                                    label = "import_step_text",
                                ) { text ->
                                    Text(
                                        text = text,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (!indeterminate && value > 0) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        text = "${value.coerceIn(0, 100)}%",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }

                        if (indeterminate) {
                            LinearWavyProgressIndicator(
                                modifier = Modifier.fillMaxWidth().height(10.dp),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                stroke = waveStroke,
                                trackStroke = waveStroke,
                            )
                        } else {
                            LinearWavyProgressIndicator(
                                progress = { animatedProgress },
                                modifier = Modifier.fillMaxWidth().height(10.dp),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                stroke = waveStroke,
                                trackStroke = waveStroke,
                            )
                        }
                    }
                }
            }
        }
    }
}
