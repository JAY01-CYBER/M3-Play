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
 * │  Glossy Premium Home Screen Integration    │
 * │  Signature: M3PLAY::UI::GLOSSY_EXPRESSIVE  │
 * ╰────────────────────────────────────────────╯
 */

package com.j.m3play.ui.screens

import com.j.m3play.constants.ShowHomeSpeedDialKey
import com.j.m3play.constants.ShowHomeCommunityKey
import com.j.m3play.constants.ShowHomeChartsKey
import com.j.m3play.constants.ShowHomeMoodsKey
import com.j.m3play.constants.ShowHomeEndlessMoodFeedsKey

import com.j.m3play.innertube.models.PlaylistItem

import androidx.compose.ui.res.stringResource

import androidx.activity.compose.BackHandler
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.material3.carousel.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.hapticfeedback.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.j.m3play.LocalAnimatedVisibilityScope
import com.j.m3play.LocalPlayerAwareWindowInsets
import com.j.m3play.LocalPlayerConnection
import com.j.m3play.LocalSharedTransitionScope
import com.j.m3play.R
import com.j.m3play.constants.*
import com.j.m3play.extensions.togglePlayPause
import com.j.m3play.db.entities.Song
import com.j.m3play.innertube.models.SongItem
import com.j.m3play.innertube.models.WatchEndpoint
import com.j.m3play.innertube.pages.HomePage
import com.j.m3play.innertube.utils.parseCookieString
import com.j.m3play.models.toMediaMetadata
import com.j.m3play.playback.queues.YouTubeQueue
import com.j.m3play.ui.component.*
import com.j.m3play.ui.menu.*
import com.j.m3play.utils.rememberPreference
import com.j.m3play.viewmodels.HomeViewModel
import java.util.Calendar

private sealed interface WeightedHomeSection {
    val id: String

    data object MetroSpeedDial : WeightedHomeSection { override val id = "metro_speed_dial" }
    data object SpeedDial : WeightedHomeSection { override val id = "speed_dial" }
    data object KeepListening : WeightedHomeSection { override val id = "keep_listening" }
    data object FromTheCommunity : WeightedHomeSection { override val id = "from_the_community" }
    data object AccountPlaylists : WeightedHomeSection { override val id = "account_playlists" }
    data object ForgottenFavorites : WeightedHomeSection { override val id = "forgotten_favorites" }
    data object SimilarRecommendations : WeightedHomeSection { override val id = "similar_recommendations" }
    data class FeedSection(val index: Int, val section: HomePage.Section) : WeightedHomeSection {
        override val id = "feed_${section.title}_$index"
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalSharedTransitionApi::class)
@Composable
fun GlossyCarouselCard(
    song: Song,
    onClick: () -> Unit,
    navController: NavController,
    modifier: Modifier = Modifier,
) {
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val sharedTransitionScope = LocalSharedTransitionScope.current
    val animatedVisibilityScope = LocalAnimatedVisibilityScope.current

    Card(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(24.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    menuState.show { SongMenu(originalSong = song, navController = navController, onDismiss = { menuState.dismiss() }) }
                },
            ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            var imageModifier: Modifier = Modifier.fillMaxSize()
            if (sharedTransitionScope != null && animatedVisibilityScope != null) {
                with(sharedTransitionScope) {
                    imageModifier = imageModifier.sharedElement(
                        sharedContentState = rememberSharedContentState(key = "image_${song.id}"),
                        animatedVisibilityScope = animatedVisibilityScope,
                        boundsTransform = { _, _ -> spring(dampingRatio = 0.8f, stiffness = 300f) }
                    )
                }
            }

            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(song.song.thumbnailUrl?.replace(Regex("w\\d+-h\\d+"), "w544-h544"))
                    .build(), 
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = imageModifier,
            )

            if (maxWidth > 200.dp) {
                Box(
                    modifier = Modifier.fillMaxSize().background(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.3f), Color.Black.copy(alpha = 0.85f)),
                        )
                    )
                )

                Column(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.Bottom, 
                ) {
                    Text(text = stringResource(R.string.based_on_your_history), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.padding(bottom = 2.dp))
                    Text(text = song.song.title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(text = song.artists.joinToString(", ") { it.name }, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    navController: NavController,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val menuState = LocalMenuState.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val haptic = LocalHapticFeedback.current

    val isPlaying by playerConnection.isPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
  
    val quickPicks by viewModel.quickPicks.collectAsState()
    val speedDialSongs by viewModel.speedDialSongs.collectAsState()
    val metroSpeedDialItems by viewModel.metroSpeedDialItems.collectAsState()
    val forgottenFavorites by viewModel.forgottenFavorites.collectAsState()
    val keepListening by viewModel.keepListening.collectAsState()
    val communityPlaylists by viewModel.communityPlaylists.collectAsState(initial = emptyList())
    val homePage by viewModel.homePage.collectAsState()
    val explorePage by viewModel.explorePage.collectAsState()
    val exploreHomeSections by viewModel.exploreHomeSections.collectAsState()
    val chartsPage by viewModel.chartsPage.collectAsState()
    val chipFeeds by viewModel.chipFeeds.collectAsState()
    val isLoadingMore by viewModel.isLoadingMore.collectAsState()
    val fallbackYtQuickPicks = remember(homePage) {
        val sections = homePage?.sections.orEmpty()
        val ytQuickSection = sections.firstOrNull { it.title.contains("quick picks", ignoreCase = true) }
        val primarySongs = ytQuickSection?.items?.filterIsInstance<SongItem>().orEmpty()
        val extraSongs = sections.flatMap { it.items }.filterIsInstance<SongItem>()
        (primarySongs + extraSongs).distinctBy { it.id }.take(20)
    }
    val selectedChip by viewModel.selectedChip.collectAsState()

    val isLoading: Boolean by viewModel.isLoading.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()

    val accountName by viewModel.accountName.collectAsState()
    val accountImageUrl by viewModel.accountImageUrl.collectAsState()
    val innerTubeCookie by rememberPreference(InnerTubeCookieKey, "")
    val (disableBlur) = rememberPreference(DisableBlurKey, false)
    val (showHomeCategoryChips) = rememberPreference(ShowHomeCategoryChipsKey, true)
    val (randomizeHomeOrder) = rememberPreference(RandomizeHomeOrderKey, true)
    val (showHomeSpeedDial) = rememberPreference(ShowHomeSpeedDialKey, true)
    val (showHomeCommunity) = rememberPreference(ShowHomeCommunityKey, true)
    val (showHomeCharts) = rememberPreference(ShowHomeChartsKey, true)
    val (showHomeMoods) = rememberPreference(ShowHomeMoodsKey, true)
    val (showHomeEndlessMoodFeeds) = rememberPreference(ShowHomeEndlessMoodFeedsKey, true)
    val homeOrderSeed by viewModel.homeOrderSeed.collectAsState()
    val accountPlaylists by viewModel.accountPlaylists.collectAsState()
    val similarRecommendations by viewModel.similarRecommendations.collectAsState()
    val exploreSections = remember(explorePage, exploreHomeSections, chartsPage, selectedChip, showHomeCharts) {
        if (selectedChip != null) return@remember emptyList()
        buildList {
            addAll(exploreHomeSections)
            val existingTitles = mapTo(HashSet()) { it.title.trim().lowercase() }
            val newReleases = explorePage?.newReleaseAlbums.orEmpty()
            if (newReleases.isNotEmpty() && existingTitles.none { it.contains("new release") }) {
                add(
                    HomePage.Section(
                        title = "New releases",
                        label = null,
                        thumbnail = null,
                        endpoint = null,
                        items = newReleases,
                    )
                )
                existingTitles.add("new releases")
            }
            if (showHomeCharts) chartsPage?.sections.orEmpty().forEach { chartSection ->
                val key = chartSection.title.trim().lowercase()
                if (chartSection.items.isNotEmpty() && existingTitles.add(key)) {
                    add(
                        HomePage.Section(
                            title = chartSection.title,
                            label = null,
                            thumbnail = null,
                            endpoint = null,
                            items = chartSection.items,
                        )
                    )
                }
            }
        }
    }
    val filteredFeedSections = remember(homePage, exploreSections) {
        val primary = homePage?.sections
            ?.filterNot {
                it.title.contains("listen together", ignoreCase = true) ||
                it.title.contains("quick picks", ignoreCase = true)
            }
            .orEmpty()
        val seenTitles = primary.mapTo(HashSet()) { it.title.trim().lowercase() }
        primary + exploreSections.filter { seenTitles.add(it.title.trim().lowercase()) }
    }

    val orderedHomeSections = remember(
        randomizeHomeOrder,
        homeOrderSeed,
        showHomeSpeedDial,
        showHomeCommunity,
        metroSpeedDialItems,
        speedDialSongs,
        keepListening,
        communityPlaylists,
        accountPlaylists,
        forgottenFavorites,
        similarRecommendations,
        filteredFeedSections,
    ) {
        val topFeaturedIndices = filteredFeedSections.indices
            .filter { idx -> idx < 2 || !filteredFeedSections[idx].label.isNullOrBlank() }
            .take(3)
            .toSet()

        val candidates = buildList {
            if (showHomeSpeedDial && metroSpeedDialItems.isNotEmpty()) add(WeightedHomeSection.MetroSpeedDial)
            if (showHomeSpeedDial && speedDialSongs.isNotEmpty()) add(WeightedHomeSection.SpeedDial)
            filteredFeedSections.forEachIndexed { index, section ->
                if (index in topFeaturedIndices) {
                    add(WeightedHomeSection.FeedSection(index, section))
                }
            }
            if (!keepListening.isNullOrEmpty()) add(WeightedHomeSection.KeepListening)
            if (showHomeCommunity && !communityPlaylists.isNullOrEmpty()) add(WeightedHomeSection.FromTheCommunity)
            if (!accountPlaylists.isNullOrEmpty()) add(WeightedHomeSection.AccountPlaylists)
            if (!forgottenFavorites.isNullOrEmpty()) add(WeightedHomeSection.ForgottenFavorites)
            if (!similarRecommendations.isNullOrEmpty()) add(WeightedHomeSection.SimilarRecommendations)
            filteredFeedSections.forEachIndexed { index, section ->
                if (index !in topFeaturedIndices) {
                    add(WeightedHomeSection.FeedSection(index, section))
                }
            }
        }

        if (randomizeHomeOrder) {
            candidates.sortedByDescending { entry ->
                val sectionRandom = kotlin.random.Random(homeOrderSeed + entry.id.hashCode())
                val base = when (entry) {
                    WeightedHomeSection.MetroSpeedDial,
                    WeightedHomeSection.SpeedDial -> 550
                    is WeightedHomeSection.FeedSection -> if (entry.index in topFeaturedIndices) 480 else 100
                    WeightedHomeSection.KeepListening,
                    WeightedHomeSection.AccountPlaylists,
                    WeightedHomeSection.ForgottenFavorites,
                    WeightedHomeSection.FromTheCommunity -> 300
                    else -> 100
                }
                val modifier = when (entry) {
                    WeightedHomeSection.MetroSpeedDial,
                    WeightedHomeSection.SpeedDial -> sectionRandom.nextInt(-200, 400)
                    WeightedHomeSection.KeepListening,
                    WeightedHomeSection.AccountPlaylists,
                    WeightedHomeSection.ForgottenFavorites,
                    WeightedHomeSection.FromTheCommunity -> sectionRandom.nextInt(-100, 400)
                    else -> sectionRandom.nextInt(-50, 50)
                }
                base + modifier
            }
        } else {
            candidates
        }
    }
    
    val isLoggedIn = remember(innerTubeCookie) { "SAPISID" in parseCookieString(innerTubeCookie) }
    val url = if (isLoggedIn) accountImageUrl else null

    val scope = rememberCoroutineScope()
    val lazylistState = rememberLazyListState()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val scrollToTop = backStackEntry?.savedStateHandle?.getStateFlow("scrollToTop", false)?.collectAsState()

    LaunchedEffect(scrollToTop?.value) {
        if (scrollToTop?.value == true) {
            lazylistState.animateScrollToItem(0)
            backStackEntry?.savedStateHandle?.set("scrollToTop", false)
        }
    }

    LaunchedEffect(
        homePage?.continuation,
        chipFeeds.size,
        chipFeeds.lastOrNull()?.continuation,
        selectedChip,
    ) {
        snapshotFlow { lazylistState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .collect { lastVisibleIndex ->
                val len = lazylistState.layoutInfo.totalItemsCount
                if (lastVisibleIndex != null && len > 0 && lastVisibleIndex >= len - 6) {
                    viewModel.loadMoreYouTubeItems(homePage?.continuation)
                }
            }
    }

    if (selectedChip != null) { BackHandler { viewModel.toggleChip(selectedChip) } }

    LaunchedEffect(showHomeCategoryChips, selectedChip) {
        if (!showHomeCategoryChips && selectedChip != null) { viewModel.toggleChip(selectedChip) }
    }

    val color1 = MaterialTheme.colorScheme.primary
    val color2 = MaterialTheme.colorScheme.secondary
    val color3 = MaterialTheme.colorScheme.tertiary
    val color4 = MaterialTheme.colorScheme.primaryContainer
    val color5 = MaterialTheme.colorScheme.secondaryContainer
    val surfaceColor = MaterialTheme.colorScheme.surface

    Box(modifier = Modifier.fillMaxSize()) {
        
        if (!disableBlur) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxSize(0.75f) 
                    .align(Alignment.TopCenter)
                    .zIndex(-1f)
                    .graphicsLayer() 
                    .drawWithCache {
                        val width = this.size.width
                        val height = this.size.height

                        val brush1 = Brush.radialGradient(colors = listOf(color1.copy(alpha = 0.35f), color1.copy(alpha = 0.20f), color1.copy(alpha = 0.10f), Color.Transparent), center = Offset(width * 0.15f, height * 0.1f), radius = width * 0.60f)
                        val brush2 = Brush.radialGradient(colors = listOf(color2.copy(alpha = 0.30f), color2.copy(alpha = 0.18f), color2.copy(alpha = 0.08f), Color.Transparent), center = Offset(width * 0.85f, height * 0.2f), radius = width * 0.70f)
                        val brush3 = Brush.radialGradient(colors = listOf(color3.copy(alpha = 0.25f), color3.copy(alpha = 0.15f), color3.copy(alpha = 0.05f), Color.Transparent), center = Offset(width * 0.3f, height * 0.45f), radius = width * 0.65f)
                        val brush4 = Brush.radialGradient(colors = listOf(color4.copy(alpha = 0.20f), color4.copy(alpha = 0.12f), color4.copy(alpha = 0.04f), Color.Transparent), center = Offset(width * 0.7f, height * 0.5f), radius = width * 0.75f)
                        val brush5 = Brush.radialGradient(colors = listOf(color5.copy(alpha = 0.18f), color5.copy(alpha = 0.10f), color5.copy(alpha = 0.03f), Color.Transparent), center = Offset(width * 0.5f, height * 0.75f), radius = width * 0.85f)

                        val overlayBrush = Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Transparent, surfaceColor.copy(alpha = 0.35f), surfaceColor.copy(alpha = 0.75f), surfaceColor),
                            startY = height * 0.35f, endY = height
                        )

                        onDrawBehind {
                            drawRect(brush = brush1)
                            drawRect(brush = brush2)
                            drawRect(brush = brush3)
                            drawRect(brush = brush4)
                            drawRect(brush = brush5)
                            drawRect(brush = overlayBrush)
                        }
                    }
            ) {}
        }

        ExpressivePullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = lazylistState,
                    contentPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues()
                ) {
                    if (showHomeCategoryChips) {
                        item(key = "chips", contentType = "chips") {
                            val dynamicEmojis: Map<HomePage.Chip?, String> = homePage?.chips.orEmpty().associate { chip ->
                                val emoji = when (chip.title.lowercase()) {
                                    "relax" -> "🌿"
                                    "workout" -> "🏋️"
                                    "feel good" -> "☀️"
                                    "energize" -> "⚡"
                                    "romance" -> "❤️"
                                    "focus" -> "🎯"
                                    "sleep" -> "🌙"
                                    "party" -> "🎉"
                                    "commute" -> "🚗"
                                    "sad" -> "🌧️"
                                    else -> "🎵" 
                                }
                                (chip as HomePage.Chip?) to emoji 
                            }

                            ChipsRow(
                                chips = homePage?.chips.orEmpty().map { it to it.title },
                                currentValue = selectedChip,
                                onValueUpdate = { viewModel.toggleChip(it) },
                                emojiIcons = dynamicEmojis 
                            )
                        }
                    }


                    item(key = "greeting", contentType = "greeting") {
                        val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

                        TimeGreetingCard(
                            onMixClick = {
                                val picks = quickPicks ?: emptyList()

                                if (picks.isNotEmpty()) {
                                    val seedSong = when (currentHour) {
                                        in 4..11 -> picks.firstOrNull()
                                        in 12..16 -> picks.getOrNull(picks.size / 3) ?: picks.random()
                                        in 17..20 -> picks.getOrNull(picks.size / 2) ?: picks.random()
                                        else -> picks.lastOrNull() ?: picks.random()
                                    }

                                    seedSong?.let { song ->
                                        playerConnection.playQueue(YouTubeQueue.radio(song.toMediaMetadata()))
                                    }
                                } else {
                                    fallbackYtQuickPicks.firstOrNull()?.let { ytSong ->
                                        playerConnection.playQueue(YouTubeQueue.radio(ytSong.toMediaMetadata()))
                                    }
                                }
                            }
                        )
                    }

                    item(key = "quick_actions", contentType = "actions") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ActionCard(
                                title = "Liked",
                                icon = R.drawable.favorite,
                                iconTint = Color(0xFF673AB7),
                                onClick = { runCatching { navController.navigate("auto_playlist/liked") } },
                                modifier = Modifier.weight(1f)
                            )
                            ActionCard(
                                title = "Downloads",
                                icon = R.drawable.download,
                                iconTint = Color(0xFF1976D2),
                                onClick = { runCatching { navController.navigate("auto_playlist/downloaded") } },
                                modifier = Modifier.weight(1f)
                            )
                            ActionCard(
                                title = "History",
                                icon = R.drawable.history,
                                iconTint = Color(0xFF388E3C),
                                onClick = { runCatching { navController.navigate("history") } },
                                modifier = Modifier.weight(1f)
                            )
                            ActionCard(
                                title = if (isLoggedIn) "Account" else "Library",
                                icon = if (isLoggedIn) R.drawable.person else R.drawable.library_music,
                                iconTint = Color(0xFFFF5722),
                                onClick = {
                                    if (isLoggedIn) runCatching { navController.navigate("account") }
                                    else runCatching { navController.navigate("library") }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    val localQuickPicks = quickPicks.orEmpty().distinctBy { it.id }

                    if (localQuickPicks.isNotEmpty() || fallbackYtQuickPicks.isNotEmpty()) {
                        item(key = "quick_picks_title", contentType = "title") {
                            NavigationTitle(
                                label = "Start radio from a song",
                                title = stringResource(R.string.quick_picks),
                                modifier = Modifier.animateItem()
                            )
                        }
                        item(key = "quick_picks_carousel", contentType = "carousel") {
                            val quickPicksGridState = rememberLazyGridState()
                            val itemWidth = maxWidth * 0.85f
                            LazyHorizontalGrid(
                                state = quickPicksGridState,
                                rows = GridCells.Fixed(4),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(ListItemHeight * 4)
                            ) {
                                if (localQuickPicks.isNotEmpty()) {
                                    items(
                                        items = localQuickPicks,
                                        key = { "glossy_quickpick_${it.id}" }
                                    ) { song ->
                                        val currentSong = song
                                        SongListItem(
                                            song = currentSong,
                                            showInLibraryIcon = true,
                                            isActive = currentSong.id == mediaMetadata?.id,
                                            isPlaying = isPlaying,
                                            isSwipeable = false,
                                            trailingContent = {
                                                IconButton(onClick = {
                                                    menuState.show {
                                                        SongMenu(
                                                            originalSong = currentSong,
                                                            navController = navController,
                                                            onDismiss = menuState::dismiss
                                                        )
                                                    }
                                                }) {
                                                    Icon(painter = painterResource(R.drawable.more_vert), contentDescription = null)
                                                }
                                            },
                                            modifier = Modifier
                                                .width(itemWidth)
                                                .clip(RoundedCornerShape(12.dp))
                                                .combinedClickable(
                                                    onClick = {
                                                        if (currentSong.id == mediaMetadata?.id) playerConnection.player.togglePlayPause()
                                                        else playerConnection.playQueue(YouTubeQueue.radio(currentSong.toMediaMetadata()))
                                                    },
                                                    onLongClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        menuState.show {
                                                            SongMenu(
                                                                originalSong = currentSong,
                                                                navController = navController,
                                                                onDismiss = menuState::dismiss
                                                            )
                                                        }
                                                    }
                                                )
                                        )
                                    }
                                } else {
                                    items(
                                        items = fallbackYtQuickPicks,
                                        key = { "yt_quickpick_${it.id}" }
                                    ) { song ->
                                        YouTubeListItem(
                                            item = song,
                                            isActive = song.id == mediaMetadata?.id,
                                            isPlaying = isPlaying,
                                            isSwipeable = false,
                                            trailingContent = {
                                                IconButton(onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    menuState.show {
                                                        YouTubeSongMenu(
                                                            song = song,
                                                            navController = navController,
                                                            onDismiss = menuState::dismiss
                                                        )
                                                    }
                                                }) {
                                                    Icon(painter = painterResource(R.drawable.more_vert), contentDescription = null)
                                                }
                                            },
                                            modifier = Modifier
                                                .width(itemWidth)
                                                .clip(RoundedCornerShape(12.dp))
                                                .combinedClickable(
                                                    onClick = {
                                                        if (song.id == mediaMetadata?.id) playerConnection.player.togglePlayPause()
                                                        else playerConnection.playQueue(YouTubeQueue(song.endpoint ?: WatchEndpoint(videoId = song.id), song.toMediaMetadata()))
                                                    },
                                                    onLongClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        menuState.show {
                                                            YouTubeSongMenu(
                                                                song = song,
                                                                navController = navController,
                                                                onDismiss = menuState::dismiss
                                                            )
                                                        }
                                                    }
                                                )
                                        )
                                    }
                                }
                            }
                        }
                    }


                    orderedHomeSections.forEach { entry ->
                        when (entry) {
                            WeightedHomeSection.MetroSpeedDial -> {
                                metroSpeedDialItems.takeIf { it.isNotEmpty() }?.let { items ->
                                    item(key = "metro_speed_dial_title", contentType = "title") { NavigationTitle(title = stringResource(R.string.speed_dial), modifier = Modifier.animateItem()) }
                                    item(key = "metro_speed_dial_section", contentType = "section") { MetroSpeedDialSection(items = items, mediaMetadata = mediaMetadata, isPlaying = isPlaying, navController = navController, playerConnection = playerConnection, menuState = menuState, haptic = haptic) }
                                }
                            }
                            WeightedHomeSection.SpeedDial -> {
                                speedDialSongs.takeIf { it.isNotEmpty() }?.let { songs ->
                                    item(key = "speed_dial_title", contentType = "title") { NavigationTitle(title = stringResource(R.string.speed_dial), modifier = Modifier.animateItem()) }
                                    item(key = "speed_dial_section", contentType = "section") { SpeedDialSection(speedDialSongs = songs, mediaMetadata = mediaMetadata, isPlaying = isPlaying, navController = navController, playerConnection = playerConnection, menuState = menuState, haptic = haptic) }
                                }
                            }
                            WeightedHomeSection.KeepListening -> {
                                keepListening?.takeIf { it.isNotEmpty() }?.let { items ->
                                    item(key = "keep_listening_title", contentType = "title") { NavigationTitle(title = stringResource(R.string.keep_listening), modifier = Modifier.animateItem()) }
                                    item(key = "keep_listening_section", contentType = "section") { KeepListeningSection(keepListening = items, mediaMetadata = mediaMetadata, isPlaying = isPlaying, navController = navController, playerConnection = playerConnection, menuState = menuState, haptic = haptic, scope = scope) }
                                }
                            }
                            WeightedHomeSection.FromTheCommunity -> {
                                communityPlaylists?.takeIf { it.isNotEmpty() }?.let { playlists ->
                                    item(key = "community_title", contentType = "title") {
                                        NavigationTitle(title = stringResource(R.string.from_the_community), modifier = Modifier.animateItem())
                                    }
                                    item(key = "community_row", contentType = "row") {
                                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.animateItem()) {
                                            items(items = playlists, key = { it.playlist.id }, contentType = { "community_card" }) { item ->
                                                CommunityPlaylistCard(
                                                    item = item,
                                                    onClick = { navController.navigate("online_playlist/${item.playlist.id.removePrefix("VL")}") },
                                                    onSongClick = { song: SongItem -> playerConnection.playQueue(YouTubeQueue(song.endpoint ?: WatchEndpoint(videoId = song.id), song.toMediaMetadata())) },
                                                    onMenuClick = { song: SongItem -> menuState.show { YouTubeSongMenu(song = song, navController = navController, onDismiss = menuState::dismiss) } },
                                                    onSaveClick = { menuState.show { YouTubePlaylistMenu(playlist = item.playlist, coroutineScope = scope, onDismiss = menuState::dismiss) } }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            WeightedHomeSection.AccountPlaylists -> {
                                AccountPlaylistsContainer(viewModel = viewModel, accountName = accountName, accountImageUrl = url, mediaMetadata = mediaMetadata, isPlaying = isPlaying, navController = navController, playerConnection = playerConnection, menuState = menuState, haptic = haptic, scope = scope)
                            }
                            WeightedHomeSection.ForgottenFavorites -> {
                                forgottenFavorites?.takeIf { it.isNotEmpty() }?.let { favorites ->
                                    item(key = "forgotten_favorites_title", contentType = "title") { NavigationTitle(title = stringResource(R.string.forgotten_favorites), modifier = Modifier.animateItem()) }
                                    item(key = "forgotten_favorites_section", contentType = "section") {
                                        ForgottenFavoritesSection(
                                            forgottenFavorites = favorites,
                                            mediaMetadata = mediaMetadata,
                                            isPlaying = isPlaying,
                                            navController = navController,
                                            playerConnection = playerConnection,
                                            menuState = menuState,
                                            haptic = haptic
                                        )
                                    }
                                }
                            }
                            WeightedHomeSection.SimilarRecommendations -> {
                                SimilarRecommendationsContainer(viewModel = viewModel, mediaMetadata = mediaMetadata, isPlaying = isPlaying, navController = navController, playerConnection = playerConnection, menuState = menuState, haptic = haptic, scope = scope)
                            }
                            is WeightedHomeSection.FeedSection -> {
                                val index = entry.index
                                val section = entry.section
                                item(key = "section_title_${section.title}_$index", contentType = "title") { HomePageSectionTitle(section = section, navController = navController, modifier = Modifier.animateItem()) }
                                item(key = "section_content_${section.title}_$index", contentType = "section") { HomePageSectionContent(section = section, mediaMetadata = mediaMetadata, isPlaying = isPlaying, navController = navController, playerConnection = playerConnection, menuState = menuState, haptic = haptic, scope = scope) }
                            }
                        }
                    }

                    if (selectedChip == null && showHomeMoods) {
                        explorePage?.moodAndGenres?.takeIf { it.isNotEmpty() }?.let { moods ->
                            item(key = "home_moods_title", contentType = "title") {
                                NavigationTitle(
                                    title = stringResource(R.string.mood_and_genres),
                                    onClick = { navController.navigate(Screens.MoodAndGenres.route) },
                                    modifier = Modifier.animateItem(),
                                )
                            }
                            item(key = "home_moods_section", contentType = "section") {
                                HomeMoodsAndGenresSection(
                                    items = moods,
                                    navController = navController,
                                    modifier = Modifier.animateItem(),
                                )
                            }
                        }
                    }

                    if (selectedChip == null && showHomeEndlessMoodFeeds && chipFeeds.isNotEmpty()) {
                        chipFeeds.forEachIndexed { feedIndex, feed ->
                            if (feed.sections.isNotEmpty()) {
                                item(
                                    key = "chip_feed_header_${feedIndex}_${feed.chip.title}",
                                    contentType = "chip_header",
                                ) {
                                    HomeChipFeedHeader(
                                        title = feed.chip.title,
                                        stripeColor = feed.stripeColor,
                                        onClick = {
                                            val ep = feed.chip.endpoint
                                            if (ep != null && ep.browseId != null && ep.browseId != "FEmusic_home") {
                                                navController.navigate("youtube_browse/${ep.browseId}?params=${ep.params}")
                                            } else {
                                                viewModel.toggleChip(feed.chip)
                                            }
                                        },
                                        modifier = Modifier.animateItem(),
                                    )
                                }
                                feed.sections.forEachIndexed { sectionIndex, section ->
                                    item(
                                        key = "chip_feed_title_${feedIndex}_${sectionIndex}_${section.title}",
                                        contentType = "title",
                                    ) {
                                        HomePageSectionTitle(
                                            section = section,
                                            navController = navController,
                                            modifier = Modifier.animateItem(),
                                        )
                                    }
                                    item(
                                        key = "chip_feed_content_${feedIndex}_${sectionIndex}_${section.title}",
                                        contentType = "section",
                                    ) {
                                        HomePageSectionContent(
                                            section = section,
                                            mediaMetadata = mediaMetadata,
                                            isPlaying = isPlaying,
                                            navController = navController,
                                            playerConnection = playerConnection,
                                            menuState = menuState,
                                            haptic = haptic,
                                            scope = scope,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (isLoading || isLoadingMore || homePage?.continuation != null && homePage?.sections?.isNotEmpty() == true) {
                        item(key = "loading_wavy", contentType = "loading") { HomeWavyLoading(modifier = Modifier.animateItem()) }
                    }
                }
            }
        }
    }
}

@Composable
fun ActionCard(
    title: String,
    icon: Int,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(targetValue = if (isPressed) 0.95f else 1f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow), label = "action_card_scale")
    val alpha by animateFloatAsState(targetValue = if (isPressed) 0.8f else 1f, animationSpec = tween(durationMillis = 120), label = "action_card_alpha")

    Card(
        onClick = onClick,
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale; this.alpha = alpha }
            .height(95.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)),
        interactionSource = interactionSource
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(vertical = 12.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(painter = painterResource(icon), contentDescription = null, tint = iconTint, modifier = Modifier.size(28.dp))
            Spacer(modifier = Modifier.height(10.dp))
            Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
