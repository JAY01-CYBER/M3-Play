/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.ui.screens.library

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.media3.exoplayer.offline.Download
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.j.m3play.LocalDownloadUtil
import com.j.m3play.LocalPlayerAwareWindowInsets
import com.j.m3play.LocalPlayerConnection
import com.j.m3play.R
import com.j.m3play.constants.CONTENT_TYPE_HEADER
import com.j.m3play.extensions.bounceClick
import com.j.m3play.extensions.togglePlayPause
import com.j.m3play.innertube.models.PlaylistItem
import com.j.m3play.innertube.models.WatchEndpoint
import com.j.m3play.models.toMediaMetadata
import com.j.m3play.playback.queues.YouTubeQueue
import com.j.m3play.ui.component.LocalMenuState
import com.j.m3play.ui.component.M3AutoPlaylistCard
import com.j.m3play.ui.component.PodcastEpisodeListRow
import com.j.m3play.ui.component.shimmer.ListItemPlaceHolder
import com.j.m3play.ui.component.shimmer.ShimmerHost
import com.j.m3play.ui.menu.YouTubePlaylistMenu
import com.j.m3play.ui.menu.YouTubeSongMenu
import com.j.m3play.ui.utils.resize
import com.j.m3play.utils.LocalPodcastStore
import com.j.m3play.viewmodels.LibraryPodcastsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class PodcastLibrarySubTab {
    PODCASTS,
    EPISODES,
    CHANNELS,
    DOWNLOADED,
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LibraryPodcastsScreen(
    navController: NavController,
    filterContent: @Composable () -> Unit,
    viewModel: LibraryPodcastsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val menuState = LocalMenuState.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val downloadUtil = LocalDownloadUtil.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val isPlaying by playerConnection.isPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val downloads by downloadUtil.downloads.collectAsState()

    val newEpisodes by viewModel.newEpisodes.collectAsState()
    val remoteSavedEpisodes by viewModel.savedEpisodes.collectAsState()
    val localSavedEpisodes by viewModel.localSavedEpisodes.collectAsState()
    val playedEpisodeIds by viewModel.playedEpisodeIds.collectAsState()
    val remotePodcasts by viewModel.remotePodcasts.collectAsState()
    val bookmarkedPodcasts by viewModel.bookmarkedPodcasts.collectAsState()
    val localSavedShows by viewModel.localSavedShows.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()

    var selectedTab by rememberSaveable { mutableStateOf(PodcastLibrarySubTab.PODCASTS) }
    var sortAlphabetical by rememberSaveable { mutableStateOf(false) }
    var gridView by rememberSaveable { mutableStateOf(false) }
    var showAddPodcastSheet by rememberSaveable { mutableStateOf(false) }
    var showRssDialog by rememberSaveable { mutableStateOf(false) }
    var rssUrl by rememberSaveable { mutableStateOf("") }
    var isAddingRss by remember { mutableStateOf(false) }

    val savedEpisodes = remember(localSavedEpisodes, remoteSavedEpisodes) {
        (localSavedEpisodes + remoteSavedEpisodes).distinctBy { it.id }
    }
    val allShows = remember(localSavedShows, remotePodcasts, bookmarkedPodcasts, sortAlphabetical) {
        val merged = (localSavedShows + remotePodcasts + bookmarkedPodcasts).distinctBy { it.id }
        if (sortAlphabetical) merged.sortedBy { it.title.lowercase() } else merged
    }
    val podcastChannels = remember(allShows) {
        allShows.mapNotNull { show ->
            val name = show.author?.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Triple(show.author?.id ?: show.id, name, show.thumbnail)
        }.distinctBy { it.first }
    }
    val allKnownEpisodes = remember(newEpisodes, savedEpisodes) {
        (newEpisodes + savedEpisodes).distinctBy { it.id }
    }
    val downloadedEpisodes = remember(allKnownEpisodes, downloads) {
        allKnownEpisodes.filter { ep -> downloads[ep.id]?.state == Download.STATE_COMPLETED }
    }

    val pullRefreshState = rememberPullToRefreshState()
    val bottomPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()

    Box(modifier = Modifier.fillMaxSize()) {
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { viewModel.refresh() },
            state = pullRefreshState,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                contentPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues(),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "filter", contentType = CONTENT_TYPE_HEADER) {
                    filterContent()
                }

                // YT Music sub-chips: Podcasts | Episodes | Channels | Downloaded
                item(key = "podcast_sub_tabs", contentType = CONTENT_TYPE_HEADER) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    ) {
                        val tabs = listOf(
                            PodcastLibrarySubTab.PODCASTS to R.string.filter_podcasts,
                            PodcastLibrarySubTab.EPISODES to R.string.filter_episodes,
                            PodcastLibrarySubTab.CHANNELS to R.string.podcast_channels,
                            PodcastLibrarySubTab.DOWNLOADED to R.string.downloaded_episodes,
                        )
                        tabs.forEach { (tab, labelRes) ->
                            val active = selectedTab == tab
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                contentColor = if (active) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                border = if (active) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                modifier = Modifier.bounceClick { selectedTab = tab },
                            ) {
                                Text(
                                    text = stringResource(labelRes),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }

                if (isLoading && allKnownEpisodes.isEmpty() && allShows.isEmpty()) {
                    item(key = "podcast_loading") {
                        ShimmerHost { repeat(6) { ListItemPlaceHolder() } }
                    }
                } else {
                    when (selectedTab) {
                        PodcastLibrarySubTab.PODCASTS -> {
                            item(key = "podcast_auto_playlists", contentType = CONTENT_TYPE_HEADER) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                ) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        M3AutoPlaylistCard(
                                            stringResource(R.string.new_episodes),
                                            if (newEpisodes.isNotEmpty()) "${newEpisodes.size} episodes" else stringResource(R.string.auto_playlist_podcast_subtitle),
                                            R.drawable.new_release,
                                            { navController.navigate("online_playlist/VLRDPN") },
                                            Modifier.fillMaxWidth().bounceClick { navController.navigate("online_playlist/VLRDPN") },
                                        )
                                    }
                                    Box(modifier = Modifier.weight(1f)) {
                                        M3AutoPlaylistCard(
                                            stringResource(R.string.episodes_for_later),
                                            if (savedEpisodes.isNotEmpty()) "${savedEpisodes.size} saved" else stringResource(R.string.auto_playlist_podcast_subtitle),
                                            R.drawable.bookmark,
                                            { navController.navigate("online_playlist/VLSE") },
                                            Modifier.fillMaxWidth().bounceClick { navController.navigate("online_playlist/VLSE") },
                                        )
                                    }
                                }
                            }

                            // YT Music Sort & Grid/List toggle bar
                            item(key = "podcast_sort_bar") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { sortAlphabetical = !sortAlphabetical }
                                            .padding(horizontal = 4.dp, vertical = 6.dp),
                                    ) {
                                        Text(
                                            text = stringResource(if (sortAlphabetical) R.string.sort_a_to_z else R.string.recently_saved),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            painter = painterResource(R.drawable.expand_more),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    IconButton(onClick = { gridView = !gridView }) {
                                        Icon(
                                            painter = painterResource(if (gridView) R.drawable.list else R.drawable.grid_view),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }

                            if (allShows.isEmpty()) {
                                item(key = "empty_shows") {
                                    PodcastEmptyState(
                                        iconRes = R.drawable.mic,
                                        title = stringResource(R.string.no_podcast_shows),
                                        description = stringResource(R.string.no_podcast_shows_desc),
                                    )
                                }
                            } else if (gridView) {
                                items(items = allShows.chunked(2), key = { row -> "grid_${row.first().id}" }) { rowShows ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 6.dp),
                                    ) {
                                        rowShows.forEach { show ->
                                            Box(modifier = Modifier.weight(1f)) {
                                                PodcastShowGridTile(
                                                    show = show,
                                                    onClick = { navController.navigate("online_playlist/${show.id}") },
                                                    onLongClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        menuState.show {
                                                            YouTubePlaylistMenu(playlist = show, coroutineScope = scope, onDismiss = menuState::dismiss)
                                                        }
                                                    },
                                                )
                                            }
                                        }
                                        if (rowShows.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            } else {
                                items(items = allShows, key = { "show_${it.id}" }) { show ->
                                    PodcastShowRow(
                                        show = show,
                                        onClick = { navController.navigate("online_playlist/${show.id}") },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            menuState.show {
                                                YouTubePlaylistMenu(playlist = show, coroutineScope = scope, onDismiss = menuState::dismiss)
                                            }
                                        },
                                        onMenuClick = {
                                            menuState.show {
                                                YouTubePlaylistMenu(playlist = show, coroutineScope = scope, onDismiss = menuState::dismiss)
                                            }
                                        },
                                    )
                                }
                            }
                        }

                        PodcastLibrarySubTab.EPISODES -> {
                            if (newEpisodes.isEmpty() && savedEpisodes.isEmpty()) {
                                item(key = "empty_episodes") {
                                    PodcastEmptyState(
                                        iconRes = R.drawable.mic,
                                        title = stringResource(R.string.no_episodes_yet),
                                        description = stringResource(R.string.no_episodes_yet_desc),
                                    )
                                }
                            } else {
                                if (savedEpisodes.isNotEmpty()) {
                                    item(key = "hdr_saved_episodes") {
                                        PodcastSectionHeader(
                                            title = stringResource(R.string.episodes_for_later),
                                            count = savedEpisodes.size,
                                            onClick = { navController.navigate("online_playlist/VLSE") },
                                        )
                                    }
                                    items(items = savedEpisodes, key = { "saved_ep_${it.id}" }) { ep ->
                                        PodcastEpisodeListRow(
                                            episode = ep,
                                            isActive = mediaMetadata?.id == ep.id,
                                            isPlaying = isPlaying,
                                            isPlayed = ep.id in playedEpisodeIds,
                                            onClick = {
                                                if (ep.id == mediaMetadata?.id) playerConnection.player.togglePlayPause()
                                                else playerConnection.playQueue(YouTubeQueue(ep.endpoint ?: WatchEndpoint(videoId = ep.id), ep.toMediaMetadata()))
                                            },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                menuState.show { YouTubeSongMenu(song = ep, navController = navController, onDismiss = menuState::dismiss) }
                                            },
                                            onMenuClick = {
                                                menuState.show { YouTubeSongMenu(song = ep, navController = navController, onDismiss = menuState::dismiss) }
                                            },
                                        )
                                    }
                                }
                                if (newEpisodes.isNotEmpty()) {
                                    item(key = "hdr_new_episodes") {
                                        PodcastSectionHeader(
                                            title = stringResource(R.string.new_episodes),
                                            count = newEpisodes.size,
                                            onClick = { navController.navigate("online_playlist/VLRDPN") },
                                        )
                                    }
                                    items(items = newEpisodes.take(20), key = { "new_ep_${it.id}" }) { ep ->
                                        PodcastEpisodeListRow(
                                            episode = ep,
                                            isActive = mediaMetadata?.id == ep.id,
                                            isPlaying = isPlaying,
                                            isPlayed = ep.id in playedEpisodeIds,
                                            onClick = {
                                                if (ep.id == mediaMetadata?.id) playerConnection.player.togglePlayPause()
                                                else playerConnection.playQueue(YouTubeQueue(ep.endpoint ?: WatchEndpoint(videoId = ep.id), ep.toMediaMetadata()))
                                            },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                menuState.show { YouTubeSongMenu(song = ep, navController = navController, onDismiss = menuState::dismiss) }
                                            },
                                            onMenuClick = {
                                                menuState.show { YouTubeSongMenu(song = ep, navController = navController, onDismiss = menuState::dismiss) }
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        PodcastLibrarySubTab.CHANNELS -> {
                            if (podcastChannels.isEmpty()) {
                                item(key = "empty_channels") {
                                    PodcastEmptyState(
                                        iconRes = R.drawable.person,
                                        title = stringResource(R.string.no_podcast_channels),
                                        description = stringResource(R.string.no_podcast_channels_desc),
                                    )
                                }
                            } else {
                                items(items = podcastChannels, key = { "ch_${it.first}" }) { (channelId, name, thumb) ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 4.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable {
                                                if (channelId.startsWith("UC")) navController.navigate("artist/$channelId")
                                                else navController.navigate("online_playlist/$channelId")
                                            }
                                            .padding(horizontal = 8.dp, vertical = 8.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (!thumb.isNullOrBlank()) {
                                                AsyncImage(
                                                    model = thumb.resize(200, 200),
                                                    contentDescription = name,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                            } else {
                                                Icon(painterResource(R.drawable.person), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = stringResource(R.string.podcast_channels),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        PodcastLibrarySubTab.DOWNLOADED -> {
                            if (downloadedEpisodes.isEmpty()) {
                                item(key = "empty_downloaded") {
                                    PodcastEmptyState(
                                        iconRes = R.drawable.download,
                                        title = stringResource(R.string.no_downloaded_episodes),
                                        description = stringResource(R.string.no_downloaded_episodes_desc),
                                    )
                                }
                            } else {
                                items(items = downloadedEpisodes, key = { "dl_ep_${it.id}" }) { ep ->
                                    PodcastEpisodeListRow(
                                        episode = ep,
                                        isActive = mediaMetadata?.id == ep.id,
                                        isPlaying = isPlaying,
                                        isPlayed = ep.id in playedEpisodeIds,
                                        onClick = {
                                            if (ep.id == mediaMetadata?.id) playerConnection.player.togglePlayPause()
                                            else playerConnection.playQueue(YouTubeQueue(ep.endpoint ?: WatchEndpoint(videoId = ep.id), ep.toMediaMetadata()))
                                        },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            menuState.show { YouTubeSongMenu(song = ep, navController = navController, onDismiss = menuState::dismiss) }
                                        },
                                        onMenuClick = {
                                            menuState.show { YouTubeSongMenu(song = ep, navController = navController, onDismiss = menuState::dismiss) }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "fab_spacer") { Spacer(Modifier.height(84.dp)) }
            }
        }

        // YT Music "+ Add podcast" FAB
        ExtendedFloatingActionButton(
            onClick = { showAddPodcastSheet = true },
            icon = { Icon(painterResource(R.drawable.add), contentDescription = null) },
            text = { Text(stringResource(R.string.add_podcast), fontWeight = FontWeight.SemiBold) },
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = bottomPadding + 16.dp),
        )
    }

    if (showAddPodcastSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAddPodcastSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 28.dp)) {
                Text(
                    text = stringResource(R.string.add_a_podcast),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.browse_top_podcasts), fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text(stringResource(R.string.browse_top_podcasts_desc)) },
                    leadingContent = {
                        Icon(painterResource(R.drawable.explore_outlined), contentDescription = null)
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable {
                        showAddPodcastSheet = false
                        navController.navigate("search/podcasts")
                    },
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.add_podcast_rss), fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text(stringResource(R.string.add_podcast_rss_desc)) },
                    leadingContent = {
                        Icon(painterResource(R.drawable.radio), contentDescription = null)
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable {
                        showAddPodcastSheet = false
                        showRssDialog = true
                    },
                )
            }
        }
    }

    if (showRssDialog) {
        AlertDialog(
            onDismissRequest = { if (!isAddingRss) showRssDialog = false },
            title = { Text(stringResource(R.string.add_podcast_rss)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = rssUrl,
                        onValueChange = { rssUrl = it },
                        singleLine = true,
                        enabled = !isAddingRss,
                        placeholder = { Text(stringResource(R.string.rss_feed_url_hint)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (isAddingRss) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(text = stringResource(R.string.add_podcast), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isAddingRss && rssUrl.isNotBlank(),
                    onClick = {
                        isAddingRss = true
                        val target = rssUrl.trim()
                        scope.launch(Dispatchers.IO) {
                            val result = LocalPodcastStore.addRssFeed(context, target)
                            withContext(Dispatchers.Main) {
                                isAddingRss = false
                                result.onSuccess { show ->
                                    rssUrl = ""
                                    showRssDialog = false
                                    Toast.makeText(context, context.getString(R.string.rss_added_toast), Toast.LENGTH_SHORT).show()
                                    navController.navigate("online_playlist/${show.id}")
                                }.onFailure {
                                    Toast.makeText(context, context.getString(R.string.rss_failed_toast), Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    },
                ) { Text(stringResource(android.R.string.ok)) }
            },
            dismissButton = {
                TextButton(
                    enabled = !isAddingRss,
                    onClick = { showRssDialog = false },
                ) { Text(stringResource(android.R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun PodcastSectionHeader(
    title: String,
    count: Int,
    onClick: (() -> Unit)?,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.bounceClick(onClick = onClick) else Modifier)
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = CircleShape,
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PodcastShowGridTile(
    show: PlaylistItem,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val context = LocalContext.current
    val request = remember(show.thumbnail) {
        ImageRequest.Builder(context)
            .data(show.thumbnail?.resize(400, 400))
            .size(400, 400)
            .build()
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            if (!show.thumbnail.isNullOrBlank()) {
                AsyncImage(
                    model = request,
                    contentDescription = show.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.mic),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(36.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = show.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        show.author?.name?.takeIf { it.isNotBlank() }?.let { author ->
            Text(
                text = author,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PodcastShowRow(
    show: PlaylistItem,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMenuClick: () -> Unit,
) {
    val context = LocalContext.current
    val request = remember(show.thumbnail) {
        ImageRequest.Builder(context)
            .data(show.thumbnail?.resize(240, 240))
            .size(240, 240)
            .build()
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            if (!show.thumbnail.isNullOrBlank()) {
                AsyncImage(
                    model = request,
                    contentDescription = show.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.mic),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp),
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = show.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val sub = listOfNotNull(show.author?.name, show.songCountText).filter { it.isNotBlank() }.joinToString(" • ")
            if (sub.isNotBlank()) {
                Text(
                    text = sub,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        IconButton(onClick = onMenuClick) {
            Icon(
                painter = painterResource(R.drawable.more_vert),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PodcastEmptyState(
    iconRes: Int,
    title: String,
    description: String,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = CircleShape,
            modifier = Modifier.size(64.dp),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
