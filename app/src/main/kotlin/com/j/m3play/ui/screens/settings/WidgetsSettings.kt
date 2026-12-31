/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.ui.screens.settings

import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon as AndroidIcon
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.j.m3play.LocalPlayerAwareWindowInsets
import com.j.m3play.LocalPlayerConnection
import com.j.m3play.R
import com.j.m3play.ui.component.EnumDialog
import com.j.m3play.ui.component.IconButton
import com.j.m3play.ui.component.Material3SettingsGroup
import com.j.m3play.ui.component.Material3SettingsItem
import com.j.m3play.ui.component.hazeGlassTopBarColors
import com.j.m3play.ui.component.hazeTopBarGlass
import com.j.m3play.ui.component.hazeTopBarSource
import com.j.m3play.ui.utils.backToMain
import com.j.m3play.widget.AppThemeColorsSnapshot
import com.j.m3play.widget.M3ExpressiveWidgetReceiver
import com.j.m3play.widget.M3MusicWidgetReceiver
import com.j.m3play.widget.M3PlayWidgetManager
import com.j.m3play.widget.M3PlayWidgetReceiver
import com.j.m3play.widget.M3PlaylistWidgetReceiver
import com.j.m3play.widget.M3RecognitionTileService
import com.j.m3play.widget.M3RecognitionWidgetReceiver
import com.j.m3play.widget.M3VinylWidgetReceiver
import com.j.m3play.widget.WIDGET_CUSTOM_COLOR_SWATCHES
import com.j.m3play.widget.WidgetArtworkShape
import com.j.m3play.widget.WidgetColorResolver
import com.j.m3play.widget.WidgetConfig
import com.j.m3play.widget.WidgetPreferences
import com.j.m3play.widget.WidgetStyle
import com.j.m3play.widget.WidgetThemeMode
import com.j.m3play.widget.WidgetType
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
private fun SyncAppThemeToWidgets(): AppThemeColorsSnapshot {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val snapshot = remember(cs) {
        AppThemeColorsSnapshot(
            bg = cs.surfaceContainerHighest.toArgb(),
            card = cs.surfaceContainerHigh.toArgb(),
            title = cs.onSurface.toArgb(),
            subtitle = cs.onSurfaceVariant.toArgb(),
            accent = cs.primary.toArgb(),
            onAccent = cs.onPrimary.toArgb(),
            isDark = cs.surface.luminance() < 0.5f,
        )
    }
    LaunchedEffect(snapshot) {
        WidgetPreferences.syncAppTheme(context, snapshot)
    }
    return snapshot
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetsSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val context = LocalContext.current
    SyncAppThemeToWidgets()
    LaunchedEffect(Unit) { WidgetPreferences.get(context) }
    val config by WidgetPreferences.config.collectAsState()

    val topBarHazeState = rememberHazeState()
    val appWidgetManager = remember(context) { AppWidgetManager.getInstance(context) }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                modifier = Modifier.hazeTopBarGlass(topBarHazeState),
                colors = hazeGlassTopBarColors(),
                title = { Text("Widgets", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(
                        onClick = navController::navigateUp,
                        onLongClick = navController::backToMain,
                    ) {
                        Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        val navInsets = LocalPlayerAwareWindowInsets.current
            .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            .asPaddingValues()

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .hazeTopBarSource(topBarHazeState),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = navInsets.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Material3SettingsGroup(
                    title = "Home screen widgets",
                    items = WidgetType.entries.map { type ->
                        val style = config.styleFor(type)
                        val activeCount = remember(type, appWidgetManager) {
                            runCatching {
                                appWidgetManager.getAppWidgetIds(ComponentName(context, widgetReceiverFor(type))).size
                            }.getOrDefault(0)
                        }
                        Material3SettingsItem(
                            icon = painterResource(widgetIconFor(type)),
                            title = { Text(type.title) },
                            description = {
                                val badge = if (activeCount > 0) " • $activeCount active" else ""
                                Text("${style.themeMode.label} (${type.sizeLabel}$badge)")
                            },
                            onClick = { navController.navigate("settings/widgets/${type.routeId}") },
                        )
                    },
                )
            }

            item {
                Material3SettingsGroup(
                    title = "Quick Settings Tile",
                    items = listOf(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.mic),
                            title = { Text("Add Identify Song tile") },
                            description = { Text("Pin a 1-tap Song Recognition button to your notification Quick Settings panel") },
                            onClick = { requestAddRecognitionTile(context) },
                        ),
                    ),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetDetailSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    widgetTypeId: String,
) {
    val context = LocalContext.current
    val appThemeSnapshot = SyncAppThemeToWidgets()
    val widgetType = remember(widgetTypeId) { WidgetType.fromRoute(widgetTypeId) }
    LaunchedEffect(Unit) { WidgetPreferences.get(context) }
    val config by WidgetPreferences.config.collectAsState()
    val style = config.styleFor(widgetType)
    val widgetSnapshot by M3PlayWidgetManager.snapshot.collectAsState()

    val playerConnection = LocalPlayerConnection.current
    val mediaMetadata by (playerConnection?.mediaMetadata?.collectAsState() ?: remember { mutableStateOf(null) })
    val isPlaying by (playerConnection?.isPlaying?.collectAsState() ?: remember { mutableStateOf(false) })

    val previewTitle = mediaMetadata?.title?.takeIf { it.isNotBlank() } ?: widgetSnapshot.title
    val previewArtist = mediaMetadata?.artists?.joinToString(", ") { it.name }?.takeIf { it.isNotBlank() } ?: widgetSnapshot.artist
    val previewArtwork = mediaMetadata?.thumbnailUrl ?: widgetSnapshot.artworkUri
    val previewLiked = widgetSnapshot.isLiked

    val managerSeedPair by M3PlayWidgetManager.artworkSeed.collectAsState()
    var localSeed by remember(previewArtwork) { mutableStateOf<Int?>(null) }
    val sharedArtworkSeed = if (managerSeedPair.first == previewArtwork && managerSeedPair.second != null) {
        managerSeedPair.second
    } else {
        localSeed
    }

    LaunchedEffect(previewArtwork, managerSeedPair) {
        if (previewArtwork.isNullOrBlank()) {
            localSeed = null
            return@LaunchedEffect
        }
        if (managerSeedPair.first == previewArtwork && managerSeedPair.second != null) {
            localSeed = managerSeedPair.second
            return@LaunchedEffect
        }
        val computed = withContext(Dispatchers.IO) {
            runCatching {
                val req = ImageRequest.Builder(context)
                    .data(previewArtwork)
                    .size(256, 256)
                    .allowHardware(false)
                    .build()
                val bmp = context.imageLoader.execute(req).image?.toBitmap()
                bmp?.let { M3PlayWidgetManager.extractSeedColor(it) }
            }.getOrNull()
        }
        localSeed = computed
        M3PlayWidgetManager.cacheExternalSeed(previewArtwork, computed)
    }

    var showThemeDialog by rememberSaveable { mutableStateOf(false) }
    var showShapeDialog by rememberSaveable { mutableStateOf(false) }

    if (showThemeDialog) {
        EnumDialog(
            onDismiss = { showThemeDialog = false },
            onSelect = { mode ->
                WidgetPreferences.updateStyle(context, widgetType) { it.copy(themeMode = mode) }
                showThemeDialog = false
            },
            title = "${widgetType.title} theme",
            current = style.themeMode,
            values = WidgetThemeMode.entries,
            valueText = { it.label },
            valueDescription = { it.subtitle },
        )
    }

    if (showShapeDialog) {
        EnumDialog(
            onDismiss = { showShapeDialog = false },
            onSelect = { shape ->
                WidgetPreferences.updateStyle(context, widgetType) { it.copy(artworkShape = shape) }
                showShapeDialog = false
            },
            title = "Artwork shape",
            current = style.artworkShape,
            values = WidgetArtworkShape.entries,
            valueText = { it.label },
        )
    }

    val topBarHazeState = rememberHazeState()

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                modifier = Modifier.hazeTopBarGlass(topBarHazeState),
                colors = hazeGlassTopBarColors(),
                title = { Text(widgetType.title, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(
                        onClick = navController::navigateUp,
                        onLongClick = navController::backToMain,
                    ) {
                        Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        val navInsets = LocalPlayerAwareWindowInsets.current
            .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            .asPaddingValues()

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .hazeTopBarSource(topBarHazeState),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = navInsets.calculateBottomPadding() + 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                WidgetPreviewStage(
                    widgetType = widgetType,
                    config = config,
                    style = style,
                    artworkSeed = sharedArtworkSeed,
                    appTheme = appThemeSnapshot,
                    title = previewTitle,
                    artist = previewArtist,
                    artworkUrl = previewArtwork,
                    isPlaying = isPlaying,
                    isLiked = previewLiked,
                    onPinClick = { pinWidgetToHome(context, widgetType) },
                    onTileClick = if (widgetType == WidgetType.RECOGNITION) {
                        { requestAddRecognitionTile(context) }
                    } else null,
                )
            }

            item {
                Material3SettingsGroup(
                    title = "Buttons & details",
                    items = buildPerWidgetToggleItems(context, widgetType, config),
                )
            }

            // Per-Widget Independent Color & Style
            item {
                Material3SettingsGroup(
                    title = "Style for this widget",
                    items = buildList {
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.palette),
                                title = { Text("Color theme") },
                                description = { Text("${style.themeMode.label} • ${style.themeMode.subtitle}") },
                                onClick = { showThemeDialog = true },
                            ),
                        )
                        if (style.themeMode == WidgetThemeMode.CUSTOM) {
                            add(
                                toggleItem(
                                    R.drawable.dark_mode,
                                    "Dark card tone",
                                    "Switch custom color between deep dark and soft pastel card",
                                    style.customDarkCard,
                                ) { dark ->
                                    WidgetPreferences.updateStyle(context, widgetType) { it.copy(customDarkCard = dark) }
                                },
                            )
                        }
                        if (widgetType != WidgetType.RECOGNITION && widgetType != WidgetType.TURNTABLE) {
                            add(
                                Material3SettingsItem(
                                    icon = painterResource(R.drawable.album),
                                    title = { Text("Artwork shape") },
                                    description = { Text(style.artworkShape.label) },
                                    onClick = { showShapeDialog = true },
                                ),
                            )
                        }
                    },
                )
            }

            // 12 Custom Color Swatches Picker
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(vertical = 16.dp)) {
                        Text(
                            text = "Custom color swatches",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                        Text(
                            text = "Tap any color to give ${widgetType.title} its own custom palette",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(WIDGET_CUSTOM_COLOR_SWATCHES) { argb ->
                                val selected = style.themeMode == WidgetThemeMode.CUSTOM && style.customColorArgb == argb
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                        .then(
                                            if (selected) {
                                                Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                            } else {
                                                Modifier.border(1.dp, Color.Black.copy(alpha = 0.15f), CircleShape)
                                            },
                                        )
                                        .clickable {
                                            WidgetPreferences.updateStyle(context, widgetType) {
                                                it.copy(
                                                    themeMode = WidgetThemeMode.CUSTOM,
                                                    customColorArgb = argb,
                                                )
                                            }
                                        },
                                )
                            }
                        }
                    }
                }
            }

            // Per-Widget Opacity Slider
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Background opacity",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "${(style.backgroundOpacity * 100f).roundToInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Slider(
                            value = style.backgroundOpacity,
                            onValueChange = { value ->
                                WidgetPreferences.updateStyle(context, widgetType) { it.copy(backgroundOpacity = value) }
                            },
                            valueRange = 0.45f..1f,
                        )
                    }
                }
            }

            // Quick Actions: Apply to All & Reset
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            WidgetPreferences.applyStyleToAll(context, style)
                            Toast.makeText(context, "Style applied to all widgets", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f),
                        shape = CircleShape,
                    ) {
                        Text("Apply to all", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            WidgetPreferences.resetWidget(context, widgetType)
                            Toast.makeText(context, "${widgetType.title} reset to default", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f),
                        shape = CircleShape,
                    ) {
                        Text("Reset widget", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun buildPerWidgetToggleItems(
    context: Context,
    type: WidgetType,
    c: WidgetConfig,
): List<Material3SettingsItem> = when (type) {
    WidgetType.MUSIC_PLAYER -> listOf(
        toggleItem(R.drawable.album, "Show album artwork", "Display track cover inside the widget", c.musicShowArtwork) { v ->
            WidgetPreferences.update(context) { it.copy(musicShowArtwork = v) }
        },
        toggleItem(R.drawable.artist, "Show artist name", "Show artist below the song title", c.musicShowArtist) { v ->
            WidgetPreferences.update(context) { it.copy(musicShowArtist = v) }
        },
        toggleItem(R.drawable.tune, "Show progress bar", "Display song playback progress", c.musicShowProgress) { v ->
            WidgetPreferences.update(context) { it.copy(musicShowProgress = v) }
        },
        toggleItem(R.drawable.skip_next, "Previous & Next buttons", "Show track skip controls beside Play", c.musicShowSkipButtons) { v ->
            WidgetPreferences.update(context) { it.copy(musicShowSkipButtons = v) }
        },
        toggleItem(R.drawable.widget_ic_heart_outline, "Like button", "Quick favorite toggle directly on the widget", c.musicShowLikeButton) { v ->
            WidgetPreferences.update(context) { it.copy(musicShowLikeButton = v) }
        },
    )

    WidgetType.MINI_PLAYER -> listOf(
        toggleItem(R.drawable.album, "Show album artwork", "Display track cover on the left", c.miniShowArtwork) { v ->
            WidgetPreferences.update(context) { it.copy(miniShowArtwork = v) }
        },
        toggleItem(R.drawable.artist, "Show artist name", "Display artist under the track title", c.miniShowArtist) { v ->
            WidgetPreferences.update(context) { it.copy(miniShowArtist = v) }
        },
        toggleItem(R.drawable.skip_next, "Previous & Next buttons", "Show skip controls beside Play/Pause", c.miniShowSkipButtons) { v ->
            WidgetPreferences.update(context) { it.copy(miniShowSkipButtons = v) }
        },
        toggleItem(R.drawable.widget_ic_heart_outline, "Like button", "Add a favorite heart button to the pill", c.miniShowLikeButton) { v ->
            WidgetPreferences.update(context) { it.copy(miniShowLikeButton = v) }
        },
    )

    WidgetType.EXPRESSIVE_PLAYER -> listOf(
        toggleItem(R.drawable.motion_photos_on, "Scalloped Cookie artwork", "Use Material 3 Expressive 12-sided scalloped cover", c.expressiveScallopedArt) { v ->
            WidgetPreferences.update(context) { it.copy(expressiveScallopedArt = v) }
        },
        toggleItem(R.drawable.music_note, "Show track title", "Display the current song name above controls", c.expressiveShowTitle) { v ->
            WidgetPreferences.update(context) { it.copy(expressiveShowTitle = v) }
        },
        toggleItem(R.drawable.skip_next, "Previous & Next buttons", "Show skip controls beside the Play pill", c.expressiveShowSkipButtons) { v ->
            WidgetPreferences.update(context) { it.copy(expressiveShowSkipButtons = v) }
        },
        toggleItem(R.drawable.widget_ic_heart_outline, "Like button", "Floating favorite button in the top corner", c.expressiveShowLikeButton) { v ->
            WidgetPreferences.update(context) { it.copy(expressiveShowLikeButton = v) }
        },
    )

    WidgetType.TURNTABLE -> listOf(
        toggleItem(R.drawable.album, "Vinyl grooves & spindle", "Draw classic vinyl grooves and center ring over cover", c.turntableVinylGrooves) { v ->
            WidgetPreferences.update(context) { it.copy(turntableVinylGrooves = v) }
        },
        toggleItem(R.drawable.music_note, "Show track title", "Show song title at the top of the turntable", c.turntableShowTitle) { v ->
            WidgetPreferences.update(context) { it.copy(turntableShowTitle = v) }
        },
        toggleItem(R.drawable.skip_next, "Previous & Next buttons", "Show bottom-left and bottom-right skip buttons", c.turntableShowSkipButtons) { v ->
            WidgetPreferences.update(context) { it.copy(turntableShowSkipButtons = v) }
        },
        toggleItem(R.drawable.widget_ic_heart_outline, "Like button", "Quick heart button in the top-right corner", c.turntableShowLikeButton) { v ->
            WidgetPreferences.update(context) { it.copy(turntableShowLikeButton = v) }
        },
    )

    WidgetType.PLAYLISTS -> listOf(
        toggleItem(R.drawable.play, "Mini-player header", "Show currently playing track & controls at the top", c.playlistsShowHeader) { v ->
            WidgetPreferences.update(context) { it.copy(playlistsShowHeader = v) }
        },
        toggleItem(R.drawable.widget_ic_heart_outline, "Include Liked Songs", "Pin Liked Songs as the first shortcut card", c.playlistsIncludeLiked) { v ->
            WidgetPreferences.update(context) { it.copy(playlistsIncludeLiked = v) }
        },
        toggleItem(R.drawable.queue_music, "Show song counts", "Display track count under each playlist name", c.playlistsShowSongCount) { v ->
            WidgetPreferences.update(context) { it.copy(playlistsShowSongCount = v) }
        },
    )

    WidgetType.RECOGNITION -> listOf(
        toggleItem(R.drawable.mic, "Show subtitle", "Display "Tap to listen" helper text under the mic", c.recognitionShowSubtitle) { v ->
            WidgetPreferences.update(context) { it.copy(recognitionShowSubtitle = v) }
        },
    )
}

@Composable
private fun toggleItem(
    iconRes: Int,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
): Material3SettingsItem = Material3SettingsItem(
    icon = painterResource(iconRes),
    title = { Text(title) },
    description = { Text(subtitle) },
    trailingContent = {
        SettingsSwitch(checked = checked, onCheckedChange = onCheckedChange)
    },
    onClick = { onCheckedChange(!checked) },
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WidgetPreviewStage(
    widgetType: WidgetType,
    config: WidgetConfig,
    style: WidgetStyle,
    artworkSeed: Int?,
    appTheme: AppThemeColorsSnapshot,
    title: String,
    artist: String,
    artworkUrl: String?,
    isPlaying: Boolean,
    isLiked: Boolean,
    onPinClick: () -> Unit,
    onTileClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val resolved = remember(style, artworkSeed, appTheme) {
        WidgetColorResolver.resolve(context, style, artworkSeed, appTheme)
    }

    val cardBg = Color(resolved.backgroundRgb).copy(alpha = resolved.bgAlphaInt / 255f)
    val subCardBg = Color(resolved.cardRgb).copy(alpha = resolved.cardAlphaInt / 255f)
    val onBg = Color(resolved.titleColor)
    val subOnBg = Color(resolved.subtitleColor)
    val accent = Color(resolved.accentRgb)
    val onAccent = Color(resolved.onAccentColor)
    val btnBg = Color(resolved.buttonSurfaceRgb).copy(alpha = resolved.buttonSurfaceAlphaInt / 255f)
    val btnIcon = Color(resolved.buttonIconColor)
    val likeColor = if (isLiked) Color(resolved.likeActiveColor) else btnIcon
    val heartIcon = if (isLiked) R.drawable.widget_ic_heart_filled else R.drawable.widget_ic_heart_outline
    val progressTrack = Color(resolved.progressTrackColor)

    val artShape: Shape = when (style.artworkShape) {
        WidgetArtworkShape.ROUNDED -> RoundedCornerShape(14.dp)
        WidgetArtworkShape.COOKIE12 -> MaterialShapes.Cookie12Sided.toShape()
        WidgetArtworkShape.CIRCLE -> CircleShape
    }
    val playIcon = if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                    ),
                ),
            )
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "LIVE PREVIEW • ${widgetType.sizeLabel}",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
        )
        Spacer(Modifier.height(14.dp))

        when (widgetType) {
            WidgetType.MUSIC_PLAYER -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(cardBg)
                        .padding(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (config.musicShowArtwork) {
                            PreviewArt(artworkUrl, artShape, 54.dp)
                            Spacer(Modifier.width(10.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, color = onBg, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (config.musicShowArtist) {
                                Text(artist, color = subOnBg, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (config.musicShowLikeButton) {
                            PreviewCircleButton(heartIcon, btnBg, likeColor, 36.dp)
                        }
                    }
                    if (config.musicShowProgress) {
                        Spacer(Modifier.height(9.dp))
                        LinearProgressIndicator(
                            progress = { 0.42f },
                            color = accent,
                            trackColor = progressTrack,
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (config.musicShowSkipButtons) {
                            PreviewCircleButton(R.drawable.skip_previous, btnBg, btnIcon, 38.dp)
                            Spacer(Modifier.width(12.dp))
                        }
                        Box(
                            modifier = Modifier
                                .width(74.dp)
                                .height(40.dp)
                                .clip(CircleShape)
                                .background(accent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(painterResource(playIcon), null, tint = onAccent, modifier = Modifier.size(22.dp))
                        }
                        if (config.musicShowSkipButtons) {
                            Spacer(Modifier.width(12.dp))
                            PreviewCircleButton(R.drawable.skip_next, btnBg, btnIcon, 38.dp)
                        }
                    }
                }
            }

            WidgetType.MINI_PLAYER -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(cardBg)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (config.miniShowArtwork) {
                        PreviewArt(artworkUrl, artShape, 44.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, color = onBg, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (config.miniShowArtist) {
                            Text(artist, color = subOnBg, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (config.miniShowLikeButton) {
                        Icon(painterResource(heartIcon), null, tint = likeColor, modifier = Modifier.padding(horizontal = 4.dp).size(18.dp))
                    }
                    if (config.miniShowSkipButtons) {
                        Icon(painterResource(R.drawable.skip_previous), null, tint = btnIcon, modifier = Modifier.padding(horizontal = 4.dp).size(20.dp))
                    }
                    PreviewCircleButton(playIcon, accent, onAccent, 38.dp)
                    if (config.miniShowSkipButtons) {
                        Icon(painterResource(R.drawable.skip_next), null, tint = btnIcon, modifier = Modifier.padding(horizontal = 4.dp).size(20.dp))
                    }
                }
            }

            WidgetType.EXPRESSIVE_PLAYER -> {
                val expShape = if (config.expressiveScallopedArt) MaterialShapes.Cookie12Sided.toShape() else artShape
                Column(
                    modifier = Modifier
                        .size(164.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(cardBg)
                        .padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        PreviewArt(artworkUrl, expShape, 74.dp, modifier = Modifier.align(Alignment.Center))
                        if (config.expressiveShowLikeButton) {
                            PreviewCircleButton(
                                heartIcon,
                                btnBg,
                                likeColor,
                                28.dp,
                                modifier = Modifier.align(Alignment.TopEnd),
                            )
                        }
                    }
                    if (config.expressiveShowTitle) {
                        Text(title, color = onBg, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(4.dp))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (config.expressiveShowSkipButtons) {
                            PreviewCircleButton(R.drawable.skip_previous, btnBg, btnIcon, 32.dp)
                        }
                        Box(
                            modifier = Modifier.width(48.dp).height(36.dp).clip(CircleShape).background(accent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(painterResource(playIcon), null, tint = onAccent, modifier = Modifier.size(20.dp))
                        }
                        if (config.expressiveShowSkipButtons) {
                            PreviewCircleButton(R.drawable.skip_next, btnBg, btnIcon, 32.dp)
                        }
                    }
                }
            }

            WidgetType.TURNTABLE -> {
                Column(
                    modifier = Modifier
                        .size(164.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(cardBg)
                        .padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(28.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (config.turntableShowTitle) title else "",
                            color = onBg,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 6.dp),
                        )
                        if (config.turntableShowLikeButton) {
                            PreviewCircleButton(heartIcon, btnBg, likeColor, 28.dp)
                        }
                    }
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Box(modifier = Modifier.size(76.dp)) {
                            PreviewArt(artworkUrl, CircleShape, 76.dp)
                            if (config.turntableVinylGrooves) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                                )
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .align(Alignment.Center)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.72f))
                                        .border(1.5.dp, Color.White.copy(alpha = 0.6f), CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(Color.White))
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().height(38.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (config.turntableShowSkipButtons) {
                            PreviewCircleButton(R.drawable.skip_previous, btnBg, btnIcon, 32.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        PreviewCircleButton(playIcon, accent, onAccent, 38.dp)
                        if (config.turntableShowSkipButtons) {
                            Spacer(Modifier.width(8.dp))
                            PreviewCircleButton(R.drawable.skip_next, btnBg, btnIcon, 32.dp)
                        }
                    }
                }
            }

            WidgetType.PLAYLISTS -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(cardBg)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (config.playlistsShowHeader) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PreviewArt(artworkUrl, artShape, 40.dp)
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(title, color = onBg, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(artist, color = subOnBg, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            PreviewCircleButton(playIcon, accent, onAccent, 36.dp)
                            Spacer(Modifier.width(4.dp))
                            Icon(painterResource(R.drawable.skip_next), null, tint = btnIcon, modifier = Modifier.size(20.dp))
                        }
                    }
                    val cards = buildList {
                        if (config.playlistsIncludeLiked) add("Liked Songs" to "48 songs")
                        add("Chill Vibes" to "26 songs")
                        add("Late Night" to "19 songs")
                        add("Quick Mix" to "Shuffle library")
                    }.take(4)

                    for (row in 0 until 2) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (col in 0 until 2) {
                                val (cTitle, cSub) = cards[row * 2 + col]
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(subCardBg)
                                        .padding(7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(accent.copy(alpha = 0.20f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            painterResource(if (cTitle == "Liked Songs") R.drawable.widget_ic_heart_filled else R.drawable.playlist_play),
                                            null,
                                            tint = if (cTitle == "Liked Songs") Color(resolved.likeActiveColor) else onBg,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Spacer(Modifier.width(7.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(cTitle, color = onBg, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (config.playlistsShowSongCount) {
                                            Text(cSub, color = subOnBg, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            WidgetType.RECOGNITION -> {
                Column(
                    modifier = Modifier
                        .size(164.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(cardBg)
                        .padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(accent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(painterResource(R.drawable.mic), null, tint = onAccent, modifier = Modifier.size(26.dp))
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Identify song", color = onBg, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    if (config.recognitionShowSubtitle) {
                        Text("Tap to listen", color = subOnBg, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onPinClick,
                shape = CircleShape,
            ) {
                Icon(painterResource(R.drawable.grid_view), null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add widget")
            }
            if (onTileClick != null) {
                OutlinedButton(
                    onClick = onTileClick,
                    shape = CircleShape,
                ) {
                    Icon(painterResource(R.drawable.mic), null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add QS Tile")
                }
            }
        }
    }
}

@Composable
private fun PreviewArt(
    url: String?,
    shape: Shape,
    size: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(painterResource(R.drawable.music_note), null, tint = Color.White, modifier = Modifier.size(size * 0.45f))
        }
    }
}

@Composable
private fun PreviewCircleButton(
    iconRes: Int,
    bg: Color,
    tint: Color,
    size: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(iconRes), null, tint = tint, modifier = Modifier.size(size * 0.52f))
    }
}

private fun widgetIconFor(type: WidgetType): Int = when (type) {
    WidgetType.MUSIC_PLAYER -> R.drawable.music_note
    WidgetType.MINI_PLAYER -> R.drawable.play
    WidgetType.EXPRESSIVE_PLAYER -> R.drawable.motion_photos_on
    WidgetType.TURNTABLE -> R.drawable.album
    WidgetType.PLAYLISTS -> R.drawable.playlist_play
    WidgetType.RECOGNITION -> R.drawable.mic
}

private fun widgetReceiverFor(type: WidgetType): Class<*> = when (type) {
    WidgetType.MUSIC_PLAYER -> M3MusicWidgetReceiver::class.java
    WidgetType.MINI_PLAYER -> M3PlayWidgetReceiver::class.java
    WidgetType.EXPRESSIVE_PLAYER -> M3ExpressiveWidgetReceiver::class.java
    WidgetType.TURNTABLE -> M3VinylWidgetReceiver::class.java
    WidgetType.PLAYLISTS -> M3PlaylistWidgetReceiver::class.java
    WidgetType.RECOGNITION -> M3RecognitionWidgetReceiver::class.java
}

private fun pinWidgetToHome(context: Context, type: WidgetType) {
    val manager = AppWidgetManager.getInstance(context)
    val provider = ComponentName(context, widgetReceiverFor(type))
    if (manager.isRequestPinAppWidgetSupported) {
        val requested = runCatching { manager.requestPinAppWidget(provider, null, null) }.getOrDefault(false)
        if (!requested) {
            Toast.makeText(context, "Long-press your home screen → Widgets → M3-Play", Toast.LENGTH_LONG).show()
        }
    } else {
        Toast.makeText(context, "Long-press your home screen → Widgets → M3-Play", Toast.LENGTH_LONG).show()
    }
}

private fun requestAddRecognitionTile(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val statusBarManager = context.getSystemService(StatusBarManager::class.java)
        if (statusBarManager != null) {
            statusBarManager.requestAddTileService(
                ComponentName(context, M3RecognitionTileService::class.java),
                "Identify song",
                AndroidIcon.createWithResource(context, R.drawable.mic),
                ContextCompat.getMainExecutor(context),
            ) { resultCode ->
                val msg = when (resultCode) {
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "Identify Song tile added to Quick Settings!"
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "Identify Song tile is already in Quick Settings"
                    else -> null
                }
                if (msg != null) Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
            return
        }
    }
    Toast.makeText(context, "Open Quick Settings → Edit → drag 'Identify song' tile", Toast.LENGTH_LONG).show()
}
