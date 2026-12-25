package com.j.m3play.ui.screens.settings

import kotlinx.coroutines.launch

import kotlinx.coroutines.Dispatchers

import com.j.m3play.ui.component.TextFieldDialog

import com.j.m3play.ui.component.InfoLabel

import com.j.m3play.ui.component.DefaultDialog

import com.j.m3play.LocalDatabase

import androidx.compose.ui.text.input.TextFieldValue

import androidx.compose.runtime.rememberCoroutineScope

import androidx.compose.material3.TextButton

import androidx.compose.material3.Checkbox

import android.widget.Toast

import android.content.Context

import android.content.ClipboardManager

import android.content.ClipData

import androidx.compose.material3.MaterialShapes
import com.j.m3play.ui.utils.toPolygonShape

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.j.m3play.App.Companion.forgetAccount
import com.j.m3play.BuildConfig
import com.j.m3play.LocalPlayerAwareWindowInsets
import com.j.m3play.R
import com.j.m3play.constants.AccountChannelHandleKey
import com.j.m3play.constants.AccountEmailKey
import com.j.m3play.constants.AccountNameKey
import com.j.m3play.constants.DataSyncIdKey
import com.j.m3play.constants.InnerTubeCookieKey
import com.j.m3play.constants.PoTokenKey
import com.j.m3play.constants.UseLoginForBrowse
import com.j.m3play.constants.VisitorDataKey
import com.j.m3play.constants.YtmSyncKey
import com.j.m3play.innertube.YouTube
import com.j.m3play.innertube.utils.parseCookieString
import com.j.m3play.ui.component.Material3SettingsGroup
import com.j.m3play.ui.component.Material3SettingsItem
import com.j.m3play.ui.screens.buildLoginRoute
import com.j.m3play.utils.Updater
import com.j.m3play.utils.rememberPreference
import com.j.m3play.viewmodels.HomeViewModel

@Composable
fun AccountSettings(
    navController: NavController,
    onClose: () -> Unit,
    latestVersionName: String
) {
    val context = LocalContext.current

    val (accountNamePref, onAccountNameChange) = rememberPreference(AccountNameKey, "")
    val (accountEmail, onAccountEmailChange) = rememberPreference(AccountEmailKey, "")
    val (accountChannelHandle, onAccountChannelHandleChange) = rememberPreference(AccountChannelHandleKey, "")
    val (innerTubeCookie, onInnerTubeCookieChange) = rememberPreference(InnerTubeCookieKey, "")
    val (poToken, onPoTokenChange) = rememberPreference(PoTokenKey, "")
    val (visitorData, onVisitorDataChange) = rememberPreference(VisitorDataKey, "")
    val (dataSyncId, onDataSyncIdChange) = rememberPreference(DataSyncIdKey, "")

    val isLoggedIn = remember(innerTubeCookie) { "SAPISID" in parseCookieString(innerTubeCookie) }
    val (useLoginForBrowse, onUseLoginForBrowseChange) = rememberPreference(UseLoginForBrowse, true)
    val (ytmSync, onYtmSyncChange) = rememberPreference(YtmSyncKey, true)

    val viewModel: HomeViewModel = hiltViewModel()
    val accountName by viewModel.accountName.collectAsState()
    val accountImageUrl by viewModel.accountImageUrl.collectAsState()

    var showToken by remember { mutableStateOf(false) }
    var showTokenEditor by remember { mutableStateOf(false) }
    var showPlaylistDialog by remember { mutableStateOf(false) }

    val database = LocalDatabase.current
    val coroutineScope = rememberCoroutineScope()
    val hasUpdate = BuildConfig.UPDATER_AVAILABLE && Updater.isUpdateAvailable(latestVersionName, BuildConfig.VERSION_NAME)

    if (showTokenEditor) {
        val formattedToken = remember(
            innerTubeCookie,
            visitorData,
            dataSyncId,
            poToken,
            accountNamePref,
            accountEmail,
            accountChannelHandle
        ) {
            """
            ***INNERTUBE COOKIE*** =$innerTubeCookie
            ***VISITOR DATA*** =$visitorData
            ***DATASYNC ID*** =$dataSyncId
            ***PO TOKEN*** =$poToken
            ***ACCOUNT NAME*** =$accountNamePref
            ***ACCOUNT EMAIL*** =$accountEmail
            ***ACCOUNT CHANNEL HANDLE*** =$accountChannelHandle
            """.trimIndent()
        }

        TextFieldDialog(
            initialTextFieldValue = TextFieldValue(formattedToken),
            singleLine = false,
            maxLines = 20,
            autoFocus = false,
            isInputValid = { input ->
                val trimmed = input.trim()
                trimmed.isNotEmpty() && (
                    trimmed.contains("***INNERTUBE COOKIE***") ||
                        "SAPISID" in parseCookieString(trimmed)
                    )
            },
            onDone = { data ->
                var parsedCookie: String? = null
                val lines = data.lines()
                val hasMarkers = lines.any { it.trimStart().startsWith("***") }
                if (hasMarkers) {
                    lines.forEach { line ->
                        when {
                            line.startsWith("***INNERTUBE COOKIE*** =") -> {
                                parsedCookie = line.substringAfter("***INNERTUBE COOKIE*** =").trim()
                                onInnerTubeCookieChange(parsedCookie.orEmpty())
                            }
                            line.startsWith("***VISITOR DATA*** =") -> {
                                onVisitorDataChange(line.substringAfter("***VISITOR DATA*** =").trim())
                            }
                            line.startsWith("***DATASYNC ID*** =") -> {
                                onDataSyncIdChange(line.substringAfter("***DATASYNC ID*** =").trim())
                            }
                            line.startsWith("***PO TOKEN*** =") -> {
                                onPoTokenChange(line.substringAfter("***PO TOKEN*** =").trim())
                            }
                            line.startsWith("***ACCOUNT NAME*** =") -> {
                                onAccountNameChange(line.substringAfter("***ACCOUNT NAME*** =").trim())
                            }
                            line.startsWith("***ACCOUNT EMAIL*** =") -> {
                                onAccountEmailChange(line.substringAfter("***ACCOUNT EMAIL*** =").trim())
                            }
                            line.startsWith("***ACCOUNT CHANNEL HANDLE*** =") -> {
                                onAccountChannelHandleChange(line.substringAfter("***ACCOUNT CHANNEL HANDLE*** =").trim())
                            }
                        }
                    }
                } else {
                    parsedCookie = data.trim()
                    onInnerTubeCookieChange(parsedCookie.orEmpty())
                }
                val newCookie = parsedCookie
                if (!newCookie.isNullOrBlank()) {
                    runCatching { YouTube.cookie = newCookie }
                }
                showToken = false
            },
            onDismiss = {
                showTokenEditor = false
                showToken = false
            },
            extraContent = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(ClipData.newPlainText("M3Play Token", formattedToken))
                            Toast.makeText(context, R.string.token_copied, Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.token_shown),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    InfoLabel(text = "Keep this token private. Do not share it with anyone.")
                }
            }
        )
    }

    if (showPlaylistDialog) {
        val allPlaylists by database.playlistsByNameAsc().collectAsState(initial = emptyList())
        val syncablePlaylists = remember(allPlaylists) {
            allPlaylists.filter { it.playlist.browseId != null }
        }

        DefaultDialog(
            onDismiss = { showPlaylistDialog = false },
            title = { Text(stringResource(R.string.select_playlist_to_sync)) },
            contentScrollable = true,
            buttons = {
                TextButton(onClick = { showPlaylistDialog = false }) {
                    Text(stringResource(android.R.string.ok))
                }
            }
        ) {
            if (syncablePlaylists.isEmpty()) {
                Text(
                    text = stringResource(R.string.not_logged_in).takeIf { !isLoggedIn } ?: "No YouTube playlists synced yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    syncablePlaylists.forEach { playlist ->
                        val checked = playlist.playlist.isAutoSync
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    coroutineScope.launch(Dispatchers.IO) {
                                        database.query {
                                            update(playlist.playlist.copy(isAutoSync = !checked))
                                        }
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { newVal ->
                                    coroutineScope.launch(Dispatchers.IO) {
                                        database.query {
                                            update(playlist.playlist.copy(isAutoSync = newVal))
                                        }
                                    }
                                }
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = playlist.playlist.name,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .background(Color.Transparent)
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
    ) {
        AccountSettingsHeader(onClose = onClose)

        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            AccountCard(
                isLoggedIn = isLoggedIn,
                accountName = accountName,
                accountEmail = accountEmail,
                accountImageUrl = accountImageUrl,
                onAccountClick = {
                    onClose()
                    if (isLoggedIn) navController.navigate("account")
                    else navController.navigate(buildLoginRoute())
                },
                onLogout = {
                    onInnerTubeCookieChange("")
                    forgetAccount(context)
                }
            )

            AnimatedVisibility(
                visible = isLoggedIn,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Material3SettingsGroup(
                    title = stringResource(R.string.account),
                    items = listOf(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.add_circle),
                            title = { Text(stringResource(R.string.more_content)) },
                            description = { Text(stringResource(R.string.use_login_for_browse_desc)) },
                            trailingContent = {
                                Switch(
                                    checked = useLoginForBrowse,
                                    onCheckedChange = {
                                        YouTube.useLoginForBrowse = it
                                        onUseLoginForBrowseChange(it)
                                    },
                                    thumbContent = { Icon(painterResource(if (useLoginForBrowse) R.drawable.check else R.drawable.close), null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
                                )
                            },
                            onClick = {
                                val newState = !useLoginForBrowse
                                YouTube.useLoginForBrowse = newState
                                onUseLoginForBrowseChange(newState)
                            }
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.cached),
                            title = { Text(stringResource(R.string.yt_sync)) },
                            trailingContent = {
                                Switch(
                                    checked = ytmSync,
                                    onCheckedChange = onYtmSyncChange,
                                    thumbContent = { Icon(painterResource(if (ytmSync) R.drawable.check else R.drawable.close), null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
                                )
                            },
                            onClick = { onYtmSyncChange(!ytmSync) }
                        )
                    )
                )
            }

            Material3SettingsGroup(
                title = stringResource(R.string.integration),
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.playlist_add),
                        title = { Text(stringResource(R.string.select_playlist_to_sync)) },
                        onClick = { showPlaylistDialog = true }
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.integration),
                        title = { Text(stringResource(R.string.integration)) },
                        description = { Text(stringResource(R.string.account_integrations_summary)) },
                        showChevron = true,
                        onClick = {
                            onClose()
                            navController.navigate("settings/integration")
                        }
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.fire),
                        title = { Text(stringResource(R.string.music_together)) },
                        showChevron = true,
                        onClick = {
                            onClose()
                            navController.navigate("settings/music_together")
                        }
                    )
                )
            )

            Material3SettingsGroup(
                title = stringResource(R.string.misc),
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.token),
                        title = {
                            Text(
                                when {
                                    !isLoggedIn -> stringResource(R.string.advanced_login)
                                    showToken -> stringResource(R.string.token_shown)
                                    else -> stringResource(R.string.token_hidden)
                                }
                            )
                        },
                        onClick = {
                            if (!isLoggedIn) showTokenEditor = true
                            else if (!showToken) showToken = true
                            else showTokenEditor = true
                        }
                    )
                )
            )

            Material3SettingsGroup(
                items = buildList {
                    add(Material3SettingsItem(
                        icon = painterResource(R.drawable.settings),
                        title = { Text(stringResource(R.string.settings)) },
                        showBadge = hasUpdate,
                        showChevron = true,
                        onClick = {
                            onClose()
                            navController.navigate("settings")
                        }
                    ))
                    if (hasUpdate) {
                        add(Material3SettingsItem(
                            icon = painterResource(R.drawable.update),
                            title = { Text(stringResource(R.string.new_version_available)) },
                            description = { Text(latestVersionName) },
                            showChevron = true,
                            onClick = {
                                onClose()
                                navController.navigate("settings/update")
                            }
                        ))
                    }
                }
            )

            AppVersionFooter()
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun AccountSettingsHeader(onClose: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.08f)
                    )
                )
            )
            .padding(top = 8.dp, bottom = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_app_logo),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = stringResource(id = R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            IconButton(
                onClick = onClose,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                )
            ) {
                Icon(
                    painter = painterResource(R.drawable.close),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AccountCard(
    isLoggedIn: Boolean,
    accountName: String,
    accountEmail: String,
    accountImageUrl: String?,
    onAccountClick: () -> Unit,
    onLogout: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(32.dp))
            .clickable(onClick = onAccountClick),
        shape = RoundedCornerShape(32.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isLoggedIn) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.42f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(MaterialShapes.Cookie9Sided.toPolygonShape())
                    .background(
                        if (isLoggedIn) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.1f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isLoggedIn && accountImageUrl != null) {
                    AsyncImage(
                        model = accountImageUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(64.dp).clip(MaterialShapes.Cookie9Sided.toPolygonShape())
                    )
                } else {
                    Icon(
                        painter = painterResource(if (isLoggedIn) R.drawable.account else R.drawable.login),
                        contentDescription = null,
                        modifier = Modifier.size(32.dp),
                        tint = if (isLoggedIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isLoggedIn) accountName else stringResource(R.string.login),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (isLoggedIn && accountEmail.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = accountEmail,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (!isLoggedIn) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.not_logged_in),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isLoggedIn) {
                FilledTonalButton(
                    onClick = onLogout,
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.action_logout),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Icon(
                    painter = painterResource(R.drawable.arrow_forward),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AppVersionFooter() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f)
        )
    }
}
