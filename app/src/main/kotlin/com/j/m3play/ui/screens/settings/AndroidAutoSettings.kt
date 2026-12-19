/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

package com.j.m3play.ui.screens.settings

import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import com.j.m3play.ui.component.ExpressiveBottomSheet

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.j.m3play.constants.AutoRadioQueueKey
import com.j.m3play.constants.MediaSessionConstants
import com.j.m3play.ui.component.IconButton
import com.j.m3play.ui.component.Material3SettingsGroup
import com.j.m3play.ui.component.Material3SettingsGroupedItemCard
import com.j.m3play.ui.component.Material3SettingsItem
import com.j.m3play.ui.component.Material3SettingsSectionTitle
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

    val (autoRadioQueueEnabled, onAutoRadioQueueChange) = rememberPreference(
        key = AutoRadioQueueKey,
        defaultValue = true,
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
        val fromIndex = sections.indexOfFirst { (section, _) -> section.id == from.key }
        val toIndex = sections.indexOfFirst { (section, _) -> section.id == to.key }
        if (fromIndex >= 0 && toIndex >= 0 && fromIndex != toIndex) {
            sections = sections.toMutableList().apply {
                add(toIndex, removeAt(fromIndex))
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
        ExpressiveBottomSheet(
            onDismiss = { showTargetPlaylistDialog = false },
        ) {
            Text(
                text = stringResource(R.string.android_auto_target_playlist),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(12.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
            ) {
                items(playlistOptions) { value ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                showTargetPlaylistDialog = false
                                onTargetPlaylistChange(value)
                            }
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                    ) {
                        RadioButton(
                            selected = value == targetPlaylist,
                            onClick = null,
                        )
                        Text(
                            text = playlistLabels(value),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(start = 14.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            TextButton(
                onClick = { showTargetPlaylistDialog = false },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(android.R.string.cancel))
            }
        }
    }

    val playerInsets = LocalPlayerAwareWindowInsets.current.asPaddingValues()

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
        LazyColumn(
            state = lazyListState,
            modifier = Modifier
                .fillMaxSize()
                .hazeTopBarSource(topBarHazeState)
                .windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal),
                ),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding(),
                bottom = playerInsets.calculateBottomPadding() + 24.dp,
            ),
        ) {
            item(key = "header_visible_sections") {
                Material3SettingsSectionTitle(
                    title = stringResource(R.string.android_auto_visible_sections),
                )
            }

            itemsIndexed(
                items = sections,
                key = { _, (section, _) -> section.id },
            ) { index, (section, enabled) ->
                ReorderableItem(reorderableState, key = section.id) { isDragging ->
                    val isFirst = index == 0
                    val isLast = index == sections.lastIndex
                    val topCorner by animateDpAsState(
                        targetValue = if (isDragging || isFirst) 32.dp else 8.dp,
                        label = "aa_top_corner",
                    )
                    val bottomCorner by animateDpAsState(
                        targetValue = if (isDragging || isLast) 32.dp else 8.dp,
                        label = "aa_bottom_corner",
                    )
                    val dragElevation by animateDpAsState(
                        targetValue = if (isDragging) 6.dp else 0.dp,
                        label = "aa_drag_elevation",
                    )

                    Material3SettingsGroupedItemCard(
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .padding(bottom = if (isLast) 0.dp else 4.dp),
                        shape = RoundedCornerShape(
                            topStart = topCorner,
                            topEnd = topCorner,
                            bottomStart = bottomCorner,
                            bottomEnd = bottomCorner,
                        ),
                        elevation = dragElevation,
                        item = Material3SettingsItem(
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
                    )
                }
            }

            item(key = "hint_visible_sections") {
                Text(
                    text = stringResource(R.string.android_auto_reorder_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 4.dp),
                )
            }

            item(key = "section_target_playlist") {
                Spacer(Modifier.height(8.dp))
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
            }

            item(key = "section_mixes") {
                Spacer(Modifier.height(8.dp))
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
            }

            item(key = "section_search") {
                Spacer(Modifier.height(8.dp))
                Material3SettingsGroup(
                    title = stringResource(R.string.android_auto_search_options),
                    items = listOf(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.radio),
                            title = { Text(stringResource(R.string.android_auto_auto_radio_queue)) },
                            description = { Text(stringResource(R.string.android_auto_auto_radio_queue_desc)) },
                            trailingContent = {
                                Switch(
                                    checked = autoRadioQueueEnabled,
                                    onCheckedChange = onAutoRadioQueueChange,
                                    thumbContent = {
                                        Icon(
                                            painter = painterResource(
                                                if (autoRadioQueueEnabled) R.drawable.check else R.drawable.close,
                                            ),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onAutoRadioQueueChange(!autoRadioQueueEnabled) },
                        ),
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
            }
        }
    }
}
