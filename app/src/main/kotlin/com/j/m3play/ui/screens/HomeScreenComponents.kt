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
 * │  YT Music Premium Home Components          │
 * │  Signature: M3PLAY::UI::YTM_PREMIUM_V2     │
 * ╰────────────────────────────────────────────╯
 */

package com.j.m3play.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.LoadingIndicator
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.delay

import com.j.m3play.ui.utils.resize

import androidx.compose.ui.layout.ContentScale

import androidx.compose.foundation.layout.fillMaxHeight
import com.j.m3play.innertube.pages.MoodAndGenres

import com.j.m3play.ui.utils.CarouselItemCornerRadius

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.carousel.CarouselDefaults
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.j.m3play.ui.component.ItemThumbnail
import com.j.m3play.ui.component.OverlayPlayButton
import com.j.m3play.ui.utils.CarouselItemSpacing
import com.j.m3play.ui.utils.CarouselPreferredItemWidth
import com.j.m3play.ui.utils.animatedCurrentSongArtworkShape
import com.j.m3play.ui.utils.artistArtworkShape
import com.j.m3play.ui.utils.carouselArtworkShape
import com.j.m3play.ui.utils.carouselCaption
import com.j.m3play.ui.utils.toPolygonShape
import com.j.m3play.utils.joinByBullet
import com.j.m3play.utils.makeTimeString

import androidx.compose.ui.res.stringResource

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.material3.carousel.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.hapticfeedback.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.util.lerp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest

import com.j.m3play.LocalDatabase
import com.j.m3play.LocalPlayerConnection
import com.j.m3play.R
import com.j.m3play.constants.*
import com.j.m3play.db.entities.Album
import com.j.m3play.db.entities.Artist
import com.j.m3play.db.entities.LocalItem
import com.j.m3play.db.entities.Playlist
import com.j.m3play.db.entities.Song
import com.j.m3play.extensions.toMediaItem
import com.j.m3play.extensions.togglePlayPause
import com.j.m3play.innertube.models.AlbumItem
import com.j.m3play.innertube.models.ArtistItem
import com.j.m3play.innertube.models.PlaylistItem
import com.j.m3play.innertube.models.SongItem
import com.j.m3play.innertube.models.WatchEndpoint
import com.j.m3play.innertube.models.YTItem
import com.j.m3play.innertube.pages.HomePage
import com.j.m3play.models.MediaMetadata
import com.j.m3play.models.SimilarRecommendation
import com.j.m3play.models.toMediaMetadata
import com.j.m3play.playback.PlayerConnection
import com.j.m3play.playback.queues.ListQueue
import com.j.m3play.playback.queues.YouTubeQueue
import com.j.m3play.ui.component.*
import com.j.m3play.ui.menu.*
import com.j.m3play.viewmodels.CommunityPlaylistItem
import com.j.m3play.viewmodels.HomeViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.absoluteValue
import kotlin.random.Random

// ==========================================
// YT MUSIC PREMIUM CAROUSEL (For Discover/Mixes)
// ==========================================

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun YTPremiumDiscoverCard(
    item: YTItem,
    onClick: () -> Unit,
    navController: NavController,
    modifier: Modifier = Modifier,
    isActive: Boolean = false,
    isPlaying: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    val haptic = LocalHapticFeedback.current
    val song = item as? SongItem
    val badgeText = when (item) {
        is PlaylistItem -> "DAILY MIX"
        is AlbumItem -> "ALBUM PICK"
        is ArtistItem -> "ARTIST SPOTLIGHT"
        is SongItem -> "FOR YOU"
        else -> "DISCOVER"
    }
    val subtitle = when (item) {
        is SongItem -> item.artists.joinToString(", ") { it.name }
        is PlaylistItem -> item.author?.name ?: "Curated for you"
        is AlbumItem -> item.artists?.joinToString(", ") { it.name } ?: "Album"
        is ArtistItem -> "Artist"
        else -> ""
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick?.invoke()
                }
            )
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(item.thumbnail?.replace(Regex("w\\d+-h\\d+"), "w544-h544"))
                .build(),
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.25f),
                        0.40f to Color.Transparent,
                        0.70f to Color.Black.copy(alpha = 0.68f),
                        1.0f to Color.Black.copy(alpha = 0.92f)
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.94f)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            painter = painterResource(if (isActive && isPlaying) R.drawable.pause else R.drawable.play),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .size(20.dp)
                                .padding(start = if (isActive && isPlaying) 0.dp else 2.dp)
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.86f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = if (song != null) "Discover more like ${song.artists.firstOrNull()?.name ?: song.title}"
                    else "Recommended for your taste",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// ==========================================
// YTM SQUARE GRID ITEM (For Mixes, Daily Discover, Listen Again)
// ==========================================

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun YTMSquareGridItem(
    item: YTItem,
    isActive: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(160.dp)
            .combinedClickable(onClick = onClick, onLongClick = onMenuClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            AsyncImage(
                model = item.thumbnail?.resize(400, 400),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (isActive) {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                    Icon(painterResource(if (isPlaying) R.drawable.pause else R.drawable.play), tint = Color.White, contentDescription = null, modifier = Modifier.size(32.dp))
                }
            }
        }
        
        Spacer(modifier = Modifier.height(8.dp))
        
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        
        val subtitle = when (item) {
            is SongItem -> item.artists.joinToString(", ") { it.name }
            is PlaylistItem -> item.author?.name ?: ""
            is AlbumItem -> "Album"
            is ArtistItem -> "Artist"
            else -> ""
        }
        
        if (subtitle.isNotEmpty()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ==========================================
// EXACT YTM COMMUNITY PLAYLIST CARD (BUBBLE ANIMATION)
// ==========================================

@Composable
fun CommunityPlaylistCard(
    item: CommunityPlaylistItem,
    onClick: () -> Unit,
    onSongClick: (SongItem) -> Unit,
    onMenuClick: (SongItem) -> Unit = {},
    onSaveClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val playerConnection = LocalPlayerConnection.current
    val haptic = LocalHapticFeedback.current
    
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "bubble_scale"
    )
    
    Card(
        modifier = modifier
            .width(300.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }, 
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        ),
        shape = RoundedCornerShape(24.dp),
        interactionSource = interactionSource, 
        onClick = { 
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onClick() 
        },
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            
            val firstSongImage = item.songs.firstOrNull()?.thumbnail?.replace(Regex("w\\d+-h\\d+"), "w400-h400")
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFF6D4C41),
                                Color(0xFF3E2723)
                            )
                        )
                    )
                    .padding(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(
                        model = firstSongImage?.resize(240, 240),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(72.dp) 
                            .clip(RoundedCornerShape(12.dp))
                    )
                    
                    Spacer(modifier = Modifier.width(10.dp))
                    
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                painter = painterResource(R.drawable.favorite),
                                contentDescription = null, 
                                tint = Color(0xFFFF5252),
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.most_loved), color = Color.White, style = MaterialTheme.typography.labelSmall)
                        }
                        Text(
                            text = item.playlist.title,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = item.playlist.author?.name ?: "Community",
                            color = Color.White.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = item.playlist.songCountText ?: "${item.songs.size} tracks", 
                            color = Color.White.copy(alpha = 0.5f), 
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            item.songs.take(4).forEachIndexed { index, song ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSongClick(song) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${index + 1}", 
                        style = MaterialTheme.typography.bodyMedium, 
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f), 
                        modifier = Modifier.width(20.dp)
                    )
                    
                    AsyncImage(
                        model = song.thumbnail?.resize(160, 160),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp) 
                            .clip(RoundedCornerShape(8.dp))
                    )
                    
                    Spacer(modifier = Modifier.width(12.dp))
                    
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = song.title, 
                            style = MaterialTheme.typography.bodyMedium, 
                            fontWeight = FontWeight.SemiBold, 
                            color = MaterialTheme.colorScheme.onBackground, 
                            maxLines = 1, 
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = song.artists.joinToString(", ") { it.name }, 
                            style = MaterialTheme.typography.bodySmall, 
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f), 
                            maxLines = 1, 
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    
                    IconButton(
                        onClick = { 
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onMenuClick(song) 
                        },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(painterResource(R.drawable.more_vert), contentDescription = "More", tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f))
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { item.playlist.playEndpoint?.let { playerConnection?.playQueue(YouTubeQueue(it)) } },
                    modifier = Modifier.size(48.dp).background(MaterialTheme.colorScheme.onBackground, CircleShape)
                ) {
                    Icon(painterResource(R.drawable.play), contentDescription = null, tint = MaterialTheme.colorScheme.background)
                }
                
                IconButton(
                    onClick = { item.playlist.radioEndpoint?.let { playerConnection?.playQueue(YouTubeQueue(it)) } },
                    modifier = Modifier.size(48.dp).border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), CircleShape)
                ) {
                    Icon(painterResource(R.drawable.radio), contentDescription = null, tint = MaterialTheme.colorScheme.onBackground)
                }
                
                IconButton(
                    onClick = { 
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSaveClick() 
                    },
                    modifier = Modifier.size(48.dp).border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), CircleShape)
                ) {
                    Icon(painterResource(R.drawable.bookmark_filled), contentDescription = null, tint = MaterialTheme.colorScheme.onBackground)
                }
            }
        }
    }
}

// ==========================================
// YTM LARGE VIDEO CARD
// ==========================================

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun YTMLargeVideoCard(
    item: YTItem,
    onClick: () -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(224.dp)
            .combinedClickable(onClick = onClick, onLongClick = onMenuClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            AsyncImage(
                model = item.thumbnail?.replace(Regex("w\\d+-h\\d+"), "w640-h360"),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 4.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                val subtitle = when (item) {
                    is SongItem -> item.artists.joinToString(", ") { it.name }
                    is PlaylistItem -> item.author?.name ?: ""
                    else -> ""
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onMenuClick, modifier = Modifier.size(24.dp)) {
                Icon(
                    painterResource(R.drawable.more_vert),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

// ==========================================
// ORIGINAL M3PLAY COMPONENTS
// ==========================================

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun QuickPicksSection(
    quickPicks: List<Song>,
    mediaMetadata: MediaMetadata?,
    isPlaying: Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    haptic: HapticFeedback,
    modifier: Modifier = Modifier
) {
    val distinctQuickPicks = remember(quickPicks) { quickPicks.distinctBy { it.id } }
    val listState = rememberLazyGridState()
    val rowHeight = 64.dp
    val rowSpacing = 4.dp
    val rows = 4
    val gridHeight = rowHeight * rows + rowSpacing * (rows - 1)

    LazyHorizontalGrid(
        state = listState,
        rows = GridCells.Fixed(rows),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(rowSpacing),
        contentPadding = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal).asPaddingValues(),
        modifier = modifier.fillMaxWidth().height(gridHeight)
    ) {
        items(
            items = distinctQuickPicks,
            key = { "glossy_quick_pick_${it.id}" }
        ) { song ->
            val isActive = song.id == mediaMetadata?.id
            Row(
                modifier = Modifier
                    .width(280.dp)
                    .height(rowHeight)
                    .clip(RoundedCornerShape(12.dp))
                    .combinedClickable(
                        onClick = {
                            if (isActive) playerConnection.player.togglePlayPause()
                            else playerConnection.playQueue(YouTubeQueue.radio(song.toMediaMetadata()))
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuState.show {
                                SongMenu(
                                    originalSong = song,
                                    navController = navController,
                                    onDismiss = menuState::dismiss
                                )
                            }
                        }
                    )
                    .padding(horizontal = 4.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(song.song.thumbnailUrl)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp))
                )
                Column(
                    modifier = Modifier.weight(1f).padding(start = 10.dp, end = 4.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = song.song.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = song.artists.joinToString { it.name },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = {
                        menuState.show {
                            SongMenu(
                                originalSong = song,
                                navController = navController,
                                onDismiss = menuState::dismiss
                            )
                        }
                    },
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.more_vert),
                        contentDescription = "More options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SpeedDialSection(
    speedDialSongs: List<Song>,
    mediaMetadata: MediaMetadata?,
    isPlaying: Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    haptic: HapticFeedback,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val distinctSpeedDial = remember(speedDialSongs) { speedDialSongs.distinctBy { it.id }.take(24) }
    val speedDialIndexById = remember(distinctSpeedDial) { distinctSpeedDial.mapIndexed { index, song -> song.id to index }.toMap() }
    val tileSize = CarouselPreferredItemWidth
    val spacing = 10.dp
    val state = rememberLazyGridState()
    val rowCount = min(3, distinctSpeedDial.size + 1)
    val gridHeight = (tileSize * rowCount) + (spacing * (rowCount - 1))

    fun playSpeedDialQueue(startIndex: Int) {
        if (distinctSpeedDial.isEmpty()) return
        playerConnection.playQueue(ListQueue(title = context.getString(R.string.speed_dial), items = distinctSpeedDial.map { it.toMediaItem() }, startIndex = startIndex))
    }

    val dotState by
        remember(state, distinctSpeedDial.size) {
            derivedStateOf {
                val songsPerDot = 8
                val totalSongs = distinctSpeedDial.size
                if (totalSongs <= 0) {
                    Triple(0, 0, 0)
                } else {
                    val pages = ceil(totalSongs / songsPerDot.toFloat()).toInt().coerceAtLeast(1)
                    val visibleSongIndex = state.firstVisibleItemIndex.coerceIn(0, (totalSongs - 1).coerceAtLeast(0))
                    val currentPage = (visibleSongIndex / songsPerDot).coerceIn(0, pages - 1)
                    val dots = min(3, pages)
                    val selectedDot = if (pages <= 3) currentPage else ((currentPage.toFloat() / (pages - 1).coerceAtLeast(1)) * (dots - 1)).toInt().coerceIn(0, dots - 1)
                    Triple(dots, selectedDot, pages)
                }
            }
        }

    val (dotsCount, selectedDotIndex) = dotState.let { (dots, selected, _) -> dots to selected }

    Column(modifier = modifier.fillMaxWidth()) {
        LazyHorizontalGrid(
            state = state,
            rows = GridCells.Fixed(rowCount),
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalArrangement = Arrangement.spacedBy(spacing),
            contentPadding = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal).asPaddingValues(),
            modifier = Modifier.fillMaxWidth().height(gridHeight),
        ) {
            items(items = distinctSpeedDial, key = { it.id }, contentType = { "speed_dial_song" }) { song ->
                val songIndex = speedDialIndexById[song.id] ?: 0
                val isActive = song.id == mediaMetadata?.id

                Box(
                    modifier = Modifier
                        .width(tileSize)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .combinedClickable(
                            onClick = { if (isActive) playerConnection.player.togglePlayPause() else playSpeedDialQueue(songIndex) },
                            onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); menuState.show { SongMenu(originalSong = song, navController = navController, onDismiss = menuState::dismiss) } }
                        )
                ) {
                    AsyncImage(model = song.song.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(colors = listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.7f)))))
                    Text(text = song.song.title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 12.dp, vertical = 10.dp))
                    if (isActive && isPlaying) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)) {
                            Icon(painter = painterResource(R.drawable.volume_up), contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.padding(6.dp).size(16.dp))
                        }
                    }
                }
            }

            item(key = "speed_dial_random", contentType = "speed_dial_random") {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.width(tileSize).aspectRatio(1f).combinedClickable(onClick = { if (distinctSpeedDial.isNotEmpty()) playSpeedDialQueue(Random.nextInt(distinctSpeedDial.size)) }, onLongClick = {})
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(painterResource(R.drawable.casino), contentDescription = stringResource(R.string.speed_dial_random), tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(36.dp))
                    }
                }
            }
        }

        if (dotsCount > 1) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                repeat(dotsCount) { index ->
                    val isSelected = index == selectedDotIndex
                    Surface(color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f), shape = CircleShape, modifier = Modifier.size(if (isSelected) 8.dp else 6.dp)) {}
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun KeepListeningSection(
    keepListening: List<LocalItem>,
    mediaMetadata: MediaMetadata?,
    isPlaying: Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    haptic: HapticFeedback,
    scope: CoroutineScope,
    modifier: Modifier = Modifier
) {
    val distinctItems = remember(keepListening) { keepListening.distinctBy { it.id } }
    if (distinctItems.isEmpty()) return
    val state = rememberCarouselState { distinctItems.size }
    HorizontalMultiBrowseCarousel(
        state = state,
        preferredItemWidth = CarouselPreferredItemWidth,
        itemSpacing = CarouselItemSpacing,
        flingBehavior = CarouselDefaults.multiBrowseFlingBehavior(state),
        contentPadding = PaddingValues(0.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(CarouselItemCornerRadius)),
    ) { index ->
        val item = distinctItems[index]
        val isActive = when (item) {
            is Song -> item.id == mediaMetadata?.id
            is com.j.m3play.db.entities.Album -> item.id == mediaMetadata?.album?.id
            else -> false
        }
        val baseShape = if (item is com.j.m3play.db.entities.Artist) {
            artistArtworkShape(item.id)
        } else {
            RoundedCornerShape(CarouselItemCornerRadius)
        }
        val artworkShape = if (item is Song) {
            animatedCurrentSongArtworkShape(isCurrent = isActive, inactiveShape = baseShape)
        } else {
            baseShape
        }
        val title = when (item) {
            is Song -> item.song.title
            is com.j.m3play.db.entities.Album -> item.album.title
            is com.j.m3play.db.entities.Artist -> item.artist.name
            is com.j.m3play.db.entities.Playlist -> item.playlist.name
        }
        val subtitle = when (item) {
            is Song -> item.artists.joinToString(", ") { it.name }
            is com.j.m3play.db.entities.Album -> item.artists.joinToString(", ") { it.name }
            is com.j.m3play.db.entities.Artist -> null
            is com.j.m3play.db.entities.Playlist -> "${item.songCount} songs"
        }
        val thumbUrl = when (item) {
            is Song -> item.song.thumbnailUrl
            is com.j.m3play.db.entities.Album -> item.album.thumbnailUrl
            is com.j.m3play.db.entities.Artist -> item.artist.thumbnailUrl
            is com.j.m3play.db.entities.Playlist -> item.playlist.thumbnailUrl
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = {
                        when (item) {
                            is Song -> {
                                if (item.id == mediaMetadata?.id) playerConnection.player.togglePlayPause()
                                else playerConnection.playQueue(YouTubeQueue.radio(item.toMediaMetadata()))
                            }
                            is com.j.m3play.db.entities.Album -> navController.navigate("album/${item.id}")
                            is com.j.m3play.db.entities.Artist -> navController.navigate("artist/${item.id}")
                            is com.j.m3play.db.entities.Playlist -> navController.navigate("local_playlist/${item.id}")
                        }
                    },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuState.show {
                            when (item) {
                                is Song -> SongMenu(originalSong = item, navController = navController, onDismiss = menuState::dismiss)
                                is com.j.m3play.db.entities.Album -> AlbumMenu(originalAlbum = item, navController = navController, onDismiss = menuState::dismiss)
                                is com.j.m3play.db.entities.Artist -> ArtistMenu(originalArtist = item, coroutineScope = scope, onDismiss = menuState::dismiss)
                                is com.j.m3play.db.entities.Playlist -> PlaylistMenu(playlist = item, coroutineScope = scope, onDismiss = menuState::dismiss)
                            }
                        }
                    },
                ),
            horizontalAlignment = if (item is com.j.m3play.db.entities.Artist) Alignment.CenterHorizontally else Alignment.Start,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .maskClip(artworkShape),
                contentAlignment = Alignment.Center,
            ) {
                ItemThumbnail(
                    thumbnailUrl = thumbUrl,
                    isActive = isActive,
                    isPlaying = isPlaying,
                    shape = RectangleShape,
                    thumbnailRatio = 1f,
                )
                if (item is Song && !isActive) {
                    OverlayPlayButton(visible = true)
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .carouselCaption(carouselItemDrawInfo),
                horizontalAlignment = if (item is com.j.m3play.db.entities.Artist) Alignment.CenterHorizontally else Alignment.Start,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = if (item is com.j.m3play.db.entities.Artist) TextAlign.Center else TextAlign.Start,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ForgottenFavoritesSection(
    forgottenFavorites: List<Song>,
    mediaMetadata: MediaMetadata?,
    isPlaying: Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    haptic: HapticFeedback,
    modifier: Modifier = Modifier
) {
    val distinctForgottenFavorites = remember(forgottenFavorites) { forgottenFavorites.distinctBy { it.id } }
    if (distinctForgottenFavorites.isEmpty()) return
    val state = rememberCarouselState { distinctForgottenFavorites.size }
    HorizontalMultiBrowseCarousel(
        state = state,
        preferredItemWidth = CarouselPreferredItemWidth,
        itemSpacing = CarouselItemSpacing,
        flingBehavior = CarouselDefaults.multiBrowseFlingBehavior(state),
        contentPadding = PaddingValues(0.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(CarouselItemCornerRadius)),
    ) { index ->
        val song = distinctForgottenFavorites[index]
        val isActive = song.id == mediaMetadata?.id
        val artworkShape = animatedCurrentSongArtworkShape(
            isCurrent = isActive,
            inactiveShape = RoundedCornerShape(CarouselItemCornerRadius),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = {
                        if (isActive) playerConnection.player.togglePlayPause()
                        else playerConnection.playQueue(YouTubeQueue.radio(song.toMediaMetadata()))
                    },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuState.show { SongMenu(originalSong = song, navController = navController, onDismiss = menuState::dismiss) }
                    },
                ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .maskClip(artworkShape),
                contentAlignment = Alignment.Center,
            ) {
                ItemThumbnail(
                    thumbnailUrl = song.song.thumbnailUrl,
                    isActive = isActive,
                    isPlaying = isPlaying,
                    shape = RectangleShape,
                    thumbnailRatio = 1f,
                )
                if (!isActive) {
                    OverlayPlayButton(visible = true)
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .carouselCaption(carouselItemDrawInfo),
            ) {
                Text(
                    text = song.song.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                )
                val artistText = song.artists.joinToString(", ") { it.name }
                if (artistText.isNotBlank()) {
                    Text(
                        text = artistText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AccountPlaylistsSection(
    accountPlaylists: List<PlaylistItem>,
    accountName: String,
    accountImageUrl: String?,
    mediaMetadata: MediaMetadata?,
    isPlaying: Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    haptic: HapticFeedback,
    scope: CoroutineScope,
    modifier: Modifier = Modifier
) {
    val distinctPlaylists = remember(accountPlaylists) {
        accountPlaylists
            .map { it.copy(id = it.id.removePrefix("VL")) }
            .distinctBy { it.id }
    }
    ExpressiveYouTubeCarousel(
        items = distinctPlaylists,
        mediaMetadata = mediaMetadata,
        isPlaying = isPlaying,
        navController = navController,
        playerConnection = playerConnection,
        menuState = menuState,
        haptic = haptic,
        scope = scope,
        modifier = modifier,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SimilarRecommendationsSection(
    recommendation: SimilarRecommendation,
    mediaMetadata: MediaMetadata?,
    isPlaying: Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    haptic: HapticFeedback,
    scope: CoroutineScope,
    modifier: Modifier = Modifier
) {
    ExpressiveYouTubeCarousel(
        items = recommendation.items.distinctBy { it.id },
        mediaMetadata = mediaMetadata,
        isPlaying = isPlaying,
        navController = navController,
        playerConnection = playerConnection,
        menuState = menuState,
        haptic = haptic,
        scope = scope,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeWavyLoading(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth().padding(vertical = 48.dp),
        contentAlignment = Alignment.Center
    ) {
        CircularWavyProgressIndicator(
            modifier = Modifier.size(54.dp),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun YouTubeGridItemWrapper(
    item: YTItem,
    mediaMetadata: MediaMetadata?,
    isPlaying: Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    haptic: HapticFeedback,
    scope: CoroutineScope,
    modifier: Modifier = Modifier
) {
    YouTubeGridItem(
        item = item,
        isActive = item.id in listOf(mediaMetadata?.album?.id, mediaMetadata?.id),
        isPlaying = isPlaying,
        coroutineScope = scope,
        thumbnailRatio = 1f,
        modifier = modifier.combinedClickable(
            onClick = {
                when (item) {
                    is SongItem -> playerConnection.playQueue(YouTubeQueue(item.endpoint ?: WatchEndpoint(videoId = item.id), item.toMediaMetadata()))
                    is AlbumItem -> navController.navigate("album/${item.id}")
                    is ArtistItem -> navController.navigate("artist/${item.id}")
                    is PlaylistItem -> navController.navigate("online_playlist/${item.id}")
                    else -> {}
                }
            },
            onLongClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                menuState.show {
                    when (item) {
                        is SongItem -> YouTubeSongMenu(song = item, navController = navController, onDismiss = menuState::dismiss)
                        is AlbumItem -> YouTubeAlbumMenu(albumItem = item, navController = navController, onDismiss = menuState::dismiss)
                        is ArtistItem -> YouTubeArtistMenu(artist = item, onDismiss = menuState::dismiss)
                        is PlaylistItem -> YouTubePlaylistMenu(playlist = item, coroutineScope = scope, onDismiss = menuState::dismiss)
                        else -> {}
                    }
                }
            }
        )
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LocalGridItem(
    item: LocalItem,
    mediaMetadata: MediaMetadata?,
    isPlaying: Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    haptic: HapticFeedback,
    scope: CoroutineScope,
    modifier: Modifier = Modifier
) {
    when (item) {
        is com.j.m3play.db.entities.Song -> SongGridItem(
            song = item,
            modifier = modifier.fillMaxWidth().combinedClickable(
                onClick = { if (item.id == mediaMetadata?.id) playerConnection.player.togglePlayPause() else playerConnection.playQueue(YouTubeQueue.radio(item.toMediaMetadata())) },
                onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); menuState.show { SongMenu(originalSong = item, navController = navController, onDismiss = menuState::dismiss) } }
            ),
            isActive = item.id == mediaMetadata?.id,
            isPlaying = isPlaying
        )
        is com.j.m3play.db.entities.Album -> AlbumGridItem(
            album = item,
            isActive = item.id == mediaMetadata?.album?.id,
            isPlaying = isPlaying,
            coroutineScope = scope,
            modifier = modifier.fillMaxWidth().combinedClickable(
                onClick = { navController.navigate("album/${item.id}") },
                onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); menuState.show { AlbumMenu(originalAlbum = item, navController = navController, onDismiss = menuState::dismiss) } }
            )
        )
        is com.j.m3play.db.entities.Artist -> ArtistGridItem(
            artist = item,
            modifier = modifier.fillMaxWidth().combinedClickable(
                onClick = { navController.navigate("artist/${item.id}") },
                onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); menuState.show { ArtistMenu(originalArtist = item, coroutineScope = scope, onDismiss = menuState::dismiss) } }
            )
        )
        is com.j.m3play.db.entities.Playlist -> {}
        else -> {}
    }
}

@Composable
fun AccountPlaylistsTitle(
    accountName: String,
    accountImageUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    NavigationTitle(
        label = stringResource(R.string.your_youtube_playlists),
        title = accountName,
        thumbnail = {
            if (accountImageUrl != null) {
                AsyncImage(model = ImageRequest.Builder(LocalContext.current).data(accountImageUrl).diskCachePolicy(CachePolicy.ENABLED).diskCacheKey(accountImageUrl).build(), placeholder = painterResource(id = R.drawable.person), error = painterResource(id = R.drawable.person), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(ListThumbnailSize).clip(MaterialShapes.Cookie9Sided.toPolygonShape()))
            } else {
                Icon(painter = painterResource(id = R.drawable.person), contentDescription = null, modifier = Modifier.size(ListThumbnailSize))
            }
        },
        onClick = onClick,
        modifier = modifier
    )
}

@Composable
fun SimilarRecommendationsTitle(
    recommendation: SimilarRecommendation,
    navController: NavController,
    modifier: Modifier = Modifier
) {
    NavigationTitle(
        label = stringResource(R.string.similar_to),
        title = recommendation.title.title,
        thumbnail = recommendation.title.thumbnailUrl?.let { thumbnailUrl ->
            {
                val shape = if (recommendation.title is com.j.m3play.db.entities.Artist) artistArtworkShape(recommendation.title.id) else RoundedCornerShape(ThumbnailCornerRadius)
                AsyncImage(model = thumbnailUrl, contentDescription = null, modifier = Modifier.size(ListThumbnailSize).clip(shape))
            }
        },
        onClick = {
            val itemTitle = recommendation.title
            when (itemTitle) {
                is com.j.m3play.db.entities.Song -> navController.navigate("album/${itemTitle.album!!.id}")
                is com.j.m3play.db.entities.Album -> navController.navigate("album/${itemTitle.id}")
                is com.j.m3play.db.entities.Artist -> navController.navigate("artist/${itemTitle.id}")
                is com.j.m3play.db.entities.Playlist -> {}
                else -> {}
            }
        },
        modifier = modifier
    )
}

@Composable
fun HomePageSectionTitle(
    section: HomePage.Section,
    navController: NavController,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = section.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
        val endpoint = section.endpoint
        val browseId = endpoint?.browseId?.takeIf { it.isNotBlank() }
        if (browseId != null) {
            Surface(
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                color = Color.Transparent,
                modifier = Modifier.clickable {
                    val params = endpoint.params?.takeIf { it.isNotBlank() }
                    when {
                        browseId == "FEmusic_moods_and_genres" -> navController.navigate("mood_and_genres")
                        browseId.startsWith("VL") -> navController.navigate("online_playlist/${browseId.removePrefix("VL")}")
                        browseId.startsWith("MPRE") -> navController.navigate("album/$browseId")
                        browseId.startsWith("UC") -> navController.navigate("artist/$browseId")
                        params != null -> navController.navigate("youtube_browse/$browseId?params=$params")
                        else -> navController.navigate("browse/$browseId")
                    }
                }
            ) {
                Text(text = stringResource(R.string.play_all), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
fun LazyListScope.AccountPlaylistsContainer(
    viewModel: HomeViewModel,
    accountName: String?,
    accountImageUrl: String?,
    mediaMetadata: MediaMetadata?,
    isPlaying: Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    haptic: HapticFeedback,
    scope: CoroutineScope
) {
    item {
        val accountPlaylists by viewModel.accountPlaylists.collectAsState()
        if (!accountPlaylists.isNullOrEmpty()) {
            Column {
                AccountPlaylistsTitle(accountName = accountName ?: "", accountImageUrl = accountImageUrl, onClick = { navController.navigate("account") }, modifier = Modifier)
                AccountPlaylistsSection(accountPlaylists = accountPlaylists!!, accountName = accountName ?: "", accountImageUrl = accountImageUrl, mediaMetadata = mediaMetadata, isPlaying = isPlaying, navController = navController, playerConnection = playerConnection, menuState = menuState, haptic = haptic, scope = scope)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
fun LazyListScope.SimilarRecommendationsContainer(
    viewModel: HomeViewModel,
    mediaMetadata: MediaMetadata?,
    isPlaying: Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    haptic: HapticFeedback,
    scope: CoroutineScope
) {
     item {
        val similarRecommendations by viewModel.similarRecommendations.collectAsState()
        Column {
            similarRecommendations?.forEach { recommendation ->
                SimilarRecommendationsTitle(recommendation = recommendation, navController = navController, modifier = Modifier)
                SimilarRecommendationsSection(recommendation = recommendation, mediaMetadata = mediaMetadata, isPlaying = isPlaying, navController = navController, playerConnection = playerConnection, menuState = menuState, haptic = haptic, scope = scope)
             }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MetroSpeedDialSection(
    items: List<YTItem>,
    mediaMetadata: MediaMetadata?,
    isPlaying: Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    haptic: HapticFeedback,
    modifier: Modifier = Modifier
) {
    val database = LocalDatabase.current
    val viewModel: HomeViewModel = hiltViewModel()
    val isRandomizing by viewModel.isRandomizing.collectAsState()
    val pinnedEntries by database.speedDialDao.getAll().collectAsState(initial = emptyList())
    val distinctItems = remember(items) { items.distinctBy { it.id }.take(26) }
    val columns = 3
    val rows = 3
    val slotsPerPage = columns * rows
    val firstPageContentSlots = slotsPerPage - 1
    val pagerCount = remember(distinctItems.size) {
        when {
            distinctItems.isEmpty() -> 1
            distinctItems.size <= firstPageContentSlots -> 1
            else -> 1 + ceil((distinctItems.size - firstPageContentSlots) / slotsPerPage.toFloat()).toInt()
        }
    }
    val pagerState = rememberPagerState(pageCount = { pagerCount })
    val coroutineScope = rememberCoroutineScope()

    fun openItem(item: YTItem) {
        when (item) {
            is SongItem -> playerConnection.playQueue(
                YouTubeQueue(item.endpoint ?: WatchEndpoint(videoId = item.id), item.toMediaMetadata())
            )
            is AlbumItem -> navController.navigate("album/${item.id}")
            is ArtistItem -> navController.navigate("artist/${item.id}")
            is PlaylistItem -> {
                val rawType = pinnedEntries.find { it.id == item.id }?.type
                if (rawType == "LOCAL_PLAYLIST") navController.navigate("local_playlist/${item.id}")
                else navController.navigate("online_playlist/${item.id}")
            }
            else -> {}
        }
    }

    fun showItemMenu(item: YTItem) {
        menuState.show {
            when (item) {
                is SongItem -> YouTubeSongMenu(
                    song = item,
                    navController = navController,
                    onDismiss = menuState::dismiss
                )
                is AlbumItem -> YouTubeAlbumMenu(
                    albumItem = item,
                    navController = navController,
                    onDismiss = menuState::dismiss
                )
                is ArtistItem -> YouTubeArtistMenu(
                    artist = item,
                    onDismiss = menuState::dismiss
                )
                is PlaylistItem -> YouTubePlaylistMenu(
                    playlist = item,
                    coroutineScope = coroutineScope,
                    onDismiss = menuState::dismiss
                )
                else -> {}
            }
        }
    }

    @Composable
    fun SpeedDialPoster(item: YTItem) {
        val isActive = item.id in listOf(mediaMetadata?.album?.id, mediaMetadata?.id)
        val isPinned by database.speedDialDao.isPinned(item.id).collectAsState(initial = false)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(16.dp))
                .combinedClickable(
                    onClick = {
                        if (item is SongItem && isActive) {
                            playerConnection.player.togglePlayPause()
                        } else {
                            openItem(item)
                        }
                    },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        showItemMenu(item)
                    }
                )
        ) {
            AsyncImage(
                model = item.thumbnail?.resize(360, 360),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.35f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.65f),
                                Color.Black.copy(alpha = 0.92f),
                            )
                        )
                    )
            )

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                if (item !is SongItem) {
                    Icon(
                        painter = painterResource(R.drawable.navigate_next),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (isPinned) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.28f),
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.bookmark_filled),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.padding(6.dp).size(12.dp),
                    )
                }
            } else if (isActive && isPlaying && item is SongItem) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.volume_up),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(6.dp).size(12.dp),
                    )
                }
            }
        }
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    fun RandomTile() {
        var isAnimating by remember { mutableStateOf(false) }
        var showLoader by remember { mutableStateOf(false) }
        val dotSpread = remember { Animatable(1f) }

        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .combinedClickable(
                    onClick = {
                        if (!isRandomizing && !isAnimating) {
                            isAnimating = true
                            coroutineScope.launch {
                                try {
                                    dotSpread.animateTo(
                                        targetValue = 0f,
                                        animationSpec = tween(
                                            durationMillis = 220,
                                            easing = FastOutSlowInEasing,
                                        ),
                                    )
                                    showLoader = true
                                    val startTime = System.currentTimeMillis()
                                    val randomItem = viewModel.getRandomItem()
                                    val elapsed = System.currentTimeMillis() - startTime
                                    if (elapsed < 650L) {
                                        delay(650L - elapsed)
                                    }
                                    randomItem?.let(::openItem)
                                } finally {
                                    showLoader = false
                                    dotSpread.animateTo(
                                        targetValue = 1f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                    )
                                    isAnimating = false
                                }
                            }
                        }
                    },
                    onLongClick = {}
                )
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                val dotColor = MaterialTheme.colorScheme.onSecondaryContainer
                if (showLoader) {
                    LoadingIndicator(
                        modifier = Modifier.size(40.dp),
                        color = dotColor,
                    )
                } else {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val radius = 6.dp.toPx()
                        val cornerInset = 20.dp.toPx() + radius
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val dx = (cx - cornerInset).coerceAtLeast(0f) * dotSpread.value
                        val dy = (cy - cornerInset).coerceAtLeast(0f) * dotSpread.value

                        drawCircle(color = dotColor, radius = radius, center = Offset(cx - dx, cy - dy))
                        drawCircle(color = dotColor, radius = radius, center = Offset(cx + dx, cy - dy))
                        drawCircle(color = dotColor, radius = radius, center = Offset(cx, cy))
                        drawCircle(color = dotColor, radius = radius, center = Offset(cx - dx, cy + dy))
                        drawCircle(color = dotColor, radius = radius, center = Offset(cx + dx, cy + dy))
                    }
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            pageSpacing = 16.dp,
            modifier = Modifier.fillMaxWidth().height(268.dp),
        ) { page ->
            val pageItems = when (page) {
                0 -> distinctItems.take(firstPageContentSlots)
                else -> distinctItems.drop(firstPageContentSlots + (page - 1) * slotsPerPage).take(slotsPerPage)
            }

            Column(modifier = Modifier.fillMaxSize()) {
                for (row in 0 until rows) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        for (col in 0 until columns) {
                            val slotIndex = row * columns + col
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 5.dp)
                            ) {
                                when {
                                    page == 0 && slotIndex == slotsPerPage - 1 -> RandomTile()
                                    slotIndex < pageItems.size -> SpeedDialPoster(pageItems[slotIndex])
                                    else -> Spacer(modifier = Modifier.fillMaxSize())
                                }
                            }
                        }
                    }
                }
            }
        }

        if (pagerState.pageCount > 1) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.height(24.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(pagerState.pageCount) { index ->
                    val color = if (pagerState.currentPage == index) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    }
                    Box(
                        modifier = Modifier
                            .padding(4.dp)
                            .clip(CircleShape)
                            .background(color)
                            .size(8.dp)
                    )
                }
            }
        }
    }
}


@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun YTMExpressiveMixCard(
    item: YTItem,
    onClick: () -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val subtitle = when (item) {
        is SongItem -> item.artists.joinToString(", ") { it.name }
        is PlaylistItem -> item.author?.name ?: "Your mix"
        is AlbumItem -> "Album"
        is ArtistItem -> "Artist mix"
        else -> "Made for you"
    }
    Column(modifier = modifier.width(232.dp).combinedClickable(onClick = onClick, onLongClick = onMenuClick)) {
        Box(
            modifier = Modifier.fillMaxWidth().aspectRatio(1.08f)
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            AsyncImage(
                model = item.thumbnail?.resize(544, 544),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(
                0f to Color.Transparent, 0.48f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.72f)
            )))
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                shape = CircleShape,
                modifier = Modifier.align(Alignment.TopStart).padding(12.dp)
            ) {
                Text(stringResource(R.string.for_you_badge), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
            }
            IconButton(onClick = onMenuClick, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)) {
                Icon(painter = painterResource(R.drawable.more_vert), contentDescription = "More options", tint = Color.White)
            }
            Column(modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp)) {
                Text(item.title, style = MaterialTheme.typography.titleLarge, color = Color.White,
                    fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.82f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HomePageSectionContent(
    section: HomePage.Section,
    mediaMetadata: MediaMetadata?,
    isPlaying: Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    haptic: HapticFeedback,
    scope: CoroutineScope,
    modifier: Modifier = Modifier
) {
    val sectionTitle = section.title.lowercase()
    val sectionSongs = section.items.filterIsInstance<SongItem>()
    val isSongsOnlySection = section.items.isNotEmpty() && section.items.all { it is SongItem }

    val isVideoSection = false
    val isDailyDiscoverSection = false
    val isStandardMixOrGridSection =
        sectionTitle.contains("mixed for you") ||
        sectionTitle == "mixed" ||
        sectionTitle.contains("discover") ||
        sectionTitle.contains("mix") ||
        sectionTitle.contains("cover") ||
        sectionTitle.contains("remix") ||
        sectionTitle.contains("listen again") ||
        sectionTitle.contains("similar")

    when {
        isDailyDiscoverSection -> {
            val discoverItems = section.items.distinctBy { it.id }
            if (discoverItems.isNotEmpty()) {
                val pagerState = rememberPagerState(pageCount = { discoverItems.size })
                Column(modifier = modifier.fillMaxWidth()) {
                    HorizontalPager(
                        state = pagerState,
                        contentPadding = PaddingValues(start = 16.dp, end = 64.dp),
                        pageSpacing = 12.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(236.dp)
                    ) { page ->
                        val item = discoverItems[page]
                        val isItemActive = item.id in listOf(mediaMetadata?.album?.id, mediaMetadata?.id)
                        val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                            .absoluteValue
                            .coerceIn(0f, 1f)
                        val cardScaleY = lerp(1f, 0.90f, pageOffset)
                        val cardAlpha = lerp(1f, 0.80f, pageOffset)

                        YTPremiumDiscoverCard(
                            item = item,
                            isActive = isItemActive,
                            isPlaying = isPlaying,
                            onClick = {
                                when (item) {
                                    is SongItem -> playerConnection.playQueue(YouTubeQueue(item.endpoint ?: WatchEndpoint(videoId = item.id), item.toMediaMetadata()))
                                    is AlbumItem -> navController.navigate("album/${item.id}")
                                    is ArtistItem -> navController.navigate("artist/${item.id}")
                                    is PlaylistItem -> navController.navigate("online_playlist/${item.id}")
                                    else -> {}
                                }
                            },
                            onLongClick = {
                                menuState.show {
                                    when (item) {
                                        is SongItem -> YouTubeSongMenu(song = item, navController = navController, onDismiss = menuState::dismiss)
                                        is AlbumItem -> YouTubeAlbumMenu(albumItem = item, navController = navController, onDismiss = menuState::dismiss)
                                        is ArtistItem -> YouTubeArtistMenu(artist = item, onDismiss = menuState::dismiss)
                                        is PlaylistItem -> YouTubePlaylistMenu(playlist = item, coroutineScope = scope, onDismiss = menuState::dismiss)
                                        else -> {}
                                    }
                                }
                            },
                            navController = navController,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleY = cardScaleY
                                    alpha = cardAlpha
                                }
                                .clip(RoundedCornerShape(28.dp))
                                .border(
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
                                    RoundedCornerShape(28.dp)
                                )
                        )
                    }

                    if (discoverItems.size > 1) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val visibleDots = min(discoverItems.size, 8)
                            val activeDot = pagerState.currentPage % visibleDots
                            repeat(visibleDots) { dotIndex ->
                                val isSelected = dotIndex == activeDot
                                val dotWidth by animateDpAsState(
                                    targetValue = if (isSelected) 22.dp else 7.dp,
                                    animationSpec = spring(dampingRatio = 0.75f, stiffness = 400f),
                                    label = "discover_dot_width"
                                )
                                Box(
                                    modifier = Modifier
                                        .padding(horizontal = 3.dp)
                                        .height(7.dp)
                                        .width(dotWidth)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }

        isVideoSection -> {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = modifier.fillMaxWidth()
            ) {
                items(items = section.items.distinctBy { it.id }, key = { "large_video_${it.id}" }) { video ->
                    YTMLargeVideoCard(
                        item = video,
                        onClick = {
                            if (video is SongItem) playerConnection.playQueue(YouTubeQueue(video.endpoint ?: WatchEndpoint(videoId = video.id), video.toMediaMetadata()))
                        },
                        onMenuClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (video is SongItem) menuState.show { YouTubeSongMenu(song = video, navController = navController, onDismiss = menuState::dismiss) }
                        }
                    )
                }
            }
        }

        isStandardMixOrGridSection -> {
            ExpressiveYouTubeCarousel(
                items = section.items.distinctBy { it.id },
                mediaMetadata = mediaMetadata,
                isPlaying = isPlaying,
                navController = navController,
                playerConnection = playerConnection,
                menuState = menuState,
                haptic = haptic,
                scope = scope,
                modifier = modifier,
            )
        }

        sectionSongs.isNotEmpty() && (
            sectionTitle.contains("episode") ||
                sectionTitle.contains("podcast") ||
                sectionTitle.contains("continue listening") ||
                (sectionSongs.count { it.isEpisode } * 10 >= sectionSongs.size * 7 &&
                    !sectionTitle.contains("trending") &&
                    !sectionTitle.contains("chart") &&
                    !sectionTitle.contains("song") &&
                    !sectionTitle.contains("music") &&
                    !sectionTitle.contains("video"))
            ) -> {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = modifier.fillMaxWidth(),
            ) {
                items(
                    items = sectionSongs.distinctBy { it.id },
                    key = { "episode_${it.id}" },
                ) { episode ->
                    HomeEpisodeCard(
                        episode = episode,
                        isActive = episode.id == mediaMetadata?.id,
                        isPlaying = isPlaying,
                        onClick = {
                            if (episode.id == mediaMetadata?.id) {
                                playerConnection.player.togglePlayPause()
                            } else {
                                playerConnection.playQueue(
                                    YouTubeQueue(
                                        episode.endpoint ?: WatchEndpoint(videoId = episode.id),
                                        episode.toMediaMetadata(),
                                    )
                                )
                            }
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuState.show {
                                YouTubeSongMenu(
                                    song = episode,
                                    navController = navController,
                                    onDismiss = menuState::dismiss,
                                )
                            }
                        },
                    )
                }
            }
        }

        isSongsOnlySection -> {
            BoxWithConstraints {
                val horizontalLazyGridItemWidth = maxWidth * 0.92f
                LazyHorizontalGrid(
                    state = rememberLazyGridState(),
                    rows = GridCells.Fixed(4),
                    contentPadding = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal).asPaddingValues(),
                    modifier = modifier.fillMaxWidth().height(ListItemHeight * 4)
                ) {
                    items(items = sectionSongs.distinctBy { it.id }, key = { "list_song_${it.id}" }) { song ->
                        YouTubeListItem(
                            item = song,
                            isActive = song.id == mediaMetadata?.id,
                            isPlaying = isPlaying,
                            isSwipeable = false,
                            trailingContent = {
                                IconButton(onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    menuState.show { YouTubeSongMenu(song = song, navController = navController, onDismiss = menuState::dismiss) }
                                }) { Icon(painterResource(R.drawable.more_vert), null) }
                            },
                            modifier = Modifier.width(horizontalLazyGridItemWidth).combinedClickable(
                                onClick = { playerConnection.playQueue(YouTubeQueue(song.endpoint ?: WatchEndpoint(videoId = song.id), song.toMediaMetadata())) },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    menuState.show { YouTubeSongMenu(song = song, navController = navController, onDismiss = menuState::dismiss) }
                                }
                            )
                        )
                    }
                }
            }
        }

        else -> {
            ExpressiveYouTubeCarousel(
                items = section.items.distinctBy { it.id },
                mediaMetadata = mediaMetadata,
                isPlaying = isPlaying,
                navController = navController,
                playerConnection = playerConnection,
                menuState = menuState,
                haptic = haptic,
                scope = scope,
                modifier = modifier,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
@Composable
fun ExpressiveYouTubeCarousel(
    items: List<YTItem>,
    mediaMetadata: MediaMetadata?,
    isPlaying: Boolean,
    navController: NavController,
    playerConnection: PlayerConnection,
    menuState: MenuState,
    haptic: HapticFeedback,
    scope: CoroutineScope,
    modifier: Modifier = Modifier,
    preferredItemWidth: Dp = CarouselPreferredItemWidth,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    if (items.isEmpty()) return
    val state = rememberCarouselState { items.size }
    val flingBehavior = CarouselDefaults.multiBrowseFlingBehavior(state)
    HorizontalMultiBrowseCarousel(
        state = state,
        preferredItemWidth = preferredItemWidth,
        itemSpacing = CarouselItemSpacing,
        flingBehavior = flingBehavior,
        contentPadding = PaddingValues(0.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(CarouselItemCornerRadius)),
    ) { index ->
        val item = items[index]
        val isActive = item.id in listOf(mediaMetadata?.album?.id, mediaMetadata?.id)
        val baseShape = carouselArtworkShape(item)
        val artworkShape = if (item is SongItem) {
            animatedCurrentSongArtworkShape(isCurrent = isActive, inactiveShape = baseShape)
        } else {
            baseShape
        }
        val subtitle = when (item) {
            is SongItem -> joinByBullet(
                item.artists.joinToString { it.name },
                makeTimeString(item.duration?.times(1000L)),
            )
            is AlbumItem -> joinByBullet(
                item.artists?.joinToString { it.name },
                item.year?.toString(),
            )
            is ArtistItem -> null
            is PlaylistItem -> joinByBullet(item.author?.name, item.songCountText)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = {
                        when (item) {
                            is SongItem -> playerConnection.playQueue(
                                YouTubeQueue(
                                    item.endpoint ?: WatchEndpoint(videoId = item.id),
                                    item.toMediaMetadata(),
                                )
                            )
                            is AlbumItem -> navController.navigate("album/${item.id}")
                            is ArtistItem -> navController.navigate("artist/${item.id}")
                            is PlaylistItem -> navController.navigate("online_playlist/${item.id}")
                            else -> {}
                        }
                    },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuState.show {
                            when (item) {
                                is SongItem -> YouTubeSongMenu(song = item, navController = navController, onDismiss = menuState::dismiss)
                                is AlbumItem -> YouTubeAlbumMenu(albumItem = item, navController = navController, onDismiss = menuState::dismiss)
                                is ArtistItem -> YouTubeArtistMenu(artist = item, onDismiss = menuState::dismiss)
                                is PlaylistItem -> YouTubePlaylistMenu(playlist = item, coroutineScope = scope, onDismiss = menuState::dismiss)
                                else -> {}
                            }
                        }
                    },
                ),
            horizontalAlignment = if (item is ArtistItem) Alignment.CenterHorizontally else Alignment.Start,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .maskClip(artworkShape),
                contentAlignment = Alignment.Center,
            ) {
                ItemThumbnail(
                    thumbnailUrl = item.thumbnail,
                    isActive = isActive,
                    isPlaying = isPlaying,
                    shape = RectangleShape,
                    thumbnailRatio = 1f,
                )
                if (item is SongItem && !isActive) {
                    OverlayPlayButton(visible = true)
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .carouselCaption(carouselItemDrawInfo),
                horizontalAlignment = if (item is ArtistItem) Alignment.CenterHorizontally else Alignment.Start,
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = if (item is ArtistItem) TextAlign.Center else TextAlign.Start,
                    color = titleColor,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}


@Composable
fun HomeMoodsAndGenresSection(
    items: List<MoodAndGenres.Item>,
    navController: NavController,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val rows = 4
    val count = items.size
    val pageCount = (count + rows - 1) / rows
    val cardWidth = 185.dp
    val rowHeight = 52.dp
    val gap = 5.dp

    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(gap),
        modifier = modifier.fillMaxWidth(),
    ) {
        items(pageCount) { page ->
            Column(
                modifier = Modifier.width(cardWidth),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                repeat(rows) { row ->
                    val index = page * rows + row
                    val item = items.getOrNull(index)
                    if (item != null) {
                        val cardShape = RoundedCornerShape(
                            topStart = if (index == 0) 12.dp else 5.dp,
                            topEnd = if (index == ((count - 1) / rows) * rows) 12.dp else 5.dp,
                            bottomStart = if (index == minOf(rows - 1, count - 1)) 12.dp else 5.dp,
                            bottomEnd = if (index == count - 1) 12.dp else 5.dp,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(rowHeight)
                                .clip(cardShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable {
                                    navController.navigate(
                                        "youtube_browse/${item.endpoint.browseId}?params=${item.endpoint.params}"
                                    )
                                },
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(6.dp)
                                    .fillMaxHeight()
                                    .background(Color(item.stripeColor)),
                            )
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 12.dp),
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.height(rowHeight))
                    }
                }
            }
        }
    }
}


@Composable
fun HomeChipFeedHeader(
    title: String,
    stripeColor: Long?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = stripeColor?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 2.dp),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = CircleShape,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onClick),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.width(2.dp))
                Icon(
                    painter = painterResource(R.drawable.navigate_next),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}


@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeEpisodeCard(
    episode: SongItem,
    isActive: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = episode.playbackProgressPercent?.coerceIn(0, 100)
    val subtitleLine = listOfNotNull(
        episode.artists.joinToString(", ") { it.name }.takeIf { it.isNotBlank() },
        episode.episodeSubtitle?.takeIf { it.isNotBlank() },
    ).distinct().joinToString(" • ")

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (isActive) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isActive) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            },
        ),
        modifier = modifier
            .width(288.dp)
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    val epContext = LocalContext.current
                    val epRequest = remember(episode.thumbnail) {
                        ImageRequest.Builder(epContext)
                            .data(episode.thumbnail.resize(240, 240))
                            .size(240, 240)
                            .build()
                    }
                    AsyncImage(
                        model = epRequest,
                        contentDescription = episode.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (isActive) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(if (isPlaying) R.drawable.pause else R.drawable.play),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = CircleShape,
                        ) {
                            Text(
                                text = stringResource(R.string.episode_badge),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                        episode.durationText?.let { dur ->
                            Text(
                                text = dur,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Text(
                        text = episode.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (subtitleLine.isNotBlank()) {
                        Text(
                            text = subtitleLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (progress != null && progress > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress / 100f)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                    Text(
                        text = "$progress%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
