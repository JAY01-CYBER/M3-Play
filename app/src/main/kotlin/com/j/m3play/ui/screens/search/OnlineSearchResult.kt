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
 * │                                            │
 * │  Signature: M3PLAY::UI::EXPRESSIVE::V1     │
 * ╰────────────────────────────────────────────╯
 */

package com.j.m3play.ui.screens.search

import android.net.Uri

import com.j.m3play.innertube.YouTube.SearchFilter.Companion.FILTER_PODCAST
import com.j.m3play.innertube.YouTube.SearchFilter.Companion.FILTER_EPISODE

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.j.m3play.innertube.YouTube.SearchFilter.Companion.FILTER_ALBUM
import com.j.m3play.innertube.YouTube.SearchFilter.Companion.FILTER_ARTIST
import com.j.m3play.innertube.YouTube.SearchFilter.Companion.FILTER_COMMUNITY_PLAYLIST
import com.j.m3play.innertube.YouTube.SearchFilter.Companion.FILTER_FEATURED_PLAYLIST
import com.j.m3play.innertube.YouTube.SearchFilter.Companion.FILTER_SONG
import com.j.m3play.innertube.YouTube.SearchFilter.Companion.FILTER_VIDEO
import com.j.m3play.innertube.models.AlbumItem
import com.j.m3play.innertube.models.ArtistItem
import com.j.m3play.innertube.models.PlaylistItem
import com.j.m3play.innertube.models.SongItem
import com.j.m3play.innertube.models.WatchEndpoint
import com.j.m3play.innertube.models.YTItem
import com.j.m3play.LocalPlayerAwareWindowInsets
import com.j.m3play.LocalPlayerConnection
import com.j.m3play.R
import com.j.m3play.constants.AppBarHeight
import com.j.m3play.constants.SearchFilterHeight
import com.j.m3play.extensions.togglePlayPause
import com.j.m3play.models.toMediaMetadata
import com.j.m3play.playback.queues.YouTubeQueue
import com.j.m3play.ui.component.EmptyPlaceholder
import com.j.m3play.ui.component.LocalMenuState
import com.j.m3play.ui.component.YouTubeListItem
import com.j.m3play.ui.component.hazeTopBarGlass
import com.j.m3play.ui.component.hazeTopBarSource
import com.j.m3play.ui.component.layerBackdrop
import com.j.m3play.ui.component.rememberBackdrop
import com.j.m3play.ui.theme.LocalBlurEnabled
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import dev.chrisbanes.haze.rememberHazeState
import com.j.m3play.ui.component.shimmer.ListItemPlaceHolder
import com.j.m3play.ui.component.shimmer.ShimmerHost
import com.j.m3play.ui.menu.YouTubeAlbumMenu
import com.j.m3play.ui.menu.YouTubeArtistMenu
import com.j.m3play.ui.menu.YouTubePlaylistMenu
import com.j.m3play.ui.menu.YouTubeSongMenu
import com.j.m3play.viewmodels.OnlineSearchViewModel
import kotlinx.coroutines.launch

private val CustomBgColor = Color(0xFF0A0A0A)
private val CustomSurfaceColor = Color(0xFF222222)
private val CustomAccentColor = Color(0xFFFFD2B4)

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun OnlineSearchResult(
    navController: NavController,
    pureBlack: Boolean,
    viewModel: OnlineSearchViewModel = hiltViewModel(),
) {
    val menuState = LocalMenuState.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val haptic = LocalHapticFeedback.current
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current 

    val coroutineScope = rememberCoroutineScope()
    val lazyListState = rememberLazyListState()

    val searchFilter by viewModel.filter.collectAsState()
    val searchSummary = viewModel.summaryPage
    val itemsPage by remember(searchFilter) {
        derivedStateOf { searchFilter?.value?.let { viewModel.viewStateMap[it] } }
    }

    LaunchedEffect(lazyListState) {
        snapshotFlow { lazyListState.layoutInfo.visibleItemsInfo.any { it.key == "loading" } }
            .collect { shouldLoadMore -> if (shouldLoadMore) viewModel.loadMore() }
    }

    val ytItemContent: @Composable LazyItemScope.(YTItem) -> Unit = { item: YTItem ->
        val longClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            menuState.show {
                when (item) {
                    is SongItem -> YouTubeSongMenu(song = item, navController = navController, onDismiss = menuState::dismiss)
                    is AlbumItem -> YouTubeAlbumMenu(albumItem = item, navController = navController, onDismiss = menuState::dismiss)
                    is ArtistItem -> YouTubeArtistMenu(artist = item, onDismiss = menuState::dismiss)
                    is PlaylistItem -> YouTubePlaylistMenu(playlist = item, coroutineScope = coroutineScope, onDismiss = menuState::dismiss)
                }
            }
        }
        YouTubeListItem(
            item = item,
            isActive = when (item) {
                is SongItem -> mediaMetadata?.id == item.id
                is AlbumItem -> mediaMetadata?.album?.id == item.id
                else -> false
            },
            isPlaying = isPlaying,
            trailingContent = { IconButton(onClick = longClick) { Icon(painter = painterResource(R.drawable.more_vert), contentDescription = null, tint = MaterialTheme.colorScheme.onBackground) } },
            modifier = Modifier
                .combinedClickable(
                    onClick = {
                        when (item) {
                            is SongItem -> {
                                if (item.id == mediaMetadata?.id) playerConnection.player.togglePlayPause()
                                else playerConnection.playQueue(YouTubeQueue(item.endpoint ?: WatchEndpoint(videoId = item.id), item.toMediaMetadata()))
                            }
                            is AlbumItem -> navController.navigate("album/${item.id}")
                            is ArtistItem -> navController.navigate("artist/${item.id}")
                            is PlaylistItem -> navController.navigate("online_playlist/${item.id}")
                        }
                    },
                    onLongClick = longClick,
                )
                .animateItem(),
        )
    }

    val topBarHazeState = rememberHazeState()
    val screenBg = if (pureBlack) Color.Black else MaterialTheme.colorScheme.background
    val pillBackdrop = rememberBackdrop(screenBg)
    val liquidBlurEnabled = LocalBlurEnabled.current
    val isDarkTheme = pureBlack || isSystemInDarkTheme()
    val primaryAccent = MaterialTheme.colorScheme.primary

    Box(
        modifier = Modifier.fillMaxSize().background(screenBg)
    ) {
        LazyColumn(
            state = lazyListState,
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(pillBackdrop)
                .hazeTopBarSource(topBarHazeState),
            contentPadding = PaddingValues(
                // FIX: Removed extra 20.dp to fix the large gap, keeping accurate spacing.
                top = WindowInsets.systemBars.asPaddingValues().calculateTopPadding() + AppBarHeight + SearchFilterHeight + 8.dp,
                bottom = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
            )
        ) {
            if (searchFilter == null) {
                searchSummary?.summaries?.forEachIndexed { index, summary ->
                    if (index > 0) {
                        item(key = "divider_$index") {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        }
                    }

                    val targetFilter = when (summary.title.lowercase()) {
                        "songs" -> FILTER_SONG
                        "videos" -> FILTER_VIDEO
                        "albums" -> FILTER_ALBUM
                        "artists" -> FILTER_ARTIST
                        "community playlists", "playlists" -> FILTER_COMMUNITY_PLAYLIST
                        "featured playlists" -> FILTER_FEATURED_PLAYLIST
                        "podcasts" -> FILTER_PODCAST
                        "episodes" -> FILTER_EPISODE
                        else -> null
                    }
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (targetFilter != null) {
                                        Modifier.clickable {
                                            viewModel.filter.value = targetFilter
                                            coroutineScope.launch { lazyListState.animateScrollToItem(0) }
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                        ) {
                            Box(modifier = Modifier.width(3.dp).height(18.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.primary))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = summary.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            if (targetFilter != null) {
                                Icon(
                                    painter = painterResource(R.drawable.arrow_forward),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }

                    if (summary.title.equals("Top result", ignoreCase = true) && summary.items.isNotEmpty()) {
                        val topItem = summary.items.first()
                        item(key = "top_result_card_${topItem.id}") {
                            PremiumTopResultCard(
                                item = topItem,
                                pureBlack = pureBlack,
                                onCardClick = {
                                    when (topItem) {
                                        is SongItem -> {
                                            if (topItem.id == mediaMetadata?.id) playerConnection.player.togglePlayPause()
                                            else playerConnection.playQueue(YouTubeQueue(topItem.endpoint ?: WatchEndpoint(videoId = topItem.id), topItem.toMediaMetadata()))
                                        }
                                        is AlbumItem -> navController.navigate("album/${topItem.id}")
                                        is ArtistItem -> navController.navigate("artist/${topItem.id}")
                                        is PlaylistItem -> navController.navigate("online_playlist/${topItem.id}")
                                    }
                                },
                                onPlayClick = {
                                    when (topItem) {
                                        is SongItem -> {
                                            if (topItem.id == mediaMetadata?.id) playerConnection.player.togglePlayPause()
                                            else playerConnection.playQueue(YouTubeQueue(topItem.endpoint ?: WatchEndpoint(videoId = topItem.id), topItem.toMediaMetadata()))
                                        }
                                        is ArtistItem -> {
                                            val ep = topItem.shuffleEndpoint ?: topItem.radioEndpoint
                                            if (ep != null) playerConnection.playQueue(YouTubeQueue(ep))
                                            else navController.navigate("artist/${topItem.id}")
                                        }
                                        is AlbumItem -> {
                                            if (topItem.playlistId.isNotBlank()) playerConnection.playQueue(YouTubeQueue(WatchEndpoint(playlistId = topItem.playlistId)))
                                            else navController.navigate("album/${topItem.id}")
                                        }
                                        is PlaylistItem -> {
                                            val ep = topItem.playEndpoint
                                            if (ep != null && !topItem.isPodcast) playerConnection.playQueue(YouTubeQueue(ep))
                                            else navController.navigate("online_playlist/${topItem.id}")
                                        }
                                    }
                                },
                                onSecondaryClick = {
                                    when (topItem) {
                                        is SongItem -> playerConnection.playQueue(YouTubeQueue.radio(topItem.toMediaMetadata()))
                                        is ArtistItem -> {
                                            val ep = topItem.radioEndpoint ?: topItem.shuffleEndpoint
                                            if (ep != null) playerConnection.playQueue(YouTubeQueue(ep))
                                            else navController.navigate("artist/${topItem.id}")
                                        }
                                        is AlbumItem -> navController.navigate("album/${topItem.id}")
                                        is PlaylistItem -> navController.navigate("online_playlist/${topItem.id}")
                                    }
                                },
                                onMenuClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    menuState.show {
                                        when (topItem) {
                                            is SongItem -> YouTubeSongMenu(song = topItem, navController = navController, onDismiss = menuState::dismiss)
                                            is AlbumItem -> YouTubeAlbumMenu(albumItem = topItem, navController = navController, onDismiss = menuState::dismiss)
                                            is ArtistItem -> YouTubeArtistMenu(artist = topItem, onDismiss = menuState::dismiss)
                                            is PlaylistItem -> YouTubePlaylistMenu(playlist = topItem, coroutineScope = coroutineScope, onDismiss = menuState::dismiss)
                                        }
                                    }
                                }
                            )
                        }
                        if (summary.items.size > 1) {
                            item { Text(text = stringResource(R.string.more_from_youtube), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 8.dp)) }
                            items(items = summary.items.drop(1), key = { "more_from_yt_${it.id}" }, itemContent = ytItemContent)
                        }
                    } else {
                        items(items = summary.items, key = { "${summary.title}/${it.id}/${summary.items.indexOf(it)}" }, itemContent = ytItemContent)
                    }
                    item { Spacer(Modifier.height(4.dp)) }
                }

                if (searchSummary?.summaries?.isEmpty() == true) {
                    item { EmptyPlaceholder(icon = R.drawable.search, text = stringResource(R.string.no_results_found)) }
                }
            } else {
                
                // FIX: Removed the extra Spacer here which was causing the huge blank gap

                items(items = itemsPage?.items.orEmpty().distinctBy { it.id }, key = { "filtered_${it.id}" }, itemContent = ytItemContent)
                
                if (itemsPage?.continuation != null) {
                    item(key = "loading") { 
                        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            LottieLoadingAnimation() 
                        }
                    }
                }
                if (itemsPage?.items?.isEmpty() == true) {
                    item { EmptyPlaceholder(icon = R.drawable.search, text = stringResource(R.string.no_results_found)) }
                }
            }

            if (searchFilter == null && searchSummary == null || searchFilter != null && itemsPage == null) {
                item {
                    val err = viewModel.errorMessage
                    if (err != null && !viewModel.isLoading) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FilledTonalButton(onClick = { viewModel.retry() }) {
                                Text(stringResource(R.string.retry))
                            }
                        }
                    } else {
                        Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                            LottieLoadingAnimation()
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .hazeTopBarGlass(
                    hazeState = topBarHazeState,
                    containerColor = screenBg,
                    blurRadius = 30.dp
                )
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(AppBarHeight),
                verticalAlignment = Alignment.CenterVertically
            ) {
            IconButton(onClick = { navController.popBackStack() }) { 
                Icon(
                    painter = painterResource(R.drawable.arrow_back), 
                    contentDescription = "Back", 
                    tint = MaterialTheme.colorScheme.onSurface
                ) 
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 16.dp, top = 8.dp, bottom = 8.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(if (pureBlack) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.CenterStart
            ) {
                val queryText = viewModel.query
                
                var textFieldValue by remember(queryText) { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(queryText)) }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), 
                    horizontalArrangement = Arrangement.SpaceBetween, 
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (textFieldValue.text.isEmpty()) {
                            Text(
                                text = stringResource(R.string.search_youtube_music), 
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f), 
                                maxLines = 1, 
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                        
                        androidx.compose.foundation.text.BasicTextField(
                            value = textFieldValue,
                            onValueChange = { textFieldValue = it },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                            singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                            keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                                onSearch = {
                                    focusManager.clearFocus()
                                    if (textFieldValue.text.isNotEmpty() && textFieldValue.text != queryText) {
                                        navController.popBackStack()
                                        navController.navigate("search/${Uri.encode(textFieldValue.text.trim())}")
                                    }
                                }
                            ),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    
                    if (textFieldValue.text.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            painter = painterResource(R.drawable.close), 
                            contentDescription = "Clear", 
                            tint = MaterialTheme.colorScheme.onSurfaceVariant, 
                            modifier = Modifier
                                .size(20.dp)
                                .clickable { 
                                    textFieldValue = androidx.compose.ui.text.input.TextFieldValue("") 
                                }
                        )
                    }
                }
            }
        }


            val podcastsFilterLabel = stringResource(R.string.filter_podcasts)
            val episodesFilterLabel = stringResource(R.string.filter_episodes)
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // FIX: Restored all tabs!
                val filters = listOf(
                    null to "All",
                    FILTER_SONG to "Songs",
                    FILTER_VIDEO to "Videos",
                    FILTER_ALBUM to "Albums",
                    FILTER_ARTIST to "Artists",
                    FILTER_COMMUNITY_PLAYLIST to "Community playlists",
                    FILTER_FEATURED_PLAYLIST to "Featured playlists",
                    FILTER_PODCAST to podcastsFilterLabel,
                    FILTER_EPISODE to episodesFilterLabel
                )
                
                items(filters.size) { index ->
                    val filterItem = filters[index]
                    val isSelected = searchFilter == filterItem.first
                    val interactionSource = remember { MutableInteractionSource() }
                    val isPressed by interactionSource.collectIsPressedAsState()
                    val pillScale by animateFloatAsState(
                        targetValue = if (isPressed) 0.92f else 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "search_filter_scale"
                    )
                    val pillContentColor by animateColorAsState(
                        targetValue = when {
                            isSelected && isDarkTheme -> Color.White
                            isSelected -> MaterialTheme.colorScheme.onSecondaryContainer
                            isDarkTheme -> Color.White.copy(alpha = 0.86f)
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = tween(200),
                        label = "search_filter_fg"
                    )

                    Row(
                        modifier = Modifier
                            .scale(pillScale)
                            .clip(CircleShape)
                            .then(
                                if (liquidBlurEnabled) {
                                    Modifier.drawBackdrop(
                                        backdrop = pillBackdrop,
                                        shape = { CircleShape },
                                        effects = {
                                            vibrancy()
                                            blur(if (isSelected) 16.dp.toPx() else 12.dp.toPx())
                                            lens(
                                                if (isSelected) 9.dp.toPx() else 6.dp.toPx(),
                                                if (isSelected) 13.dp.toPx() else 10.dp.toPx(),
                                                chromaticAberration = false
                                            )
                                        },
                                        highlight = {
                                            Highlight.Default.copy(
                                                alpha = if (isSelected) 0.58f else 0.42f
                                            )
                                        },
                                        shadow = {
                                            Shadow(alpha = if (isSelected) 0.16f else 0.08f)
                                        },
                                        innerShadow = {
                                            InnerShadow(
                                                radius = 5.dp,
                                                alpha = if (isSelected) 0.14f else 0.09f
                                            )
                                        },
                                        onDrawSurface = {
                                            if (isSelected) {
                                                drawRect(
                                                    primaryAccent.copy(
                                                        alpha = if (isDarkTheme) 0.34f else 0.22f
                                                    )
                                                )
                                                drawRect(
                                                    Color.White.copy(
                                                        alpha = if (isDarkTheme) 0.08f else 0.26f
                                                    )
                                                )
                                            } else {
                                                drawRect(
                                                    if (isDarkTheme) Color.Black.copy(alpha = 0.28f)
                                                    else Color.White.copy(alpha = 0.46f)
                                                )
                                                drawRect(Color.White.copy(alpha = 0.05f))
                                            }
                                        }
                                    )
                                } else {
                                    Modifier.background(
                                        if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                }
                            )
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null
                            ) {
                                if (viewModel.filter.value != filterItem.first) {
                                    viewModel.filter.value = filterItem.first
                                }
                                coroutineScope.launch { lazyListState.animateScrollToItem(0) }
                            }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = filterItem.second,
                            color = pillContentColor,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        )
                    }
                }
            }
        }
    }
}

// --- Premium Top Result Card (Theme Dependent Colors) ---
@Composable
fun PremiumTopResultCard(
    item: YTItem,
    pureBlack: Boolean,
    onCardClick: () -> Unit,
    onPlayClick: () -> Unit,
    onSecondaryClick: () -> Unit,
    onMenuClick: () -> Unit
) {
    val subtitleText = when (item) {
        is SongItem -> "${if (item.isEpisode) stringResource(R.string.label_episode) else "Song"} • ${item.artists.joinToString { it.name }}"
        is ArtistItem -> "Artist"
        is AlbumItem -> "Album • ${item.artists?.joinToString { it.name } ?: ""}"
        is PlaylistItem -> "${if (item.isPodcast) stringResource(R.string.label_podcast) else "Playlist"} • ${item.author?.name ?: ""}"
        else -> ""
    }

    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(20.dp)).clickable(onClick = onCardClick),
        colors = CardDefaults.cardColors(
            containerColor = if (pureBlack) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f) else MaterialTheme.colorScheme.surfaceVariant
        ),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                AsyncImage(
                    model = item.thumbnail,
                    contentDescription = null,
                    modifier = Modifier.size(72.dp).clip(if (item is ArtistItem) CircleShape else RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Crop
                )
                Spacer(modifier = Modifier.width(16.dp))
                
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = item.title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = subtitleText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                
                IconButton(onClick = onMenuClick, modifier = Modifier.size(24.dp).padding(top = 4.dp)) {
                    Icon(painter = painterResource(R.drawable.more_vert), contentDescription = "Menu", tint = MaterialTheme.colorScheme.onSurface)
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = onPlayClick,
                    modifier = Modifier.weight(1f).height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                    shape = RoundedCornerShape(50)
                ) {
                    Icon(imageVector = Icons.Rounded.PlayArrow, contentDescription = "Play", modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.play), fontWeight = FontWeight.Bold)
                }
                
                Spacer(modifier = Modifier.width(16.dp))
                
                FilledTonalButton(
                    onClick = onSecondaryClick,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(50),
                ) {
                    val isAudioTarget = item is SongItem || item is ArtistItem
                    Icon(
                        painter = painterResource(if (isAudioTarget) R.drawable.radio else R.drawable.arrow_forward),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isAudioTarget) stringResource(R.string.start_radio) else stringResource(R.string.more_from_youtube).substringBefore(" "),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
