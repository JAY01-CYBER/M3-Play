package com.j.m3play.ui.screens.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.j.m3play.BuildConfig
import com.j.m3play.LocalPlayerAwareWindowInsets
import com.j.m3play.R
import com.j.m3play.constants.EnableUpdateNotificationKey
import com.j.m3play.ui.component.ExpressiveBottomSheet
import com.j.m3play.ui.component.IconButton
import com.j.m3play.ui.component.Material3SettingsGroup
import com.j.m3play.ui.component.Material3SettingsItem
import com.j.m3play.ui.component.hazeGlassTopBarColors
import com.j.m3play.ui.component.hazeTopBarGlass
import com.j.m3play.ui.component.hazeTopBarSource
import com.j.m3play.ui.utils.backToMain
import com.j.m3play.utils.ReleaseInfo
import com.j.m3play.utils.UpdateDownloadService
import com.j.m3play.utils.UpdateDownloadState
import com.j.m3play.utils.UpdateDownloadStateHolder
import com.j.m3play.utils.UpdateInstaller
import com.j.m3play.utils.UpdateNotificationManager
import com.j.m3play.utils.Updater
import com.j.m3play.utils.rememberPreference
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val (notificationsEnabled, setNotificationsEnabled) = rememberPreference(EnableUpdateNotificationKey, false)
    val downloadState by UpdateDownloadStateHolder.state.collectAsStateWithLifecycle()

    var latestVersion by remember { mutableStateOf<String?>(null) }
    var latestRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var checkError by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }

    var showNotificationDialog by remember { mutableStateOf(false) }
    var showDownloadConfirmSheet by remember { mutableStateOf(false) }
    var showProgressSheet by remember { mutableStateOf(false) }
    var showInstallPermissionSheet by remember { mutableStateOf(false) }
    var showInstallReadySheet by remember { mutableStateOf(false) }
    var showFailedSheet by remember { mutableStateOf(false) }
    var pendingInstallFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    var lastHandledCompletedAtMs by rememberSaveable { mutableLongStateOf(0L) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            setNotificationsEnabled(true)
            UpdateNotificationManager.schedulePeriodicUpdateCheck(context)
            val release = latestRelease
            val ver = latestVersion
            if (release != null && ver != null && Updater.isUpdateAvailable(ver, BuildConfig.VERSION_NAME)) {
                scope.launch {
                    UpdateNotificationManager.notifyIfNewVersion(
                        context = context,
                        latestVersion = ver,
                        downloadUrl = Updater.getDownloadUrl(release),
                    )
                }
            }
        }
    }

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        val filePath = pendingInstallFilePath
        if (filePath != null && UpdateInstaller.canInstallPackages(context)) {
            UpdateInstaller.launchInstall(context, File(filePath))
        }
    }

    fun requestInstall(file: File) {
        if (!file.exists()) {
            checkError = "Downloaded update file not found. Please download again."
            UpdateDownloadStateHolder.reset()
            return
        }
        pendingInstallFilePath = file.absolutePath
        if (UpdateInstaller.canInstallPackages(context)) {
            UpdateInstaller.launchInstall(context, file)
        } else {
            showInstallPermissionSheet = true
        }
    }

    fun checkForUpdate() {
        if (checking) return
        checking = true
        checkError = null
        scope.launch {
            val result = Updater.getLatestReleaseInfo()
            result.onSuccess { release ->
                latestRelease = release
                latestVersion = Updater.releaseVersionName(release)
            }.onFailure {
                latestRelease = null
                latestVersion = null
                checkError = it.message ?: "Unable to check for updates"
            }
            checking = false
        }
    }

    fun startUpdateDownload(version: String, url: String?) {
        showDownloadConfirmSheet = false
        showFailedSheet = false
        if (url.isNullOrBlank()) {
            checkError = "No APK asset found for this device."
            return
        }
        UpdateDownloadService.startDownload(
            context = context,
            version = version,
            downloadUrl = url,
        )
        showProgressSheet = true
    }

    LaunchedEffect(Unit) {
        checkForUpdate()
    }

    LaunchedEffect(downloadState) {
        when (val state = downloadState) {
            is UpdateDownloadState.Downloading -> {
                showProgressSheet = true
                showFailedSheet = false
            }

            is UpdateDownloadState.ReadyToInstall -> {
                showProgressSheet = false
                showFailedSheet = false
                pendingInstallFilePath = state.apkFilePath
                if (state.completedAtMs != lastHandledCompletedAtMs) {
                    lastHandledCompletedAtMs = state.completedAtMs
                    val apkFile = File(state.apkFilePath)
                    if (UpdateInstaller.canInstallPackages(context)) {
                        showInstallReadySheet = true
                        UpdateInstaller.launchInstall(context, apkFile)
                    } else {
                        showInstallPermissionSheet = true
                    }
                }
            }

            is UpdateDownloadState.Failed -> {
                showProgressSheet = false
                showFailedSheet = true
            }

            UpdateDownloadState.Cancelled, UpdateDownloadState.Idle -> {
                showProgressSheet = false
            }
        }
    }

    val hasUpdate = BuildConfig.UPDATER_AVAILABLE &&
        latestVersion?.let { Updater.isUpdateAvailable(it, BuildConfig.VERSION_NAME) } == true
    val isDownloading = downloadState is UpdateDownloadState.Downloading
    val readyState = downloadState as? UpdateDownloadState.ReadyToInstall

    // 1. Enable Notifications bottom sheet (exact reference style)
    if (showNotificationDialog) {
        ExpressiveBottomSheet(onDismiss = { showNotificationDialog = false }) {
            Text(
                text = stringResource(R.string.enable_notifications),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.enable_update_notifications_desc),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            ) {
                TextButton(onClick = { showNotificationDialog = false }) {
                    Text(stringResource(R.string.cancel_button))
                }
                TextButton(
                    onClick = {
                        showNotificationDialog = false
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS,
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            setNotificationsEnabled(true)
                            UpdateNotificationManager.schedulePeriodicUpdateCheck(context)
                            val release = latestRelease
                            val ver = latestVersion
                            if (release != null && ver != null && Updater.isUpdateAvailable(ver, BuildConfig.VERSION_NAME)) {
                                scope.launch {
                                    UpdateNotificationManager.notifyIfNewVersion(
                                        context = context,
                                        latestVersion = ver,
                                        downloadUrl = Updater.getDownloadUrl(release),
                                    )
                                }
                            }
                        }
                    },
                ) {
                    Text(stringResource(R.string.enable))
                }
            }
        }
    }

    // 2. Confirm Update Download bottom sheet
    if (showDownloadConfirmSheet && latestVersion != null && latestRelease != null) {
        val ver = latestVersion!!
        val release = latestRelease!!
        ExpressiveBottomSheet(onDismiss = { showDownloadConfirmSheet = false }) {
            Text(
                text = stringResource(R.string.update_confirm_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(
                    R.string.update_confirm_desc,
                    ver,
                    Updater.getAssetFileName(),
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            ) {
                TextButton(onClick = { showDownloadConfirmSheet = false }) {
                    Text(stringResource(R.string.cancel_button))
                }
                TextButton(
                    onClick = { startUpdateDownload(ver, Updater.getDownloadUrl(release)) },
                ) {
                    Text(stringResource(R.string.update_download_action))
                }
            }
        }
    }

    // 3. Live Download Progress bottom sheet
    val downloadingState = downloadState as? UpdateDownloadState.Downloading
    if (showProgressSheet && downloadingState != null) {
        ExpressiveBottomSheet(onDismiss = { showProgressSheet = false }) {
            Text(
                text = stringResource(R.string.update_downloading_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (downloadingState.totalBytes > 0L) {
                    stringResource(
                        R.string.update_download_progress_text,
                        downloadingState.version,
                        downloadingState.progressPercent,
                    )
                } else {
                    stringResource(R.string.update_downloading_preparing)
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            if (downloadingState.totalBytes > 0L) {
                LinearProgressIndicator(
                    progress = { (downloadingState.progressPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "${downloadingState.progressPercent}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${UpdateInstaller.formatBytes(downloadingState.downloadedBytes)} / ${UpdateInstaller.formatBytes(downloadingState.totalBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                )
            }
            Spacer(Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            ) {
                TextButton(
                    onClick = {
                        UpdateDownloadService.cancelDownload(context)
                        showProgressSheet = false
                    },
                ) {
                    Text(stringResource(R.string.cancel_button))
                }
                TextButton(onClick = { showProgressSheet = false }) {
                    Text(stringResource(R.string.update_hide))
                }
            }
        }
    }

    // 4. Allow Unknown Apps permission bottom sheet
    if (showInstallPermissionSheet) {
        ExpressiveBottomSheet(onDismiss = { showInstallPermissionSheet = false }) {
            Text(
                text = stringResource(R.string.update_install_permission_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.update_install_permission_desc),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            ) {
                TextButton(onClick = { showInstallPermissionSheet = false }) {
                    Text(stringResource(R.string.cancel_button))
                }
                TextButton(
                    onClick = {
                        showInstallPermissionSheet = false
                        unknownSourcesLauncher.launch(
                            UpdateInstaller.createUnknownSourcesSettingsIntent(context),
                        )
                    },
                ) {
                    Text(stringResource(R.string.update_open_settings))
                }
            }
        }
    }

    // 5. Ready to Install bottom sheet
    if (showInstallReadySheet && readyState != null) {
        ExpressiveBottomSheet(onDismiss = { showInstallReadySheet = false }) {
            Text(
                text = stringResource(R.string.update_ready_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.update_ready_desc, readyState.version),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            ) {
                TextButton(onClick = { showInstallReadySheet = false }) {
                    Text(stringResource(R.string.update_close))
                }
                TextButton(
                    onClick = {
                        showInstallReadySheet = false
                        requestInstall(File(readyState.apkFilePath))
                    },
                ) {
                    Text(stringResource(R.string.update_install_action))
                }
            }
        }
    }

    // 6. Download Failed bottom sheet
    val failedState = downloadState as? UpdateDownloadState.Failed
    if (showFailedSheet && failedState != null) {
        ExpressiveBottomSheet(onDismiss = { showFailedSheet = false }) {
            Text(
                text = stringResource(R.string.update_failed_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = failedState.message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            ) {
                TextButton(
                    onClick = {
                        showFailedSheet = false
                        UpdateDownloadStateHolder.reset()
                    },
                ) {
                    Text(stringResource(R.string.update_close))
                }
                TextButton(
                    onClick = {
                        startUpdateDownload(
                            version = failedState.version,
                            url = failedState.downloadUrl ?: latestRelease?.let { Updater.getDownloadUrl(it) },
                        )
                    },
                ) {
                    Text(stringResource(R.string.update_retry))
                }
            }
        }
    }

    val topBarHazeState = rememberHazeState()

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                modifier = Modifier.hazeTopBarGlass(topBarHazeState),
                title = { Text(stringResource(R.string.updates), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(
                        onClick = navController::navigateUp,
                        onLongClick = navController::backToMain,
                    ) {
                        Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = hazeGlassTopBarColors(),
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
    ) { padding ->
        val bottomInsets = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .hazeTopBarSource(topBarHazeState)
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal)),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = bottomInsets + 40.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(32.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    elevation = CardDefaults.cardElevation(0.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                        MaterialTheme.colorScheme.surfaceContainerHigh,
                                    ),
                                ),
                            )
                            .padding(20.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            ) {
                                Box(
                                    modifier = Modifier.size(56.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.update),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(28.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.current_version),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    BuildConfig.VERSION_NAME,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(Modifier.height(6.dp))
                                val statusText = when {
                                    checking -> "Checking GitHub releases…"
                                    checkError != null -> checkError!!
                                    hasUpdate -> "Update available: $latestVersion"
                                    latestVersion != null && !Updater.isSameVersion(latestVersion!!, BuildConfig.VERSION_NAME) ->
                                        "You're up to date (latest release: v$latestVersion)"
                                    latestVersion != null -> "You're up to date"
                                    else -> "Checking…"
                                }
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (hasUpdate) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    fontWeight = if (hasUpdate) FontWeight.Bold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = { checkForUpdate() },
                    enabled = !checking,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Text(
                        if (checking) "Checking…" else stringResource(R.string.check_for_updates),
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            if (isDownloading && downloadingState != null) {
                item {
                    Button(
                        onClick = { showProgressSheet = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Text(
                            text = if (downloadingState.totalBytes > 0L) {
                                "Downloading… ${downloadingState.progressPercent}%"
                            } else {
                                "Downloading…"
                            },
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            } else if (readyState != null && File(readyState.apkFilePath).exists()) {
                item {
                    Button(
                        onClick = { requestInstall(File(readyState.apkFilePath)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Text(stringResource(R.string.update_install_now), fontWeight = FontWeight.Bold)
                    }
                }
            } else if (hasUpdate) {
                item {
                    Button(
                        onClick = { showDownloadConfirmSheet = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Text(stringResource(R.string.download_update), fontWeight = FontWeight.Bold)
                    }
                }
            }

            item {
                Material3SettingsGroup(
                    title = "Notification Settings",
                    items = listOf(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.info),
                            title = { Text(stringResource(R.string.enable_update_notification)) },
                            description = {
                                Text(
                                    if (notificationsEnabled) {
                                        stringResource(R.string.stable_github_updates_enabled)
                                    } else {
                                        "Disabled"
                                    },
                                )
                            },
                            trailingContent = {
                                Switch(
                                    checked = notificationsEnabled,
                                    onCheckedChange = { enabled ->
                                        if (enabled) {
                                            showNotificationDialog = true
                                        } else {
                                            setNotificationsEnabled(false)
                                            UpdateNotificationManager.cancelPeriodicUpdateCheck(context)
                                        }
                                    },
                                    thumbContent = {
                                        Icon(
                                            painterResource(if (notificationsEnabled) R.drawable.check else R.drawable.close),
                                            null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = {
                                if (!notificationsEnabled) {
                                    showNotificationDialog = true
                                } else {
                                    setNotificationsEnabled(false)
                                    UpdateNotificationManager.cancelPeriodicUpdateCheck(context)
                                }
                            },
                        ),
                    ),
                )
            }

            item {
                val showChangelog = com.j.m3play.LocalChangelogState.current
                Button(
                    onClick = { showChangelog.value = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                ) {
                    Icon(
                        painterResource(R.drawable.update),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.view_changelog), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
