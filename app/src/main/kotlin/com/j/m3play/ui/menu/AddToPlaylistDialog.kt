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

import com.j.m3play.utils.PlaylistSyncCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

import com.j.m3play.ui.component.ExpressiveBottomSheet

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.j.m3play.innertube.utils.parseCookieString
import com.j.m3play.LocalDatabase
import com.j.m3play.R
import com.j.m3play.constants.InnerTubeCookieKey
import com.j.m3play.db.entities.Playlist
import com.j.m3play.ui.component.CreatePlaylistDialog
import com.j.m3play.ui.component.DefaultDialog
import com.j.m3play.ui.component.PlaylistListItem
import com.j.m3play.utils.rememberPreference
import com.j.m3play.innertube.YouTube
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val playlistRemoteSyncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

private fun enqueueRemotePlaylistAdd(
    browseId: String,
    songIds: List<String>,
) {
    if (songIds.isEmpty()) return
    val job = playlistRemoteSyncScope.launch {
        songIds.chunked(40).forEach { chunk ->
            var chunkSynced = false
            for (attempt in 0 until 2) {
                if (YouTube.addToPlaylist(browseId, chunk).isSuccess) {
                    chunkSynced = true
                    break
                }
                if (attempt == 0) delay(250)
            }
            if (!chunkSynced && chunk.size > 1) {
                val sem = Semaphore(4)
                chunk.map { songId ->
                    async {
                        sem.withPermit {
                            for (attempt in 0 until 2) {
                                if (YouTube.addToPlaylist(browseId, songId).isSuccess) break
                                if (attempt == 0) delay(250)
                            }
                        }
                    }
                }.awaitAll()
            }
        }
    }
    PlaylistSyncCoordinator.registerPendingJob(browseId, job)
}

internal fun playlistsForAddToPlaylist(playlists: List<Playlist>): List<Playlist> =
    playlists.filter { it.playlist.isEditable || it.playlist.browseId != null }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistDialog(
    isVisible: Boolean,
    allowSyncing: Boolean = true,
    initialTextFieldValue: String? = null,
    onGetSong: suspend (Playlist) -> List<String>,
    onDismiss: () -> Unit,
    onAddComplete: ((songCount: Int, playlistNames: List<String>) -> Unit)? = null,
) {
    val database = LocalDatabase.current
    val coroutineScope = rememberCoroutineScope()
    var allPlaylists by remember { mutableStateOf(emptyList<Playlist>()) }
    val (innerTubeCookie) = rememberPreference(InnerTubeCookieKey, "")
    val isLoggedIn = remember(innerTubeCookie) { "SAPISID" in parseCookieString(innerTubeCookie) }
    val playlists = remember(allPlaylists) { playlistsForAddToPlaylist(allPlaylists).asReversed() }
    var showCreatePlaylistDialog by rememberSaveable { mutableStateOf(false) }
    var showDuplicateDialog by remember { mutableStateOf(false) }
    var playlistsWithDuplicates by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var duplicateSongsMap by remember { mutableStateOf<Map<String, List<String>>>(emptyMap()) }
    var songIds by remember { mutableStateOf<List<String>?>(null) }
    val (selectedPlaylistIds, setSelectedPlaylistIds) = remember { mutableStateOf(emptySet<String>()) }
    var isAddingToPlaylist by remember { mutableStateOf(false) }

    fun addSongsToPlaylistSafely(
        playlist: Playlist,
        requestedSongIds: List<String>,
    ): Int {
        if (requestedSongIds.isEmpty()) return 0

        // Optimistic local insert first for instant UI feedback
        database.addSongToPlaylist(playlist, requestedSongIds)

        val browseId = playlist.playlist.browseId
        if (isLoggedIn && browseId != null) {
            enqueueRemotePlaylistAdd(browseId, requestedSongIds)
        }
        return requestedSongIds.size
    }

    LaunchedEffect(Unit) {
        database.playlistsByCreateDateAsc().collect {
            allPlaylists = it
        }
    }

    LaunchedEffect(isVisible) {
        if (isVisible) {
            songIds = null
            setSelectedPlaylistIds(emptySet())
            isAddingToPlaylist = false
            showDuplicateDialog = false
            playlistsWithDuplicates = emptyList()
            duplicateSongsMap = emptyMap()
        }
    }

    if (isVisible) {
        ExpressiveBottomSheet(
            onDismiss = onDismiss,
        ) {
            Column(
                        modifier = Modifier.padding(bottom = 14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondaryContainer)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.playlist_add),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.add_to_playlist),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                if (selectedPlaylistIds.isNotEmpty()) {
                                    Text(
                                        text = "${selectedPlaylistIds.size} selected",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showCreatePlaylistDialog = true }
                            .padding(vertical = 12.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.add),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Text(
                            text = stringResource(R.string.create_playlist),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    if (playlists.isNotEmpty()) {
                        HorizontalDivider(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        )

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp)
                        ) {
                            items(playlists, key = { it.id }) { playlist ->
                                val isSelected = selectedPlaylistIds.contains(playlist.id)
                                val rowBackground by animateColorAsState(
                                    targetValue = if (isSelected)
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                    else
                                        androidx.compose.ui.graphics.Color.Transparent,
                                    animationSpec = tween(durationMillis = 180),
                                    label = "rowBackground",
                                )

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(rowBackground)
                                        .clickable {
                                            val currentIds = selectedPlaylistIds.toMutableSet()
                                            if (isSelected) currentIds.remove(playlist.id)
                                            else currentIds.add(playlist.id)
                                            setSelectedPlaylistIds(currentIds)
                                        },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    PlaylistListItem(
                                        playlist = playlist,
                                        modifier = Modifier.weight(1f)
                                    )

                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .padding(end = 16.dp)
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isSelected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.surfaceVariant
                                            )
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                painter = painterResource(R.drawable.done),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(96.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.no_playlists_yet),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text(stringResource(android.R.string.cancel))
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Button(
                            enabled = selectedPlaylistIds.isNotEmpty() && !isAddingToPlaylist,
                            onClick = {
                                isAddingToPlaylist = true
                                coroutineScope.launch {
                                    val currentSongIds = withContext(Dispatchers.IO) {
                                        songIds ?: if (playlists.isNotEmpty()) onGetSong(playlists.first()) else null
                                    }

                                    if (currentSongIds.isNullOrEmpty()) {
                                        isAddingToPlaylist = false
                                        onDismiss()
                                        return@launch
                                    }
                                    songIds = currentSongIds

                                    val (withDuplicates, duplicatesMap, successfullyAddedPlaylistIds) = withContext(Dispatchers.IO) {
                                        val selectedPlaylists = playlists.filter { selectedPlaylistIds.contains(it.id) }
                                        val tempDuplicatesMap = mutableMapOf<String, List<String>>()
                                        val addedPlaylistIds = mutableSetOf<String>()

                                        val (playlistsWithDups, playlistsWithoutDups) = selectedPlaylists.partition { playlist ->
                                            val dups = database.playlistDuplicates(playlist.id, currentSongIds)
                                            if (dups.isNotEmpty()) {
                                                tempDuplicatesMap[playlist.id] = dups
                                                true
                                            } else {
                                                false
                                            }
                                        }

                                        playlistsWithoutDups.forEach { playlist ->
                                            val addedCount = addSongsToPlaylistSafely(playlist, currentSongIds)
                                            if (addedCount > 0) {
                                                addedPlaylistIds += playlist.id
                                            }
                                        }
                                        Triple(playlistsWithDups, tempDuplicatesMap, addedPlaylistIds)
                                    }

                                    isAddingToPlaylist = false

                                    val selectedPlaylists = playlists.filter { selectedPlaylistIds.contains(it.id) }
                                    val addedPlaylistNames = selectedPlaylists
                                        .filter { successfullyAddedPlaylistIds.contains(it.id) }
                                        .map { it.playlist.name }
                                    if (addedPlaylistNames.isNotEmpty()) {
                                        onAddComplete?.invoke(currentSongIds.size, addedPlaylistNames)
                                    }

                                    if (withDuplicates.isNotEmpty()) {
                                        playlistsWithDuplicates = withDuplicates
                                        duplicateSongsMap = duplicatesMap
                                        showDuplicateDialog = true
                                    }
                                    onDismiss()
                                }
                            },
                            contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                        ) {
                            if (isAddingToPlaylist) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Icon(
                                    painter = painterResource(R.drawable.done),
                                    contentDescription = null,
                                    modifier = Modifier.size(ButtonDefaults.IconSize),
                                )
                                Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
                                Text(
                                    text = if (selectedPlaylistIds.size > 1)
                                        "Add to ${selectedPlaylistIds.size}"
                                    else
                                        "Add"
                                )
                            }
                        }
                    }
        }
    }

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreatePlaylistDialog = false },
            initialTextFieldValue = initialTextFieldValue,
            allowSyncing = allowSyncing
        )
    }

    if (showDuplicateDialog) {
        val totalDuplicates = duplicateSongsMap.values.flatten().distinct().size
        DefaultDialog(
            title = { Text(stringResource(R.string.duplicates)) },
            buttons = {
                TextButton(
                    onClick = {
                        val targetPlaylists = playlistsWithDuplicates
                        val targetDups = duplicateSongsMap
                        val targetSongs = songIds.orEmpty()
                        val onCompleteCallback = onAddComplete
                        playlistRemoteSyncScope.launch {
                            var totalAdded = 0
                            val names = mutableListOf<String>()
                            targetPlaylists.forEach { playlist ->
                                val duplicatesForThisPlaylist = targetDups[playlist.id] ?: emptyList()
                                val songsToAdd = targetSongs.filter { it !in duplicatesForThisPlaylist }
                                val addedCount = addSongsToPlaylistSafely(playlist, songsToAdd)
                                if (addedCount > 0) {
                                    totalAdded += addedCount
                                    names += playlist.playlist.name
                                }
                            }
                            if (totalAdded > 0) {
                                withContext(Dispatchers.Main) {
                                    onCompleteCallback?.invoke(totalAdded, names)
                                }
                            }
                        }
                        showDuplicateDialog = false
                        onDismiss()
                    }
                ) {
                    Text(stringResource(R.string.skip_duplicates))
                }

                TextButton(
                    onClick = {
                        val targetPlaylists = playlistsWithDuplicates
                        val targetSongs = songIds.orEmpty()
                        val onCompleteCallback = onAddComplete
                        playlistRemoteSyncScope.launch {
                            var totalAdded = 0
                            val names = mutableListOf<String>()
                            targetPlaylists.forEach { playlist ->
                                val addedCount = addSongsToPlaylistSafely(playlist, targetSongs)
                                if (addedCount > 0) {
                                    totalAdded += addedCount
                                    names += playlist.playlist.name
                                }
                            }
                            if (totalAdded > 0) {
                                withContext(Dispatchers.Main) {
                                    onCompleteCallback?.invoke(totalAdded, names)
                                }
                            }
                        }
                        showDuplicateDialog = false
                        onDismiss()
                    }
                ) {
                    Text(stringResource(R.string.add_anyway))
                }

                TextButton(onClick = { showDuplicateDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
            onDismiss = { showDuplicateDialog = false }
        ) {
            Text(
                text = if (totalDuplicates == 1) {
                    stringResource(R.string.duplicates_description_single)
                } else {
                    stringResource(R.string.duplicates_description_multiple, totalDuplicates)
                },
                textAlign = TextAlign.Start,
                modifier = Modifier.align(Alignment.Start)
            )
        }
    }
}
