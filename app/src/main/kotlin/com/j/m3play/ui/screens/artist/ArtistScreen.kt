/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.ui.screens.artist

import androidx.compose.ui.draw.clipToBounds

import com.j.m3play.utils.rememberEnumPreference

import com.j.m3play.utils.MetrolistArtworkService

import com.j.m3play.utils.AppleMusicArtistArtwork

import com.j.m3play.ui.player.CanvasArtworkPlayer

import com.j.m3play.constants.DisableAnimatedArtworkOnMobileDataKey

import com.j.m3play.constants.AppleMusicArtistVideosKey

import com.j.m3play.constants.AppleMusicArtistVideoResolutionKey

import com.j.m3play.constants.AppleMusicArtistImagesKey

import com.j.m3play.constants.AnimatedCoverResolution

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition

import androidx.compose.material3.carousel.CarouselDefaults
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import com.j.m3play.ui.utils.CarouselItemCornerRadius
import com.j.m3play.ui.utils.CarouselItemSpacing
import com.j.m3play.ui.utils.carouselCaption

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.draw.scale
import com.j.m3play.ui.component.ExpressiveSwipeSongRow

import com.j.m3play.ui.screens.ExpressiveYouTubeCarousel

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastForEach
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.palette.graphics.Palette
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.j.m3play.LocalDatabase
import com.j.m3play.LocalPlayerAwareWindowInsets
import com.j.m3play.LocalPlayerConnection
import com.j.m3play.R
import com.j.m3play.constants.DisableBlurKey
import com.j.m3play.constants.HideExplicitKey
import com.j.m3play.db.entities.ArtistEntity
import com.j.m3play.extensions.togglePlayPause
import com.j.m3play.extensions.toMediaItem
import com.j.m3play.innertube.models.AlbumItem
import com.j.m3play.innertube.models.ArtistItem
import com.j.m3play.innertube.models.PlaylistItem
import com.j.m3play.innertube.models.SongItem
import com.j.m3play.innertube.models.WatchEndpoint
import com.j.m3play.models.toMediaMetadata
import com.j.m3play.playback.queues.ListQueue
import com.j.m3play.playback.queues.YouTubeQueue
import com.j.m3play.ui.component.IconButton
import com.j.m3play.ui.component.LiquidGlassIconButton
import com.j.m3play.ui.component.LocalMenuState
import com.j.m3play.ui.component.SongListItem
import com.j.m3play.ui.component.YouTubeGridItem
import com.j.m3play.ui.component.YouTubeListItem
import com.j.m3play.ui.component.liquidGlass
import com.j.m3play.ui.menu.SongMenu
import com.j.m3play.ui.menu.YouTubeAlbumMenu
import com.j.m3play.ui.menu.YouTubeArtistMenu
import com.j.m3play.ui.menu.YouTubePlaylistMenu
import com.j.m3play.ui.menu.YouTubeSongMenu
import com.j.m3play.ui.theme.PlayerColorExtractor
import com.j.m3play.ui.utils.backToMain
import com.j.m3play.ui.utils.resize
import com.j.m3play.utils.rememberPreference
import com.j.m3play.viewmodels.ArtistViewModel
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.blur.material3.Material3
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ArtistScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior, 
    viewModel: ArtistViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    
    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    
    val artistPage = viewModel.artistPage
    val libraryArtist by viewModel.libraryArtist.collectAsState()
    val librarySongs by viewModel.librarySongs.collectAsState()
    val libraryAlbums by viewModel.libraryAlbums.collectAsState()
    val hideExplicit by rememberPreference(key = HideExplicitKey, defaultValue = false)
    val (disableBlur) = rememberPreference(DisableBlurKey, false)

    val lazyListState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showLocal by rememberSaveable { mutableStateOf(false) }
    var showAboutSheet by rememberSaveable { mutableStateOf(false) }

    val primarySongsSection = remember(artistPage) {
        artistPage?.sections?.firstOrNull {
            it.items.firstOrNull() is SongItem && !it.title.contains("video", ignoreCase = true)
        } ?: artistPage?.sections?.firstOrNull { it.items.firstOrNull() is SongItem }
    }

    val latestReleaseSection = remember(artistPage) {
        artistPage?.sections?.firstOrNull {
            it.title.contains("latest", ignoreCase = true) && it.items.any { item -> item is AlbumItem }
        }
    }

    val latestReleaseInfo = remember(artistPage, latestReleaseSection) {
        val explicitAlbum = latestReleaseSection?.items?.filterIsInstance<AlbumItem>()?.firstOrNull()
        if (explicitAlbum != null) {
            val kind = if (latestReleaseSection.title.contains("single", ignoreCase = true)) "Single" else "Release"
            explicitAlbum to kind
        } else {
            val singlesSec = artistPage?.sections?.firstOrNull {
                it.title.contains("single", ignoreCase = true) || it.title.contains("ep", ignoreCase = true)
            }
            val albumsSec = artistPage?.sections?.firstOrNull {
                it.title.contains("album", ignoreCase = true)
            }
            val candidates = buildList {
                singlesSec?.items?.filterIsInstance<AlbumItem>()?.firstOrNull()?.let { add(it to "Single") }
                albumsSec?.items?.filterIsInstance<AlbumItem>()?.firstOrNull()?.let { add(it to "Album") }
            }
            candidates.maxByOrNull { it.first.year ?: 0 }
        }
    }

    val artistStatsSubtitle = remember(artistPage) {
        listOfNotNull(
            artistPage?.subscriberCountText?.takeIf { it.isNotBlank() },
            artistPage?.monthlyListenerCount?.takeIf { it.isNotBlank() },
        ).distinct().joinToString(" • ").takeIf { it.isNotBlank() }
    }
    val systemBarsTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    // Base background color
    val defaultColor = Color(0xFF121212)
    var dominantColor by remember { mutableStateOf(defaultColor) }

    val animatedExtractedColor by animateColorAsState(
        targetValue = dominantColor,
        animationSpec = tween(durationMillis = 1000),
        label = "solidColor"
    )

    // Smart Luminance Logic
    val isLightBackground = animatedExtractedColor.luminance() > 0.5f
    val smartTextColor = if (isLightBackground) Color.Black else Color.White
    val smartIconColor = if (isLightBackground) Color.Black.copy(alpha = 0.8f) else Color.White

    val rawThumbnail = artistPage?.artist?.thumbnail ?: libraryArtist?.artist?.thumbnailUrl
    val artistName = artistPage?.artist?.title ?: libraryArtist?.artist?.name ?: stringResource(R.string.unknown_artist)

    val appleMusicArtistImages by rememberPreference(AppleMusicArtistImagesKey, false)
    val appleMusicArtistVideos by rememberPreference(AppleMusicArtistVideosKey, false)
    val artistVideoResolution by rememberEnumPreference(AppleMusicArtistVideoResolutionKey, AnimatedCoverResolution.ORIGINAL)
    val disableAnimatedOnMobileData by rememberPreference(DisableAnimatedArtworkOnMobileDataKey, false)

    var appleArtistArtwork by remember(viewModel.artistId, artistName, appleMusicArtistImages, appleMusicArtistVideos, artistVideoResolution, disableAnimatedOnMobileData) {
        mutableStateOf<AppleMusicArtistArtwork?>(null)
    }

    LaunchedEffect(viewModel.artistId, artistName, appleMusicArtistImages, appleMusicArtistVideos, artistVideoResolution, disableAnimatedOnMobileData) {
        if ((!appleMusicArtistImages && !appleMusicArtistVideos) || artistName.isBlank()) {
            appleArtistArtwork = null
            return@LaunchedEffect
        }
        appleArtistArtwork = MetrolistArtworkService.fetchAppleMusicArtistArtwork(
            context = context,
            artistName = artistName,
            includeImage = appleMusicArtistImages,
            includeVideo = appleMusicArtistVideos,
            videoResolution = artistVideoResolution,
            disableOnMobileData = disableAnimatedOnMobileData,
        )
    }

    val thumbnail = (if (appleMusicArtistImages) appleArtistArtwork?.imageUrl else null) ?: rawThumbnail
    val artistProfileVideoUrl = if (appleMusicArtistVideos) appleArtistArtwork?.videoUrl else null

    LaunchedEffect(libraryArtist) { showLocal = libraryArtist?.artist?.isLocal == true }

    LaunchedEffect(thumbnail) {
        if (thumbnail != null) {
            val request = ImageRequest.Builder(context)
                .data(thumbnail)
                .size(Size(PlayerColorExtractor.Config.IMAGE_SIZE, PlayerColorExtractor.Config.IMAGE_SIZE))
                .allowHardware(false)
                .build()

            val result = runCatching { context.imageLoader.execute(request) }.getOrNull()
            if (result != null) {
                val bitmap = result.image?.toBitmap()
                if (bitmap != null) {
                    val palette = withContext(Dispatchers.Default) {
                        Palette.from(bitmap).maximumColorCount(PlayerColorExtractor.Config.MAX_COLOR_COUNT).resizeBitmapArea(PlayerColorExtractor.Config.BITMAP_AREA).generate()
                    }
                    val extractedColors = PlayerColorExtractor.extractGradientColors(palette, defaultColor.toArgb())
                    dominantColor = extractedColors.firstOrNull() ?: defaultColor
                }
            }
        }
    }

    val hazeState = rememberHazeState()

    MaterialTheme(colorScheme = darkColorScheme()) {
        Box(modifier = Modifier.fillMaxSize().background(animatedExtractedColor)) {
            // HAZE SOURCE ON ROOT
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(state = hazeState, zIndex = -2f, key = "artist-glass-backdrop")
            ) {
                Box(modifier = Modifier.fillMaxSize().background(animatedExtractedColor))
            }

            LazyColumn(
                state = lazyListState,
                modifier = Modifier.hazeSource(state = hazeState, zIndex = 0f, key = "artist-content"),
                contentPadding = LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom).union(WindowInsets.ime).asPaddingValues(),
            ) {
                // 1. HERO SECTION
                item(key = "header") {
                    ArtistGlossyHeader(
                        artistName = artistName,
                        statsSubtitle = artistStatsSubtitle,
                        thumbnail = thumbnail,
                        artistVideoUrl = artistProfileVideoUrl,
                        isSubscribed = libraryArtist?.artist?.bookmarkedAt != null,
                        showLocal = showLocal,
                        hasSongs = librarySongs.isNotEmpty(),
                        hasRadio = artistPage?.artist?.radioEndpoint != null,
                        hazeState = hazeState,
                        solidBgColor = animatedExtractedColor,
                        smartTextColor = smartTextColor,
                        smartIconColor = smartIconColor,
                        navController = navController,
                        onPlayClick = {
                            if (!showLocal) {
                                val topSongs = primarySongsSection?.items?.filterIsInstance<SongItem>()
                                if (!topSongs.isNullOrEmpty()) {
                                    playerConnection.playQueue(ListQueue(title = artistName, items = topSongs.map { it.toMediaItem() }, startIndex = 0))
                                } else {
                                    artistPage?.artist?.shuffleEndpoint?.let { playerConnection.playQueue(YouTubeQueue(it)) }
                                }
                            }
                            else if (librarySongs.isNotEmpty()) {
                                playerConnection.playQueue(ListQueue(title = artistName, items = librarySongs.shuffled().map { it.toMediaItem() }))
                            }
                        },
                        onSubscribeClick = {
                            database.transaction {
                                val artist = libraryArtist?.artist
                                if (artist != null) {
                                    update(artist.toggleLike())
                                } else {
                                    artistPage?.artist?.let {
                                        insert(
                                            ArtistEntity(
                                                id = it.id, 
                                                name = it.title, 
                                                channelId = it.channelId, 
                                                thumbnailUrl = it.thumbnail
                                            ).toggleLike()
                                        )
                                    }
                                }
                            }
                        },
                        onRadioClick = {
                            artistPage?.artist?.radioEndpoint?.let { playerConnection.playQueue(YouTubeQueue(it)) }
                        }
                    )
                }

                // 1.5 LATEST RELEASE SECTION
                if (!showLocal && latestReleaseInfo != null) {
                    val (latestAlbum, releaseKind) = latestReleaseInfo
                    item(key = "latest_release_section") {
                        ArtistLatestReleaseCard(
                            album = latestAlbum,
                            releaseKind = releaseKind,
                            smartTextColor = smartTextColor,
                            onCardClick = { navController.navigate("album/${latestAlbum.browseId}") },
                            onPlayClick = {
                                if (latestAlbum.playlistId.isNotBlank()) {
                                    playerConnection.playQueue(
                                        YouTubeQueue(WatchEndpoint(playlistId = latestAlbum.playlistId))
                                    )
                                } else {
                                    navController.navigate("album/${latestAlbum.browseId}")
                                }
                            },
                        )
                    }
                }

                // 2. TOP SONGS SECTION
                item(key = "top_songs_header") {
                    val songsSection = primarySongsSection
                    val moreEndpoint = songsSection?.moreEndpoint
                    val canOpenMore = showLocal || moreEndpoint != null

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(20.dp)
                                .clip(CircleShape)
                                .background(smartTextColor)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.songs),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = smartTextColor,
                            modifier = Modifier.weight(1f)
                        )
                        if (canOpenMore) {
                            Surface(
                                onClick = {
                                    if (showLocal) {
                                        navController.navigate("artist/${viewModel.artistId}/songs")
                                    } else if (moreEndpoint != null) {
                                        navController.navigate("artist/${viewModel.artistId}/items?browseId=${moreEndpoint.browseId}&params=${moreEndpoint.params}")
                                    }
                                },
                                shape = CircleShape,
                                color = smartTextColor.copy(alpha = 0.14f),
                                contentColor = smartTextColor,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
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

                if (showLocal) {
                    val filteredLibrarySongs = (if (hideExplicit) librarySongs.filter { !it.song.explicit } else librarySongs).take(5)
                    val totalLocal = filteredLibrarySongs.size
                    itemsIndexed(items = filteredLibrarySongs, key = { _, song -> song.id }) { index, song ->
                        val itemInteractionSource = remember { MutableInteractionSource() }
                        val rowShape = when {
                            totalLocal <= 1 -> RoundedCornerShape(24.dp)
                            index == 0 -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                            index == totalLocal - 1 -> RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
                            else -> RoundedCornerShape(0.dp)
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .clip(rowShape)
                                .background(smartTextColor.copy(alpha = 0.08f))
                        ) {
                            SongListItem(
                                song = song, showInLibraryIcon = true, isActive = song.id == mediaMetadata?.id, isPlaying = isPlaying,
                                trailingContent = { androidx.compose.material3.IconButton(onClick = { menuState.show { SongMenu(originalSong = song, navController = navController, onDismiss = menuState::dismiss) }}) { Icon(painterResource(R.drawable.more_vert), contentDescription = null, tint = smartIconColor) } },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        indication = LocalIndication.current,
                                        interactionSource = itemInteractionSource,
                                        onClick = {
                                            if (song.id == mediaMetadata?.id) {
                                                playerConnection.player.togglePlayPause()
                                            } else {
                                                playerConnection.playQueue(ListQueue(title = artistName, items = librarySongs.map { it.toMediaItem() }, startIndex = index))
                                            }
                                        },
                                        onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); menuState.show { SongMenu(originalSong = song, navController = navController, onDismiss = menuState::dismiss) } }
                                    )
                            )
                            if (index < totalLocal - 1) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    thickness = 0.5.dp,
                                    color = smartTextColor.copy(alpha = 0.14f),
                                )
                            }
                        }
                    }
                } else {
                    val songsSection = primarySongsSection
                    val topSongs = songsSection?.items?.filterIsInstance<SongItem>()?.distinctBy { it.id }?.take(5) ?: emptyList()
                    val totalTop = topSongs.size

                    itemsIndexed(items = topSongs, key = { _, item -> item.id }) { index, song ->
                        val itemInteractionSource = remember { MutableInteractionSource() }
                        val rowShape = when {
                            totalTop <= 1 -> RoundedCornerShape(24.dp)
                            index == 0 -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                            index == totalTop - 1 -> RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
                            else -> RoundedCornerShape(0.dp)
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .clip(rowShape)
                                .background(smartTextColor.copy(alpha = 0.08f))
                        ) {
                            ExpressiveSwipeSongRow(
                                song = song,
                                dragSurfaceColor = animatedExtractedColor,
                            ) {
                                YouTubeListItem(
                                    item = song, isActive = mediaMetadata?.id == song.id, isPlaying = isPlaying,
                                    isSwipeable = false,
                                    trailingContent = { androidx.compose.material3.IconButton(onClick = { menuState.show { YouTubeSongMenu(song = song, navController = navController, onDismiss = menuState::dismiss) } }) { Icon(painterResource(R.drawable.more_vert), contentDescription = null, tint = smartIconColor) } },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            indication = LocalIndication.current,
                                            interactionSource = itemInteractionSource,
                                            onClick = {
                                                if (song.id == mediaMetadata?.id) {
                                                    playerConnection.player.togglePlayPause()
                                                } else {
                                                    playerConnection.playQueue(
                                                        ListQueue(
                                                            title = artistName,
                                                            items = topSongs.map { it.toMediaItem() },
                                                            startIndex = index
                                                        )
                                                    )
                                                }
                                            },
                                            onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); menuState.show { YouTubeSongMenu(song = song, navController = navController, onDismiss = menuState::dismiss) } }
                                        )
                                )
                            }
                            if (index < totalTop - 1) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    thickness = 0.5.dp,
                                    color = smartTextColor.copy(alpha = 0.14f),
                                )
                            }
                        }
                    }
                }

                // 3. OTHER SECTIONS (Albums, Singles, Videos, Featured on, Fans might also like)
                if (!showLocal) {
                    artistPage?.sections?.fastForEach { section ->
                        if (section.items.isNotEmpty() && section !== primarySongsSection && section !== latestReleaseSection) {
                            val isVideoSection =
                                (section.title.contains("video", ignoreCase = true) ||
                                    section.title.contains("vidéo", ignoreCase = true) ||
                                    section.title.contains("वीडियो")) &&
                                    section.items.any { it is SongItem }
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .height(20.dp)
                                            .clip(CircleShape)
                                            .background(smartTextColor)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = section.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = smartTextColor,
                                        modifier = Modifier.weight(1f).basicMarquee()
                                    )
                                    section.moreEndpoint?.let { ep ->
                                        Spacer(Modifier.width(8.dp))
                                        Surface(
                                            onClick = { navController.navigate("artist/${viewModel.artistId}/items?browseId=${ep.browseId}&params=${ep.params}") },
                                            shape = CircleShape,
                                            color = smartTextColor.copy(alpha = 0.14f),
                                            contentColor = smartTextColor,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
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
                            item {
                                if (isVideoSection) {
                                    val videoItems = section.items.filterIsInstance<SongItem>().distinctBy { it.id }
                                    ArtistVideosCarousel(
                                        videos = videoItems,
                                        activeMediaId = mediaMetadata?.id,
                                        isPlaying = isPlaying,
                                        titleColor = smartTextColor,
                                        subtitleColor = smartTextColor.copy(alpha = 0.72f),
                                        onVideoClick = { index, video ->
                                            if (video.id == mediaMetadata?.id) {
                                                playerConnection.player.togglePlayPause()
                                            } else {
                                                playerConnection.playQueue(
                                                    ListQueue(
                                                        title = "${artistName} • ${section.title}",
                                                        items = videoItems.map { it.toMediaItem() },
                                                        startIndex = index,
                                                    )
                                                )
                                            }
                                        },
                                        onVideoLongClick = { video ->
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            menuState.show {
                                                YouTubeSongMenu(
                                                    song = video,
                                                    navController = navController,
                                                    onDismiss = menuState::dismiss,
                                                )
                                            }
                                        },
                                    )
                                } else {
                                    ExpressiveYouTubeCarousel(
                                        items = section.items.distinctBy { it.id },
                                        mediaMetadata = mediaMetadata,
                                        isPlaying = isPlaying,
                                        navController = navController,
                                        playerConnection = playerConnection,
                                        menuState = menuState,
                                        haptic = haptic,
                                        scope = coroutineScope,
                                        titleColor = smartTextColor,
                                        subtitleColor = smartTextColor.copy(alpha = 0.72f),
                                    )
                                }
                            }
                        }
                    }

                    // 4. ABOUT SECTION (Photo Card + Monthly Audience + Bio)
                    val aboutDescription = artistPage?.description?.takeIf { it.isNotBlank() }
                    val aboutAudience = artistPage?.monthlyListenerCount?.takeIf { it.isNotBlank() }
                        ?: artistPage?.subscriberCountText?.takeIf { it.isNotBlank() }
                    if (aboutDescription != null || aboutAudience != null) {
                        item(key = "artist_about_section") {
                            ArtistAboutSectionCard(
                                artistName = artistName,
                                thumbnail = thumbnail,
                                audienceText = aboutAudience,
                                description = aboutDescription,
                                smartTextColor = smartTextColor,
                                onClick = {
                                    if (aboutDescription != null) showAboutSheet = true
                                },
                            )
                        }
                    }
                }
                item { Spacer(modifier = Modifier.height(100.dp)) }
            }

            // FLOATING GLASSY TOP BUTTONS (Always on top without background bar)
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .padding(top = systemBarsTopPadding),
                horizontalArrangement = Arrangement.SpaceBetween, 
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Back Button
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .shadow(elevation = 12.dp, shape = CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.25f))
                        .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                        .liquidGlass(hazeState, CircleShape)
                        .clickable { navController.navigateUp() },
                    contentAlignment = Alignment.Center
                ) { Icon(painterResource(R.drawable.arrow_back), null, tint = Color.White) }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Share Button
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .shadow(elevation = 12.dp, shape = CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.25f))
                            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                            .liquidGlass(hazeState, CircleShape)
                            .clickable {
                                val shareIntent = Intent().apply {
                                    action = Intent.ACTION_SEND; type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, artistPage?.artist?.shareLink ?: "https://music.youtube.com/channel/${viewModel.artistId}")
                                }
                                context.startActivity(Intent.createChooser(shareIntent, null))
                            },
                        contentAlignment = Alignment.Center
                    ) { Icon(painterResource(R.drawable.share), null, tint = Color.White) }
                    
                    // More Button
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .shadow(elevation = 12.dp, shape = CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.25f))
                            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                            .liquidGlass(hazeState, CircleShape)
                            .clickable {
                                menuState.show { 
                                    YouTubeArtistMenu(
                                        artist = ArtistItem(
                                            id = viewModel.artistId, 
                                            title = artistName, 
                                            thumbnail = thumbnail ?: "",
                                            shuffleEndpoint = artistPage?.artist?.shuffleEndpoint, 
                                            radioEndpoint = artistPage?.artist?.radioEndpoint
                                        ), 
                                        onDismiss = menuState::dismiss
                                    ) 
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) { Icon(painterResource(R.drawable.more_vert), null, tint = Color.White) }
                }
            }

            // EXTENDED FAB FOR LIBRARY/ONLINE
            AnimatedVisibility(
                visible = librarySongs.isNotEmpty() && libraryArtist?.artist?.isLocal != true,
                enter = scaleIn(), exit = scaleOut(),
                modifier = Modifier.align(Alignment.BottomEnd).windowInsetsPadding(LocalPlayerAwareWindowInsets.current).padding(bottom = 16.dp, end = 16.dp)
            ) {
                ExtendedFloatingActionButton(
                    text = { Text(if (showLocal) "Online" else "Library", style = MaterialTheme.typography.labelLarge) },
                    icon = { Icon(painterResource(if (showLocal) R.drawable.language else R.drawable.library_music), null, modifier = Modifier.size(24.dp)) },
                    onClick = { showLocal = !showLocal; if (!showLocal && artistPage == null) viewModel.fetchArtistsFromYTM() },
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    expanded = true
                )
            }

            SnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter).padding(LocalPlayerAwareWindowInsets.current.asPaddingValues()))

            if (showAboutSheet && !artistPage?.description.isNullOrBlank()) {
                val fullBio = artistPage?.description.orEmpty()
                ModalBottomSheet(
                    onDismissRequest = { showAboutSheet = false },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp)
                            .padding(bottom = 32.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = artistName,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                (artistPage?.monthlyListenerCount ?: artistPage?.subscriberCountText)?.let { stat ->
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = stat,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                            FilledTonalButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Artist Bio", fullBio))
                                    Toast.makeText(context, "Copied bio", Toast.LENGTH_SHORT).show()
                                },
                                shape = CircleShape,
                            ) {
                                Text("Copy", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = fullBio,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 24.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistGlossyHeader(
    artistName: String,
    statsSubtitle: String?,
    thumbnail: String?,
    artistVideoUrl: String? = null,
    isSubscribed: Boolean,
    showLocal: Boolean,
    hasSongs: Boolean,
    hasRadio: Boolean,
    hazeState: HazeState,
    solidBgColor: Color,
    smartTextColor: Color,
    smartIconColor: Color,
    navController: NavController,
    onPlayClick: () -> Unit,
    onSubscribeClick: () -> Unit,
    onRadioClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val configuration = LocalConfiguration.current
    val screenHeight = configuration.screenHeightDp.dp

    Column(modifier = modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(modifier = Modifier.fillMaxWidth().height(screenHeight * 0.6f).clipToBounds()) {
            
            // Hero Image Backdrop with perfectly smooth fade to Solid Background
            if (thumbnail != null) {
                AsyncImage(
                    model = thumbnail.resize(1000, 1000), 
                    contentDescription = null, 
                    contentScale = ContentScale.Crop, 
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (!artistVideoUrl.isNullOrBlank()) {
                CanvasArtworkPlayer(
                    primaryUrl = artistVideoUrl,
                    fallbackUrl = null,
                    isPlaying = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            
            // Deep Smooth Gradient Fade 
            Box(
                modifier = Modifier.fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.45f to Color.Transparent, 
                            0.85f to solidBgColor.copy(alpha = 0.85f),
                            1.0f to solidBgColor
                        )
                    )
            )
            
            // Center Layout matching The Weeknd photo
            Column(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Glassy Pill
                Surface(
                    shape = RoundedCornerShape(50),
                    color = smartTextColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, smartTextColor.copy(alpha = 0.24f)),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                        Icon(painterResource(R.drawable.music_note), contentDescription = null, modifier = Modifier.size(16.dp), tint = smartTextColor)
                        Spacer(Modifier.width(6.dp))
                        Text(text = stringResource(R.string.sort_by_artist), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = smartTextColor)
                    }
                }
                
                Spacer(modifier = Modifier.height(12.dp))
                
                // Huge Name
                Text(
                    text = artistName, 
                    style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.ExtraBold), 
                    color = smartTextColor, 
                    maxLines = 2, 
                    textAlign = TextAlign.Center
                )
                
                if (!statsSubtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = statsSubtitle,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = smartTextColor.copy(alpha = 0.80f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))
                
                // Button Row (Radio -> Play -> Star)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val radioInteractionSource = remember { MutableInteractionSource() }
                    val radioPressed by radioInteractionSource.collectIsPressedAsState()
                    val radioScale by animateFloatAsState(
                        targetValue = if (radioPressed) 0.90f else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                        label = "artist_radio_scale",
                    )
                    val playInteractionSource = remember { MutableInteractionSource() }
                    val playPressed by playInteractionSource.collectIsPressedAsState()
                    val playScale by animateFloatAsState(
                        targetValue = if (playPressed) 0.91f else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                        label = "artist_play_scale",
                    )
                    val subscribeInteractionSource = remember { MutableInteractionSource() }
                    val subscribePressed by subscribeInteractionSource.collectIsPressedAsState()
                    val subscribeScale by animateFloatAsState(
                        targetValue = if (subscribePressed) 0.88f else if (isSubscribed) 1.04f else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                        label = "artist_sub_scale",
                    )

                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .scale(radioScale)
                            .liquidGlass(hazeState, CircleShape)
                            .clickable(interactionSource = radioInteractionSource, indication = null, role = Role.Button, onClick = onRadioClick),
                        contentAlignment = Alignment.Center
                    ) { Icon(painterResource(R.drawable.radio), null, tint = smartIconColor, modifier = Modifier.size(24.dp)) }

                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .scale(playScale)
                            .clip(CircleShape)
                            .background(smartTextColor)
                            .clickable(interactionSource = playInteractionSource, indication = null, role = Role.Button, onClick = onPlayClick),
                        contentAlignment = Alignment.Center
                    ) {
                        val invertedColor = if (smartTextColor == Color.White) Color.Black else Color.White
                        Icon(painterResource(R.drawable.play), null, tint = invertedColor, modifier = Modifier.size(36.dp))
                    }

                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .scale(subscribeScale)
                            .liquidGlass(hazeState, CircleShape)
                            .then(
                                if (isSubscribed) Modifier.background(MaterialTheme.colorScheme.error.copy(alpha = 0.22f), CircleShape)
                                else Modifier
                            )
                            .clickable(interactionSource = subscribeInteractionSource, indication = null, role = Role.Button, onClick = onSubscribeClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painterResource(if (isSubscribed) R.drawable.favorite else R.drawable.favorite_border),
                            null,
                            tint = if (isSubscribed) MaterialTheme.colorScheme.error else smartIconColor,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistLatestReleaseCard(
    album: AlbumItem,
    releaseKind: String,
    smartTextColor: Color,
    onCardClick: () -> Unit,
    onPlayClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.975f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "latest_release_scale",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(20.dp)
                    .clip(CircleShape)
                    .background(smartTextColor),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "Latest release",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = smartTextColor,
            )
        }

        val cardShape = RoundedCornerShape(24.dp)
        Surface(
            shape = cardShape,
            color = smartTextColor.copy(alpha = 0.10f),
            border = BorderStroke(1.dp, smartTextColor.copy(alpha = 0.15f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .scale(scale)
                .clip(cardShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    onClick = onCardClick,
                ),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
            ) {
                AsyncImage(
                    model = album.thumbnail.resize(544, 544),
                    contentDescription = album.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(112.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(smartTextColor.copy(alpha = 0.08f)),
                )

                Spacer(Modifier.width(16.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 112.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = album.title,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 20.sp,
                            ),
                            color = smartTextColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (album.explicit) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = smartTextColor.copy(alpha = 0.18f),
                                ) {
                                    Text(
                                        text = "E",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 9.sp,
                                        ),
                                        color = smartTextColor,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                    )
                                }
                            }
                            val metaText = listOfNotNull(
                                releaseKind,
                                album.year?.toString(),
                            ).joinToString(" • ")
                            Text(
                                text = metaText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = smartTextColor.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    val invertedText = if (smartTextColor == Color.White) Color.Black else Color.White
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        Surface(
                            onClick = onPlayClick,
                            shape = CircleShape,
                            color = smartTextColor,
                            contentColor = invertedText,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.play),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Play",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ArtistVideosCarousel(
    videos: List<SongItem>,
    activeMediaId: String?,
    isPlaying: Boolean,
    titleColor: Color,
    subtitleColor: Color,
    onVideoClick: (Int, SongItem) -> Unit,
    onVideoLongClick: (SongItem) -> Unit,
) {
    if (videos.isEmpty()) return
    val state = rememberCarouselState { videos.size }
    val flingBehavior = CarouselDefaults.multiBrowseFlingBehavior(state)
    val videoShape = RoundedCornerShape(CarouselItemCornerRadius)

    HorizontalMultiBrowseCarousel(
        state = state,
        preferredItemWidth = 312.dp,
        itemSpacing = CarouselItemSpacing,
        flingBehavior = flingBehavior,
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(videoShape),
    ) { index ->
        val video = videos[index]
        val isActive = video.id == activeMediaId
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val pressScale by animateFloatAsState(
            targetValue = if (isPressed) 0.97f else 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
            label = "artist_video_press_scale",
        )
        val durationText = video.duration?.takeIf { it > 0 }?.let { sec ->
            val m = sec / 60
            val s = sec % 60
            "%d:%02d".format(m, s)
        }
        val subText = listOfNotNull(
            video.artists.joinToString(", ") { it.name }.takeIf { it.isNotBlank() },
            durationText,
        ).joinToString(" • ")

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .scale(pressScale)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = { onVideoClick(index, video) },
                    onLongClick = { onVideoLongClick(video) },
                ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .maskClip(videoShape)
                    .background(titleColor.copy(alpha = 0.10f)),
            ) {
                // Draw-phase 2-way Parallax Window + subtle Zoom Settle
                AsyncImage(
                    model = video.thumbnail.resize(800, 450),
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val info = carouselItemDrawInfo
                            val range = (info.maxSize - info.minSize).coerceAtLeast(1f)
                            val expand = ((info.size - info.minSize) / range).coerceIn(0f, 1f)
                            val zoom = 1.22f - (0.11f * expand)
                            val maskCenter = (info.maskRect.left + info.maskRect.right) * 0.5f
                            val boxCenter = size.width * 0.5f
                            val maxShift = ((zoom - 1f) * size.width * 0.48f).coerceAtLeast(0f)
                            val parallaxX = ((maskCenter - boxCenter) * 0.45f).coerceIn(-maxShift, maxShift)
                            scaleX = zoom
                            scaleY = zoom
                            translationX = parallaxX
                        },
                )

                // Scroll-synced bottom scrim for pill legibility (invisible on peek strips)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(76.dp)
                        .align(Alignment.BottomCenter)
                        .graphicsLayer {
                            val info = carouselItemDrawInfo
                            val range = (info.maxSize - info.minSize).coerceAtLeast(1f)
                            val expand = ((info.size - info.minSize) / range).coerceIn(0f, 1f)
                            alpha = ((expand - 0.35f) / 0.65f).coerceIn(0f, 1f)
                        }
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.68f))
                            )
                        ),
                )

                // Smart Expanding Play / Playing Pill synced directly to carousel expansion
                val pillBg = if (isActive) titleColor else Color.Black.copy(alpha = 0.72f)
                val pillFg = if (isActive) {
                    if (titleColor == Color.White) Color.Black else Color.White
                } else {
                    Color.White
                }
                val pillBorder = if (isActive) null else BorderStroke(0.8.dp, Color.White.copy(alpha = 0.24f))
                val pillLabel = when {
                    isActive && isPlaying -> "Playing"
                    isActive -> "Paused"
                    !durationText.isNullOrBlank() -> "Play • $durationText"
                    else -> "Play"
                }

                Surface(
                    shape = CircleShape,
                    color = pillBg,
                    contentColor = pillFg,
                    border = pillBorder,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .graphicsLayer {
                            val info = carouselItemDrawInfo
                            val range = (info.maxSize - info.minSize).coerceAtLeast(1f)
                            val expand = ((info.size - info.minSize) / range).coerceIn(0f, 1f)
                            val progress = ((expand - 0.50f) / 0.50f).coerceIn(0f, 1f)
                            alpha = progress
                            val pillScale = 0.76f + (0.24f * progress)
                            scaleX = pillScale
                            scaleY = pillScale
                            translationY = (1f - progress) * 14f
                        },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                    ) {
                        if (isActive && isPlaying) {
                            MiniVideoEqualizer(barColor = pillFg)
                        } else {
                            Icon(
                                painter = painterResource(if (isActive && isPlaying) R.drawable.pause else R.drawable.play),
                                contentDescription = null,
                                tint = pillFg,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Text(
                            text = pillLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = pillFg,
                            maxLines = 1,
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .carouselCaption(carouselItemDrawInfo),
            ) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (subText.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subText,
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
private fun MiniVideoEqualizer(
    barColor: Color,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "video_eq")
    val bar1 by transition.animateFloat(
        initialValue = 0.30f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "eq_bar1",
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.95f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(340), RepeatMode.Reverse),
        label = "eq_bar2",
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.90f,
        animationSpec = infiniteRepeatable(tween(500), RepeatMode.Reverse),
        label = "eq_bar3",
    )
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier.height(12.dp),
    ) {
        listOf(bar1, bar2, bar3).forEach { fraction ->
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height(12.dp * fraction)
                    .clip(CircleShape)
                    .background(barColor),
            )
        }
    }
}

@Composable
private fun ArtistAboutSectionCard(
    artistName: String,
    thumbnail: String?,
    audienceText: String?,
    description: String?,
    smartTextColor: Color,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.98f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "artist_about_scale",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(20.dp)
                    .clip(CircleShape)
                    .background(smartTextColor),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "About",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = smartTextColor,
            )
        }

        val cardShape = RoundedCornerShape(26.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(360.dp)
                .scale(scale)
                .clip(cardShape)
                .background(Color(0xFF1A1A1A))
                .border(1.dp, Color.White.copy(alpha = 0.14f), cardShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    onClick = onClick,
                ),
        ) {
            if (!thumbnail.isNullOrBlank()) {
                AsyncImage(
                    model = thumbnail.resize(1000, 1000),
                    contentDescription = artistName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.35f to Color.Black.copy(alpha = 0.25f),
                            0.68f to Color.Black.copy(alpha = 0.78f),
                            1.0f to Color.Black.copy(alpha = 0.94f),
                        )
                    ),
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(20.dp),
            ) {
                Text(
                    text = artistName,
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!audienceText.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = audienceText,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFFB8C7FF),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!description.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.88f),
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 20.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(12.dp))
                        Icon(
                            painter = painterResource(R.drawable.arrow_forward),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

