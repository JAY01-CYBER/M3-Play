/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

package com.j.m3play.ui.screens.search.suggestions

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.CarouselDefaults
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.j.m3play.LocalPlayerConnection
import com.j.m3play.R
import com.j.m3play.ui.screens.search.LottieLoadingAnimation
import com.j.m3play.ui.theme.frostedControl
import com.j.m3play.ui.utils.CarouselItemCornerRadius
import com.j.m3play.ui.utils.carouselCaption
import com.j.m3play.ui.utils.resize
import com.j.m3play.ui.utils.scrollMorphCarouselShape

@Composable
fun SuggestionsTabContent(
    navController: NavController,
    viewModel: SuggestionsViewModel = hiltViewModel(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val suggestionTracks by viewModel.suggestionTracks.collectAsState()
    val suggestionArtists by viewModel.suggestionArtists.collectAsState()
    val suggestionAlbums by viewModel.suggestionAlbums.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()

    val playerConnection = LocalPlayerConnection.current

    LaunchedEffect(Unit) {
        viewModel.refresh()
    }

    val hasAnyContent =
        !suggestionTracks.isNullOrEmpty() ||
            !suggestionArtists.isNullOrEmpty() ||
            !suggestionAlbums.isNullOrEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        if (isLoading && !hasAnyContent) {
            item(key = "suggestions_loader") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    LottieLoadingAnimation()
                }
            }
        } else if (!hasAnyContent && error != null) {
            item(key = "suggestions_error") {
                SuggestionsErrorCard(
                    message = error ?: "Unable to load YouTube Music charts",
                    onRetry = { viewModel.refresh(force = true) },
                )
            }
        }

        suggestionTracks?.takeIf { it.isNotEmpty() }?.let { tracks ->
            item(key = "ytm_top_charts") {
                TopChartsSection(
                    tracks = tracks,
                    onTrackClick = { track ->
                        viewModel.playTrack(track, playerConnection)
                    },
                    onPlayFirst = {
                        tracks.firstOrNull()?.let { first ->
                            viewModel.playTrack(first, playerConnection)
                        }
                    },
                )
            }
        }

        suggestionArtists?.takeIf { it.isNotEmpty() }?.let { artists ->
            item(key = "ytm_trending_artists") {
                TopArtistsSection(
                    artists = artists,
                    onArtistClick = { artist ->
                        viewModel.navigateToArtist(artist, navController)
                    },
                )
            }
        }

        suggestionAlbums?.takeIf { it.isNotEmpty() }?.let { albums ->
            item(key = "ytm_trending_albums") {
                TrendingAlbumsSection(
                    albums = albums,
                    onAlbumClick = { album ->
                        viewModel.navigateToAlbum(album, navController)
                    },
                )
            }
        }

        if (hasAnyContent) {
            item(key = "ytm_footer") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 28.dp, bottom = 36.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
                        border = BorderStroke(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                        ),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "YouTube Music Charts",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "•",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                            )
                            Text(
                                text = "M3Play",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestionsSectionHeader(
    title: String,
    subtitle: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(26.dp)
                .clip(CircleShape)
                .background(accentColor),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.3).sp,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
private fun TopChartsSection(
    tracks: List<SuggestionTrack>,
    onTrackClick: (SuggestionTrack) -> Unit,
    onPlayFirst: () -> Unit,
) {
    if (tracks.isEmpty()) return
    val displayTracks = tracks.take(30)
    val pageCount = (displayTracks.size + 4) / 5
    val pagerState = rememberPagerState(pageCount = { pageCount })

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 20.dp),
    ) {
        SuggestionsSectionHeader(
            title = "Top Charts",
            subtitle = "Trending now on YouTube Music",
            accentColor = MaterialTheme.colorScheme.primary,
            trailing = {
                FilledTonalButton(
                    onClick = onPlayFirst,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                    modifier = Modifier.height(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Play",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    )
                }
            },
        )

        Spacer(Modifier.height(12.dp))

        HorizontalPager(
            state = pagerState,
            verticalAlignment = Alignment.Top,
            contentPadding = PaddingValues(horizontal = 16.dp),
            pageSpacing = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(tween(280, easing = FastOutSlowInEasing)),
        ) { page ->
            val startIdx = page * 5
            val endIdx = minOf(startIdx + 5, displayTracks.size)

            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                for (i in startIdx until endIdx) {
                    val isTop = i == startIdx
                    val isBottom = i == endIdx - 1
                    val shape = when {
                        isTop && isBottom -> RoundedCornerShape(24.dp)
                        isTop -> RoundedCornerShape(
                            topStart = 24.dp,
                            topEnd = 24.dp,
                            bottomStart = 6.dp,
                            bottomEnd = 6.dp,
                        )
                        isBottom -> RoundedCornerShape(
                            topStart = 6.dp,
                            topEnd = 6.dp,
                            bottomStart = 24.dp,
                            bottomEnd = 24.dp,
                        )
                        else -> RoundedCornerShape(6.dp)
                    }
                    ChartTrackRowCard(
                        track = displayTracks[i],
                        shape = shape,
                        onClick = { onTrackClick(displayTracks[i]) },
                    )
                }
            }
        }

        if (pageCount > 1) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 4.dp),
            ) {
                repeat(pageCount) { index ->
                    val isSelected = pagerState.currentPage == index
                    val width by animateDpAsState(
                        targetValue = if (isSelected) 22.dp else 6.dp,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                        label = "chartDotWidth",
                    )
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(width)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                }
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChartTrackRowCard(
    track: SuggestionTrack,
    shape: RoundedCornerShape,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.975f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "chartRowScale",
    )

    val (rankBg, rankFg) = when (track.rank) {
        1 -> Color(0xFFFFD54F).copy(alpha = 0.22f) to Color(0xFFFFD54F)
        2 -> Color(0xFFCFD8DC).copy(alpha = 0.20f) to Color(0xFFECEFF1)
        3 -> Color(0xFFFFAB91).copy(alpha = 0.22f) to Color(0xFFFFAB91)
        else -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f) to MaterialTheme.colorScheme.primary
    }

    val thumbUrl = track.thumbnailUrl?.takeIf { it.isNotBlank() }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .frostedControl(tint = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.48f))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.16f),
                shape = shape,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = rankBg,
            modifier = Modifier.width(34.dp),
        ) {
            Text(
                text = "${track.rank}",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.2).sp,
                ),
                color = rankFg,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.padding(vertical = 5.dp),
            )
        }

        Spacer(Modifier.width(10.dp))

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        ) {
            if (thumbUrl != null) {
                AsyncImage(
                    model = thumbUrl.resize(256, 256),
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (track.explicit) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ) {
                        Text(
                            text = "E",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 9.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.width(10.dp))

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
            modifier = Modifier.size(36.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play ${track.title}",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopArtistsSection(
    artists: List<SuggestionArtist>,
    onArtistClick: (SuggestionArtist) -> Unit,
) {
    if (artists.isEmpty()) return

    val state = rememberCarouselState { artists.size }
    val flingBehavior = CarouselDefaults.multiBrowseFlingBehavior(state)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 26.dp),
    ) {
        SuggestionsSectionHeader(
            title = stringResource(R.string.trending_artists),
            subtitle = "Most played artists on YouTube Music",
            accentColor = MaterialTheme.colorScheme.secondary,
            trailing = {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TrendingUp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "Top ${artists.size}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            },
        )

        Spacer(Modifier.height(14.dp))

        HorizontalMultiBrowseCarousel(
            state = state,
            preferredItemWidth = 152.dp,
            itemSpacing = 10.dp,
            flingBehavior = flingBehavior,
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(CarouselItemCornerRadius)),
        ) { index ->
            val artist = artists[index]
            val interactionSource = remember { MutableInteractionSource() }
            val isPressed by interactionSource.collectIsPressedAsState()
            val pressScale by animateFloatAsState(
                targetValue = if (isPressed) 0.95f else 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
                label = "trending_artist_morph_scale",
            )
            val morphShape = scrollMorphCarouselShape(
                info = carouselItemDrawInfo,
                isArtist = true,
                isActive = false,
            )
            val thumbUrl = artist.thumbnailUrl?.takeIf { it.isNotBlank() }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .scale(pressScale)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = { onArtistClick(artist) },
                    ),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .maskClip(morphShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    if (thumbUrl != null) {
                        AsyncImage(
                            model = thumbUrl.resize(544, 544),
                            contentDescription = artist.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val info = carouselItemDrawInfo
                                    val range = (info.maxSize - info.minSize).coerceAtLeast(1f)
                                    val expand = ((info.size - info.minSize) / range).coerceIn(0f, 1f)
                                    val zoom = 1.18f - (0.10f * expand)
                                    val maskCenter = (info.maskRect.left + info.maskRect.right) * 0.5f
                                    val boxCenter = size.width * 0.5f
                                    val maxShift = ((zoom - 1f) * size.width * 0.45f).coerceAtLeast(0f)
                                    scaleX = zoom
                                    scaleY = zoom
                                    translationX = ((maskCenter - boxCenter) * 0.35f).coerceIn(-maxShift, maxShift)
                                },
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(40.dp),
                        )
                    }

                    // Rank pill synced to card expansion so narrow peek strips stay clean
                    Surface(
                        shape = CircleShape,
                        color = if (artist.rank <= 3) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            Color.Black.copy(alpha = 0.65f)
                        },
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 8.dp)
                            .graphicsLayer {
                                val info = carouselItemDrawInfo
                                val range = (info.maxSize - info.minSize).coerceAtLeast(1f)
                                val expand = ((info.size - info.minSize) / range).coerceIn(0f, 1f)
                                val progress = ((expand - 0.45f) / 0.55f).coerceIn(0f, 1f)
                                alpha = progress
                                scaleX = 0.8f + 0.2f * progress
                                scaleY = 0.8f + 0.2f * progress
                            },
                    ) {
                        Text(
                            text = "#${artist.rank}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 10.sp,
                            ),
                            color = if (artist.rank <= 3) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                Color.White
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .carouselCaption(carouselItemDrawInfo),
                ) {
                    Text(
                        text = artist.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Artist",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrendingAlbumsSection(
    albums: List<SuggestionAlbum>,
    onAlbumClick: (SuggestionAlbum) -> Unit,
) {
    if (albums.isEmpty()) return

    val state = rememberCarouselState { albums.size }
    val flingBehavior = CarouselDefaults.multiBrowseFlingBehavior(state)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 26.dp),
    ) {
        SuggestionsSectionHeader(
            title = stringResource(R.string.trending_albums),
            subtitle = "New & popular releases on YouTube Music",
            accentColor = MaterialTheme.colorScheme.tertiary,
        )

        Spacer(Modifier.height(14.dp))

        HorizontalMultiBrowseCarousel(
            state = state,
            preferredItemWidth = 158.dp,
            itemSpacing = 10.dp,
            flingBehavior = flingBehavior,
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(CarouselItemCornerRadius)),
        ) { index ->
            val album = albums[index]
            val interactionSource = remember { MutableInteractionSource() }
            val isPressed by interactionSource.collectIsPressedAsState()
            val pressScale by animateFloatAsState(
                targetValue = if (isPressed) 0.95f else 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
                label = "trending_album_morph_scale",
            )
            val morphShape = scrollMorphCarouselShape(
                info = carouselItemDrawInfo,
                isArtist = false,
                isActive = false,
            )
            val thumbUrl = album.thumbnailUrl?.takeIf { it.isNotBlank() }

            Column(
                horizontalAlignment = Alignment.Start,
                modifier = Modifier
                    .fillMaxWidth()
                    .scale(pressScale)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = { onAlbumClick(album) },
                    ),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .maskClip(morphShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    if (thumbUrl != null) {
                        AsyncImage(
                            model = thumbUrl.resize(544, 544),
                            contentDescription = album.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val info = carouselItemDrawInfo
                                    val range = (info.maxSize - info.minSize).coerceAtLeast(1f)
                                    val expand = ((info.size - info.minSize) / range).coerceIn(0f, 1f)
                                    val zoom = 1.18f - (0.10f * expand)
                                    val maskCenter = (info.maskRect.left + info.maskRect.right) * 0.5f
                                    val boxCenter = size.width * 0.5f
                                    val maxShift = ((zoom - 1f) * size.width * 0.45f).coerceAtLeast(0f)
                                    scaleX = zoom
                                    scaleY = zoom
                                    translationX = ((maskCenter - boxCenter) * 0.35f).coerceIn(-maxShift, maxShift)
                                },
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Album,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(38.dp),
                        )
                    }

                    // Rank badge (fades in smoothly when expanded)
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.62f),
                        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.22f)),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .graphicsLayer {
                                val info = carouselItemDrawInfo
                                val range = (info.maxSize - info.minSize).coerceAtLeast(1f)
                                val expand = ((info.size - info.minSize) / range).coerceIn(0f, 1f)
                                alpha = ((expand - 0.45f) / 0.55f).coerceIn(0f, 1f)
                            },
                    ) {
                        Text(
                            text = "#${album.rank}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 10.sp,
                            ),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }

                    album.year?.let { releaseYear ->
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.58f),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                                .graphicsLayer {
                                    val info = carouselItemDrawInfo
                                    val range = (info.maxSize - info.minSize).coerceAtLeast(1f)
                                    val expand = ((info.size - info.minSize) / range).coerceIn(0f, 1f)
                                    alpha = ((expand - 0.50f) / 0.50f).coerceIn(0f, 1f)
                                },
                        ) {
                            Text(
                                text = releaseYear.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.sp,
                                ),
                                color = Color.White.copy(alpha = 0.92f),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                Column(
                    horizontalAlignment = Alignment.Start,
                    modifier = Modifier
                        .fillMaxWidth()
                        .carouselCaption(carouselItemDrawInfo),
                ) {
                    Text(
                        text = album.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = album.artist,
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

@Composable
private fun SuggestionsErrorCard(
    message: String,
    onRetry: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 24.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            FilledTonalButton(
                onClick = onRetry,
                shape = CircleShape,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(text = "Retry", fontWeight = FontWeight.Bold)
            }
        }
    }
}
