/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

package com.j.m3play.ui.screens.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.j.m3play.LocalDatabase
import com.j.m3play.LocalPlayerAwareWindowInsets
import com.j.m3play.R
import com.j.m3play.constants.AndroidAutoSearchLocalLimitKey
import com.j.m3play.constants.AndroidAutoSectionsOrderKey
import com.j.m3play.constants.AndroidAutoTargetPlaylistKey
import com.j.m3play.constants.AndroidAutoYouTubePlaylistsKey
import com.j.m3play.constants.MediaSessionConstants
import com.j.m3play.ui.component.IconButton
import com.j.m3play.ui.component.Material3SettingsGroup
import com.j.m3play.ui.component.Material3SettingsItem
import com.j.m3play.ui.component.hazeTopBarGlass
import com.j.m3play.ui.component.hazeTopBarSource
import com.j.m3play.ui.utils.backToMain
import com.j.m3play.utils.rememberPreference
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.flow.map
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import kotlin.math.roundToInt

enum class AndroidAutoSection(val id: String) {
    LIKED("liked"),
    SONGS("songs"),
    ARTISTS("artists"),
    ALBUMS("albums"),
    PLAYLISTS("playlists"),
}

@Composable
fun AndroidAutoSection.label(): String = when (this) {
    AndroidAutoSection.LIKED -> stringResource(R.string.liked_songs)
    AndroidAutoSection.SONGS -> stringResource(R.string.songs)
    AndroidAutoSection.ARTISTS -> stringResource(R.string.artists)
    AndroidAutoSection.ALBUMS -> stringResource(R.string.albums)
    AndroidAutoSection.PLAYLISTS -> stringResource(R.string.playlists)
}

fun serializeSections(sections: List<Pair<AndroidAutoSection, Boolean>>): String =
    sections.joinToString(",") { (section, enabled) -> "${section.id}:$enabled" }

fun deserializeSections(raw: String): List<Pair<AndroidAutoSection, Boolean>> {
    if (raw.isBlank()) return AndroidAutoSection.values().map { it to true }
    return raw.split(",").mapNotNull { token ->
        val parts = token.split(":")
        if (parts.size != 2) return@mapNotNull null
        val section = AndroidAutoSection.values().find { it.id == parts[0] } ?: return@mapNotNull null
        val enabled = parts[1].toBooleanStrictOrNull() ?: true
        section to enabled
    }.ifEmpty { AndroidAutoSection.values().map { it to true } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AndroidAutoSettings(
    navController: NavController,
) {
    val haptic = LocalHapticFeedback.current
    val database = LocalDatabase.current
    val topBarHazeState = rememberHazeState()

    val userPlaylists by remember {
        database.playlistsByCreateDateAsc().map { list -> list.map { it.playlist } }
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val (youtubePlaylistsEnabled, onYoutubePlaylistsChange) = rememberPreference(
        key = AndroidAutoYouTubePlaylistsKey,
        defaultValue = false,
    )

    val (sectionsRaw, onSectionsChange) = rememberPreference(
        key = AndroidAutoSectionsOrderKey,
        defaultValue = serializeSections(AndroidAutoSection.values().map { it to true }),
    )

    val (targetPlaylist, onTargetPlaylistChange) = rememberPreference(
        key = AndroidAutoTargetPlaylistKey,
        defaultValue = MediaSessionConstants.TARGET_PLAYLIST_AUTO,
    )

    val (androidAutoSearchLocalLimit, onAndroidAutoSearchLocalLimitChange) = rememberPreference(
        AndroidAutoSearchLocalLimitKey,
        defaultValue = 75,
    )

    var sections by remember(sectionsRaw) {
        mutableStateOf(deserializeSections(sectionsRaw))
    }

    val lazyListState = rememberLazyListState()
    val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
        val fromReal = from.index
        val toReal = to.index
        if (fromReal >= 0 && toReal >= 0 && fromReal < sections.size && toReal < sections.size) {
            sections = sections.toMutableList().apply {
                add(toReal, removeAt(fromReal))
            }
            onSectionsChange(serializeSections(sections))
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    val playlistOptions = listOf(MediaSessionConstants.TARGET_PLAYLIST_AUTO) +
        userPlaylists.map { it.id }

    val playlistLabels: @Composable (String) -> String = { id ->
        if (id == MediaSessionConstants.TARGET_PLAYLIST_AUTO) {
            stringResource(R.string.android_auto_target_playlist_auto)
        } else {
            userPlaylists.find { it.id == id }?.name ?: id
        }
    }

    var showTargetPlaylistDialog by remember { mutableStateOf(false) }

    if (showTargetPlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showTargetPlaylistDialog = false },
            title = { Text(stringResource(R.string.android_auto_target_playlist)) },
            text = {
                LazyColumn {
                    items(playlistOptions) { value ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showTargetPlaylistDialog = false
                                    onTargetPlaylistChange(value)
                                }
                                .padding(vertical = 12.dp),
                        ) {
                            RadioButton(
                                selected = value == targetPlaylist,
                                onClick = null,
                            )
                            Text(
                                text = playlistLabels(value),
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(start = 16.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showTargetPlaylistDialog = false },
                ) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                modifier = Modifier.hazeTopBarGlass(topBarHazeState),
                title = { Text(stringResource(R.string.android_auto)) },
                navigationIcon = {
                    IconButton(
                        onClick = navController::navigateUp,
                        onLongClick = navController::backToMain,
                    ) {
                        Icon(
                            painterResource(R.drawable.arrow_back),
                            contentDescription = null,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .hazeTopBarSource(topBarHazeState)
                .verticalScroll(rememberScrollState())
                .padding(top = innerPadding.calculateTopPadding())
                .windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(
                        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                    ),
                ),
        ) {
            // Visible sections
            Material3SettingsGroup(
                title = stringResource(R.string.android_auto_visible_sections),
                items = listOf(
                    Material3SettingsItem(
                        title = {},
                        description = { Text(stringResource(R.string.android_auto_reorder_hint)) },
                        onClick = null,
                    ),
                ),
            )

            Spacer(Modifier.height(8.dp))

            LazyColumn(
                state = lazyListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height((sections.size * 80).dp),
                userScrollEnabled = false,
            ) {
                items(sections, key = { (section, _) -> section.id }) { (section, enabled) ->
                    ReorderableItem(reorderableState, key = section.id) {
                        Material3SettingsGroup(
                            items = listOf(
                                Material3SettingsItem(
                                    icon = painterResource(
                                        when (section) {
                                            AndroidAutoSection.LIKED -> R.drawable.favorite
                                            AndroidAutoSection.SONGS -> R.drawable.music_note
                                            AndroidAutoSection.ARTISTS -> R.drawable.artist
                                            AndroidAutoSection.ALBUMS -> R.drawable.album
                                            AndroidAutoSection.PLAYLISTS -> R.drawable.queue_music
                                        },
                                    ),
                                    title = { Text(section.label()) },
                                    trailingContent = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                painter = painterResource(R.drawable.drag_handle),
                                                contentDescription = null,
                                                modifier = Modifier
                                                    .size(24.dp)
                                                    .longPressDraggableHandle(
                                                        onDragStarted = {
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        },
                                                    ),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Switch(
                                                checked = enabled,
                                                onCheckedChange = { newValue ->
                                                    sections = sections.map { (s, e) ->
                                                        if (s == section) s to newValue else s to e
                                                    }
                                                    onSectionsChange(serializeSections(sections))
                                                },
                                                thumbContent = {
                                                    Icon(
                                                        painter = painterResource(
                                                            if (enabled) R.drawable.check else R.drawable.close,
                                                        ),
                                                        contentDescription = null,
                                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                                    )
                                                },
                                            )
                                        }
                                    },
                                    onClick = {
                                        sections = sections.map { (s, e) ->
                                            if (s == section) s to !e else s to e
                                        }
                                        onSectionsChange(serializeSections(sections))
                                    },
                                ),
                            ),
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Quick-add destination playlist
            Material3SettingsGroup(
                title = stringResource(R.string.android_auto_target_playlist),
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.playlist_add),
                        title = { Text(stringResource(R.string.android_auto_target_playlist)) },
                        description = { Text(playlistLabels(targetPlaylist)) },
                        onClick = { showTargetPlaylistDialog = true },
                    ),
                ),
            )

            Spacer(Modifier.height(16.dp))

            // YouTube playlists
            Material3SettingsGroup(
                title = stringResource(R.string.mixes),
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.queue_music),
                        title = { Text(stringResource(R.string.android_auto_youtube_playlists)) },
                        description = { Text(stringResource(R.string.android_auto_youtube_playlists_desc)) },
                        trailingContent = {
                            Switch(
                                checked = youtubePlaylistsEnabled,
                                onCheckedChange = onYoutubePlaylistsChange,
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            if (youtubePlaylistsEnabled) R.drawable.check else R.drawable.close,
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onYoutubePlaylistsChange(!youtubePlaylistsEnabled) },
                    ),
                ),
            )

            Spacer(Modifier.height(16.dp))

            // Search options
            Material3SettingsGroup(
                title = stringResource(R.string.android_auto_search_options),
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.manage_search),
                        title = { Text(stringResource(R.string.android_auto_search_local_songs_limit)) },
                        description = {
                            val limitValues = remember { listOf(10, 25, 50, 75, 100, 150, 200, -1) }
                            val currentIdx = limitValues.indexOf(androidAutoSearchLocalLimit).let {
                                if (it >= 0) it else limitValues.indexOf(75)
                            }
                            Column {
                                Text(stringResource(R.string.android_auto_search_local_songs_limit_desc))
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = when (androidAutoSearchLocalLimit) {
                                        -1 -> stringResource(R.string.unlimited)
                                        else -> "$androidAutoSearchLocalLimit ${stringResource(R.string.songs)}"
                                    },
                                )
                                Slider(
                                    value = currentIdx.toFloat(),
                                    enabled = true,
                                    onValueChange = {
                                        val newValue = limitValues[it.roundToInt().coerceIn(0, limitValues.lastIndex)]
                                        onAndroidAutoSearchLocalLimitChange(newValue)
                                    },
                                    steps = limitValues.size - 2,
                                    valueRange = 0f..(limitValues.size - 1).toFloat(),
                                )
                            }
                        },
                    ),
                ),
            )

            Spacer(Modifier.height(27.dp))
        }
    }
}
