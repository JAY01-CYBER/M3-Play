/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

package com.j.m3play.ui.screens.search.suggestions

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.palette.graphics.Palette
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import com.j.m3play.LocalPlayerConnection
import com.j.m3play.R
import com.j.m3play.ui.screens.search.LottieLoadingAnimation
import com.j.m3play.ui.theme.frostedControl
import com.j.m3play.ui.utils.resize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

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
            if (!track.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = track.thumbnailUrl.resize(256, 256),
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

@Composable
fun TopArtistsSection(
    artists: List<SuggestionArtist>,
    onArtistClick: (SuggestionArtist) -> Unit,
) {
    if (artists.isEmpty()) return

    val context = LocalContext.current
    val listState = rememberLazyListState()
    val snapFlingBehavior = rememberSnapFlingBehavior(
        lazyListState = listState,
        snapPosition = SnapPosition.Start,
    )
    val fallbackGlowColor = MaterialTheme.colorScheme.primary
    val isLightTheme = MaterialTheme.colorScheme.surface.luminance() > 0.5f

    // Cache extracted artwork palette colors per thumbnail URL
    val paletteCache = remember { mutableStateMapOf<String, Color>() }

    // Spotlight index: leading card (shifts smoothly to last card when scrolled to the end)
    val focusedIndex by remember(listState, artists.size) {
        derivedStateOf {
            val info = listState.layoutInfo
            val visible = info.visibleItemsInfo
            if (visible.isEmpty()) return@derivedStateOf 0
            if (!listState.canScrollForward && visible.last().index == artists.lastIndex) {
                return@derivedStateOf artists.lastIndex
            }
            val firstSize = visible.first().size.coerceAtLeast(1)
            val targetCenter = info.viewportStartOffset + info.beforeContentPadding + (firstSize * 0.5f)
            visible.minByOrNull { item ->
                abs((item.offset + item.size * 0.5f) - targetCenter)
            }?.index ?: 0
        }
    }

    // Pre-warm palette extraction for initial visible artists + live extract focused artist
    val focusedThumb = artists.getOrNull(focusedIndex)?.thumbnailUrl?.resize(160, 160)
    LaunchedEffect(artists) {
        artists.take(4).forEach { artist ->
            val url = artist.thumbnailUrl?.resize(160, 160) ?: return@forEach
            if (!paletteCache.containsKey(url)) {
                extractPaletteGlowColor(context, url)?.let { color ->
                    paletteCache[url] = color
                }
            }
        }
    }
    LaunchedEffect(focusedThumb) {
        val url = focusedThumb ?: return@LaunchedEffect
        if (!paletteCache.containsKey(url)) {
            extractPaletteGlowColor(context, url)?.let { color ->
                paletteCache[url] = color
            }
        }
    }

    val targetGlowColor = focusedThumb?.let { paletteCache[it] } ?: fallbackGlowColor
    val animatedGlowColor by animateColorAsState(
        targetValue = targetGlowColor,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "artist_ambient_glow_color",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 26.dp),
    ) {
        SuggestionsSectionHeader(
            title = stringResource(R.string.trending_artists),
            subtitle = "Most played artists on YouTube Music",
            accentColor = animatedGlowColor,
            trailing = {
                Surface(
                    shape = CircleShape,
                    color = animatedGlowColor.copy(alpha = if (isLightTheme) 0.16f else 0.22f),
                    border = BorderStroke(1.dp, animatedGlowColor.copy(alpha = 0.32f)),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TrendingUp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "Top ${artists.size}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            },
        )

        Spacer(Modifier.height(6.dp))

        // Ambient glow halo behind the focused spotlight card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val info = listState.layoutInfo
                    val focusedItem = info.visibleItemsInfo.firstOrNull { it.index == focusedIndex }
                    val glowX = if (focusedItem != null) {
                        (focusedItem.offset + focusedItem.size * 0.5f).coerceIn(size.width * 0.16f, size.width * 0.84f)
                    } else {
                        size.width * 0.22f
                    }
                    val glowY = size.height * 0.48f
                    val glowRadius = size.height * 0.92f
                    val peakAlpha = if (isLightTheme) 0.22f else 0.36f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to animatedGlowColor.copy(alpha = peakAlpha),
                                0.48f to animatedGlowColor.copy(alpha = peakAlpha * 0.42f),
                                1.0f to Color.Transparent,
                            ),
                            center = Offset(glowX, glowY),
                            radius = glowRadius,
                        ),
                        radius = glowRadius,
                        center = Offset(glowX, glowY),
                    )
                },
        ) {
            LazyRow(
                state = listState,
                flingBehavior = snapFlingBehavior,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                itemsIndexed(
                    items = artists,
                    key = { _, artist -> "${artist.rank}_${artist.artistId ?: artist.name}" },
                ) { index, artist ->
                    val isFocused = index == focusedIndex
                    val cardGlow = artist.thumbnailUrl?.resize(160, 160)?.let { paletteCache[it] } ?: animatedGlowColor
                    ArtistShowcaseCard(
                        artist = artist,
                        isFocused = isFocused,
                        glowColor = cardGlow,
                        isLightTheme = isLightTheme,
                        onClick = { onArtistClick(artist) },
                    )
                }
            }
        }
    }
}

private suspend fun extractPaletteGlowColor(
    context: android.content.Context,
    imageUrl: String,
): Color? = runCatching {
    val request = ImageRequest.Builder(context)
        .data(imageUrl)
        .size(Size(96, 96))
        .allowHardware(false)
        .build()
    val result = context.imageLoader.execute(request)
    val bitmap = result.image?.toBitmap() ?: return null
    val palette = withContext(Dispatchers.Default) {
        Palette.from(bitmap).maximumColorCount(12).generate()
    }
    val rgb = palette.vibrantSwatch?.rgb
        ?: palette.lightVibrantSwatch?.rgb
        ?: palette.dominantSwatch?.rgb
        ?: palette.mutedSwatch?.rgb
        ?: return null
    Color(rgb)
}.getOrNull()

@Composable
private fun ArtistShowcaseCard(
    artist: SuggestionArtist,
    isFocused: Boolean,
    glowColor: Color,
    isLightTheme: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val focusProgress by animateFloatAsState(
        targetValue = if (isFocused) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "artist_focus_progress",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "artist_press_scale",
    )

    val ringBrush = when {
        isFocused -> Brush.linearGradient(
            listOf(
                glowColor,
                lerp(glowColor, Color.White, 0.35f),
            )
        )
        artist.rank == 1 -> Brush.linearGradient(listOf(Color(0xFFFFD54F), Color(0xFFFF8F00)))
        artist.rank == 2 -> Brush.linearGradient(listOf(Color(0xFFECEFF1), Color(0xFF90A4AE)))
        artist.rank == 3 -> Brush.linearGradient(listOf(Color(0xFFFFCCBC), Color(0xFFD84315)))
        else -> Brush.linearGradient(
            listOf(
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.15f),
            )
        )
    }

    val baseSurface = MaterialTheme.colorScheme.surfaceContainerLow
    val cardContainerColor = lerp(
        baseSurface.copy(alpha = 0.88f),
        lerp(baseSurface, glowColor, if (isLightTheme) 0.14f else 0.20f),
        focusProgress,
    )
    val cardBorderColor = lerp(
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f),
        glowColor.copy(alpha = 0.72f),
        focusProgress,
    )

    val cardShape = RoundedCornerShape(26.dp)

    Surface(
        shape = cardShape,
        color = cardContainerColor,
        border = BorderStroke(
            width = (1f + 0.6f * focusProgress).dp,
            color = cardBorderColor,
        ),
        shadowElevation = (2f + 10f * focusProgress).dp,
        modifier = Modifier
            .width(132.dp)
            .graphicsLayer {
                val combinedScale = (0.95f + 0.08f * focusProgress) * pressScale
                scaleX = combinedScale
                scaleY = combinedScale
                translationY = -4.dp.toPx() * focusProgress
            }
            .clip(cardShape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 13.dp),
        ) {
            Box(
                contentAlignment = Alignment.BottomCenter,
                modifier = Modifier.drawBehind {
                    if (focusProgress > 0.01f) {
                        val haloRadius = size.minDimension * 0.72f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    glowColor.copy(alpha = (if (isLightTheme) 0.30f else 0.45f) * focusProgress),
                                    Color.Transparent,
                                ),
                                radius = haloRadius,
                            ),
                            radius = haloRadius,
                        )
                    }
                },
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(96.dp)
                        .clip(CircleShape)
                        .border(
                            width = if (isFocused || artist.rank <= 3) 2.4.dp else 1.2.dp,
                            brush = ringBrush,
                            shape = CircleShape,
                        )
                        .padding(3.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                ) {
                    if (!artist.thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = artist.thumbnailUrl.resize(360, 360),
                            contentDescription = artist.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }

                val badgeBg = when {
                    isFocused -> glowColor
                    artist.rank <= 3 -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.secondaryContainer
                }
                val badgeFg = when {
                    isFocused -> if (glowColor.luminance() > 0.5f) Color.Black else Color.White
                    artist.rank <= 3 -> MaterialTheme.colorScheme.onPrimary
                    else -> MaterialTheme.colorScheme.onSecondaryContainer
                }

                Surface(
                    shape = CircleShape,
                    color = badgeBg,
                    shadowElevation = 4.dp,
                    modifier = Modifier.offset(y = 6.dp),
                ) {
                    Text(
                        text = "#${artist.rank}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 10.sp,
                        ),
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp),
                    )
                }
            }

            Spacer(Modifier.height(13.dp))

            Text(
                text = artist.name,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = "Artist",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun TrendingAlbumsSection(
    albums: List<SuggestionAlbum>,
    onAlbumClick: (SuggestionAlbum) -> Unit,
) {
    if (albums.isEmpty()) return

    val listState = rememberLazyListState()
    val snapFlingBehavior = rememberSnapFlingBehavior(
        lazyListState = listState,
        snapPosition = SnapPosition.Start,
    )
    val scope = rememberCoroutineScope()

    // Kinetic 3D tilt angle driven by real-time scroll velocity + bouncy spring return
    var rawTiltDegrees by remember { mutableFloatStateOf(0f) }
    var settleJob by remember { mutableStateOf<Job?>(null) }

    val animatedTiltState = animateFloatAsState(
        targetValue = rawTiltDegrees,
        animationSpec = spring(
            dampingRatio = if (rawTiltDegrees == 0f) Spring.DampingRatioMediumBouncy else Spring.DampingRatioNoBouncy,
            stiffness = if (rawTiltDegrees == 0f) Spring.StiffnessMediumLow else Spring.StiffnessMedium,
        ),
        label = "album_kinetic_3d_tilt",
    )

    LaunchedEffect(listState.isScrollInProgress) {
        if (!listState.isScrollInProgress) {
            settleJob?.cancel()
            rawTiltDegrees = 0f
        }
    }

    val kineticScrollConnection = remember(scope) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (abs(consumed.x) > 0.5f) {
                    val velocityTilt = (consumed.x * 0.26f).coerceIn(-15f, 15f)
                    rawTiltDegrees = (rawTiltDegrees * 0.55f + velocityTilt * 0.45f).coerceIn(-15f, 15f)
                    settleJob?.cancel()
                    settleJob = scope.launch {
                        delay(80L)
                        rawTiltDegrees = 0f
                    }
                }
                return Offset.Zero
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp),
    ) {
        SuggestionsSectionHeader(
            title = stringResource(R.string.trending_albums),
            subtitle = "New & popular releases on YouTube Music",
            accentColor = MaterialTheme.colorScheme.tertiary,
        )

        Spacer(Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .nestedScroll(kineticScrollConnection),
        ) {
            LazyRow(
                state = listState,
                flingBehavior = snapFlingBehavior,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                itemsIndexed(
                    items = albums,
                    key = { _, album -> "${album.rank}_${album.browseId}" },
                ) { index, album ->
                    AlbumShowcaseCard(
                        album = album,
                        index = index,
                        listState = listState,
                        tiltProvider = { animatedTiltState.value },
                        onClick = { onAlbumClick(album) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AlbumShowcaseCard(
    album: SuggestionAlbum,
    index: Int,
    listState: LazyListState,
    tiltProvider: () -> Float,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "albumCardScale",
    )

    val cardShape = RoundedCornerShape(22.dp)

    Surface(
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f),
        ),
        shadowElevation = 4.dp,
        modifier = Modifier
            .width(156.dp)
            .graphicsLayer {
                cameraDistance = 14f * density
                val kineticTilt = tiltProvider()
                val info = listState.layoutInfo
                val itemInfo = info.visibleItemsInfo.firstOrNull { it.index == index }
                val positionalTilt = if (itemInfo != null && info.viewportSize.width > 0) {
                    val viewportCenter = info.viewportSize.width * 0.5f
                    val itemCenter = itemInfo.offset + itemInfo.size * 0.5f
                    val norm = ((itemCenter - viewportCenter) / viewportCenter).coerceIn(-1f, 1f)
                    -norm * 4.5f
                } else {
                    0f
                }
                val totalTilt = (kineticTilt + positionalTilt).coerceIn(-18f, 18f)
                rotationY = totalTilt
                val depthScale = (1f - (abs(totalTilt) * 0.0042f)) * pressScale
                scaleX = depthScale
                scaleY = depthScale
            }
            .clip(cardShape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            ) {
                if (!album.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = album.thumbnailUrl.resize(544, 544),
                        contentDescription = album.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val tilt = tiltProvider()
                                scaleX = 1.08f
                                scaleY = 1.08f
                                translationX = (-tilt * 0.65f).coerceIn(-10f, 10f)
                            },
                    )
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Album,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }

                // Dynamic kinetic specular highlight sweeping across the cover during 3D tilt
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val tilt = tiltProvider()
                            alpha = (abs(tilt) / 14f).coerceIn(0f, 1f) * 0.32f
                            translationX = tilt * 4.5f
                        }
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.65f),
                                    Color.Transparent,
                                )
                            )
                        ),
                )

                // Subtle bottom scrim for crisp badge contrast
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f))
                            )
                        ),
                )

                // Glass Rank Badge
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.62f),
                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.22f)),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(7.dp),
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

                // Optional Year Pill
                album.year?.let { releaseYear ->
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.58f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(7.dp),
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

            Spacer(Modifier.height(10.dp))

            Text(
                text = album.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = album.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp),
            )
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
