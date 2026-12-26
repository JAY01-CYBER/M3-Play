/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.ui.screens.settings

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.j.m3play.backup.ImportPlatform
import com.j.m3play.backup.PlatformAccountImporter
import com.j.m3play.backup.PlatformSession
import com.j.m3play.backup.RemotePlaylistItem
import com.j.m3play.viewmodels.PlatformPickerUiState
import kotlinx.coroutines.delay

@Composable
internal fun PlatformImportOptionsDialog(
    platform: ImportPlatform,
    isConnected: Boolean,
    onConnectOrBrowse: () -> Unit,
    onDisconnect: () -> Unit,
    onPasteLink: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(platform.displayName) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text =
                        if (isConnected) {
                            "Your ${platform.displayName} account is connected. Choose playlists to import or paste a link."
                        } else {
                            "Sign in to your ${platform.displayName} account to import private playlists and Liked Songs, or paste a public link."
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onConnectOrBrowse,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (isConnected) "Choose ${platform.displayName} playlists"
                        else "Connect ${platform.displayName} account",
                    )
                }
                OutlinedButton(
                    onClick = onPasteLink,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Paste a ${platform.displayName} link")
                }
                if (isConnected) {
                    TextButton(
                        onClick = onDisconnect,
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text("Disconnect account", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

@Composable
internal fun AmazonMarketplacePickerDialog(
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose Amazon Music region") },
        text = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(PlatformAccountImporter.amazonMarketplaces, key = { it.host }) { market ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelect(market.host) },
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(
                                text = market.label,
                                style = MaterialTheme.typography.titleSmall,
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
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun PlatformWebLoginDialog(
    platform: ImportPlatform,
    amazonHost: String = "music.amazon.in",
    onSessionCaptured: (PlatformSession) -> Unit,
    onDismiss: () -> Unit,
) {
    val loginUrl = remember(platform, amazonHost) { PlatformAccountImporter.loginUrlFor(platform, amazonHost) }
    val cookieUrl = remember(platform, amazonHost) { PlatformAccountImporter.cookieUrlFor(platform, amazonHost) }
    val latestOnCaptured by rememberUpdatedState(onSessionCaptured)

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var captured by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    fun tryCapture(allowLooseAmazon: Boolean): Boolean {
        if (captured) return true
        val cm = CookieManager.getInstance()
        runCatching { cm.flush() }
        val cookies = cm.getCookie(cookieUrl) ?: cm.getCookie(loginUrl)
        val session =
            PlatformAccountImporter.extractSessionFromCookies(
                platform = platform,
                cookieHeader = cookies,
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

    // Poll cookies periodically for SPA logins that update cookies via JS without full page reload
    LaunchedEffect(platform, amazonHost) {
        while (!captured) {
            delay(1200)
            tryCapture(allowLooseAmazon = false)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.let { wv ->
                runCatching {
                    wv.stopLoading()
                    wv.destroy()
                }
            }
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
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
                        TextButton(onClick = onDismiss) {
                            Text("Close")
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = {
                                statusMessage = null
                                webViewRef?.loadUrl(loginUrl)
                            },
                        ) {
                            Text("Reload")
                        }
                        TextButton(
                            onClick = {
                                if (!tryCapture(allowLooseAmazon = true)) {
                                    statusMessage = "Sign in first — no active ${platform.displayName} session detected yet."
                                }
                            },
                        ) {
                            Text("Done")
                        }
                    },
                )
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
            ) {
                if (loadProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { loadProgress / 100f },
                        modifier = Modifier.fillMaxWidth(),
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
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            webViewRef = this
                            val cm = CookieManager.getInstance()
                            cm.setAcceptCookie(true)
                            cm.setAcceptThirdPartyCookies(this, true)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            webChromeClient =
                                object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        loadProgress = newProgress
                                    }
                                }
                            webViewClient =
                                object : WebViewClient() {
                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        super.onPageFinished(view, url)
                                        tryCapture(allowLooseAmazon = false)
                                    }

                                    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                        super.doUpdateVisitedHistory(view, url, isReload)
                                        tryCapture(allowLooseAmazon = false)
                                    }
                                }
                            loadUrl(loginUrl)
                        }
                    },
                )
            }
        }
    }
}

@Composable
internal fun PlatformPlaylistPickerDialog(
    state: PlatformPickerUiState,
    onRetry: () -> Unit,
    onImportSelected: (List<RemotePlaylistItem>) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedIds by remember(state.playlists) { mutableStateOf<Set<String>>(emptySet()) }
    val allSelected = state.playlists.isNotEmpty() && selectedIds.size == state.playlists.size

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose ${state.platform.displayName} playlists") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when {
                    state.isLoading -> {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    text = "Loading your ${state.platform.displayName} playlists...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    state.error != null -> {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = state.error,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                            OutlinedButton(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
                                Text("Retry")
                            }
                        }
                    }
                    state.playlists.isEmpty() -> {
                        Text(
                            text = "No playlists were found on this ${state.platform.displayName} account.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    else -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${selectedIds.size} selected",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    selectedIds =
                                        if (allSelected) emptySet()
                                        else state.playlists.mapTo(linkedSetOf()) { it.id }
                                },
                            ) {
                                Text(if (allSelected) "Clear" else "Select all")
                            }
                        }
                        HorizontalDivider()
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(state.playlists, key = { it.id }) { pl ->
                                val selected = pl.id in selectedIds
                                val shape = RoundedCornerShape(14.dp)
                                Surface(
                                    shape = shape,
                                    color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(shape)
                                            .toggleable(value = selected, role = Role.Checkbox) {
                                                selectedIds = if (selected) selectedIds - pl.id else selectedIds + pl.id
                                            },
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Box(
                                            modifier =
                                                Modifier
                                                    .size(44.dp)
                                                    .clip(RoundedCornerShape(10.dp))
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
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = pl.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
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
                                        }
                                        Checkbox(
                                            checked = selected,
                                            onCheckedChange = null,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !state.isLoading && selectedIds.isNotEmpty(),
                onClick = {
                    val chosen = state.playlists.filter { it.id in selectedIds }
                    onImportSelected(chosen)
                },
            ) {
                Text(
                    if (selectedIds.size <= 1) "Import"
                    else "Import (${selectedIds.size})",
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}
