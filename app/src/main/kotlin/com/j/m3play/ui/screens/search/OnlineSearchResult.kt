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
 * │  Signature: M3PLAY::UI::EXPRESSIVE::V2     │
 * ╰────────────────────────────────────────────╯
 */

package com.j.m3play.ui.screens.search

import com.j.m3play.ui.component.ExpressiveSwipeSongRow

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.j.m3play.LocalDatabase
import com.j.m3play.LocalPlayerAwareWindowInsets
import com.j.m3play.LocalPlayerConnection
import com.j.m3play.R
import com.j.m3play.constants.AppBarHeight
import com.j.m3play.constants.PauseSearchHistoryKey
import com.j.m3play.constants.SearchFilterHeight
import com.j.m3play.db.entities.SearchHistory
import com.j.m3play.extensions.togglePlayPause
import com.j.m3play.innertube.YouTube.SearchFilter.Companion.FILTER_ALBUM
import com.j.m3play.innertube.YouTube.SearchFilter.Companion.FILTER_ARTIST
import com.j.m3play.innertube.YouTube.SearchFilter.Companion.FILTER_COMMUNITY_PLAYLIST
import com.j.m3play.innertube.YouTube.SearchFilter.Companion.FILTER_EPISODE
import com.j.m3play.innertube.YouTube.SearchFilter.Companion.FILTER_FEATURED_PLAYLIST
import com.j.m3play.innertube.YouTube.SearchFilter.Companion.FILTER_PODCAST
import com.j.m3play.innertube.YouTube.SearchFilter.Companion.FILTER_SONG
import com.j.m3play.innertube.YouTube.SearchFilter.Companion.FILTER_VIDEO
import com.j.m3play.innertube.models.AlbumItem
import com.j.m3play.innertube.models.ArtistItem
import com.j.m3play.innertube.models.PlaylistItem
import com.j.m3play.innertube.models.SongItem
import com.j.m3play.innertube.models.WatchEndpoint
import com.j.m3play.innertube.models.YTItem
import com.j.m3play.models.toMediaMetadata
import com.j.m3play.playback.queues.YouTubeQueue
import com.j.m3play.ui.component.EmptyPlaceholder
import com.j.m3play.ui.component.LocalMenuState
import com.j.m3play.ui.component.YouTubeListItem
import com.j.m3play.ui.component.hazeTopBarGlass
import com.j.m3play.ui.component.hazeTopBarSource
import com.j.m3play.ui.component.layerBackdrop
import com.j.m3play.ui.component.rememberBackdrop
import com.j.m3play.ui.menu.YouTubeAlbumMenu
import com.j.m3play.ui.menu.YouTubeArtistMenu
import com.j.m3play.ui.menu.YouTubePlaylistMenu
import com.j.m3play.ui.menu.YouTubeSongMenu
import com.j.m3play.ui.theme.LocalBlurEnabled
import com.j.m3play.utils.RecentSearchItemsStore
import com.j.m3play.utils.rememberPreference
import com.j.m3play.viewmodels.OnlineSearchViewModel
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun OnlineSearchResult(
    navController: NavController,
    pureBlack: Boolean,
    viewModel: OnlineSearchViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val menuState = LocalMenuState.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val haptic = LocalHapticFeedback.current
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val pauseSearchHistory by rememberPreference(PauseSearchHistoryKey, defaultValue = false)

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val searchFocusRequester = remember { FocusRequester() }

    val coroutineScope = rememberCoroutineScope()
    val lazyListState = rememberLazyListState()

    val searchFilter by viewModel.filter.collectAsState()
    val searchSummary = viewModel.summaryPage
    val itemsPage by remember(searchFilter) {
        derivedStateOf { searchFilter?.value?.let { viewModel.viewStateMap[it] } }
    }

    val queryText = viewModel.query
    var textFieldValue by remember(queryText) {
        mutableStateOf(TextFieldValue(queryText, TextRange(queryText.length)))
    }
    var isEditingQuery by remember { mutableStateOf(false) }

    val launchVoiceSearch = rememberVoiceSearchLauncher { spoken ->
        textFieldValue = TextFieldValue(spoken, TextRange(spoken.length))
        isEditingQuery = false
        focusManager.clearFocus()
        keyboardController?.hide()
        if (!pauseSearchHistory) {
            coroutineScope.launch(Dispatchers.IO) {
                database.query { insert(SearchHistory(query = spoken)) }
            }
        }
        if (spoken != queryText) {
            navController.popBackStack()
            navController.navigate("search/${Uri.encode(spoken)}")
        }
    }

    fun submitNewSearch(newQuery: String) {
        val cleaned = newQuery.trim()
        if (cleaned.isEmpty()) return
        isEditingQuery = false
        focusManager.clearFocus()
        keyboardController?.hide()
        if (!pauseSearchHistory) {
            coroutineScope.launch(Dispatchers.IO) {
                database.query { insert(SearchHistory(query = cleaned)) }
            }
        }
        if (cleaned != queryText) {
            navController.popBackStack()
            navController.navigate("search/${Uri.encode(cleaned)}")
        }
    }

    fun exitEditMode() {
        isEditingQuery = false
        textFieldValue = TextFieldValue(queryText, TextRange(queryText.length))
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    BackHandler(enabled = isEditingQuery) {
        exitEditMode()
    }

    LaunchedEffect(lazyListState) {
        snapshotFlow { lazyListState.layoutInfo.visibleItemsInfo.any { it.key == "loading" } }
            .collect { shouldLoadMore -> if (shouldLoadMore) viewModel.loadMore() }
    }

    val openItem: (YTItem) -> Unit = { item ->
        RecentSearchItemsStore.add(context, item)
        when (item) {
            is SongItem -> {
                if (item.id == mediaMetadata?.id) playerConnection.player.togglePlayPause()
                else playerConnection.playQueue(
                    YouTubeQueue(item.endpoint ?: WatchEndpoint(videoId = item.id), item.toMediaMetadata())
                )
            }
            is AlbumItem -> navController.navigate("album/${item.id}")
            is ArtistItem -> navController.navigate("artist/${item.id}")
            is PlaylistItem -> navController.navigate("online_playlist/${item.id}")
        }
    }

    val showItemMenu: (YTItem) -> Unit = { item ->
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

    val ytItemContent: @Composable LazyItemScope.(YTItem) -> Unit = { item: YTItem ->
        val rowBg = if (pureBlack) Color.Black else MaterialTheme.colorScheme.background
        val rowContent: @Composable () -> Unit = {
            YouTubeListItem(
                item = item,
                isActive = when (item) {
                    is SongItem -> mediaMetadata?.id == item.id
                    is AlbumItem -> mediaMetadata?.album?.id == item.id
                    else -> false
                },
                isPlaying = isPlaying,
                isSwipeable = false,
                trailingContent = {
                    IconButton(onClick = { showItemMenu(item) }) {
                        Icon(
                            painter = painterResource(R.drawable.more_vert),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                },
                modifier = Modifier
                    .combinedClickable(
                        onClick = { openItem(item) },
                        onLongClick = { showItemMenu(item) },
                    ),
            )
        }
        if (item is SongItem) {
            ExpressiveSwipeSongRow(
                song = item,
                dragSurfaceColor = rowBg,
                modifier = Modifier.animateItem(),
            ) {
                rowContent()
            }
        } else {
            Box(modifier = Modifier.animateItem()) {
                rowContent()
            }
        }
    }

    val topBarHazeState = rememberHazeState()
    val screenBg = if (pureBlack) Color.Black else MaterialTheme.colorScheme.background
    val pillBackdrop = rememberBackdrop(screenBg)
    val liquidBlurEnabled = LocalBlurEnabled.current
    val isDarkTheme = pureBlack || isSystemInDarkTheme()
    val primaryAccent = MaterialTheme.colorScheme.primary
    val sectionCardColor = if (pureBlack) {
        Color(0xFF121318)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(screenBg)
    ) {
        if (isEditingQuery) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(screenBg)
                    .padding(
                        top = WindowInsets.systemBars.asPaddingValues().calculateTopPadding() + AppBarHeight + 4.dp
                    )
            ) {
                OnlineSearchScreen(
                    query = textFieldValue.text,
                    onQueryChange = { updated -> textFieldValue = updated },
                    navController = navController,
                    onSearch = { q -> submitNewSearch(q) },
                    onDismiss = { exitEditMode() },
                    pureBlack = pureBlack,
                )
            }
        } else {
            LazyColumn(
                state = lazyListState,
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(pillBackdrop)
                    .hazeTopBarSource(topBarHazeState),
                contentPadding = PaddingValues(
                    top = WindowInsets.systemBars.asPaddingValues().calculateTopPadding() + AppBarHeight + SearchFilterHeight + 10.dp,
                    bottom = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding() + 16.dp,
                ),
            ) {
                if (searchFilter == null) {
                    searchSummary?.summaries?.forEachIndexed { index, summary ->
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

                        if (summary.title.equals("Top result", ignoreCase = true) && summary.items.isNotEmpty()) {
                            val topItem = summary.items.first()
                            item(key = "top_result_header_$index") {
                                ExpressiveSectionHeader(
                                    title = summary.title,
                                    showSeeAll = false,
                                    onSeeAll = {},
                                )
                            }

                            item(key = "top_result_card_${topItem.id}") {
                                val isTopActive = when (topItem) {
                                    is SongItem -> mediaMetadata?.id == topItem.id
                                    is AlbumItem -> mediaMetadata?.album?.id == topItem.id
                                    else -> false
                                }
                                ExpressiveTopResultCard(
                                    item = topItem,
                                    isActive = isTopActive,
                                    isPlaying = isPlaying && isTopActive,
                                    pureBlack = pureBlack,
                                    onCardClick = { openItem(topItem) },
                                    onPlayClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        RecentSearchItemsStore.add(context, topItem)
                                        when (topItem) {
                                            is SongItem -> {
                                                if (topItem.id == mediaMetadata?.id) playerConnection.player.togglePlayPause()
                                                else playerConnection.playQueue(
                                                    YouTubeQueue(topItem.endpoint ?: WatchEndpoint(videoId = topItem.id), topItem.toMediaMetadata())
                                                )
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
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        RecentSearchItemsStore.add(context, topItem)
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
                                    onMenuClick = { showItemMenu(topItem) },
                                )
                            }

                            if (summary.items.size > 1) {
                                val related = summary.items.drop(1)
                                item(key = "more_from_yt_header") {
                                    Text(
                                        text = stringResource(R.string.more_from_youtube),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 6.dp),
                                    )
                                }
                                item(key = "more_from_yt_card") {
                                    Surface(
                                        shape = RoundedCornerShape(24.dp),
                                        color = sectionCardColor,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 4.dp),
                                    ) {
                                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                            related.forEachIndexed { idx, relItem ->
                                                val relRow: @Composable () -> Unit = {
                                                    YouTubeListItem(
                                                        item = relItem,
                                                        isActive = when (relItem) {
                                                            is SongItem -> mediaMetadata?.id == relItem.id
                                                            is AlbumItem -> mediaMetadata?.album?.id == relItem.id
                                                            else -> false
                                                        },
                                                        isPlaying = isPlaying,
                                                        isSwipeable = false,
                                                        trailingContent = {
                                                            IconButton(onClick = { showItemMenu(relItem) }) {
                                                                Icon(
                                                                    painter = painterResource(R.drawable.more_vert),
                                                                    contentDescription = null,
                                                                    tint = MaterialTheme.colorScheme.onBackground,
                                                                )
                                                            }
                                                        },
                                                        modifier = Modifier.combinedClickable(
                                                            onClick = { openItem(relItem) },
                                                            onLongClick = { showItemMenu(relItem) },
                                                        ),
                                                    )
                                                }
                                                if (relItem is SongItem) {
                                                    ExpressiveSwipeSongRow(song = relItem, dragSurfaceColor = sectionCardColor) {
                                                        relRow()
                                                    }
                                                } else {
                                                    relRow()
                                                }
                                                if (idx < related.lastIndex) {
                                                    HorizontalDivider(
                                                        modifier = Modifier.padding(horizontal = 16.dp),
                                                        thickness = 0.5.dp,
                                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            item(key = "section_header_${index}_${summary.title}") {
                                ExpressiveSectionHeader(
                                    title = summary.title,
                                    showSeeAll = targetFilter != null,
                                    onSeeAll = {
                                        if (targetFilter != null) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            viewModel.filter.value = targetFilter
                                            coroutineScope.launch { lazyListState.animateScrollToItem(0) }
                                        }
                                    },
                                )
                            }

                            item(key = "section_card_${index}_${summary.title}") {
                                Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = sectionCardColor,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 2.dp),
                                ) {
                                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                        summary.items.forEachIndexed { itemIdx, item ->
                                            val secRow: @Composable () -> Unit = {
                                                YouTubeListItem(
                                                    item = item,
                                                    isActive = when (item) {
                                                        is SongItem -> mediaMetadata?.id == item.id
                                                        is AlbumItem -> mediaMetadata?.album?.id == item.id
                                                        else -> false
                                                    },
                                                    isPlaying = isPlaying,
                                                    isSwipeable = false,
                                                    trailingContent = {
                                                        IconButton(onClick = { showItemMenu(item) }) {
                                                            Icon(
                                                                painter = painterResource(R.drawable.more_vert),
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.onBackground,
                                                            )
                                                        }
                                                    },
                                                    modifier = Modifier.combinedClickable(
                                                        onClick = { openItem(item) },
                                                        onLongClick = { showItemMenu(item) },
                                                    ),
                                                )
                                            }
                                            if (item is SongItem) {
                                                ExpressiveSwipeSongRow(song = item, dragSurfaceColor = sectionCardColor) {
                                                    secRow()
                                                }
                                            } else {
                                                secRow()
                                            }
                                            if (itemIdx < summary.items.lastIndex) {
                                                HorizontalDivider(
                                                    modifier = Modifier.padding(horizontal = 16.dp),
                                                    thickness = 0.5.dp,
                                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "section_spacer_$index") {
                            Spacer(Modifier.height(10.dp))
                        }
                    }

                    if (searchSummary?.summaries?.isEmpty() == true) {
                        item { EmptyPlaceholder(icon = R.drawable.search, text = stringResource(R.string.no_results_found)) }
                    }
                } else {
                    items(
                        items = itemsPage?.items.orEmpty().distinctBy { it.id },
                        key = { "filtered_${it.id}" },
                        itemContent = ytItemContent,
                    )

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
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .then(
                    if (isEditingQuery) {
                        Modifier.background(screenBg)
                    } else {
                        Modifier.hazeTopBarGlass(
                            hazeState = topBarHazeState,
                            containerColor = screenBg,
                            blurRadius = 30.dp,
                        )
                    }
                )
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(AppBarHeight),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        if (isEditingQuery) exitEditMode()
                        else navController.popBackStack()
                    },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.arrow_back),
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 16.dp, top = 7.dp, bottom = 7.dp)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(
                            if (pureBlack) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                        .border(
                            width = 1.dp,
                            color = if (isEditingQuery) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                            shape = CircleShape,
                        )
                        .clickable {
                            if (!isEditingQuery) {
                                isEditingQuery = true
                                searchFocusRequester.requestFocus()
                                keyboardController?.show()
                            }
                        },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (textFieldValue.text.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.search_youtube_music),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }

                            BasicTextField(
                                value = textFieldValue,
                                onValueChange = { updated ->
                                    textFieldValue = updated
                                    if (!isEditingQuery) {
                                        isEditingQuery = true
                                    }
                                },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium,
                                ),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = { submitNewSearch(textFieldValue.text) }
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(searchFocusRequester)
                                    .onFocusChanged { focusState ->
                                        if (focusState.isFocused && !isEditingQuery) {
                                            isEditingQuery = true
                                        }
                                    },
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
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        textFieldValue = TextFieldValue("")
                                        isEditingQuery = true
                                        searchFocusRequester.requestFocus()
                                        keyboardController?.show()
                                    },
                            )
                        } else {
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                painter = painterResource(R.drawable.mic),
                                contentDescription = "Voice Search",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        launchVoiceSearch()
                                    },
                            )
                        }
                    }
                }
            }

            if (!isEditingQuery) {
                val podcastsFilterLabel = stringResource(R.string.filter_podcasts)
                val episodesFilterLabel = stringResource(R.string.filter_episodes)
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val filters = listOf(
                        null to "All",
                        FILTER_SONG to "Songs",
                        FILTER_VIDEO to "Videos",
                        FILTER_ALBUM to "Albums",
                        FILTER_ARTIST to "Artists",
                        FILTER_COMMUNITY_PLAYLIST to "Community playlists",
                        FILTER_FEATURED_PLAYLIST to "Featured playlists",
                        FILTER_PODCAST to podcastsFilterLabel,
                        FILTER_EPISODE to episodesFilterLabel,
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
                                stiffness = Spring.StiffnessMedium,
                            ),
                            label = "search_filter_scale",
                        )
                        val pillContentColor by animateColorAsState(
                            targetValue = when {
                                isSelected && liquidBlurEnabled && isDarkTheme -> Color.White
                                isSelected && liquidBlurEnabled -> MaterialTheme.colorScheme.onSecondaryContainer
                                isSelected -> MaterialTheme.colorScheme.onPrimary
                                isDarkTheme -> Color.White.copy(alpha = 0.86f)
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = tween(200),
                            label = "search_filter_fg",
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
                                                    chromaticAberration = false,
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
                                                    alpha = if (isSelected) 0.14f else 0.09f,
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
                                            },
                                        )
                                    } else {
                                        Modifier.background(
                                            if (isSelected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceContainerHigh
                                        )
                                    }
                                )
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                ) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (viewModel.filter.value != filterItem.first) {
                                        viewModel.filter.value = filterItem.first
                                    }
                                    coroutineScope.launch { lazyListState.animateScrollToItem(0) }
                                }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = filterItem.second,
                                color = pillContentColor,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpressiveSectionHeader(
    title: String,
    showSeeAll: Boolean,
    onSeeAll: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 14.dp, top = 10.dp, bottom = 8.dp),
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(20.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (showSeeAll) {
            Surface(
                onClick = onSeeAll,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = stringResource(R.string.see_all),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        painter = painterResource(R.drawable.arrow_forward),
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun ExpressiveTopResultCard(
    item: YTItem,
    isActive: Boolean,
    isPlaying: Boolean,
    pureBlack: Boolean,
    onCardClick: () -> Unit,
    onPlayClick: () -> Unit,
    onSecondaryClick: () -> Unit,
    onMenuClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val cardScale by animateFloatAsState(
        targetValue = if (isPressed) 0.98f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "top_result_scale",
    )

    val typeBadge = when (item) {
        is SongItem -> if (item.isEpisode) stringResource(R.string.label_episode) else "Song"
        is ArtistItem -> "Artist"
        is AlbumItem -> "Album"
        is PlaylistItem -> if (item.isPodcast) stringResource(R.string.label_podcast) else "Playlist"
    }

    val subtitleText = when (item) {
        is SongItem -> {
            val artists = item.artists.joinToString(", ") { it.name }.takeIf { it.isNotBlank() }
            val dur = item.duration?.takeIf { it > 0 }?.let { "%d:%02d".format(it / 60, it % 60) }
            listOfNotNull(artists, dur).joinToString(" • ")
        }
        is ArtistItem -> ""
        is AlbumItem -> {
            val artists = item.artists?.joinToString(", ") { it.name }?.takeIf { it.isNotBlank() }
            listOfNotNull(artists, item.year?.toString()).joinToString(" • ")
        }
        is PlaylistItem -> listOfNotNull(item.author?.name, item.songCountText).joinToString(" • ")
    }

    val gradientColors = if (pureBlack) {
        listOf(
            MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
            Color(0xFF14161D),
        )
    } else {
        listOf(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = Color.Transparent,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.primary.copy(alpha = if (pureBlack) 0.25f else 0.18f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .scale(cardScale)
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(gradientColors))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onCardClick,
            ),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(if (item is ArtistItem) CircleShape else RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                ) {
                    AsyncImage(
                        model = item.thumbnail,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (isActive) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.35f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(if (isPlaying) R.drawable.pause else R.drawable.play),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = typeBadge.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitleText.isNotBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                IconButton(onClick = onMenuClick) {
                    Icon(
                        painter = painterResource(R.drawable.more_vert),
                        contentDescription = "Menu",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onPlayClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    shape = CircleShape,
                ) {
                    AnimatedContent(
                        targetState = isPlaying,
                        transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
                        label = "top_result_play_icon",
                    ) { playing ->
                        Icon(
                            painter = painterResource(if (playing) R.drawable.pause else R.drawable.play),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(if (isPlaying) R.string.pause else R.string.play),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                FilledTonalButton(
                    onClick = onSecondaryClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = CircleShape,
                ) {
                    val isAudioTarget = item is SongItem || item is ArtistItem
                    Icon(
                        painter = painterResource(if (isAudioTarget) R.drawable.radio else R.drawable.arrow_forward),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(if (isAudioTarget) R.string.start_radio else R.string.open),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
