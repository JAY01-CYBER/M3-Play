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

import com.j.m3play.ui.component.Material3SettingsItem

import com.j.m3play.ui.component.Material3SettingsGroup

import androidx.compose.foundation.layout.height


import androidx.compose.material3.rememberModalBottomSheetState

import androidx.compose.material3.OutlinedButton

import androidx.compose.material3.ModalBottomSheet

import androidx.compose.material3.FilledTonalButton

import androidx.compose.foundation.verticalScroll

import androidx.compose.foundation.rememberScrollState

import androidx.compose.foundation.layout.navigationBarsPadding

import com.j.m3play.backup.ImportPlatform

import androidx.compose.foundation.layout.heightIn

import androidx.compose.material3.OutlinedTextField

import android.net.Uri
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import com.j.m3play.LocalPlayerAwareWindowInsets
import com.j.m3play.R
import com.j.m3play.backup.AutoBackupFrequency
import com.j.m3play.backup.AutomaticBackupWorker
import com.j.m3play.backup.BackupArchiveHelper
import com.j.m3play.constants.AutoBackupEnabledKey
import com.j.m3play.constants.AutoBackupFrequencyKey
import com.j.m3play.constants.AutoBackupLastSuccessKey
import com.j.m3play.db.entities.Song
import com.j.m3play.ui.component.IconButton
import com.j.m3play.ui.component.hazeGlassTopBarColors
import com.j.m3play.ui.component.hazeTopBarGlass
import com.j.m3play.ui.component.hazeTopBarSource
import com.j.m3play.ui.menu.AddToPlaylistDialogOnline
import com.j.m3play.ui.menu.LoadingScreen
import com.j.m3play.ui.utils.backToMain
import com.j.m3play.utils.dataStore
import com.j.m3play.viewmodels.BackupRestoreViewModel
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

private val CSV_MIME_TYPES =
    arrayOf(
        "text/csv",
        "text/x-csv",
        "text/comma-separated-values",
        "text/x-comma-separated-values",
        "application/csv",
        "application/x-csv",
        "application/vnd.ms-excel",
        "text/plain",
        "text/*",
        "application/octet-stream",
    )

private enum class GroupedCardPosition { SINGLE, TOP, MIDDLE, BOTTOM }

private fun groupedCardShape(position: GroupedCardPosition): RoundedCornerShape =
    when (position) {
        GroupedCardPosition.SINGLE -> RoundedCornerShape(22.dp)
        GroupedCardPosition.TOP -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
        GroupedCardPosition.MIDDLE -> RoundedCornerShape(6.dp)
        GroupedCardPosition.BOTTOM -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
    }

@Composable
private fun BackupSectionHeader(
    title: String,
    subtitle: String? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BackupGroupedCard(
    title: String,
    description: String,
    position: GroupedCardPosition,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    val shape = groupedCardShape(position)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(enabled = enabled, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .alpha(if (enabled) 1f else 0.55f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (trailingContent != null) {
                trailingContent()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupAndRestore(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    viewModel: BackupRestoreViewModel = hiltViewModel(),
) {
    var importedTitle by remember { mutableStateOf("") }
    val importedSongs = remember { mutableStateListOf<Song>() }
    var showChoosePlaylistDialogOnline by rememberSaveable { mutableStateOf(false) }
    var isProgressStarted by rememberSaveable { mutableStateOf(false) }
    var progressStatus by remember { mutableStateOf("") }
    var progressPercentage by rememberSaveable { mutableIntStateOf(0) }

    var showFrequencyDialog by rememberSaveable { mutableStateOf(false) }
    var showRestoreConfirmDialog by rememberSaveable { mutableStateOf(false) }
    var showLocalBackupsDialog by rememberSaveable { mutableStateOf(false) }
    var pendingRestoreFile by remember { mutableStateOf<File?>(null) }

    val backupRestoreProgress by viewModel.backupRestoreProgress.collectAsState()
    val foreignImportResult by viewModel.foreignImportResult.collectAsState()
    val playlistImportResult by viewModel.playlistImportResult.collectAsState()
    val connectedAccounts by viewModel.connectedAccounts.collectAsState()
    val platformPickerState by viewModel.platformPickerState.collectAsState()
    var activeOptionsPlatform by rememberSaveable { mutableStateOf<String?>(null) }
    var activeWebLoginPlatform by rememberSaveable { mutableStateOf<String?>(null) }
    var clearCookiesForNextLogin by rememberSaveable { mutableStateOf(false) }
    var showAmazonRegionPicker by rememberSaveable { mutableStateOf(false) }
    var selectedAmazonHost by rememberSaveable { mutableStateOf("music.amazon.in") }

    val platformAccountContext = LocalContext.current
    LaunchedEffect(Unit) {
        viewModel.loadSavedPlatformAccounts(platformAccountContext)
    }
    var activeLinkPlatform by rememberSaveable { mutableStateOf<String?>(null) }
    var showFileOrTextDialog by rememberSaveable { mutableStateOf(false) }
    var importLinkUrl by rememberSaveable { mutableStateOf("") }
    var importLinkName by rememberSaveable { mutableStateOf("") }
    var showImportTextDialog by rememberSaveable { mutableStateOf(false) }
    var importRawText by rememberSaveable { mutableStateOf("") }
    var importTextName by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val prefs by context.dataStore.data.collectAsState(initial = null)
    val autoBackupEnabled = prefs?.get(AutoBackupEnabledKey) == true
    val autoBackupFrequency = AutoBackupFrequency.fromSetting(prefs?.get(AutoBackupFrequencyKey))
    val lastAutoBackupMillis = prefs?.get(AutoBackupLastSuccessKey) ?: 0L

    var localBackups by remember { mutableStateOf<List<File>>(emptyList()) }
    LaunchedEffect(lastAutoBackupMillis, showLocalBackupsDialog) {
        localBackups = AutomaticBackupWorker.listBackups(context)
    }

    val backupLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
            if (uri != null) {
                viewModel.backup(context, uri)
            }
        }
    val restoreLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                viewModel.restore(context, uri)
            }
        }
    val foreignImportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                viewModel.importFromAnotherApp(context, uri)
            }
        }
    val unifiedPlaylistFileLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                viewModel.importPlaylistFromFile(context, uri)
            }
        }
    val importPlaylistFromCsv =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            coroutineScope.launch {
                val result = viewModel.importPlaylistFromCsv(context, uri)
                importedSongs.clear()
                importedSongs.addAll(result)
                if (importedSongs.isNotEmpty()) {
                    showChoosePlaylistDialogOnline = true
                }
            }
        }
    val importM3uLauncherOnline =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            coroutineScope.launch {
                val result = viewModel.loadM3UOnline(context, uri)
                importedSongs.clear()
                importedSongs.addAll(result)
                if (importedSongs.isNotEmpty()) {
                    showChoosePlaylistDialogOnline = true
                }
            }
        }

    fun updateAutoBackup(enabled: Boolean, frequency: AutoBackupFrequency) {
        coroutineScope.launch {
            context.dataStore.edit { settings ->
                settings[AutoBackupEnabledKey] = enabled
                settings[AutoBackupFrequencyKey] = frequency.name
            }
            AutomaticBackupWorker.schedule(
                context = context,
                enabled = enabled,
                frequency = frequency,
                replaceExisting = true,
            )
        }
    }

    val isBusy = backupRestoreProgress != null || isProgressStarted
    val topBarHazeState = rememberHazeState()

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                modifier = Modifier.hazeTopBarGlass(topBarHazeState),
                title = {
                    Text(
                        text = "Backup & import",
                        fontWeight = FontWeight.Bold,
                    )
                },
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
    ) { innerPadding ->
        val bottomInsets = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .hazeTopBarSource(topBarHazeState)
                .windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal)
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = bottomInsets + 40.dp,
            ),
        ) {
            // 1. Automatic backup
            item(key = "automatic_backup_section") {
                val hasLocalCopies = localBackups.isNotEmpty()
                val autoItems = buildList {
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.sync),
                            title = { Text("Automatic backup") },
                            description = {
                                Text("Save a local backup automatically and keep the 10 most recent copies.")
                            },
                            isHighlighted = autoBackupEnabled,
                            enabled = !isBusy,
                            onClick = { updateAutoBackup(!autoBackupEnabled, autoBackupFrequency) },
                            trailingContent = {
                                Switch(
                                    checked = autoBackupEnabled,
                                    onCheckedChange = { checked ->
                                        updateAutoBackup(checked, autoBackupFrequency)
                                    },
                                    enabled = !isBusy,
                                    thumbContent = if (autoBackupEnabled) {
                                        {
                                            Icon(
                                                painter = painterResource(R.drawable.check),
                                                contentDescription = null,
                                                modifier = Modifier.size(SwitchDefaults.IconSize),
                                            )
                                        }
                                    } else null,
                                )
                            },
                        )
                    )

                    if (autoBackupEnabled) {
                        val freqDescription =
                            if (lastAutoBackupMillis > 0L) {
                                val rel = DateUtils.getRelativeTimeSpanString(
                                    lastAutoBackupMillis,
                                    System.currentTimeMillis(),
                                    DateUtils.MINUTE_IN_MILLIS,
                                )
                                "${autoBackupFrequency.label} • Last backup $rel"
                            } else {
                                autoBackupFrequency.label
                            }
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.ic_backup_schedule),
                                title = { Text("Backup frequency") },
                                description = { Text(freqDescription) },
                                enabled = !isBusy,
                                showChevron = true,
                                onClick = { showFrequencyDialog = true },
                            )
                        )
                    }

                    if (hasLocalCopies) {
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.ic_backup_folder),
                                title = { Text("Saved automatic backups") },
                                description = {
                                    Text("${localBackups.size} local copy(s) ready to restore or share")
                                },
                                enabled = !isBusy,
                                showChevron = true,
                                onClick = { showLocalBackupsDialog = true },
                            )
                        )
                    }
                }

                Column {
                    Material3SettingsGroup(
                        title = "AUTOMATIC BACKUP",
                        items = autoItems,
                    )
                    Text(
                        text = "Backups stay on this device. Android may defer scheduled runs to save battery.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp),
                    )
                }
            }

            // 2. Backup & import
            item(key = "backup_and_restore_section") {
                Material3SettingsGroup(
                    title = "BACKUP & IMPORT",
                    items = listOf(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.backup),
                            title = { Text("Back up") },
                            description = {
                                Text("Export settings, library database, playlists, likes, and history to a zip file")
                            },
                            enabled = !isBusy,
                            showChevron = true,
                            onClick = {
                                backupLauncher.launch(BackupArchiveHelper.defaultBackupFilename("M3Play"))
                            },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.share),
                            title = { Text("Share backup") },
                            description = {
                                Text("Create a backup and send it straight to another app")
                            },
                            enabled = !isBusy,
                            showChevron = true,
                            onClick = { viewModel.shareBackup(context) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.restore),
                            title = { Text("Restore") },
                            description = {
                                Text("Restore an M3Play backup. The app will restart after a successful restore.")
                            },
                            enabled = !isBusy,
                            showChevron = true,
                            onClick = { showRestoreConfirmDialog = true },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.ic_backup_swap),
                            title = { Text("Import from another app") },
                            description = {
                                Text("Merge likes, playlists and history from Metrolist, ArchiveTune, VIVI Music, InnerTune, OuterTune, ViMusic, RiMusic, Kreate, SimpMusic, Prism and compatible apps. Import listening history from BitChord and compatible Replay JSON backups.")
                            },
                            enabled = !isBusy,
                            showChevron = true,
                            onClick = {
                                foreignImportLauncher.launch(arrayOf("*/*"))
                            },
                        ),
                    ),
                )
            }

            // 3. Playlist imports
            item(key = "playlist_imports_section") {
                val accountSubtitle: (ImportPlatform, String) -> String = { platform, defaultText ->
                    val list = connectedAccounts[platform].orEmpty()
                    when (list.size) {
                        0 -> defaultText
                        1 -> "${list.first().displayName} • Manage playlists or add account"
                        else -> {
                            val preview = list.take(2).joinToString(", ") { it.displayName }
                            val suffix = if (list.size > 2) " +${list.size - 2}" else ""
                            "${list.size} accounts ($preview$suffix) • Manage playlists"
                        }
                    }
                }

                Material3SettingsGroup(
                    title = "PLAYLIST IMPORTS",
                    items = listOf(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.ic_platform_spotify),
                            title = { Text("Spotify") },
                            description = {
                                Text(
                                    accountSubtitle(
                                        ImportPlatform.SPOTIFY,
                                        "Connect your account or paste a Spotify link",
                                    )
                                )
                            },
                            isHighlighted = connectedAccounts[ImportPlatform.SPOTIFY].orEmpty().isNotEmpty(),
                            enabled = !isBusy,
                            showChevron = true,
                            onClick = { activeOptionsPlatform = ImportPlatform.SPOTIFY.name },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.ic_platform_apple_music),
                            title = { Text("Apple Music") },
                            description = {
                                Text(
                                    accountSubtitle(
                                        ImportPlatform.APPLE_MUSIC,
                                        "Connect your account or paste an Apple Music link",
                                    )
                                )
                            },
                            isHighlighted = connectedAccounts[ImportPlatform.APPLE_MUSIC].orEmpty().isNotEmpty(),
                            enabled = !isBusy,
                            showChevron = true,
                            onClick = { activeOptionsPlatform = ImportPlatform.APPLE_MUSIC.name },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.ic_platform_youtube_music),
                            title = { Text("YouTube Music") },
                            description = {
                                Text("Import public playlists from YouTube or YouTube Music links")
                            },
                            enabled = !isBusy,
                            showChevron = true,
                            onClick = { activeLinkPlatform = "YouTube Music" },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.ic_platform_deezer),
                            title = { Text("Deezer") },
                            description = {
                                Text(
                                    accountSubtitle(
                                        ImportPlatform.DEEZER,
                                        "Connect your account or paste a Deezer link",
                                    )
                                )
                            },
                            isHighlighted = connectedAccounts[ImportPlatform.DEEZER].orEmpty().isNotEmpty(),
                            enabled = !isBusy,
                            showChevron = true,
                            onClick = { activeOptionsPlatform = ImportPlatform.DEEZER.name },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.ic_platform_tidal),
                            title = { Text("Tidal") },
                            description = {
                                Text(
                                    accountSubtitle(
                                        ImportPlatform.TIDAL,
                                        "Connect your account or paste a Tidal link",
                                    )
                                )
                            },
                            isHighlighted = connectedAccounts[ImportPlatform.TIDAL].orEmpty().isNotEmpty(),
                            enabled = !isBusy,
                            showChevron = true,
                            onClick = { activeOptionsPlatform = ImportPlatform.TIDAL.name },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.ic_platform_amazon_music),
                            title = { Text("Amazon Music") },
                            description = {
                                Text(
                                    accountSubtitle(
                                        ImportPlatform.AMAZON_MUSIC,
                                        "Connect your account or paste an Amazon Music link",
                                    )
                                )
                            },
                            isHighlighted = connectedAccounts[ImportPlatform.AMAZON_MUSIC].orEmpty().isNotEmpty(),
                            enabled = !isBusy,
                            showChevron = true,
                            onClick = { activeOptionsPlatform = ImportPlatform.AMAZON_MUSIC.name },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.ic_backup_file),
                            title = { Text("File or text") },
                            description = {
                                Text("Import playlist files (CSV, TSV, M3U, M3U8, JSON)")
                            },
                            enabled = !isBusy,
                            showChevron = true,
                            onClick = { showFileOrTextDialog = true },
                        ),
                    ),
                )
            }
        }
    }

    if (showFrequencyDialog) {
        ModalBottomSheet(
            onDismissRequest = { showFrequencyDialog = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Backup frequency",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Choose how often M3Play saves an automatic local backup.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AutoBackupFrequency.entries.forEach { freq ->
                        val selected = autoBackupFrequency == freq
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .selectable(
                                    selected = selected,
                                    role = Role.RadioButton,
                                    onClick = {
                                        updateAutoBackup(true, freq)
                                        showFrequencyDialog = false
                                    },
                                ),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = selected, onClick = null)
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = freq.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = { showFrequencyDialog = false },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        }
    }

    if (showRestoreConfirmDialog) {
        ModalBottomSheet(
            onDismissRequest = { showRestoreConfirmDialog = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = "Restore backup?",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Restoring replaces your current library, playlists, and settings, then restarts M3Play.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = { showRestoreConfirmDialog = false },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text(stringResource(android.R.string.cancel))
                    }
                    Button(
                        onClick = {
                            showRestoreConfirmDialog = false
                            restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                        },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text("Restore")
                    }
                }
            }
        }
    }

    if (showLocalBackupsDialog) {
        ModalBottomSheet(
            onDismissRequest = { showLocalBackupsDialog = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Saved automatic backups",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (localBackups.isEmpty()) {
                        Text(
                            text = "No automatic backups saved yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        localBackups.take(10).forEach { file ->
                            val relTime = DateUtils.getRelativeTimeSpanString(
                                file.lastModified(),
                                System.currentTimeMillis(),
                                DateUtils.MINUTE_IN_MILLIS,
                            )
                            val sizeLabel = Formatter.formatShortFileSize(context, file.length())
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = file.name,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "$relTime • $sizeLabel",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        FilledTonalButton(
                                            onClick = {
                                                showLocalBackupsDialog = false
                                                viewModel.shareExistingBackupFile(context, file)
                                            },
                                            modifier = Modifier.weight(1f).height(40.dp),
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp),
                                        ) {
                                            Text("Share")
                                        }
                                        Button(
                                            onClick = {
                                                showLocalBackupsDialog = false
                                                pendingRestoreFile = file
                                            },
                                            modifier = Modifier.weight(1f).height(40.dp),
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp),
                                        ) {
                                            Text("Restore")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = { showLocalBackupsDialog = false },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            }
        }
    }

    pendingRestoreFile?.let { file ->
        ModalBottomSheet(
            onDismissRequest = { pendingRestoreFile = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = "Restore automatic backup?",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Restore ${file.name}? Your current library and settings will be replaced and M3Play will restart.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = { pendingRestoreFile = null },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text(stringResource(android.R.string.cancel))
                    }
                    Button(
                        onClick = {
                            pendingRestoreFile = null
                            viewModel.restore(context, Uri.fromFile(file))
                        },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text("Restore")
                    }
                }
            }
        }
    }

    foreignImportResult?.let { summary ->
        ModalBottomSheet(
            onDismissRequest = { viewModel.clearForeignImportResult() },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Import complete",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Imported from ${summary.sourceName}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (summary.totalSongsFound > 0 || summary.totalPlaylistsFound > 0) {
                            Text(
                                text = "Found ${summary.totalSongsFound} songs and ${summary.totalPlaylistsFound} playlists in backup",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text("• Songs merged: ${summary.songsMerged}")
                        Text("• Liked songs merged: ${summary.likesMerged}")
                        Text("• Playlists updated/created: ${summary.playlistsMerged} (${summary.playlistTracksAdded} tracks)")
                        Text("• History events added: ${summary.historyEventsAdded}")
                        if (!summary.accountImportedName.isNullOrBlank()) {
                            Text("• Account imported: ${summary.accountImportedName}")
                        }
                        if (summary.artistsBookmarked > 0) {
                            Text("• Bookmarked artists added: ${summary.artistsBookmarked}")
                        }
                    }
                }
                Button(
                    onClick = { viewModel.clearForeignImportResult() },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            }
        }
    }

    activeOptionsPlatform?.let { platformName ->
        val platform = runCatching { ImportPlatform.valueOf(platformName) }.getOrNull()
        if (platform != null) {
            val accounts = connectedAccounts[platform].orEmpty()
            PlatformImportOptionsDialog(
                platform = platform,
                accounts = accounts,
                onManageAccount = { account ->
                    activeOptionsPlatform = null
                    viewModel.openAccountPlaylists(context, account)
                },
                onRemoveAccount = { account ->
                    viewModel.removeConnectedAccount(context, account)
                },
                onAddAccount = {
                    activeOptionsPlatform = null
                    clearCookiesForNextLogin = accounts.isNotEmpty()
                    if (platform == ImportPlatform.AMAZON_MUSIC) {
                        showAmazonRegionPicker = true
                    } else {
                        activeWebLoginPlatform = platform.name
                    }
                },
                onPasteLink = {
                    activeOptionsPlatform = null
                    activeLinkPlatform = platform.displayName
                },
                onDismiss = { activeOptionsPlatform = null },
            )
        }
    }

    if (showAmazonRegionPicker) {
        AmazonMarketplacePickerDialog(
            onSelect = { host ->
                selectedAmazonHost = host
                showAmazonRegionPicker = false
                activeWebLoginPlatform = ImportPlatform.AMAZON_MUSIC.name
            },
            onDismiss = { showAmazonRegionPicker = false },
        )
    }

    activeWebLoginPlatform?.let { platformName ->
        val platform = runCatching { ImportPlatform.valueOf(platformName) }.getOrNull()
        if (platform != null) {
            PlatformWebLoginDialog(
                platform = platform,
                amazonHost = selectedAmazonHost,
                clearExistingCookies = clearCookiesForNextLogin,
                onSessionCaptured = { session ->
                    activeWebLoginPlatform = null
                    clearCookiesForNextLogin = false
                    viewModel.connectPlatformAccount(context, session)
                },
                onDismiss = {
                    activeWebLoginPlatform = null
                    clearCookiesForNextLogin = false
                },
            )
        }
    }

    platformPickerState?.let { pickerState ->
        PlatformPlaylistPickerDialog(
            state = pickerState,
            onRetry = {
                pickerState.account?.let { acc ->
                    viewModel.openAccountPlaylists(context, acc)
                }
            },
            onImportSelected = { account, chosen ->
                viewModel.importSelectedPlatformPlaylists(context, account, chosen)
            },
            onDismiss = { viewModel.dismissPlatformPicker() },
        )
    }

    activeLinkPlatform?.let { platform ->
        val placeholderUrl =
            when (platform) {
                "Spotify" -> "https://open.spotify.com/playlist/..."
                "Apple Music" -> "https://music.apple.com/..."
                "YouTube Music" -> "https://music.youtube.com/playlist?list=..."
                "Deezer" -> "https://www.deezer.com/playlist/..."
                "Tidal" -> "https://tidal.com/browse/playlist/..."
                "Amazon Music" -> "https://music.amazon.com/playlists/..."
                else -> "https://..."
            }
        PlatformLinkImportSheet(
            platformName = platform,
            placeholderUrl = placeholderUrl,
            linkUrl = importLinkUrl,
            onLinkUrlChange = { importLinkUrl = it },
            playlistName = importLinkName,
            onPlaylistNameChange = { importLinkName = it },
            enabled = !isBusy,
            onImport = {
                val url = importLinkUrl.trim()
                val custom = importLinkName.trim().takeIf(String::isNotBlank)
                activeLinkPlatform = null
                importLinkUrl = ""
                importLinkName = ""
                viewModel.importPlaylistFromLink(context, url, custom)
            },
            onDismiss = { activeLinkPlatform = null },
        )
    }

    if (showFileOrTextDialog) {
        FileOrTextImportSheet(
            onChooseFile = {
                showFileOrTextDialog = false
                unifiedPlaylistFileLauncher.launch(arrayOf("*/*"))
            },
            onPasteText = {
                showFileOrTextDialog = false
                showImportTextDialog = true
            },
            onDismiss = { showFileOrTextDialog = false },
        )
    }

    if (showImportTextDialog) {
        PasteTrackListSheet(
            playlistName = importTextName,
            onPlaylistNameChange = { importTextName = it },
            rawText = importRawText,
            onRawTextChange = { importRawText = it },
            enabled = !isBusy,
            onImport = {
                val text = importRawText
                val name = importTextName.trim().takeIf(String::isNotBlank)
                showImportTextDialog = false
                importRawText = ""
                importTextName = ""
                viewModel.importPlaylistFromText(context, text, name)
            },
            onDismiss = { showImportTextDialog = false },
        )
    }

    playlistImportResult?.let { summary ->
        ModalBottomSheet(
            onDismissRequest = { viewModel.clearPlaylistImportResult() },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Playlist imported",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "${summary.playlistName} (${summary.source})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text("• Matched: ${summary.matchedTracks} / ${summary.totalTracks} tracks")
                        if (summary.unmatchedSample.isNotEmpty()) {
                            val missed = summary.totalTracks - summary.matchedTracks
                            Text(
                                text = "Unmatched ($missed): ${summary.unmatchedSample.take(5).joinToString(", ")}" +
                                    if (missed > 5) "…" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Button(
                    onClick = { viewModel.clearPlaylistImportResult() },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            }
        }
    }

    AddToPlaylistDialogOnline(
        isVisible = showChoosePlaylistDialogOnline,
        allowSyncing = false,
        initialTextFieldValue = importedTitle,
        songs = importedSongs,
        onDismiss = { showChoosePlaylistDialogOnline = false },
        onProgressStart = { newVal -> isProgressStarted = newVal },
        onPercentageChange = { newPercentage -> progressPercentage = newPercentage },
        onStatusChange = { progressStatus = it },
    )

    LaunchedEffect(progressPercentage, isProgressStarted) {
        if (isProgressStarted && progressPercentage == 99) {
            delay(10000)
            if (progressPercentage == 99) {
                isProgressStarted = false
                progressPercentage = 0
            }
        }
    }

    ExpressiveImportProgressSheet(
        isVisible = backupRestoreProgress != null || isProgressStarted,
        value = backupRestoreProgress?.percent ?: progressPercentage,
        title = backupRestoreProgress?.title,
        stepText = backupRestoreProgress?.step ?: progressStatus,
        indeterminate = backupRestoreProgress?.indeterminate ?: false,
    )
}
