/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

/*
 * M3Play - Modern Music Player
 *
 * Copyright (c) 2026 JAY01-CYBER
 * Signature: M3PLAY::GENERAL::V1
 */

package com.j.m3play.ui.menu

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import com.j.m3play.utils.PlaylistExporter

import android.content.Intent
import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ListItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import com.j.m3play.innertube.YouTube
import com.j.m3play.LocalDatabase
import com.j.m3play.LocalDownloadUtil
import com.j.m3play.LocalPlayerConnection
import com.j.m3play.R
import com.j.m3play.db.entities.Playlist
import com.j.m3play.db.entities.PlaylistSong
import com.j.m3play.db.entities.Song
import com.j.m3play.db.entities.SpeedDialItem
import com.j.m3play.extensions.toMediaItem
import com.j.m3play.playback.ExoDownloadService
import com.j.m3play.playback.queues.ListQueue
import com.j.m3play.playback.queues.YouTubeQueue
import com.j.m3play.ui.component.DefaultDialog
import com.j.m3play.ui.component.AssignTagsDialog
import com.j.m3play.ui.component.EditPlaylistDialog
import com.j.m3play.ui.component.MenuSurfaceSection
import com.j.m3play.ui.component.NewAction
import com.j.m3play.ui.component.NewActionGrid
import com.j.m3play.ui.component.PlaylistListItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime

@Composable
fun PlaylistMenu(
    playlist: Playlist,
    coroutineScope: CoroutineScope,
    onDismiss: () -> Unit,
    autoPlaylist: Boolean? = false,
    downloadPlaylist: Boolean? = false,
    songList: List<Song>? = emptyList(),
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val downloadUtil = LocalDownloadUtil.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val dbPlaylist by database.playlist(playlist.id).collectAsState(initial = playlist)
    val isInSpeedDial by database.speedDialDao.isPinned(playlist.id).collectAsState(initial = false)
    var songs by remember {
        mutableStateOf(emptyList<Song>())
    }

    val exportScope = rememberCoroutineScope()
    val pmExportM3uLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/x-mpegurl")
    ) { uri ->
        if (uri != null) {
            exportScope.launch {
                val tracks = PlaylistExporter.fromDbSongs(songs)
                if (tracks.isEmpty()) {
                    Toast.makeText(context, "No songs to export", Toast.LENGTH_SHORT).show()
                } else {
                    PlaylistExporter.writeToUri(context, uri, PlaylistExporter.toM3u(tracks))
                        .onSuccess { Toast.makeText(context, "Exported ${tracks.size} songs (.m3u)", Toast.LENGTH_SHORT).show() }
                        .onFailure { Toast.makeText(context, "Export failed", Toast.LENGTH_SHORT).show() }
                }
                onDismiss()
            }
        } else {
            onDismiss()
        }
    }
    val pmExportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            exportScope.launch {
                val tracks = PlaylistExporter.fromDbSongs(songs)
                if (tracks.isEmpty()) {
                    Toast.makeText(context, "No songs to export", Toast.LENGTH_SHORT).show()
                } else {
                    PlaylistExporter.writeToUri(context, uri, PlaylistExporter.toCsv(tracks))
                        .onSuccess { Toast.makeText(context, "Exported ${tracks.size} songs (.csv)", Toast.LENGTH_SHORT).show() }
                        .onFailure { Toast.makeText(context, "Export failed", Toast.LENGTH_SHORT).show() }
                }
                onDismiss()
            }
        } else {
            onDismiss()
        }
    }

    LaunchedEffect(Unit) {
        if (autoPlaylist == false) {
            database.playlistSongs(playlist.id).collect {
                songs = it.map(PlaylistSong::song)
            }
        } else {
            if (songList != null) {
                songs = songList
            }
        }
    }

    var downloadState by remember {
        mutableIntStateOf(Download.STATE_STOPPED)
    }

    val editable: Boolean = playlist.playlist.isEditable == true

    LaunchedEffect(songs) {
        if (songs.isEmpty()) return@LaunchedEffect
        downloadUtil.downloads.collect { downloads ->
            downloadState =
                if (songs.all { downloads[it.id]?.state == Download.STATE_COMPLETED }) {
                    Download.STATE_COMPLETED
                } else if (songs.all {
                        downloads[it.id]?.state == Download.STATE_QUEUED ||
                                downloads[it.id]?.state == Download.STATE_DOWNLOADING ||
                                downloads[it.id]?.state == Download.STATE_COMPLETED
                    }
                ) {
                    Download.STATE_DOWNLOADING
                } else {
                    Download.STATE_STOPPED
                }
        }
    }

    var showEditDialog by remember { mutableStateOf(false) }

    if (showEditDialog) {
        EditPlaylistDialog(
            initialName = playlist.playlist.name,
            initialThumbnailUrl = playlist.playlist.thumbnailUrl,
            fallbackThumbnails = playlist.songThumbnails.filterNotNull(),
            onDismiss = { showEditDialog = false },
            onSave = { name, thumbnailUrl ->
                onDismiss()
                database.query {
                    update(
                        playlist.playlist.copy(
                            name = name,
                            thumbnailUrl = thumbnailUrl,
                            lastUpdateTime = LocalDateTime.now(),
                        )
                    )
                }
                coroutineScope.launch(Dispatchers.IO) {
                    playlist.playlist.browseId?.let { YouTube.renamePlaylist(it, name) }
                }
            },
        )
    }

    var showRemoveDownloadDialog by remember { mutableStateOf(false) }

    if (showRemoveDownloadDialog) {
        DefaultDialog(
            onDismiss = { showRemoveDownloadDialog = false },
            content = {
                Text(
                    text = stringResource(
                        R.string.remove_download_playlist_confirm,
                        playlist.playlist.name
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
            },
            buttons = {
                TextButton(onClick = { showRemoveDownloadDialog = false }) {
                    Text(text = stringResource(android.R.string.cancel))
                }

                TextButton(
                    onClick = {
                        showRemoveDownloadDialog = false
                        songs.forEach { song ->
                            DownloadService.sendRemoveDownload(
                                context,
                                ExoDownloadService::class.java,
                                song.id,
                                false,
                            )
                        }
                    },
                ) {
                    Text(text = stringResource(android.R.string.ok))
                }
            },
        )
    }

    var showDeletePlaylistDialog by remember { mutableStateOf(false) }
    var showAssignTagsDialog by remember { mutableStateOf(false) }

    if (showAssignTagsDialog) {
        AssignTagsDialog(
            database = database,
            playlistId = playlist.id,
            onDismiss = { 
                showAssignTagsDialog = false
                onDismiss()
            }
        )
    }

    if (showDeletePlaylistDialog) {
        DefaultDialog(
            onDismiss = { showDeletePlaylistDialog = false },
            content = {
                Text(
                    text = stringResource(R.string.delete_playlist_confirm, playlist.playlist.name),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 18.dp)
                )
            },
            buttons = {
                TextButton(onClick = { showDeletePlaylistDialog = false }) {
                    Text(text = stringResource(android.R.string.cancel))
                }

                TextButton(
                    onClick = {
                        showDeletePlaylistDialog = false
                        onDismiss()
                        database.transaction {
                            if (playlist.playlist.bookmarkedAt != null) {
                                update(playlist.playlist.toggleLike())
                            }
                            delete(playlist.playlist)
                        }

                        coroutineScope.launch(Dispatchers.IO) {
                            playlist.playlist.browseId?.let { YouTube.deletePlaylist(it) }
                        }
                    }
                ) {
                    Text(text = stringResource(android.R.string.ok))
                }
            }
        )
    }

    val configuration = LocalConfiguration.current
    val dividerModifier = Modifier.padding(horizontal = 32.dp)
    
    val startRadioText = stringResource(R.string.start_radio)
    val playText = stringResource(R.string.play)
    val shuffleText = stringResource(R.string.shuffle)
    val playNextText = stringResource(R.string.play_next)
    val addToQueueText = stringResource(R.string.add_to_queue)
    val shareText = stringResource(R.string.share)
    val speedDialText = stringResource(if (isInSpeedDial) R.string.remove_from_speed_dial else R.string.pin_to_speed_dial)

    val primaryActions = remember(
        songs, playText, shuffleText, shareText, speedDialText, isInSpeedDial,
        playlist.playlist.name, dbPlaylist?.playlist?.browseId, onDismiss, playerConnection,
    ) {
        listOf(
            NewAction(
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.play),
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                text = playText,
                onClick = {
                    onDismiss()
                    if (songs.isNotEmpty()) {
                        playerConnection.playQueue(
                            ListQueue(
                                title = playlist.playlist.name,
                                items = songs.map(Song::toMediaItem),
                            ),
                        )
                    }
                },
            ),
            NewAction(
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.shuffle),
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                text = shuffleText,
                onClick = {
                    onDismiss()
                    if (songs.isNotEmpty()) {
                        playerConnection.playQueue(
                            ListQueue(
                                title = playlist.playlist.name,
                                items = songs.shuffled().map(Song::toMediaItem),
                            ),
                        )
                    }
                },
            ),
            NewAction(
                icon = {
                    Icon(
                        painter = painterResource(if (isInSpeedDial) R.drawable.bookmark_filled else R.drawable.bookmark),
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                text = speedDialText,
                onClick = {
                    coroutineScope.launch(Dispatchers.IO) {
                        if (isInSpeedDial) database.speedDialDao.delete(playlist.id)
                        else database.speedDialDao.insert(
                            SpeedDialItem(
                                id = playlist.id,
                                secondaryId = playlist.playlist.browseId,
                                title = playlist.playlist.name,
                                subtitle = null,
                                thumbnailUrl = playlist.playlist.thumbnailUrl,
                                type = "LOCAL_PLAYLIST",
                                explicit = false,
                            )
                        )
                    }
                    onDismiss()
                },
            ),
            NewAction(
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.share),
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                text = shareText,
                onClick = {
                    onDismiss()
                    val intent = Intent().apply {
                        action = Intent.ACTION_SEND
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "https://music.youtube.com/playlist?list=${dbPlaylist?.playlist?.browseId}")
                    }
                    context.startActivity(Intent.createChooser(intent, null))
                },
            ),
        )
    }

    LazyColumn(
        // BUG FIXED: userScrollEnabled hatakar true kiya taki humesha scroll ho sake
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(
            start = 12.dp,
            top = 16.dp,
            end = 12.dp,
            bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
        ),
    ) {
        // --- Premium Header Card ---
        item {
            Surface(
                shape = RoundedCornerShape(32.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            ) {
                PlaylistListItem(
                    playlist = playlist,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    trailingContent = {
                        if (playlist.playlist.isEditable != true) {
                            IconButton(
                                onClick = {
                                    database.query {
                                        dbPlaylist?.playlist?.toggleLike()?.let { update(it) }
                                    }
                                },
                            ) {
                                Icon(
                                    painter = painterResource(if (dbPlaylist?.playlist?.bookmarkedAt != null) R.drawable.favorite else R.drawable.favorite_border),
                                    tint = if (dbPlaylist?.playlist?.bookmarkedAt != null) MaterialTheme.colorScheme.error else LocalContentColor.current,
                                    contentDescription = null,
                                )
                            }
                        }
                    },
                )
            }
        }

        item { Spacer(modifier = Modifier.height(20.dp)) }

        // --- Quick Actions Grid ---
        item {
            MenuSurfaceSection(modifier = Modifier.padding(vertical = 6.dp)) {
                NewActionGrid(
                    actions = primaryActions,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }

        // --- Main Operations Section ---
        item {
            MenuSurfaceSection(modifier = Modifier.padding(vertical = 6.dp)) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    playlist.playlist.browseId?.let { browseId ->
                        ListItem(
                            headlineContent = { Text(text = startRadioText, fontWeight = FontWeight.Medium) },
                            leadingContent = {
                                Icon(
                                    painter = painterResource(R.drawable.radio),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            modifier = Modifier.clickable {
                                coroutineScope.launch(Dispatchers.IO) {
                                    YouTube.playlist(browseId).getOrNull()?.playlist?.let { playlistItem ->
                                        playlistItem.radioEndpoint?.let { radioEndpoint ->
                                            withContext(Dispatchers.Main) {
                                                playerConnection.playQueue(YouTubeQueue(radioEndpoint))
                                            }
                                        }
                                    }
                                }
                                onDismiss()
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )

                        HorizontalDivider(
                            modifier = dividerModifier,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        )
                    }

                    ListItem(
                        headlineContent = { Text(text = playNextText, fontWeight = FontWeight.Medium) },
                        leadingContent = {
                            Icon(
                                painter = painterResource(R.drawable.playlist_play),
                                contentDescription = null,
                            )
                        },
                        modifier = Modifier.clickable {
                            coroutineScope.launch {
                                playerConnection.playNext(songs.map { it.toMediaItem() })
                            }
                            onDismiss()
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )

                    HorizontalDivider(
                        modifier = dividerModifier,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )

                    ListItem(
                        headlineContent = { Text(text = addToQueueText, fontWeight = FontWeight.Medium) },
                        leadingContent = {
                            Icon(
                                painter = painterResource(R.drawable.queue_music),
                                contentDescription = null,
                            )
                        },
                        modifier = Modifier.clickable {
                            onDismiss()
                            playerConnection.addToQueue(songs.map { it.toMediaItem() })
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )

                    if (editable && autoPlaylist != true) {
                        HorizontalDivider(
                            modifier = dividerModifier,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        )

                        ListItem(
                            headlineContent = { Text(text = stringResource(R.string.edit), fontWeight = FontWeight.Medium) },
                            leadingContent = {
                                Icon(
                                    painter = painterResource(R.drawable.edit),
                                    contentDescription = null,
                                )
                            },
                            modifier = Modifier.clickable {
                                showEditDialog = true
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    }

                    if (autoPlaylist != true && downloadPlaylist != true) {
                        HorizontalDivider(
                            modifier = dividerModifier,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        )

                        ListItem(
                            headlineContent = { Text(text = stringResource(R.string.manage_tags), fontWeight = FontWeight.Medium) },
                            leadingContent = {
                                Icon(
                                    painter = painterResource(R.drawable.style),
                                    contentDescription = null,
                                )
                            },
                            modifier = Modifier.clickable {
                                showAssignTagsDialog = true
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    }
                }
            }
        }

        // --- Download Section ---
        if (downloadPlaylist != true) {
            item { Spacer(modifier = Modifier.height(16.dp)) }

            item {
                MenuSurfaceSection(modifier = Modifier.padding(vertical = 6.dp)) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        when (downloadState) {
                            Download.STATE_COMPLETED -> {
                                ListItem(
                                    headlineContent = {
                                        Text(
                                            text = stringResource(R.string.remove_download),
                                            color = MaterialTheme.colorScheme.error,
                                            fontWeight = FontWeight.Medium
                                        )
                                    },
                                    leadingContent = {
                                        Icon(
                                            painter = painterResource(R.drawable.offline),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    modifier = Modifier.clickable {
                                        showRemoveDownloadDialog = true
                                    },
                                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                )
                            }

                            Download.STATE_QUEUED, Download.STATE_DOWNLOADING -> {
                                ListItem(
                                    headlineContent = { Text(text = stringResource(R.string.downloading), fontWeight = FontWeight.Medium) },
                                    leadingContent = {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(24.dp),
                                            strokeWidth = 2.dp,
                                        )
                                    },
                                    modifier = Modifier.clickable {
                                        showRemoveDownloadDialog = true
                                    },
                                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                )
                            }

                            else -> {
                                ListItem(
                                    headlineContent = { Text(text = stringResource(R.string.action_download), fontWeight = FontWeight.Medium) },
                                    leadingContent = {
                                        Icon(
                                            painter = painterResource(R.drawable.download),
                                            contentDescription = null,
                                        )
                                    },
                                    modifier = Modifier.clickable {
                                        songs.forEach { song ->
                                            val downloadRequest =
                                                DownloadRequest
                                                    .Builder(song.id, song.id.toUri())
                                                    .setCustomCacheKey(song.id)
                                                    .setData(song.song.title.toByteArray())
                                                    .build()
                                            DownloadService.sendAddDownload(
                                                context,
                                                ExoDownloadService::class.java,
                                                downloadRequest,
                                                false,
                                            )
                                        }
                                    },
                                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                )
                            }
                        }
                    }
                }
            }
        }

        // --- Delete Section ---
        if (autoPlaylist != true) {
            item { Spacer(modifier = Modifier.height(16.dp)) }

            item {
                MenuSurfaceSection(modifier = Modifier.padding(vertical = 6.dp)) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        ListItem(
                            headlineContent = {
                                Text(
                                    text = stringResource(R.string.delete),
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            leadingContent = {
                                Icon(
                                    painter = painterResource(R.drawable.delete),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            },
                            modifier = Modifier.clickable {
                                showDeletePlaylistDialog = true
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    }
                }
            }
        }

        // --- Share Link Section ---
        playlist.playlist.shareLink?.let { shareLink ->
            item { Spacer(modifier = Modifier.height(16.dp)) }

            item {
                MenuSurfaceSection(modifier = Modifier.padding(vertical = 6.dp)) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        ListItem(
                            headlineContent = { Text(text = shareText, fontWeight = FontWeight.Medium) },
                            leadingContent = {
                                Icon(
                                    painter = painterResource(R.drawable.share),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            modifier = Modifier.clickable {
                                val intent = Intent().apply {
                                    action = Intent.ACTION_SEND
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareLink)
                                }
                                context.startActivity(Intent.createChooser(intent, null))
                                onDismiss()
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    }
                }
            }
        }

        // --- Export Playlist Section ---
        if (songs.isNotEmpty()) {
            item { Spacer(modifier = Modifier.height(16.dp)) }

            item {
                MenuSurfaceSection(modifier = Modifier.padding(vertical = 6.dp)) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        ListItem(
                            headlineContent = { Text(text = "Export (.m3u)", fontWeight = FontWeight.Medium) },
                            leadingContent = {
                                Icon(
                                    painter = painterResource(R.drawable.download),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            modifier = Modifier.clickable {
                                pmExportM3uLauncher.launch(PlaylistExporter.sanitizeFileName(playlist.playlist.name, "m3u"))
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )

                        ListItem(
                            headlineContent = { Text(text = "Export (.csv)", fontWeight = FontWeight.Medium) },
                            leadingContent = {
                                Icon(
                                    painter = painterResource(R.drawable.download),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            modifier = Modifier.clickable {
                                pmExportCsvLauncher.launch(PlaylistExporter.sanitizeFileName(playlist.playlist.name, "csv"))
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    }
                }
            }
        }

        
        item {
            Spacer(modifier = Modifier.height(100.dp))
        }
    }
}
