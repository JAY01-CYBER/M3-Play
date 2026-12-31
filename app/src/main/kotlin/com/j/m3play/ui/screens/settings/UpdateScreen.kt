@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.j.m3play.ui.screens.settings

import android.Manifest
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.icu.text.RelativeDateTimeFormatter
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.j.m3play.BuildConfig
import com.j.m3play.LocalPlayerAwareWindowInsets
import com.j.m3play.R
import com.j.m3play.constants.EnableUpdateNotificationKey
import com.j.m3play.constants.GitHubReleasesLastCheckedAtKey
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Date

@Composable
fun UpdateScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    val (notificationsEnabled, setNotificationsEnabled) = rememberPreference(EnableUpdateNotificationKey, false)
    val (lastCheckedAtMs) = rememberPreference(GitHubReleasesLastCheckedAtKey, 0L)
    val downloadState by UpdateDownloadStateHolder.state.collectAsStateWithLifecycle()

    var releases by remember { mutableStateOf<List<ReleaseInfo>>(emptyList()) }
    var latestRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var latestVersion by remember { mutableStateOf<String?>(null) }
    var checkError by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }

    var showDetails by rememberSaveable { mutableStateOf(false) }
    var expandedRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var showNotificationDialog by remember { mutableStateOf(false) }
    var showInstallPermissionSheet by remember { mutableStateOf(false) }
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

    fun checkForUpdate(forceRefresh: Boolean = false) {
        if (checking) return
        checking = true
        checkError = null
        scope.launch {
            val result = Updater.getAllReleases(perPage = 30, forceRefresh = forceRefresh)
            result.onSuccess { list ->
                releases = list
                val latest = Updater.findLatestRelease(list)
                latestRelease = latest
                latestVersion = latest?.let { Updater.releaseVersionName(it) }
                if (latest == null) {
                    checkError = "No releases found"
                }
            }.onFailure {
                checkError = it.message ?: "Unable to check for updates"
            }
            checking = false
        }
    }

    fun startUpdateDownload(version: String, url: String?) {
        if (url.isNullOrBlank()) {
            checkError = "No APK asset found for this device."
            return
        }
        checkError = null
        UpdateDownloadService.startDownload(
            context = context,
            version = version,
            downloadUrl = url,
        )
    }

    LaunchedEffect(Unit) {
        val cached = Updater.getCachedReleases()
        if (cached.isNotEmpty()) {
            releases = cached
            val latest = Updater.findLatestRelease(cached)
            latestRelease = latest
            latestVersion = latest?.let { Updater.releaseVersionName(it) }
        }
        checkForUpdate(forceRefresh = false)
    }

    LaunchedEffect(downloadState) {
        when (val state = downloadState) {
            is UpdateDownloadState.ReadyToInstall -> {
                pendingInstallFilePath = state.apkFilePath
                if (state.completedAtMs != lastHandledCompletedAtMs) {
                    lastHandledCompletedAtMs = state.completedAtMs
                    val apkFile = File(state.apkFilePath)
                    if (UpdateInstaller.canInstallPackages(context)) {
                        UpdateInstaller.launchInstall(context, apkFile)
                    } else {
                        showInstallPermissionSheet = true
                    }
                }
            }

            else -> Unit
        }
    }

    BackHandler(enabled = showDetails) {
        showDetails = false
    }

    val hasUpdate = BuildConfig.UPDATER_AVAILABLE &&
        latestVersion?.let { Updater.isUpdateAvailable(it, BuildConfig.VERSION_NAME) } == true
    val downloadingState = downloadState as? UpdateDownloadState.Downloading
    val readyState = (downloadState as? UpdateDownloadState.ReadyToInstall)?.takeIf { File(it.apkFilePath).exists() }
    val failedState = downloadState as? UpdateDownloadState.Failed
    val activeRelease = if (hasUpdate) latestRelease else null

    // Notification confirmation sheet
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

    // Install unknown apps permission sheet
    if (showInstallPermissionSheet) {
        ExpressiveBottomSheet(onDismiss = { showInstallPermissionSheet = false }) {
            Text(
                text = "Allow app installs",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "To install updates directly, enable \"Install unknown apps\" for M3Play in Android settings.",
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
                Button(
                    onClick = {
                        showInstallPermissionSheet = false
                        unknownSourcesLauncher.launch(UpdateInstaller.createUnknownSourcesSettingsIntent(context))
                    },
                    shape = RoundedCornerShape(24.dp),
                ) {
                    Text("Open settings")
                }
            }
        }
    }

    // Release notes bottom sheet (Metrolist style)
    expandedRelease?.let { release ->
        val versionName = Updater.releaseVersionName(release)
        val matchingAsset = remember(release) { Updater.getMatchingAsset(release) }
        ExpressiveBottomSheet(onDismiss = { expandedRelease = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = "Release v$versionName",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                MetrolistUpdateInfo(
                    version = "v$versionName",
                    details = buildList {
                        release.publishedAt.substringBefore('T').takeIf { it.isNotBlank() }?.let {
                            add("Date" to it)
                        }
                        matchingAsset?.size?.takeIf { it > 0L }?.let {
                            add("Size" to UpdateInstaller.formatBytes(it))
                        }
                    },
                )
                ReleaseNotesMarkdown(
                    content = release.body.orEmpty().ifBlank { "No release notes provided." },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                ) {
                    if (release.htmlUrl.isNotBlank()) {
                        TextButton(onClick = { runCatching { uriHandler.openUri(release.htmlUrl) } }) {
                            Text("GitHub")
                        }
                    }
                    Button(
                        onClick = { expandedRelease = null },
                        shape = RoundedCornerShape(24.dp),
                    ) {
                        Text("Close")
                    }
                }
            }
        }
    }

    AnimatedContent(
        targetState = showDetails,
        transitionSpec = {
            if (targetState) {
                (slideInHorizontally(tween(260)) { it / 4 } + fadeIn(tween(220))) togetherWith
                    (slideOutHorizontally(tween(220)) { -it / 6 } + fadeOut(tween(180)))
            } else {
                (slideInHorizontally(tween(260)) { -it / 4 } + fadeIn(tween(220))) togetherWith
                    (slideOutHorizontally(tween(220)) { it / 6 } + fadeOut(tween(180)))
            }
        },
        label = "updates_screen_transition",
    ) { inDetails ->
        if (!inDetails) {
            UpdatesHubView(
                navController = navController,
                scrollBehavior = scrollBehavior,
                checking = checking,
                hasUpdate = hasUpdate,
                latestVersion = latestVersion,
                checkError = checkError,
                downloadingState = downloadingState,
                readyState = readyState,
                failedState = failedState,
                notificationsEnabled = notificationsEnabled,
                releases = releases,
                onOpenDetails = { showDetails = true },
                onToggleNotifications = { enabled ->
                    if (enabled) {
                        showNotificationDialog = true
                    } else {
                        setNotificationsEnabled(false)
                        UpdateNotificationManager.cancelPeriodicUpdateCheck(context)
                    }
                },
                onOpenNotificationSettings = {
                    runCatching { context.startActivity(appNotificationSettingsIntent(context)) }
                },
                onShareApk = {
                    scope.launch {
                        try {
                            shareInstalledApk(context)
                        } catch (error: CancellationException) {
                            throw error
                        } catch (_: Exception) {
                            Toast.makeText(context, "Unable to share APK", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onOpenReleaseNotes = { expandedRelease = it },
            )
        } else {
            UpdateDetailsView(
                checking = checking,
                hasUpdate = hasUpdate,
                activeRelease = activeRelease,
                latestVersion = latestVersion,
                lastCheckedAtMs = lastCheckedAtMs,
                checkError = checkError,
                downloadingState = downloadingState,
                readyState = readyState,
                failedState = failedState,
                onNavigateBack = { showDetails = false },
                onCheckForUpdate = { checkForUpdate(forceRefresh = true) },
                onDownload = {
                    val release = activeRelease ?: latestRelease
                    val ver = latestVersion
                    if (release != null && ver != null) {
                        startUpdateDownload(ver, Updater.getDownloadUrl(release))
                    } else {
                        checkForUpdate(forceRefresh = true)
                    }
                },
                onCancelDownload = { UpdateDownloadService.cancelDownload(context) },
                onInstall = { path -> requestInstall(File(path)) },
                onRetry = {
                    val url = failedState?.downloadUrl ?: latestRelease?.let { Updater.getDownloadUrl(it) }
                    val ver = failedState?.version ?: latestVersion
                    if (url != null && ver != null) {
                        startUpdateDownload(ver, url)
                    } else {
                        checkForUpdate(forceRefresh = true)
                    }
                },
            )
        }
    }
}

@Composable
private fun UpdatesHubView(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    checking: Boolean,
    hasUpdate: Boolean,
    latestVersion: String?,
    checkError: String?,
    downloadingState: UpdateDownloadState.Downloading?,
    readyState: UpdateDownloadState.ReadyToInstall?,
    failedState: UpdateDownloadState.Failed?,
    notificationsEnabled: Boolean,
    releases: List<ReleaseInfo>,
    onOpenDetails: () -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onShareApk: () -> Unit,
    onOpenReleaseNotes: (ReleaseInfo) -> Unit,
) {
    val topBarHazeState = rememberHazeState()
    val showChangelog = com.j.m3play.LocalChangelogState.current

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

        val statusPending = hasUpdate || downloadingState != null || readyState != null
        val statusHasError = checkError != null || failedState != null
        val statusSubtitle = when {
            downloadingState != null -> {
                val pct = if (downloadingState.totalBytes > 0L) " ${downloadingState.progressPercent}%" else ""
                "Downloading v${downloadingState.version}$pct"
            }
            readyState != null -> "Update ready to install (v${readyState.version})"
            statusHasError -> failedState?.message ?: checkError ?: "Unable to check for updates"
            checking -> "Checking for updates…"
            hasUpdate && latestVersion != null -> "Update available · v$latestVersion"
            else -> "Up to date · v${BuildConfig.VERSION_NAME}"
        }
        val statusTint = when {
            statusPending -> MaterialTheme.colorScheme.tertiary
            statusHasError -> MaterialTheme.colorScheme.error
            checking -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.primary
        }
        val statusContainer = when {
            statusPending -> MaterialTheme.colorScheme.tertiaryContainer
            statusHasError -> MaterialTheme.colorScheme.errorContainer
            else -> MaterialTheme.colorScheme.primaryContainer
        }
        val statusIconRes = when {
            statusPending -> R.drawable.update
            statusHasError -> R.drawable.error
            else -> R.drawable.check
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .hazeTopBarSource(topBarHazeState)
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal)),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding() + 8.dp,
                bottom = bottomInsets + 40.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. Metrolist-style Status Overview Item
            item {
                Material3SettingsGroup(
                    items = listOf(
                        Material3SettingsItem(
                            leadingContent = {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(statusContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(statusIconRes),
                                        contentDescription = null,
                                        tint = statusTint,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            },
                            title = { Text(stringResource(R.string.updates)) },
                            description = {
                                Text(
                                    text = statusSubtitle,
                                    color = if (statusPending) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (statusPending) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            },
                            isHighlighted = statusPending,
                            showBadge = statusPending,
                            showChevron = true,
                            onClick = onOpenDetails,
                        ),
                    ),
                )
            }

            // 2. General Settings Group (Metrolist layout)
            item {
                Material3SettingsGroup(
                    title = "GENERAL",
                    items = listOf(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.info),
                            title = { Text(stringResource(R.string.enable_update_notification)) },
                            description = {
                                Text(
                                    if (notificationsEnabled) {
                                        stringResource(R.string.stable_github_updates_enabled)
                                    } else {
                                        "Get notified when a new stable release is published"
                                    },
                                )
                            },
                            trailingContent = {
                                Switch(
                                    checked = notificationsEnabled,
                                    onCheckedChange = onToggleNotifications,
                                    thumbContent = {
                                        Icon(
                                            painterResource(if (notificationsEnabled) R.drawable.check else R.drawable.close),
                                            null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onToggleNotifications(!notificationsEnabled) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.update),
                            title = { Text("Notification settings") },
                            description = { Text("Manage Android notification channels & alerts") },
                            showChevron = true,
                            onClick = onOpenNotificationSettings,
                        ),
                    ),
                )
            }

            // 3. Share App Group (Metrolist Share APK feature)
            item {
                Material3SettingsGroup(
                    title = "SHARE APP",
                    items = listOf(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.share),
                            title = { Text("Share APK") },
                            description = { Text("Export and share the installed M3Play APK file") },
                            showChevron = true,
                            onClick = onShareApk,
                        ),
                    ),
                )
            }

            // 4. Changelogs Group (Metrolist release history with date + relative age)
            if (releases.isNotEmpty()) {
                item {
                    val locale = LocalConfiguration.current.locales[0]
                    val dateFormatter = remember(locale) { DateTimeFormatter.ofPattern("dd/MM/yyyy", locale) }
                    val now by produceState(Instant.now()) {
                        while (true) {
                            delay(60_000)
                            value = Instant.now()
                        }
                    }

                    Material3SettingsGroup(
                        title = "CHANGELOGS",
                        items = releases.map { release ->
                            val version = Updater.releaseVersionName(release)
                            val dateLine = release.publishedAt.takeIf { it.isNotBlank() }?.let { publishedAt ->
                                val rawDate = publishedAt.substringBefore('T')
                                val formattedDate = try {
                                    LocalDate.parse(rawDate).format(dateFormatter)
                                } catch (_: DateTimeParseException) {
                                    rawDate
                                }
                                val age = formatReleaseAge(publishedAt, now, locale)
                                if (age == null) formattedDate else "$formattedDate · $age"
                            }
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.history),
                                title = { Text("v$version") },
                                description = dateLine?.let { line -> { Text(line) } },
                                showChevron = true,
                                onClick = { onOpenReleaseNotes(release) },
                            )
                        } + Material3SettingsItem(
                            icon = painterResource(R.drawable.sync),
                            title = { Text(stringResource(R.string.view_changelog)) },
                            description = { Text("Open full commit history & release notes") },
                            showChevron = true,
                            onClick = { showChangelog.value = true },
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdateDetailsView(
    checking: Boolean,
    hasUpdate: Boolean,
    activeRelease: ReleaseInfo?,
    latestVersion: String?,
    lastCheckedAtMs: Long,
    checkError: String?,
    downloadingState: UpdateDownloadState.Downloading?,
    readyState: UpdateDownloadState.ReadyToInstall?,
    failedState: UpdateDownloadState.Failed?,
    onNavigateBack: () -> Unit,
    onCheckForUpdate: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: (String) -> Unit,
    onRetry: () -> Unit,
) {
    val topBarHazeState = rememberHazeState()
    val bottomInsets = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()

    val headlineTitle = when {
        failedState != null -> "Download failed"
        checkError != null -> "Unable to check updates"
        downloadingState != null -> "Downloading update"
        readyState != null -> "Ready to install"
        hasUpdate && activeRelease != null -> "Update available"
        checking -> "Checking for updates"
        else -> "You're up to date"
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                modifier = Modifier.hazeTopBarGlass(topBarHazeState),
                title = {},
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, onLongClick = onNavigateBack) {
                        Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
                    }
                },
                colors = hazeGlassTopBarColors(),
            )
        },
        bottomBar = {
            val buttonModifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp + bottomInsets)
                .heightIn(min = 56.dp)

            when {
                downloadingState != null -> {
                    OutlinedButton(
                        onClick = onCancelDownload,
                        modifier = buttonModifier,
                        shape = RoundedCornerShape(28.dp),
                    ) {
                        Text(stringResource(R.string.cancel_button), fontWeight = FontWeight.SemiBold)
                    }
                }

                readyState != null -> {
                    Button(
                        onClick = { onInstall(readyState.apkFilePath) },
                        modifier = buttonModifier,
                        shape = RoundedCornerShape(28.dp),
                    ) {
                        Text(stringResource(R.string.update_install_now), fontWeight = FontWeight.SemiBold)
                    }
                }

                failedState != null || checkError != null -> {
                    Button(
                        onClick = onRetry,
                        modifier = buttonModifier,
                        shape = RoundedCornerShape(28.dp),
                    ) {
                        Text("Retry", fontWeight = FontWeight.SemiBold)
                    }
                }

                hasUpdate && activeRelease != null -> {
                    Button(
                        onClick = onDownload,
                        modifier = buttonModifier,
                        shape = RoundedCornerShape(28.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.download),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.download_update), fontWeight = FontWeight.SemiBold)
                    }
                }

                else -> {
                    Button(
                        enabled = !checking,
                        onClick = onCheckForUpdate,
                        modifier = buttonModifier,
                        shape = RoundedCornerShape(28.dp),
                    ) {
                        Text(
                            if (checking) "Checking…" else stringResource(R.string.check_for_updates),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
    ) { paddingValues ->
        PullToRefreshBox(
            isRefreshing = checking,
            onRefresh = onCheckForUpdate,
            modifier = Modifier
                .fillMaxSize()
                .hazeTopBarSource(topBarHazeState)
                .padding(paddingValues),
            indicator = {},
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = headlineTitle,
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                )

                // Metrolist Expressive LinearWavyProgressIndicator
                if (checking || downloadingState != null) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (downloadingState != null && downloadingState.totalBytes > 0L) {
                            LinearWavyProgressIndicator(
                                progress = { (downloadingState.progressPercent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                text = "${downloadingState.progressPercent}% · ${UpdateInstaller.formatBytes(downloadingState.downloadedBytes)} / ${UpdateInstaller.formatBytes(downloadingState.totalBytes)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        } else {
                            LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                            if (downloadingState != null) {
                                Text(
                                    text = "Downloading v${downloadingState.version}…",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }

                // Error banner
                val errorText = failedState?.message ?: checkError
                if (!errorText.isNullOrBlank()) {
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                // Metrolist Expressive UpdateInfo Pill-Tiles
                if (activeRelease == null) {
                    val lastCheckedFormatted = lastCheckedAtMs
                        .takeIf { it > 0L }
                        ?.let { DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it)) }
                        ?: "Just now"

                    MetrolistUpdateInfo(
                        version = "v${BuildConfig.VERSION_NAME}",
                        details = listOf(
                            "Last checked" to lastCheckedFormatted,
                        ),
                    )
                } else {
                    val matchingAsset = remember(activeRelease) { Updater.getMatchingAsset(activeRelease) }
                    val displayVersion = latestVersion ?: Updater.releaseVersionName(activeRelease)
                    MetrolistUpdateInfo(
                        version = "v$displayVersion",
                        details = listOf(
                            "Size" to (matchingAsset?.size?.takeIf { it > 0L }?.let(UpdateInstaller::formatBytes) ?: "APK"),
                            "Date" to activeRelease.publishedAt.substringBefore('T').ifBlank { "Latest" },
                        ),
                    )

                    Text(
                        text = "Changelog",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )

                    ReleaseNotesMarkdown(
                        content = activeRelease.body.orEmpty().ifBlank { "No release notes provided." },
                    )
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

/**
 * Metrolist-style Expressive UpdateInfo split-tile card.
 * Top tile: primaryContainer (outer 24.dp top, inner 4.dp bottom) with monospace bold version.
 * Bottom row: secondaryContainer tiles split with 2.dp gap and 24.dp outer bottom corners.
 */
@Composable
private fun MetrolistUpdateInfo(
    version: String,
    details: List<Pair<String, String>>,
    versionLabel: String = "Version",
) {
    val outer = 24.dp
    val inner = 4.dp
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val topShape = if (details.isEmpty()) {
            RoundedCornerShape(outer)
        } else {
            RoundedCornerShape(topStart = outer, topEnd = outer, bottomStart = inner, bottomEnd = inner)
        }
        UpdateInfoTile(
            label = versionLabel,
            value = version,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shape = topShape,
            modifier = Modifier.fillMaxWidth(),
        )
        if (details.isNotEmpty()) {
            Row(
                modifier = Modifier.height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                details.forEachIndexed { index, (label, value) ->
                    UpdateInfoTile(
                        label = label,
                        value = value,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        shape = RoundedCornerShape(
                            topStart = inner,
                            topEnd = inner,
                            bottomStart = if (index == 0) outer else inner,
                            bottomEnd = if (index == details.lastIndex) outer else inner,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdateInfoTile(
    label: String,
    value: String,
    containerColor: Color,
    contentColor: Color,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(containerColor, shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = contentColor.copy(alpha = 0.85f),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            ),
            color = contentColor,
        )
    }
}

/**
 * Lightweight GitHub-flavored Markdown renderer for release notes (headings, bullets,
 * bold, inline code, links, @mentions, dividers, and fenced code blocks).
 */
@Composable
private fun ReleaseNotesMarkdown(
    content: String,
    modifier: Modifier = Modifier,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    val lines = remember(content) { content.replace("\r\n", "\n").lines() }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        var i = 0
        while (i < lines.size) {
            val raw = lines[i]
            val trimmed = raw.trim()
            when {
                trimmed.isEmpty() -> {
                    Spacer(Modifier.height(2.dp))
                }

                trimmed.startsWith("```") -> {
                    val codeLines = mutableListOf<String>()
                    i++
                    while (i < lines.size && !lines[i].trim().startsWith("```")) {
                        codeLines.add(lines[i])
                        i++
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = codeBg,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = codeLines.joinToString("\n"),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = onSurface,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                trimmed == "---" || trimmed == "***" || trimmed == "___" -> {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                trimmed.startsWith("### ") -> {
                    Text(
                        text = parseInlineMarkdown(trimmed.removePrefix("### ").trim(), primaryColor, codeBg),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = onSurface,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }

                trimmed.startsWith("## ") -> {
                    Text(
                        text = parseInlineMarkdown(trimmed.removePrefix("## ").trim(), primaryColor, codeBg),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = onSurface,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }

                trimmed.startsWith("# ") -> {
                    Text(
                        text = parseInlineMarkdown(trimmed.removePrefix("# ").trim(), primaryColor, codeBg),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = onSurface,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }

                trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ") -> {
                    val bulletBody = trimmed.drop(2).trim()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = primaryColor,
                        )
                        Text(
                            text = parseInlineMarkdown(bulletBody, primaryColor, codeBg),
                            style = MaterialTheme.typography.bodyMedium,
                            color = onSurface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                trimmed.startsWith("> ") -> {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = parseInlineMarkdown(trimmed.removePrefix("> ").trim(), primaryColor, codeBg),
                            style = MaterialTheme.typography.bodyMedium,
                            color = onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }

                else -> {
                    Text(
                        text = parseInlineMarkdown(trimmed, primaryColor, codeBg),
                        style = MaterialTheme.typography.bodyMedium,
                        color = onSurface,
                    )
                }
            }
            i++
        }
    }
}

private val InlineTokenRegex = Regex(
    """(\*\*[^*]+\*\*|`[^`]+`|\[([^\]]+)]\((https?://[^)\s]+)\)|(?<![A-Za-z0-9_@])@([A-Za-z0-9](?:[A-Za-z0-9-]{0,38}))|(https?://\S+))"""
)

private fun parseInlineMarkdown(
    text: String,
    linkColor: Color,
    codeBg: Color,
): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    val linkStyles = TextLinkStyles(
        style = SpanStyle(
            color = linkColor,
            fontWeight = FontWeight.Medium,
            textDecoration = TextDecoration.Underline,
        ),
    )

    for (match in InlineTokenRegex.findAll(text)) {
        if (match.range.first > cursor) {
            append(text.substring(cursor, match.range.first))
        }
        val token = match.value
        when {
            token.startsWith("**") && token.endsWith("**") -> {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(token.removeSurrounding("**"))
                }
            }

            token.startsWith("`") && token.endsWith("`") -> {
                withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg)) {
                    append(" ${token.removeSurrounding("`")} ")
                }
            }

            match.groupValues[2].isNotEmpty() && match.groupValues[3].isNotEmpty() -> {
                val label = match.groupValues[2]
                val url = match.groupValues[3]
                withLink(LinkAnnotation.Url(url = url, styles = linkStyles)) {
                    append(label)
                }
            }

            match.groupValues[4].isNotEmpty() -> {
                val user = match.groupValues[4]
                withLink(LinkAnnotation.Url(url = "https://github.com/$user", styles = linkStyles)) {
                    append("@$user")
                }
            }

            match.groupValues[5].isNotEmpty() -> {
                val url = match.groupValues[5].trimEnd('.', ',', ')')
                withLink(LinkAnnotation.Url(url = url, styles = linkStyles)) {
                    append(url)
                }
                val suffix = match.groupValues[5].removePrefix(url)
                if (suffix.isNotEmpty()) append(suffix)
            }

            else -> append(token)
        }
        cursor = match.range.last + 1
    }
    if (cursor < text.length) {
        append(text.substring(cursor))
    }
}

private fun formatReleaseAge(
    publishedAt: String?,
    now: Instant,
    locale: java.util.Locale,
): String? {
    val published = try {
        Instant.parse(publishedAt ?: return null)
    } catch (_: DateTimeParseException) {
        return null
    }
    if (published > now) return null
    val days = Duration.between(published, now).toDays()
    if (days == 0L) return "Today"
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        runCatching {
            RelativeDateTimeFormatter.getInstance(locale).format(
                days.toDouble(),
                RelativeDateTimeFormatter.Direction.LAST,
                RelativeDateTimeFormatter.RelativeUnit.DAYS,
            )
        }.getOrElse { "$days days ago" }
    } else {
        if (days == 1L) "Yesterday" else "$days days ago"
    }
}

private suspend fun shareInstalledApk(context: Context) {
    val apkUri = withContext(Dispatchers.IO) {
        val sourceApk = File(context.applicationInfo.sourceDir)
        check(sourceApk.isFile) { "Installed APK is unavailable" }
        val directory = File(context.cacheDir, "shared_apks").apply { mkdirs() }
        val destination = File(directory, "M3Play-${BuildConfig.VERSION_NAME}.apk")
        sourceApk.copyTo(destination, overwrite = true)
        FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", destination)
    }
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "application/vnd.android.package-archive"
        putExtra(Intent.EXTRA_STREAM, apkUri)
        clipData = ClipData.newUri(context.contentResolver, "M3Play APK", apkUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(sendIntent, "Share M3Play APK"))
}

private fun appNotificationSettingsIntent(context: Context): Intent =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())
    }
