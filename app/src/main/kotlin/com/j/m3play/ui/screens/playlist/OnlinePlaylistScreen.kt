/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.ui.screens.playlist

import dev.chrisbanes.haze.HazePerformanceMode

import com.j.m3play.ui.component.SelectionFloatingToolbar

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.draw.scale
import com.j.m3play.ui.component.ExpressiveSwipeSongRow

import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.offline.Download
import com.j.m3play.LocalDownloadUtil
import com.j.m3play.playback.queues.ListQueue
import com.j.m3play.utils.LocalPodcastStore

import com.j.m3play.innertube.YouTube

import androidx.compose.foundation.BorderStroke
import com.j.m3play.ui.component.PodcastEpisodeListRow
import com.j.m3play.ui.utils.resize

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastAny
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.toBitmap
import com.j.m3play.LocalDatabase
import com.j.m3play.LocalPlayerAwareWindowInsets
import com.j.m3play.LocalPlayerConnection
import com.j.m3play.R
import com.j.m3play.constants.HideExplicitKey
import com.j.m3play.db.entities.Playlist
import com.j.m3play.db.entities.PlaylistEntity
import com.j.m3play.db.entities.PlaylistSongMap
import com.j.m3play.extensions.metadata
import com.j.m3play.extensions.toMediaItem
import com.j.m3play.extensions.togglePlayPause
import com.j.m3play.innertube.models.PlaylistItem
import com.j.m3play.innertube.models.SongItem
import com.j.m3play.innertube.models.WatchEndpoint
import com.j.m3play.models.toMediaMetadata
import com.j.m3play.playback.queues.YouTubeQueue
import com.j.m3play.ui.component.DraggableScrollbar
import com.j.m3play.ui.component.IconButton
import com.j.m3play.ui.component.LiquidGlassIconButton
import com.j.m3play.ui.component.LocalMenuState
import com.j.m3play.ui.component.YouTubeListItem
import com.j.m3play.ui.component.liquidGlass
import com.j.m3play.ui.component.shimmer.ButtonPlaceholder
import com.j.m3play.ui.component.shimmer.ListItemPlaceHolder
import com.j.m3play.ui.component.shimmer.ShimmerHost
import com.j.m3play.ui.component.shimmer.TextPlaceholder
import com.j.m3play.ui.menu.SelectionMediaMetadataMenu
import com.j.m3play.ui.menu.YouTubePlaylistMenu
import com.j.m3play.ui.menu.YouTubeSongMenu
import com.j.m3play.ui.utils.ItemWrapper
import com.j.m3play.ui.utils.backToMain
import com.j.m3play.ui.utils.formatCompactCount
import com.j.m3play.utils.makeTimeString
import com.j.m3play.utils.rememberPreference
import com.j.m3play.viewmodels.OnlinePlaylistViewModel
import com.kmpalette.palette.graphics.Palette
import com.kmpalette.rememberPaletteState
import com.valentinilk.shimmer.shimmer

// HAZE BLUR FOR TOP APP BAR
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.rememberHazeState
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.material3.Material3

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun OnlinePlaylistScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    viewModel: OnlinePlaylistViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val menuState = LocalMenuState.current
    val database = LocalDatabase.current
    val haptic = LocalHapticFeedback.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()

    val playlist by viewModel.playlist.collectAsState()
    val songs by viewModel.playlistSongs.collectAsState()
    val viewCounts by viewModel.viewCounts.collectAsState()
    val dbPlaylist by viewModel.dbPlaylist.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isLoadingMore by viewModel.isLoadingMore.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val error by viewModel.error.collectAsState()

    var selection by remember { mutableStateOf(false) }
    val hideExplicit by rememberPreference(key = HideExplicitKey, defaultValue = false)
    
    val defaultColor = MaterialTheme.colorScheme.surface
    var dominantColor by remember { mutableStateOf(defaultColor) }

    val animatedExtractedColor by animateColorAsState(
        targetValue = dominantColor,
        animationSpec = tween(durationMillis = 1000),
        label = "solidColor"
    )

    // SMART COLOR LOGIC BASED ON LUMINANCE
    val isLightBackground = animatedExtractedColor.luminance() > 0.5f
    val smartTextColor = if (isLightBackground) Color.Black else Color.White
    val smartIconColor = if (isLightBackground) Color.Black.copy(alpha = 0.8f) else Color.White

    val lazyListState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val pullRefreshState = rememberPullToRefreshState()
    
    val hazeState = rememberHazeState() // FOR TOP APP BAR

    LaunchedEffect(Unit) { LocalPodcastStore.init(context) }
    val downloadUtil = LocalDownloadUtil.current
    val downloads by downloadUtil.downloads.collectAsState()
    val playedEpisodeIds by LocalPodcastStore.playedEpisodeIds.collectAsState()
    val savedShows by LocalPodcastStore.savedShows.collectAsState()

    var isSearching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var reverseEpisodeOrder by rememberSaveable { mutableStateOf(false) }
    var podcastFilterChip by rememberSaveable { mutableStateOf("ALL") } // ALL, IN_PROGRESS, UNPLAYED, DOWNLOADED

    val isPodcastOrEpisodes = remember(playlist, songs) {
        val cleanId = playlist?.id?.removePrefix("VL").orEmpty()
        playlist?.isPodcast == true ||
            cleanId.startsWith("MPSP") ||
            cleanId.startsWith("rss_") ||
            cleanId == "RDPN" ||
            cleanId == "SE"
    }

    val filteredSongs = remember(songs, query, isPodcastOrEpisodes, reverseEpisodeOrder, podcastFilterChip, playedEpisodeIds, downloads) {
        val ordered = if (isPodcastOrEpisodes && reverseEpisodeOrder) songs.asReversed() else songs
        val chipFiltered = if (!isPodcastOrEpisodes) ordered else when (podcastFilterChip) {
            "IN_PROGRESS" -> ordered.filter { (it.playbackProgressPercent ?: 0) in 1..99 && it.id !in playedEpisodeIds }
            "UNPLAYED" -> ordered.filter { it.id !in playedEpisodeIds && (it.playbackProgressPercent ?: 0) < 100 }
            "DOWNLOADED" -> ordered.filter { downloads[it.id]?.state == Download.STATE_COMPLETED }
            else -> ordered
        }
        if (query.text.isEmpty()) chipFiltered.mapIndexed { index, song -> index to song }
        else chipFiltered.mapIndexed { index, song -> index to song }.filter { (_, song) ->
            song.title.contains(query.text, ignoreCase = true) ||
                song.artists.fastAny { it.name.contains(query.text, ignoreCase = true) } ||
                song.episodeSubtitle?.contains(query.text, ignoreCase = true) == true
        }
    }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(isSearching) { if (isSearching) focusRequester.requestFocus() }

    if (isSearching) { BackHandler { isSearching = false; query = TextFieldValue() } } 
    else if (selection) { BackHandler { selection = false } }

    val wrappedSongs = remember(filteredSongs) { filteredSongs.map { item -> ItemWrapper(item) } }.toMutableStateList()

    val playlistPaletteState = rememberPaletteState()
    var playlistArtworkBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var paletteGeneratedFor by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(playlistArtworkBitmap, playlist?.thumbnail) {
        val bitmap = playlistArtworkBitmap
        if (bitmap != null && playlist?.thumbnail != null && paletteGeneratedFor != playlist?.thumbnail) {
            playlistPaletteState.generate(bitmap)
            paletteGeneratedFor = playlist?.thumbnail
        }
    }
    
    LaunchedEffect(playlistPaletteState.palette) {
        val palette = playlistPaletteState.palette
        if (palette != null) {
            val vibrant = palette.vibrantSwatch?.rgb ?: palette.dominantSwatch?.rgb
            dominantColor = vibrant?.let { Color(it) } ?: defaultColor
        }
    }

    LaunchedEffect(lazyListState) {
        snapshotFlow { lazyListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }.collect { lastVisibleIndex ->
            if (songs.size >= 5 && lastVisibleIndex != null && lastVisibleIndex >= songs.size - 5) {
                viewModel.loadMoreSongs()
            }
        }
    }

    val showTopBarTitle by remember { derivedStateOf { lazyListState.firstVisibleItemIndex > 0 || isSearching || selection } }
    val topPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 64.dp

    MaterialTheme(colorScheme = darkColorScheme()) {
        Box(
            modifier = Modifier.fillMaxSize().background(animatedExtractedColor)
        ) {
            // Full-screen backdrop source for the playlist glass controls.
            // Kept as a sibling of LazyColumn so effects never sample an ancestor source.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(state = hazeState, zIndex = -2f, key = "playlist-glass-backdrop")
            ) {
                // Keep this Haze source color-only. Playlist artwork belongs only in the hero header.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(animatedExtractedColor)
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color.Transparent,
                                    0.40f to animatedExtractedColor.copy(alpha = 0.12f),
                                    0.58f to animatedExtractedColor.copy(alpha = 0.62f),
                                    0.82f to animatedExtractedColor.copy(alpha = 0.94f),
                                    1.0f to animatedExtractedColor
                                )
                            )
                        )
                )
            }

            LazyColumn(
                state = lazyListState,
                modifier = Modifier.hazeSource(state = hazeState, zIndex = 0f, key = "playlist-content"), // HAZE SOURCE ON LIST
                contentPadding = LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom).union(WindowInsets.ime).asPaddingValues(),
            ) {
                if (isSearching || selection) {
                    item(key = "search_spacer", contentType = "header") { Spacer(modifier = Modifier.height(topPadding)) }
                }

                playlist.let { currentPlaylist ->
                    if (isLoading) {
                        item(key = "shimmer") {
                            ShimmerHost {
                                Column(modifier = Modifier.fillMaxWidth().padding(top = 100.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(modifier = Modifier.padding(bottom = 20.dp).size(240.dp).shimmer().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.onSurface))
                                    TextPlaceholder(height = 28.dp, modifier = Modifier.fillMaxWidth(0.6f).padding(horizontal = 32.dp))
                                    Spacer(modifier = Modifier.height(8.dp))
                                    TextPlaceholder(height = 20.dp, modifier = Modifier.fillMaxWidth(0.4f))
                                    Spacer(modifier = Modifier.height(24.dp))
                                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
                                        Box(modifier = Modifier.size(48.dp).shimmer().clip(CircleShape).background(MaterialTheme.colorScheme.onSurface))
                                        ButtonPlaceholder(modifier = Modifier.weight(1f).height(52.dp))
                                        Box(modifier = Modifier.size(48.dp).shimmer().clip(CircleShape).background(MaterialTheme.colorScheme.onSurface))
                                    }
                                    Spacer(modifier = Modifier.height(24.dp))
                                }
                                repeat(6) { ListItemPlaceHolder() }
                            }
                        }
                    } else if (currentPlaylist != null) {
                        if (!isSearching && !selection) {
                            item(key = "header") {
                                Box(modifier = Modifier.animateItem()) {
                                    OnlinePlaylistGlossyHeader(
                                        playlist = currentPlaylist,
                                        songs = songs,
                                        dbPlaylist = dbPlaylist,
                                        navController = navController,
                                        coroutineScope = coroutineScope,
                                        solidBgColor = animatedExtractedColor,
                                        smartTextColor = smartTextColor,
                                        smartIconColor = smartIconColor,
                                        hazeState = hazeState,
                                        onSearchClick = { isSearching = true },
                                        onImageBitmapReady = { playlistArtworkBitmap = it },
                                        isPodcastOrEpisodes = isPodcastOrEpisodes,
                                        isLocallySavedShow = savedShows.any { it.id == currentPlaylist.id },
                                        reverseEpisodeOrder = reverseEpisodeOrder,
                                        podcastFilterChip = podcastFilterChip,
                                        onSelectFilterChip = { podcastFilterChip = if (podcastFilterChip == it) "ALL" else it },
                                        onToggleSortOrder = { reverseEpisodeOrder = !reverseEpisodeOrder }
                                    )
                                }
                            }
                        }

                        if (songs.isEmpty() && !isLoading && error == null) {
                            item(key = "empty") {
                                Column(modifier = Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(stringResource(R.string.empty_playlist), style = MaterialTheme.typography.titleLarge)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(stringResource(R.string.empty_playlist_desc), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        val totalTracks = wrappedSongs.size
                        itemsIndexed(items = wrappedSongs, key = { _, it -> it.item.second.id }) { index, song ->
                            val track = song.item.second
                            val onTrackClick: () -> Unit = {
                                if (!selection) {
                                    if (track.id == mediaMetadata?.id) playerConnection.player.togglePlayPause()
                                    else {
                                        if (!isPodcastOrEpisodes) {
                                            currentPlaylist.id.let { pid -> playerConnection.service.getAutomix(playlistId = pid) }
                                        }
                                        if (track.id.startsWith("http://") || track.id.startsWith("https://")) {
                                            playerConnection.playQueue(ListQueue(title = currentPlaylist.title, items = listOf(MediaItem.Builder().setMediaId(track.id).setUri(track.id).build())))
                                        } else {
                                            playerConnection.playQueue(YouTubeQueue(track.endpoint ?: WatchEndpoint(videoId = track.id), track.toMediaMetadata()))
                                        }
                                    }
                                } else song.isSelected = !song.isSelected
                            }
                            val onTrackLongClick: () -> Unit = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (!selection) selection = true
                                wrappedSongs.forEach { it.isSelected = false }
                                song.isSelected = true
                            }
                            if (isPodcastOrEpisodes) {
                                PodcastEpisodeListRow(
                                    episode = track,
                                    isActive = mediaMetadata?.id == track.id,
                                    isPlaying = isPlaying,
                                    isSelected = song.isSelected && selection,
                                    isPlayed = track.id in playedEpisodeIds,
                                    enabled = !hideExplicit || !track.explicit,
                                    titleColor = smartTextColor,
                                    subtitleColor = smartTextColor.copy(alpha = 0.72f),
                                    iconTint = smartIconColor,
                                    onClick = onTrackClick,
                                    onLongClick = onTrackLongClick,
                                    onMenuClick = {
                                        menuState.show {
                                            YouTubeSongMenu(song = track, navController = navController, onDismiss = menuState::dismiss)
                                        }
                                    },
                                    modifier = Modifier.animateItem(),
                                )
                            } else {
                                val rowShape = when {
                                    totalTracks <= 1 -> RoundedCornerShape(24.dp)
                                    index == 0 -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                                    index == totalTracks - 1 -> RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
                                    else -> RoundedCornerShape(0.dp)
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp)
                                        .clip(rowShape)
                                        .background(smartTextColor.copy(alpha = 0.08f))
                                        .animateItem(),
                                ) {
                                    val rowItem: @Composable () -> Unit = {
                                        YouTubeListItem(
                                            item = track,
                                            viewCountText = viewCounts[track.id]?.let { formatCompactCount(it.toLong()) },
                                            isActive = mediaMetadata?.id == track.id,
                                            isPlaying = isPlaying,
                                            isSelected = song.isSelected && selection,
                                            isSwipeable = false,
                                            trailingContent = {
                                                IconButton(
                                                    onClick = {
                                                        menuState.show {
                                                            YouTubeSongMenu(song = track, navController = navController, onDismiss = menuState::dismiss)
                                                        }
                                                    },
                                                    onLongClick = {}
                                                ) { Icon(painterResource(R.drawable.more_vert), null, tint = smartIconColor) }
                                            },
                                            modifier = Modifier
                                                .combinedClickable(
                                                    enabled = !hideExplicit || !track.explicit,
                                                    onClick = onTrackClick,
                                                    onLongClick = onTrackLongClick,
                                                ),
                                        )
                                    }
                                    if (!selection) {
                                        ExpressiveSwipeSongRow(
                                            song = track,
                                            dragSurfaceColor = animatedExtractedColor,
                                        ) {
                                            rowItem()
                                        }
                                    } else {
                                        rowItem()
                                    }
                                    if (index < totalTracks - 1) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(horizontal = 16.dp),
                                            thickness = 0.5.dp,
                                            color = smartTextColor.copy(alpha = 0.14f),
                                        )
                                    }
                                }
                            }
                        }

                        if (viewModel.continuation != null && songs.isNotEmpty() && isLoadingMore) {
                            item(key = "loading_more") { ShimmerHost { repeat(2) { ListItemPlaceHolder() } } }
                        }
                    } else {
                        val isPrivatePlaylist = error?.contains("PLAYLIST_PRIVATE") == true
                        item(key = "error") {
                            Column(modifier = Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                if (isPrivatePlaylist) {
                                    Image(painterResource(R.drawable.anime_blank), null, modifier = Modifier.size(120.dp))
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Text(stringResource(R.string.playlist_private_title), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(stringResource(R.string.playlist_private_desc), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                                } else {
                                    Text(if (error != null) stringResource(R.string.error_unknown) else stringResource(R.string.playlist_not_found), style = MaterialTheme.typography.titleLarge, color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(if (error != null) error!! else stringResource(R.string.playlist_not_found_desc), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                                    if (error != null) {
                                        Spacer(modifier = Modifier.height(16.dp))
                                        Button(onClick = { viewModel.retry() }) { Text(stringResource(R.string.retry)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val selectedOnlineSongs = wrappedSongs.filter { it.isSelected }.map { it.item.second }
            SelectionFloatingToolbar(
                visible = selection,
                selectedCount = selectedOnlineSongs.size,
                allSelected = wrappedSongs.isNotEmpty() && selectedOnlineSongs.size == wrappedSongs.size,
                onPlayNext = {
                    playerConnection.playNext(selectedOnlineSongs.map { it.toMediaItem() })
                    Toast.makeText(context, R.string.play_next, Toast.LENGTH_SHORT).show()
                    selection = false
                },
                onAddToQueue = {
                    playerConnection.addToQueue(selectedOnlineSongs.map { it.toMediaItem() })
                    Toast.makeText(context, R.string.add_to_queue, Toast.LENGTH_SHORT).show()
                    selection = false
                },
                onToggleSelectAll = {
                    val selectAll = selectedOnlineSongs.size != wrappedSongs.size
                    wrappedSongs.forEach { it.isSelected = selectAll }
                },
                onMoreClick = {
                    menuState.show {
                        SelectionMediaMetadataMenu(
                            songSelection = selectedOnlineSongs.map { it.toMediaMetadata() },
                            onDismiss = menuState::dismiss,
                            clearAction = { selection = false },
                            currentItems = emptyList(),
                        )
                    }
                },
                onClose = { selection = false },
                modifier = Modifier.align(Alignment.BottomCenter),
            )

            DraggableScrollbar(
                modifier = Modifier.padding(LocalPlayerAwareWindowInsets.current.union(WindowInsets.ime).asPaddingValues()).align(Alignment.CenterEnd),
                scrollState = lazyListState,
                headerItems = if (!isSearching && playlist != null && !selection) 1 else 0
            )

            AnimatedVisibility(
                visible = showTopBarTitle,
                enter = fadeIn() + slideInVertically(),
                exit = fadeOut() + slideOutVertically(),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                TopAppBar(
                    modifier = Modifier
                        .hazeBlur(
                            input = HazeInput.Backdrop(hazeState),
                            style = HazeBlurStyle.Material3(
                                containerColor = animatedExtractedColor.copy(alpha = 0.52f)
                            ) {
                                blurRadius(16.dp)
                                noiseFactor(0f)
                                colorEffects(
                                    listOf(
                                        HazeColorEffect.tint(
                                            animatedExtractedColor.copy(alpha = 0.48f)
                                        )
                                    )
                                )
                            }
                        ,
                            performanceMode = HazePerformanceMode.Performance
                        )
                        .fillMaxWidth(), // Haze draws the frosted layer; no opaque overlay above it
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent),
                    title = {
                        if (selection) {
                            val count = wrappedSongs.count { it.isSelected }
                            Text(pluralStringResource(R.plurals.n_song, count, count), color = smartTextColor)
                        } else if (isSearching) {
                            TextField(
                                value = query,
                                onValueChange = { query = it },
                                placeholder = { Text(stringResource(R.string.search), style = MaterialTheme.typography.titleLarge, color = smartTextColor.copy(alpha = 0.7f)) },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.titleLarge.copy(color = smartTextColor),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                    disabledIndicatorColor = Color.Transparent,
                                    cursorColor = smartTextColor
                                ),
                                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
                            )
                        } else {
                            Text(playlist?.title.orEmpty(), color = smartTextColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                if (isSearching) {
                                    isSearching = false
                                    query = TextFieldValue()
                                } else if (selection) {
                                    selection = false
                                } else {
                                    navController.navigateUp()
                                }
                            },
                            onLongClick = {
                                if (!isSearching) navController.backToMain()
                            },
                        ) { Icon(painterResource(if (selection) R.drawable.close else R.drawable.arrow_back), null, tint = smartIconColor) }
                    },
                    actions = {
                        if (selection) {
                            val count = wrappedSongs.count { it.isSelected }
                            IconButton(onClick = {
                                if (count == wrappedSongs.size) wrappedSongs.forEach { it.isSelected = false }
                                else wrappedSongs.forEach { it.isSelected = true }
                            }, onLongClick = {}) {
                                Icon(painterResource(if (count == wrappedSongs.size) R.drawable.deselect else R.drawable.select_all), null, tint = smartIconColor)
                            }
                            
                            IconButton(onClick = {
                                menuState.show {
                                    SelectionMediaMetadataMenu(
                                        songSelection = wrappedSongs.filter { it.isSelected }.map { it.item.second.toMediaItem().metadata!! },
                                        onDismiss = menuState::dismiss,
                                        clearAction = { selection = false },
                                        currentItems = emptyList()
                                    )
                                }
                            }, onLongClick = {}) {
                                Icon(painterResource(R.drawable.more_vert), null, tint = smartIconColor)
                            }
                        } else if (!isSearching) {
                            IconButton(
                                onClick = {
                                    playlist?.let {
                                        val shareText = "https://music.youtube.com/playlist?list=${it.id}"
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, shareText) }
                                        context.startActivity(Intent.createChooser(sendIntent, it.title))
                                    }
                                },
                                onLongClick = {}
                            ) { Icon(painterResource(R.drawable.share), null, tint = smartIconColor) }
                            
                            IconButton(onClick = { isSearching = true }, onLongClick = {}) { Icon(painterResource(R.drawable.search), null, tint = smartIconColor) }
                            
                            IconButton(onClick = {
                                playlist?.let { currentPlaylist ->
                                    menuState.show {
                                        YouTubePlaylistMenu(
                                            playlist = currentPlaylist,
                                            songs = songs,
                                            coroutineScope = coroutineScope,
                                            onDismiss = menuState::dismiss,
                                            selectAction = { selection = true },
                                            canSelect = true,
                                            snackbarHostState = snackbarHostState,
                                        )
                                    }
                                }
                            }, onLongClick = {}) { Icon(painterResource(R.drawable.more_vert), null, tint = smartIconColor) }
                        }
                    }
                )
            }

            PullToRefreshDefaults.Indicator(isRefreshing = isRefreshing, state = pullRefreshState, modifier = Modifier.align(Alignment.TopCenter).padding(LocalPlayerAwareWindowInsets.current.asPaddingValues()))
            SnackbarHost(hostState = snackbarHostState, modifier = Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.union(WindowInsets.ime)).align(Alignment.BottomCenter))
        }
    }
}

@Composable
private fun OnlinePlaylistGlossyHeader(
    playlist: PlaylistItem,
    songs: List<SongItem>,
    dbPlaylist: Playlist?,
    navController: NavController,
    coroutineScope: kotlinx.coroutines.CoroutineScope,
    solidBgColor: Color,
    smartTextColor: Color,
    smartIconColor: Color,
    hazeState: HazeState,
    onSearchClick: () -> Unit,
    onImageBitmapReady: (ImageBitmap) -> Unit,
    isPodcastOrEpisodes: Boolean = false,
    isLocallySavedShow: Boolean = false,
    reverseEpisodeOrder: Boolean = false,
    podcastFilterChip: String = "ALL",
    onSelectFilterChip: (String) -> Unit = {},
    onToggleSortOrder: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val menuState = LocalMenuState.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()

    val configuration = LocalConfiguration.current
    val screenHeight = configuration.screenHeightDp.dp

    Column(modifier = modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        Box(modifier = Modifier.fillMaxWidth().height(screenHeight / 2)) {
            Box(modifier = Modifier.fillMaxSize().hazeSource(state = hazeState, zIndex = -1f, key = "playlist-artwork")) {
                AsyncImage(
                    model = playlist.thumbnail?.resize(1000, 1000),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onSuccess = { state ->
                        val loadedBitmap = runCatching { state.result.image.toBitmap().asImageBitmap() }.getOrNull()
                        if (loadedBitmap != null) onImageBitmapReady(loadedBitmap)
                    },
                    modifier = Modifier.fillMaxSize()
                )

                Box(
                    modifier = Modifier.fillMaxWidth().height(screenHeight * 0.35f).align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(0.0f to Color.Transparent, 0.4f to solidBgColor.copy(alpha = 0.4f), 0.8f to solidBgColor.copy(alpha = 0.9f), 1.0f to solidBgColor))
                )
                
                Column(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (isPodcastOrEpisodes) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = smartTextColor.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, smartTextColor.copy(alpha = 0.24f)),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.mic),
                                    contentDescription = null,
                                    tint = smartTextColor,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.podcast_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = smartTextColor,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Text(playlist.title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = smartTextColor, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(playlist.author?.name ?: stringResource(R.string.app_name), style = MaterialTheme.typography.titleSmall, color = smartTextColor, textAlign = TextAlign.Center, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = playlist.author?.id != null) {
                        playlist.author?.id?.let { authorId -> navController.navigate("artist/$authorId") }
                    }.padding(horizontal = 8.dp, vertical = 4.dp))
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = playlist.songCountText ?: if (isPodcastOrEpisodes) "${songs.size} episodes" else stringResource(R.string.playlist_2026),
                        style = MaterialTheme.typography.bodyMedium,
                        color = smartTextColor.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center,
                    )
                    if (isPodcastOrEpisodes && !playlist.description.isNullOrBlank()) {
                        var expandDesc by remember { mutableStateOf(false) }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = playlist.description.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = smartTextColor.copy(alpha = 0.78f),
                            maxLines = if (expandDesc) 10 else 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { expandDesc = !expandDesc }
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top)),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // LIQUID GLASS BUTTON
                LiquidGlassIconButton(
                    hazeState = hazeState, 
                    painter = painterResource(R.drawable.arrow_back), 
                    modifier = Modifier.size(48.dp), 
                    onClick = { navController.navigateUp() }
                )
                
                Row(
                    modifier = Modifier
                        .height(48.dp)
                        .liquidGlass(hazeState, RoundedCornerShape(24.dp))
                        .padding(horizontal = 4.dp), 
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isLiked = dbPlaylist?.playlist?.bookmarkedAt != null || (isPodcastOrEpisodes && isLocallySavedShow)
                    androidx.compose.material3.IconButton(onClick = {
                        val nowSaved = !isLiked
                        if (isPodcastOrEpisodes) {
                            LocalPodcastStore.setShowSaved(context, playlist, nowSaved)
                            Toast.makeText(
                                context,
                                context.getString(if (nowSaved) R.string.podcast_saved_toast else R.string.podcast_removed_toast),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                        coroutineScope.launch(Dispatchers.IO) {
                            if (dbPlaylist != null) {
                                database.withTransaction { update(dbPlaylist.playlist, playlist); update(dbPlaylist.playlist.toggleLike()) }
                            } else {
                                database.withTransaction {
                                    val playlistEntity = PlaylistEntity(
                                        name = playlist.title, browseId = playlist.id, thumbnailUrl = playlist.thumbnail, isEditable = playlist.isEditable,
                                        remoteSongCount = playlist.songCountText?.let { Regex("""\d+""").find(it)?.value?.toIntOrNull() },
                                        playEndpointParams = playlist.playEndpoint?.params, shuffleEndpointParams = playlist.shuffleEndpoint?.params, radioEndpointParams = playlist.radioEndpoint?.params
                                    ).toggleLike()
                                    insert(playlistEntity)
                                    songs.map { it.toMediaMetadata() }.onEach { insert(it) }.mapIndexed { index, song -> PlaylistSongMap(songId = song.id, playlistId = playlistEntity.id, position = index, setVideoId = song.setVideoId) }.forEach { insert(it) }
                                }
                            }
                            if (playlist.id.startsWith("MPSP")) {
                                YouTube.likePlaylist(playlist.id.removePrefix("MPSP"), !isLiked)
                            }
                        }
                    }) { Icon(painterResource(if (isPodcastOrEpisodes) { if (isLiked) R.drawable.bookmark_filled else R.drawable.bookmark } else { if (isLiked) R.drawable.favorite else R.drawable.favorite_border }), "Save", tint = if (isLiked) (if (isPodcastOrEpisodes) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error) else smartIconColor) }
                    
                    androidx.compose.material3.IconButton(onClick = onSearchClick) { Icon(painterResource(R.drawable.search), "Search", tint = smartIconColor) }
                }
            }
        }

        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(16.dp)) 
            val shuffleInteraction = remember { MutableInteractionSource() }
            val shufflePressed by shuffleInteraction.collectIsPressedAsState()
            val shuffleScale by animateFloatAsState(
                targetValue = if (shufflePressed) 0.90f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                label = "online_pl_shuffle_scale",
            )
            val playInteraction = remember { MutableInteractionSource() }
            val playPressed by playInteraction.collectIsPressedAsState()
            val playScale by animateFloatAsState(
                targetValue = if (playPressed) 0.93f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                label = "online_pl_play_scale",
            )
            val moreInteraction = remember { MutableInteractionSource() }
            val morePressed by moreInteraction.collectIsPressedAsState()
            val moreScale by animateFloatAsState(
                targetValue = if (morePressed) 0.90f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                label = "online_pl_more_scale",
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .scale(shuffleScale)
                        .liquidGlass(hazeState, CircleShape)
                        .clickable(interactionSource = shuffleInteraction, indication = null, role = Role.Button) {
                            playlist.shuffleEndpoint?.let { playerConnection.playQueue(YouTubeQueue(it)) }
                        },
                    contentAlignment = Alignment.Center
                ) { Icon(painterResource(R.drawable.shuffle), null, tint = smartIconColor, modifier = Modifier.size(22.dp)) }

                Box(
                    modifier = Modifier
                        .height(54.dp)
                        .widthIn(min = 136.dp)
                        .scale(playScale)
                        .clip(CircleShape)
                        .background(smartTextColor)
                        .clickable(interactionSource = playInteraction, indication = null, role = Role.Button) {
                            val playList = if (isPodcastOrEpisodes && reverseEpisodeOrder) songs.asReversed() else songs
                            if (isPodcastOrEpisodes) {
                                playList.firstOrNull()?.let { firstEp ->
                                    playerConnection.playQueue(YouTubeQueue(firstEp.endpoint ?: WatchEndpoint(videoId = firstEp.id), firstEp.toMediaMetadata()))
                                }
                            } else {
                                playlist.playEndpoint?.let { playerConnection.playQueue(YouTubeQueue(it)) } ?: run {
                                    playList.firstOrNull()?.let { firstSong -> playerConnection.playQueue(YouTubeQueue(firstSong.endpoint ?: WatchEndpoint(videoId = firstSong.id), firstSong.toMediaMetadata())) }
                                }
                            }
                        }
                        .padding(horizontal = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        val isThisPlaying = isPlaying && mediaMetadata?.album?.id == playlist.id
                        val invertedColor = if (smartTextColor == Color.White) Color.Black else Color.White
                        Icon(painterResource(if (isThisPlaying) R.drawable.pause else R.drawable.play), null, tint = invertedColor, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (isThisPlaying) "Pause" else "Play", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = invertedColor)
                    }
                }

                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .scale(moreScale)
                        .liquidGlass(hazeState, CircleShape)
                        .clickable(interactionSource = moreInteraction, indication = null, role = Role.Button) {
                            menuState.show {
                                YouTubePlaylistMenu(
                                    playlist = playlist, songs = songs, coroutineScope = coroutineScope, onDismiss = menuState::dismiss, snackbarHostState = SnackbarHostState()
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) { Icon(painterResource(R.drawable.more_vert), null, tint = smartIconColor, modifier = Modifier.size(22.dp)) }
            }

            Spacer(Modifier.height(20.dp)) 
            val totalDuration = songs.sumOf { it.duration ?: 0 }
            val durationText = if (totalDuration > 0) makeTimeString(totalDuration * 1000L) else ""
            val trackCountText = playlist.songCountText ?: "${songs.size} tracks"
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Surface(
                    shape = CircleShape,
                    color = smartTextColor.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, smartTextColor.copy(alpha = 0.16f)),
                ) {
                    Text(
                        text = if (durationText.isNotEmpty()) "$trackCountText • $durationText" else trackCountText,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = smartTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                    )
                }
            }
            if (isPodcastOrEpisodes) {
                Spacer(Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = smartTextColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, smartTextColor.copy(alpha = 0.24f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onToggleSortOrder),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = stringResource(if (reverseEpisodeOrder) R.string.filter_oldest else R.string.filter_latest),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = smartTextColor,
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                painter = painterResource(if (reverseEpisodeOrder) R.drawable.expand_less else R.drawable.expand_more),
                                contentDescription = null,
                                tint = smartTextColor,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    listOf(
                        "IN_PROGRESS" to R.string.filter_in_progress,
                        "UNPLAYED" to R.string.filter_unplayed,
                        "DOWNLOADED" to R.string.downloaded_episodes,
                    ).forEach { (key, labelRes) ->
                        val active = podcastFilterChip == key
                        val invText = if (smartTextColor == Color.White) Color.Black else Color.White
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) smartTextColor else smartTextColor.copy(alpha = 0.12f),
                            border = if (active) null else BorderStroke(1.dp, smartTextColor.copy(alpha = 0.22f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectFilterChip(key) },
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) invText else smartTextColor,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
