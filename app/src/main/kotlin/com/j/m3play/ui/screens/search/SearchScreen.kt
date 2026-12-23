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
 * │  Signature: M3PLAY::UI::EXPRESSIVE::V4     │
 * ╰────────────────────────────────────────────╯
 */

package com.j.m3play.ui.screens.search

import com.j.m3play.ui.component.ExpressiveLoadingIndicator

import androidx.compose.ui.text.TextRange

import android.net.Uri

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.navigation.NavController
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.j.m3play.LocalDatabase
import com.j.m3play.LocalPlayerAwareWindowInsets
import com.j.m3play.LocalPlayerConnection
import com.j.m3play.R
import com.j.m3play.constants.*
import com.j.m3play.db.entities.SearchHistory
import com.j.m3play.ui.component.LocalMenuState
import com.j.m3play.ui.component.YouTubeGridItem
import com.j.m3play.ui.component.hazeTopBarGlass
import com.j.m3play.ui.component.hazeTopBarSource
import com.j.m3play.ui.menu.YouTubeAlbumMenu
import com.j.m3play.ui.screens.search.suggestions.SuggestionsTabContent
import com.j.m3play.utils.rememberEnumPreference
import com.j.m3play.utils.rememberPreference
import com.j.m3play.viewmodels.ExploreViewModel
import com.j.m3play.viewmodels.MoodAndGenresViewModel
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.net.URLEncoder

// Helper Composable for Lottie Loading (Accessible globally in this file and others)
@Composable
fun LottieLoadingAnimation(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        contentAlignment = Alignment.Center,
    ) {
        ExpressiveLoadingIndicator(size = 52.dp)
    }
}

val dynamicQuotesList = listOf(
    "What do you want to play?", "What are you in the mood for?", "Find your next favorite song.",
    "Start listening.", "Play something amazing.", "Pick your vibe.", "Let's find your soundtrack.",
    "Ready for some music?", "What's on repeat today?", "Your next song is waiting.",
    "Search songs, artists, albums...", "Search your favorites.", "Discover something new.",
    "Find your perfect vibe.", "Music for every mood.", "Press play.", "Hit play.",
    "Listen your way.", "Explore new sounds.", "Endless music awaits.",
    "Feeling chill?", "Need some energy?", "Late-night vibes?", "What's today's mood?",
    "Calm or chaotic?", "Happy, sad, or hyped?", "Find music for every moment.",
    "Let the music speak.", "Your mood, your music.", "Soundtrack your day.",
    "Welcome back 👋", "What's the vibe today?", "Ready to play?", "What are we listening to today?",
    "Your music, your way.", "Let's make today sound better.", "Find your favorite tracks.",
    "Play what you love.", "Start your musical journey.", "Discover. Play. Repeat.",
    "Play a song that reminds you of her ✨", "Tune out the world.", "Vibe check! What's playing?",
    "Let the beat drop."
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    navController: NavController,
    pureBlack: Boolean
) {
    val database = LocalDatabase.current
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current

    var searchSource by rememberEnumPreference(SearchSourceKey, SearchSource.ONLINE)
    var query by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    val pauseSearchHistory by rememberPreference(PauseSearchHistoryKey, defaultValue = false)

    var selectedTabIndex by rememberSaveable { mutableStateOf(1) }
    var searchActive by rememberSaveable { mutableStateOf(false) }
    var showSearchContent by remember { mutableStateOf(false) }

    val currentQuote = remember { dynamicQuotesList.random() }
    val searchHazeState = rememberHazeState()
    val screenBackground = if (pureBlack) Color.Black else MaterialTheme.colorScheme.background
    val pillBackdrop = rememberBackdrop(screenBackground)
    val liquidBlurEnabled = LocalBlurEnabled.current
    val isDarkTheme = pureBlack || isSystemInDarkTheme()
    val primaryAccent = MaterialTheme.colorScheme.primary
    val hairlineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f)

    LaunchedEffect(searchActive) {
        if (searchActive) {
            kotlinx.coroutines.delay(90)
            showSearchContent = true
        } else {
            showSearchContent = false
            keyboardController?.hide()
            focusManager.clearFocus()
        }
    }

    val searchBarHorizontalPadding by animateDpAsState(
        targetValue = if (searchActive) 0.dp else 16.dp,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "search_bar_h_pad"
    )
    val searchBarCornerRadius by animateDpAsState(
        targetValue = if (searchActive) 0.dp else 28.dp,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "search_bar_corner"
    )

    val onSearch: (String) -> Unit = remember {
        { searchQuery ->
            if (searchQuery.isNotEmpty()) {
                focusManager.clearFocus()
                navController.navigate("search/${Uri.encode(searchQuery.trim())}")
                if (!pauseSearchHistory) {
                    coroutineScope.launch(Dispatchers.IO) {
                        database.query { insert(SearchHistory(query = searchQuery)) }
                    }
                }
            }
        }
    }

    val launchVoiceSearch = rememberVoiceSearchLauncher { spoken ->
        query = TextFieldValue(spoken, TextRange(spoken.length))
        searchActive = false
        onSearch(spoken)
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (!searchActive) {
                            Modifier
                                .hazeTopBarGlass(
                                    hazeState = searchHazeState,
                                    containerColor = screenBackground,
                                    blurRadius = 30.dp
                                )
                                .drawBehind {
                                    val y = size.height - 0.5.dp.toPx()
                                    drawLine(
                                        color = hairlineColor,
                                        start = Offset(0f, y),
                                        end = Offset(size.width, y),
                                        strokeWidth = 0.5.dp.toPx()
                                    )
                                }
                                .statusBarsPadding()
                        } else {
                            Modifier.background(screenBackground)
                        }
                    )
            ) {
                // Clean Editorial Greeting Header
                AnimatedVisibility(
                    visible = !searchActive,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 10.dp)
                    ) {
                        Text(
                            text = "DISCOVER",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.4.sp
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = currentQuote,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.3).sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Sleek Pill SearchBar
                val pillSurface = if (searchActive) {
                    screenBackground
                } else if (pureBlack) {
                    Color(0xFF16181F).copy(alpha = 0.82f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f)
                }

                SearchBar(
                    windowInsets = if (searchActive) WindowInsets.statusBars else WindowInsets(0, 0, 0, 0),
                    query = query.text,
                    onQueryChange = { query = TextFieldValue(it) },
                    onSearch = {
                        onSearch(it)
                        searchActive = false
                    },
                    active = searchActive,
                    onActiveChange = { searchActive = it },
                    placeholder = {
                        Text(
                            text = if (searchSource == SearchSource.ONLINE) {
                                "Search songs, artists, albums..."
                            } else {
                                "Search downloaded & local music..."
                            },
                            style = TextStyle(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 15.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        IconButton(onClick = {
                            if (searchActive) {
                                searchActive = false
                                query = TextFieldValue("")
                            } else {
                                searchActive = true
                            }
                        }) {
                            Icon(
                                painter = painterResource(
                                    if (searchActive) R.drawable.arrow_back else R.drawable.search
                                ),
                                contentDescription = null,
                                tint = if (searchActive) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                    },
                    trailingIcon = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(end = 4.dp)
                        ) {
                            if (searchActive) {
                                Surface(
                                    onClick = {
                                        searchSource = if (searchSource == SearchSource.ONLINE) {
                                            SearchSource.LOCAL
                                        } else {
                                            SearchSource.ONLINE
                                        }
                                    },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(end = 4.dp)
                                ) {
                                    Text(
                                        text = if (searchSource == SearchSource.ONLINE) "Online" else "Local",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            if (query.text.isNotEmpty()) {
                                IconButton(onClick = { query = TextFieldValue("") }) {
                                    Icon(
                                        painter = painterResource(R.drawable.close),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            } else {
                                IconButton(onClick = { launchVoiceSearch() }) {
                                    Icon(
                                        painter = painterResource(R.drawable.mic),
                                        contentDescription = "Voice Search",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    },
                    colors = SearchBarDefaults.colors(
                        containerColor = pillSurface,
                        dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = searchBarHorizontalPadding)
                ) {
                    if (showSearchContent) {
                        when (searchSource) {
                            SearchSource.LOCAL -> LocalSearchScreen(
                                query = query.text,
                                navController = navController,
                                onDismiss = { searchActive = false },
                                pureBlack = pureBlack
                            )
                            SearchSource.ONLINE -> OnlineSearchScreen(
                                query = query.text,
                                onQueryChange = { query = it },
                                navController = navController,
                                onSearch = {
                                    onSearch(it)
                                    searchActive = false
                                },
                                onDismiss = { searchActive = false },
                                pureBlack = pureBlack
                            )
                        }
                    }
                }

                // High-Contrast Category Pills
                AnimatedVisibility(
                    visible = !searchActive,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp, bottom = 12.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val tabs = listOf(
                            Triple("Explore", Icons.Rounded.Explore, 0),
                            Triple("Suggestions", Icons.Rounded.Star, 1),
                            Triple("Albums", Icons.Rounded.Album, 2)
                        )

                        items(tabs.size) { index ->
                            val isSelected = selectedTabIndex == index
                            val item = tabs[index]
                            val interactionSource = remember { MutableInteractionSource() }
                            val isPressed by interactionSource.collectIsPressedAsState()
                            val pillScale by animateFloatAsState(
                                targetValue = if (isPressed) 0.92f else 1f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                ),
                                label = "search_tab_scale"
                            )
                            val fallbackBg by animateColorAsState(
                                targetValue = if (isSelected) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else if (pureBlack) {
                                    Color(0xFF181A20).copy(alpha = 0.78f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.68f)
                                },
                                animationSpec = tween(200),
                                label = "tab_pill_bg"
                            )
                            val pillContentColor by animateColorAsState(
                                targetValue = when {
                                    isSelected && isDarkTheme -> Color.White
                                    isSelected -> MaterialTheme.colorScheme.onSecondaryContainer
                                    isDarkTheme -> Color.White.copy(alpha = 0.86f)
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                animationSpec = tween(200),
                                label = "tab_pill_fg"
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
                                            Modifier.background(fallbackBg)
                                        }
                                    )
                                    .clickable(
                                        interactionSource = interactionSource,
                                        indication = null
                                    ) { selectedTabIndex = index }
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = item.second,
                                    contentDescription = null,
                                    tint = pillContentColor,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(7.dp))
                                Text(
                                    text = item.first,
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
        },
        containerColor = screenBackground
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(pillBackdrop)
                .hazeTopBarSource(searchHazeState)
        ) {
            if (!searchActive) {
                val bottomPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
                val tabPadding = PaddingValues(
                    top = paddingValues.calculateTopPadding() + 4.dp,
                    bottom = bottomPadding + 84.dp
                )

                when (selectedTabIndex) {
                    0 -> ExploreTabContent(navController = navController, contentPadding = tabPadding)
                    1 -> SuggestionsTabContent(navController = navController, contentPadding = tabPadding)
                    2 -> AlbumsTabContent(navController = navController, contentPadding = tabPadding)
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                focusManager.clearFocus()
                keyboardController?.hide()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}

@Composable
fun ExploreTabContent(
    navController: NavController,
    viewModel: MoodAndGenresViewModel = hiltViewModel(),
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val moodAndGenresList by viewModel.moodAndGenres.collectAsState()

    if (moodAndGenresList == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            LottieLoadingAnimation()
        }
    } else {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(
                start = 10.dp,
                top = 8.dp + contentPadding.calculateTopPadding(),
                end = 10.dp,
                bottom = 12.dp + contentPadding.calculateBottomPadding()
            ),
            modifier = Modifier.fillMaxSize()
        ) {
            items(items = moodAndGenresList!!) { item ->
                val accentColor = remember(item.title) {
                    val palette = listOf(
                        Color(0xFF6C63FF),
                        Color(0xFF00BFA6),
                        Color(0xFFFF6584),
                        Color(0xFFFFB74D),
                        Color(0xFF4FC3F7),
                        Color(0xFFBA68C8)
                    )
                    palette[kotlin.math.abs(item.title.hashCode()) % palette.size]
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(6.dp)
                        .height(64.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    accentColor.copy(alpha = 0.16f),
                                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
                                )
                            )
                        )
                        .border(
                            width = 0.8.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable {
                            navController.navigate(
                                "youtube_browse/${item.endpoint.browseId}?params=${item.endpoint.params}"
                            )
                        }
                        .padding(end = 14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(28.dp)
                            .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                            .background(accentColor)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun AlbumsTabContent(
    navController: NavController,
    viewModel: ExploreViewModel = hiltViewModel(),
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val playerConnection = LocalPlayerConnection.current
    val mediaMetadata by (playerConnection?.mediaMetadata?.collectAsState() ?: remember { mutableStateOf(null) })
    val isPlaying by (playerConnection?.isPlaying?.collectAsState() ?: remember { mutableStateOf(false) })
    val coroutineScope = rememberCoroutineScope()

    val explorePage by viewModel.explorePage.collectAsState()
    val newReleaseAlbums = explorePage?.newReleaseAlbums

    if (newReleaseAlbums == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            LottieLoadingAnimation()
        }
    } else {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 160.dp),
            contentPadding = PaddingValues(
                start = 12.dp,
                top = 8.dp + contentPadding.calculateTopPadding(),
                end = 12.dp,
                bottom = 12.dp + contentPadding.calculateBottomPadding()
            ),
            modifier = Modifier.fillMaxSize()
        ) {
            items(items = newReleaseAlbums, key = { it.id }) { album ->
                YouTubeGridItem(
                    item = album,
                    isActive = mediaMetadata?.album?.id == album.id,
                    isPlaying = isPlaying,
                    coroutineScope = coroutineScope,
                    fillMaxWidth = true,
                    modifier = Modifier.combinedClickable(
                        onClick = { navController.navigate("album/${album.id}") },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuState.show {
                                YouTubeAlbumMenu(
                                    albumItem = album,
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
