package com.j.m3play.ui.screens.settings

import com.j.m3play.constants.RoundedRectPlayButtonKey

import com.j.m3play.constants.PlayerActionsAtBottomKey

import com.j.m3play.constants.MonochromePlayerControlsKey

import com.j.m3play.constants.ImmersivePlayerKey

import com.j.m3play.constants.PlayerThumbnailStyleKey

import com.j.m3play.constants.PlayerThumbnailStyle

import com.j.m3play.constants.SelectedAppIconKey
import com.j.m3play.constants.SyncThemeWithAppIconKey
import com.j.m3play.ui.component.AppIconOption

import com.j.m3play.ui.component.AppIconManager
import com.j.m3play.ui.component.AppIconPickerSheet
import com.j.m3play.ui.component.AppIconPreview
import com.j.m3play.ui.theme.paletteStylePreviewColors
import com.j.m3play.ui.theme.DefaultThemeColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas

import com.j.m3play.ui.component.hazeTopBarGlass
import com.j.m3play.ui.component.hazeGlassTopBarColors
import com.j.m3play.ui.component.hazeGlassCenterTopBarColors
import com.j.m3play.ui.component.hazeTopBarSource
import dev.chrisbanes.haze.rememberHazeState

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.j.m3play.LocalPlayerAwareWindowInsets
import com.j.m3play.R
import com.j.m3play.constants.*
import com.j.m3play.ui.component.DefaultDialog
import com.j.m3play.ui.component.EnumDialog
import com.j.m3play.ui.component.IconButton
import com.j.m3play.ui.component.M3PlaySlider
import com.j.m3play.ui.component.Material3SettingsGroup
import com.j.m3play.ui.component.Material3SettingsItem
import com.j.m3play.ui.utils.backToMain
import com.j.m3play.utils.rememberEnumPreference
import com.j.m3play.utils.rememberPreference
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val (dynamicTheme, onDynamicThemeChange) = rememberPreference(DynamicThemeKey, true)
    val (randomThemeOnStartup, onRandomThemeOnStartupChange) = rememberPreference(RandomThemeOnStartupKey, false)
    val (darkMode, onDarkModeChange) = rememberEnumPreference(DarkModeKey, DarkMode.AUTO)
    val (paletteStyle, onPaletteStyleChange) = rememberEnumPreference(ThemePaletteStyleKey, ThemePaletteStyle.TONAL_SPOT)
    val (playerDesignStyle, onPlayerDesignStyleChange) = rememberEnumPreference(PlayerDesignStyleKey, PlayerDesignStyle.V4)
    val (miniPlayerStyle, onMiniPlayerStyleChange) = rememberEnumPreference(MiniPlayerStyleKey, MiniPlayerStyle.MODERN)
    val (useNewLibraryDesign, onUseNewLibraryDesignChange) = rememberPreference(com.j.m3play.constants.UseNewLibraryDesignKey, false)
    val (hidePlayerThumbnail, onHidePlayerThumbnailChange) = rememberPreference(HidePlayerThumbnailKey, false)
    val (playerThumbnailStyle, onPlayerThumbnailStyleChange) = rememberEnumPreference(PlayerThumbnailStyleKey, PlayerThumbnailStyle.COMPACT)
    val (playerActionsAtBottom, onPlayerActionsAtBottomChange) = rememberPreference(PlayerActionsAtBottomKey, true)
    val (useRoundedRectPlayButton, onUseRoundedRectPlayButtonChange) = rememberPreference(RoundedRectPlayButtonKey, false)
    val (monochromePlayerControls, onMonochromePlayerControlsChange) = rememberPreference(MonochromePlayerControlsKey, true)
    val (immersivePlayer, onImmersivePlayerChange) = rememberPreference(ImmersivePlayerKey, false)
    val (archiveTuneCanvasEnabled, onM3PlayCanvasEnabledChange) = rememberPreference(M3PlayCanvasKey, false)
    val (thumbnailCornerRadius, onThumbnailCornerRadiusChange) = rememberPreference(ThumbnailCornerRadiusKey, 16f)
    val (cropThumbnailToSquare, onCropThumbnailToSquareChange) = rememberPreference(CropThumbnailToSquareKey, false)
    val (playerBackground, onPlayerBackgroundChange) = rememberEnumPreference(PlayerBackgroundStyleKey, PlayerBackgroundStyle.DEFAULT)
    val (miniPlayerBackground, onMiniPlayerBackgroundChange) = rememberEnumPreference(MiniPlayerBackgroundStyleKey, PlayerBackgroundStyle.DEFAULT)
    val (pureBlack, onPureBlackChange) = rememberPreference(PureBlackKey, false)
    val (disableBlur, onDisableBlurChange) = rememberPreference(DisableBlurKey, true)
    
    val (defaultOpenTab, onDefaultOpenTabChange) = rememberEnumPreference(DefaultOpenTabKey, NavigationTab.HOME)
    val (playerButtonsStyle, onPlayerButtonsStyleChange) = rememberEnumPreference(PlayerButtonsStyleKey, PlayerButtonsStyle.DEFAULT)
    val (sliderStyle, onSliderStyleChange) = rememberEnumPreference(SliderStyleKey, SliderStyle.Standard)
    val (swipeThumbnail, onSwipeThumbnailChange) = rememberPreference(SwipeThumbnailKey, true)
    val (swipeSensitivity, onSwipeSensitivityChange) = rememberPreference(SwipeSensitivityKey, 0.73f)
    val (gridItemSize, onGridItemSizeChange) = rememberEnumPreference(GridItemsSizeKey, GridItemSize.SMALL)
    val (slimNav, onSlimNavChange) = rememberPreference(SlimNavBarKey, false)
    val (navigationBarStyle, onNavigationBarStyleChange) = rememberEnumPreference(NavigationBarStyleKey, NavigationBarStyle.CLASSIC)
    val (swipeToSong, onSwipeToSongChange) = rememberPreference(SwipeToSongKey, false)
    val (showLikedPlaylist, onShowLikedPlaylistChange) = rememberPreference(ShowLikedPlaylistKey, true)
    val (showDownloadedPlaylist, onShowDownloadedPlaylistChange) = rememberPreference(ShowDownloadedPlaylistKey, true)
    val (showTopPlaylist, onShowTopPlaylistChange) = rememberPreference(ShowTopPlaylistKey, true)
    val (showCachedPlaylist, onShowCachedPlaylistChange) = rememberPreference(ShowCachedPlaylistKey, true)
    val (showTagsInLibrary, onShowTagsInLibraryChange) = rememberPreference(ShowTagsInLibraryKey, true)
    val (showHomeCategoryChips, onShowHomeCategoryChipsChange) = rememberPreference(ShowHomeCategoryChipsKey, true)
    val (defaultChip, onDefaultChipChange) = rememberEnumPreference(ChipSortTypeKey, LibraryFilter.LIBRARY)

    val isSystemInDarkTheme = isSystemInDarkTheme()
    val useDarkTheme = remember(darkMode, isSystemInDarkTheme) {
        if (darkMode == DarkMode.AUTO) isSystemInDarkTheme else darkMode == DarkMode.ON
    }

    var showDarkModeDialog by rememberSaveable { mutableStateOf(false) }
    var showPaletteStyleDialog by rememberSaveable { mutableStateOf(false) }
    val appIconContext = LocalContext.current
    val (syncThemeWithAppIcon, onSyncThemeWithAppIconChange) = rememberPreference(SyncThemeWithAppIconKey, defaultValue = false)
    val (selectedAppIconName, onSelectedAppIconNameChange) = rememberPreference(SelectedAppIconKey, defaultValue = "")
    var currentAppIcon by remember(selectedAppIconName) {
        mutableStateOf(
            AppIconOption.entries.firstOrNull { it.name == selectedAppIconName }
                ?: AppIconManager.getCurrentIcon(appIconContext)
        )
    }
    var showAppIconSheet by rememberSaveable { mutableStateOf(false) }
    val previewContext = LocalContext.current
    val previewSeedColor = remember(previewContext, dynamicTheme, useDarkTheme) {
        if (dynamicTheme && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (if (useDarkTheme) dynamicDarkColorScheme(previewContext) else dynamicLightColorScheme(previewContext)).primary
        } else {
            DefaultThemeColor
        }
    }
    var showPlayerDesignDialog by rememberSaveable { mutableStateOf(false) }
    var showMiniPlayerStyleDialog by rememberSaveable { mutableStateOf(false) }
    var showPlayerBackgroundDialog by rememberSaveable { mutableStateOf(false) }
    var showPlayerThumbnailStyleDialog by rememberSaveable { mutableStateOf(false) }
    var showMiniPlayerBackgroundDialog by rememberSaveable { mutableStateOf(false) }
    var showPlayerButtonsDialog by rememberSaveable { mutableStateOf(false) }
    var showSliderOptionDialog by rememberSaveable { mutableStateOf(false) }
    var showGridSizeDialog by rememberSaveable { mutableStateOf(false) }
    var showDefaultOpenTabDialog by rememberSaveable { mutableStateOf(false) }
    var showDefaultChipDialog by rememberSaveable { mutableStateOf(false) }
    var showSensitivityDialog by rememberSaveable { mutableStateOf(false) }
    var showNavigationBarStyleDialog by rememberSaveable { mutableStateOf(false) }

    if (showNavigationBarStyleDialog) {
        EnumDialog(
            onDismiss = { showNavigationBarStyleDialog = false },
            onSelect = { onNavigationBarStyleChange(it); showNavigationBarStyleDialog = false },
            title = "Floating navigation style",
            current = navigationBarStyle,
            values = NavigationBarStyle.values().toList(),
            valueText = {
                when (it) {
                    NavigationBarStyle.CLASSIC -> "Classic Floating Navigation"
                    NavigationBarStyle.LIQUID_GLASS -> "Liquid Glass Navigation"
                }
            }
        )
    }

    if (showAppIconSheet) {
        AppIconPickerSheet(
            currentIcon = currentAppIcon,
            syncThemeWithIcon = syncThemeWithAppIcon,
            onSyncThemeWithIconChange = { enabled ->
                if (enabled) {
                    onSelectedAppIconNameChange(currentAppIcon.name)
                }
                onSyncThemeWithAppIconChange(enabled)
            },
            onSelect = { selected ->
                if (selected != currentAppIcon) {
                    currentAppIcon = selected
                    onSelectedAppIconNameChange(selected.name)
                    AppIconManager.setAppIcon(appIconContext, selected)
                }
                showAppIconSheet = false
            },
            onDismiss = { showAppIconSheet = false },
        )
    }

    if (showPaletteStyleDialog) {
        EnumDialog(
            onDismiss = { showPaletteStyleDialog = false },
            onSelect = { onPaletteStyleChange(it); showPaletteStyleDialog = false },
            title = "Palette style",
            current = paletteStyle,
            values = ThemePaletteStyle.entries,
            valueText = { it.displayName },
        )
    }

    if (showDarkModeDialog) {
        EnumDialog(
            onDismiss = { showDarkModeDialog = false },
            onSelect = { onDarkModeChange(it); showDarkModeDialog = false },
            title = stringResource(R.string.dark_theme),
            current = darkMode,
            values = DarkMode.values().toList(),
            valueText = {
                when (it) {
                    DarkMode.ON -> stringResource(R.string.dark_theme_on)
                    DarkMode.OFF -> stringResource(R.string.dark_theme_off)
                    DarkMode.AUTO -> stringResource(R.string.dark_theme_follow_system)
                }
            }
        )
    }

    if (showPlayerDesignDialog) {
        EnumDialog(
            onDismiss = { showPlayerDesignDialog = false },
            onSelect = {
                onPlayerDesignStyleChange(it)
                if (it == PlayerDesignStyle.CLASSIC) {
                    onMonochromePlayerControlsChange(true)
                }
                showPlayerDesignDialog = false
            },
            title = stringResource(R.string.player_design_style),
            current = playerDesignStyle,
            values = PlayerDesignStyle.values().toList(),
            valueText = {
                when (it) {
                    PlayerDesignStyle.MODERN -> "Modern (Metrolist)"
                    PlayerDesignStyle.VINTAGE -> "Vintage (Metrolist)"
                    PlayerDesignStyle.CLASSIC -> "Classic (Metrolist)"
                    else -> it.name
                }
            }
        )
    }

    if (showMiniPlayerStyleDialog) {
        EnumDialog(
            onDismiss = { showMiniPlayerStyleDialog = false },
            onSelect = { onMiniPlayerStyleChange(it); showMiniPlayerStyleDialog = false },
            title = "Mini player style",
            current = miniPlayerStyle,
            values = MiniPlayerStyle.values().toList(),
            valueText = { it.name }
        )
    }

    if (showPlayerThumbnailStyleDialog) {
        EnumDialog(
            onDismiss = { showPlayerThumbnailStyleDialog = false },
            onSelect = { onPlayerThumbnailStyleChange(it); showPlayerThumbnailStyleDialog = false },
            title = "Thumbnail",
            current = playerThumbnailStyle,
            values = PlayerThumbnailStyle.entries,
            valueText = { style ->
                when (style) {
                    PlayerThumbnailStyle.COMPACT -> "Compact rounded"
                    PlayerThumbnailStyle.FULLSCREEN -> "Full screen"
                }
            },
            valueDescription = { style ->
                when (style) {
                    PlayerThumbnailStyle.COMPACT -> "Rounded artwork card above playback controls"
                    PlayerThumbnailStyle.FULLSCREEN -> "Edge-to-edge full-screen artwork with smooth blur bleed behind controls"
                }
            },
        )
    }

    if (showPlayerBackgroundDialog) {
        EnumDialog(
            onDismiss = { showPlayerBackgroundDialog = false },
            onSelect = { onPlayerBackgroundChange(it); showPlayerBackgroundDialog = false },
            title = stringResource(R.string.player_background_style),
            current = (playerBackground.takeUnless { it == PlayerBackgroundStyle.LIQUID_GLASS } ?: PlayerBackgroundStyle.DEFAULT),
            values = PlayerBackgroundStyle.values().filter { it != PlayerBackgroundStyle.LIQUID_GLASS },
            valueText = { playerBackgroundStyleLabel(it) },
            valueDescription = { playerBackgroundStyleDescription(it) }
        )
    }
    
    if (showMiniPlayerBackgroundDialog) {
        EnumDialog(
            onDismiss = { showMiniPlayerBackgroundDialog = false },
            onSelect = { onMiniPlayerBackgroundChange(it); showMiniPlayerBackgroundDialog = false },
            title = "Mini player background style",
            current = miniPlayerBackground,
            values = PlayerBackgroundStyle.values().toList(),
            valueText = { playerBackgroundStyleLabel(it) },
            valueDescription = { playerBackgroundStyleDescription(it) }
        )
    }

    if (showPlayerButtonsDialog) {
        EnumDialog(
            onDismiss = { showPlayerButtonsDialog = false },
            onSelect = { onPlayerButtonsStyleChange(it); showPlayerButtonsDialog = false },
            title = stringResource(R.string.player_buttons_style),
            current = playerButtonsStyle,
            values = PlayerButtonsStyle.values().toList(),
            valueText = { it.name }
        )
    }
    
    if (showSliderOptionDialog) {
        EnumDialog(
            onDismiss = { showSliderOptionDialog = false },
            onSelect = { onSliderStyleChange(it); showSliderOptionDialog = false },
            title = stringResource(R.string.player_slider_style),
            current = sliderStyle,
            values = SliderStyle.values().toList(),
            valueText = { it.name }
        )
    }

    if (showDefaultOpenTabDialog) {
        EnumDialog(
            onDismiss = { showDefaultOpenTabDialog = false },
            onSelect = { onDefaultOpenTabChange(it); showDefaultOpenTabDialog = false },
            title = stringResource(R.string.default_open_tab),
            current = defaultOpenTab,
            values = NavigationTab.values().toList(),
            valueText = { it.name }
        )
    }

    if (showDefaultChipDialog) {
        EnumDialog(
            onDismiss = { showDefaultChipDialog = false },
            onSelect = { onDefaultChipChange(it); showDefaultChipDialog = false },
            title = stringResource(R.string.default_lib_chips),
            current = defaultChip,
            values = listOf(LibraryFilter.LIBRARY, LibraryFilter.PLAYLISTS, LibraryFilter.SONGS, LibraryFilter.ALBUMS, LibraryFilter.ARTISTS, LibraryFilter.PODCASTS),
            valueText = { it.name }
        )
    }

    if (showGridSizeDialog) {
        EnumDialog(
            onDismiss = { showGridSizeDialog = false },
            onSelect = { onGridItemSizeChange(it); showGridSizeDialog = false },
            title = stringResource(R.string.grid_cell_size),
            current = gridItemSize,
            values = GridItemSize.values().toList(),
            valueText = { it.name }
        )
    }

    if (showSensitivityDialog) {
        var tempSensitivity by remember { mutableFloatStateOf(swipeSensitivity) }
        DefaultDialog(
            onDismiss = { showSensitivityDialog = false },
            buttons = {
                TextButton(onClick = { tempSensitivity = 0.73f }) { Text(stringResource(R.string.reset)) }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = { showSensitivityDialog = false }) { Text(stringResource(android.R.string.cancel)) }
                TextButton(onClick = { onSwipeSensitivityChange(tempSensitivity); showSensitivityDialog = false }) { Text(stringResource(android.R.string.ok)) }
            }
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
                Text(text = "${(tempSensitivity * 100).roundToInt()}%", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(bottom = 16.dp))
                M3PlaySlider(value = tempSensitivity, onValueChange = { tempSensitivity = it }, valueRange = 0f..1f, modifier = Modifier.fillMaxWidth())
            }
        }
    }

    val topBarHazeState = rememberHazeState()

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                modifier = Modifier.hazeTopBarGlass(topBarHazeState),
                title = { Text(stringResource(R.string.appearance), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = navController::navigateUp, onLongClick = navController::backToMain) { 
                        Icon(painterResource(R.drawable.arrow_back), null) 
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = hazeGlassTopBarColors()
            )
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) { paddingValues ->
        val bottomInsets = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .hazeTopBarSource(topBarHazeState)
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal)),
            contentPadding = PaddingValues(top = paddingValues.calculateTopPadding() + 8.dp, bottom = bottomInsets + 40.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Material3SettingsGroup(
                    title = stringResource(R.string.theme),
                    items = buildList {
                        add(Material3SettingsItem(
                            icon = painterResource(R.drawable.palette),
                            title = { Text(stringResource(R.string.enable_dynamic_theme)) },
                            trailingContent = { Switch(checked = dynamicTheme, onCheckedChange = onDynamicThemeChange, thumbContent = { Icon(painterResource(if (dynamicTheme) R.drawable.check else R.drawable.close), null, modifier = Modifier.size(SwitchDefaults.IconSize)) }) },
                            onClick = { onDynamicThemeChange(!dynamicTheme) }
                        ))
                        if (!dynamicTheme || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                            add(Material3SettingsItem(
                                icon = painterResource(R.drawable.shuffle),
                                title = { Text(stringResource(R.string.random_theme_on_startup)) },
                                description = { Text(stringResource(R.string.random_theme_on_startup_desc)) },
                                trailingContent = { Switch(checked = randomThemeOnStartup, onCheckedChange = onRandomThemeOnStartupChange, thumbContent = { Icon(painterResource(if (randomThemeOnStartup) R.drawable.check else R.drawable.close), null, modifier = Modifier.size(SwitchDefaults.IconSize)) }) },
                                onClick = { onRandomThemeOnStartupChange(!randomThemeOnStartup) }
                            ))
                            add(Material3SettingsItem(
                                icon = painterResource(R.drawable.format_paint),
                                title = { Text(stringResource(R.string.color_palette)) },
                                description = { Text(stringResource(R.string.customize_theme_colors)) },
                                showChevron = true,
                                onClick = { navController.navigate("settings/appearance/palette_picker") }
                            ))
                        }
                        add(Material3SettingsItem(
                            icon = painterResource(R.drawable.palette),
                            title = { Text("Palette style") },
                            description = { Text(paletteStyle.displayName) },
                            trailingContent = {
                                val swatchColors = remember(previewSeedColor, useDarkTheme, paletteStyle) {
                                    paletteStylePreviewColors(previewSeedColor, useDarkTheme, paletteStyle)
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    swatchColors.forEach { color ->
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(color)
                                                .border(
                                                    width = 0.5.dp,
                                                    color = MaterialTheme.colorScheme.outlineVariant,
                                                    shape = CircleShape,
                                                ),
                                        )
                                    }
                                }
                            },
                            onClick = { showPaletteStyleDialog = true }
                        ))
                        add(Material3SettingsItem(
                            icon = painterResource(R.drawable.dark_mode),
                            title = { Text(stringResource(R.string.dark_theme)) },
                            description = { Text(darkMode.name) },
                            onClick = { showDarkModeDialog = true }
                        ))
                        if (useDarkTheme) {
                            add(Material3SettingsItem(
                                icon = painterResource(R.drawable.contrast),
                                title = { Text(stringResource(R.string.pure_black)) },
                                trailingContent = { Switch(checked = pureBlack, onCheckedChange = onPureBlackChange, thumbContent = { Icon(painterResource(if (pureBlack) R.drawable.check else R.drawable.close), null, modifier = Modifier.size(SwitchDefaults.IconSize)) }) },
                                onClick = { onPureBlackChange(!pureBlack) }
                            ))
                        }
                        add(Material3SettingsItem(
                            icon = painterResource(R.drawable.blur_off),
                            title = { Text(stringResource(R.string.enable_blur)) },
                            description = { Text(stringResource(R.string.enable_blur_description)) },
                            trailingContent = { Switch(checked = !disableBlur, onCheckedChange = { onDisableBlurChange(!it) }, thumbContent = { Icon(painterResource(if (!disableBlur) R.drawable.check else R.drawable.close), null, modifier = Modifier.size(SwitchDefaults.IconSize)) }) },
                            onClick = { onDisableBlurChange(!disableBlur) }
                        ))
                        add(Material3SettingsItem(
                            icon = painterResource(R.drawable.text_fields),
                            title = { Text(stringResource(R.string.app_font)) },
                            description = { Text(stringResource(R.string.app_font)) },
                            showChevron = true,
                            onClick = { navController.navigate("settings/appearance/font") }
                        ))
                        add(Material3SettingsItem(
                            icon = painterResource(R.drawable.ic_app_logo),
                            title = { Text("App icon") },
                            description = { Text(currentAppIcon.label) },
                            trailingContent = {
                                AppIconPreview(
                                    icon = currentAppIcon,
                                    size = 34.dp,
                                    animate = true,
                                )
                            },
                            onClick = { showAppIconSheet = true },
                        ))
                        add(Material3SettingsItem(
                            icon = painterResource(R.drawable.palette),
                            title = { Text("Sync theme with app icon") },
                            description = {
                                Text(
                                    if (syncThemeWithAppIcon) {
                                        "Matched to ${currentAppIcon.label}"
                                    } else {
                                        "Match app accent colors to your selected icon"
                                    }
                                )
                            },
                            trailingContent = {
                                Switch(
                                    checked = syncThemeWithAppIcon,
                                    onCheckedChange = { enabled ->
                                        if (enabled) onSelectedAppIconNameChange(currentAppIcon.name)
                                        onSyncThemeWithAppIconChange(enabled)
                                    },
                                    thumbContent = {
                                        Icon(
                                            painterResource(if (syncThemeWithAppIcon) R.drawable.check else R.drawable.close),
                                            null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = {
                                val next = !syncThemeWithAppIcon
                                if (next) onSelectedAppIconNameChange(currentAppIcon.name)
                                onSyncThemeWithAppIconChange(next)
                            },
                        ))
                    }
                )
            }

            item {
                Material3SettingsGroup(
                    title = stringResource(R.string.player),
                    items = buildList {
                        add(Material3SettingsItem(
                            icon = painterResource(R.drawable.palette),
                            title = { Text(stringResource(R.string.player_design_style)) },
                            description = {
                                Text(
                                    when (playerDesignStyle) {
                                        PlayerDesignStyle.MODERN -> "Modern (Metrolist)"
                                        PlayerDesignStyle.VINTAGE -> "Vintage (Metrolist)"
                                        PlayerDesignStyle.CLASSIC -> "Classic (Metrolist)"
                                        else -> playerDesignStyle.name
                                    }
                                )
                            },
                            onClick = { showPlayerDesignDialog = true }
                        ))
                        add(Material3SettingsItem(
                            icon = painterResource(R.drawable.nav_bar),
                            title = { Text(stringResource(R.string.mini_player_style)) },
                            description = { Text(miniPlayerStyle.name) },
                            onClick = { showMiniPlayerStyleDialog = true }
                        ))
                        add(Material3SettingsItem(
                            icon = painterResource(R.drawable.gradient),
                            title = { Text(stringResource(R.string.player_background_style)) },
                            description = { Text(playerBackgroundStyleLabel(playerBackground.takeUnless { it == PlayerBackgroundStyle.LIQUID_GLASS } ?: PlayerBackgroundStyle.DEFAULT)) },
                            onClick = { showPlayerBackgroundDialog = true }
                        ))
                        add(Material3SettingsItem(
                            icon = painterResource(R.drawable.gradient),
                            title = { Text(stringResource(R.string.mini_player_background_style)) },
                            description = { Text(playerBackgroundStyleLabel(miniPlayerBackground)) },
                            onClick = { showMiniPlayerBackgroundDialog = true }
                        ))
                        add(Material3SettingsItem(
                            icon = painterResource(R.drawable.image),
                            title = { Text("Thumbnail") },
                            description = {
                                Text(
                                    when (playerThumbnailStyle) {
                                        PlayerThumbnailStyle.COMPACT -> "Compact rounded"
                                        PlayerThumbnailStyle.FULLSCREEN -> "Full screen"
                                    }
                                )
                            },
                            showChevron = true,
                            onClick = { showPlayerThumbnailStyleDialog = true }
                        ))
                        add(Material3SettingsItem(
                            icon = painterResource(R.drawable.tune),
                            title = { Text("Player actions at the bottom") },
                            description = {
                                Text(
                                    if (playerDesignStyle == PlayerDesignStyle.CLASSIC)
                                        "Classic style keeps collapse at the top bar"
                                    else
                                        "Move collapse into the bottom controls, within reach of your thumb"
                                )
                            },
                            trailingContent = { Switch(checked = playerActionsAtBottom, onCheckedChange = onPlayerActionsAtBottomChange, thumbContent = { Icon(painterResource(if (playerActionsAtBottom) R.drawable.check else R.drawable.close), null, modifier = Modifier.size(SwitchDefaults.IconSize)) }) },
                            onClick = { onPlayerActionsAtBottomChange(!playerActionsAtBottom) }
                        ))
                        add(Material3SettingsItem(
                            icon = painterResource(R.drawable.play),
                            title = { Text("Rounded rectangle play button") },
                            trailingContent = { Switch(checked = useRoundedRectPlayButton, onCheckedChange = onUseRoundedRectPlayButtonChange, thumbContent = { Icon(painterResource(if (useRoundedRectPlayButton) R.drawable.check else R.drawable.close), null, modifier = Modifier.size(SwitchDefaults.IconSize)) }) },
                            onClick = { onUseRoundedRectPlayButtonChange(!useRoundedRectPlayButton) }
                        ))
                        add(Material3SettingsItem(
                            icon = painterResource(R.drawable.palette),
                            title = { Text("Monochrome player controls") },
                            description = { Text("Use white buttons on dark/artwork backdrops and black buttons in light mode") },
                            trailingContent = { Switch(checked = monochromePlayerControls, onCheckedChange = onMonochromePlayerControlsChange, thumbContent = { Icon(painterResource(if (monochromePlayerControls) R.drawable.check else R.drawable.close), null, modifier = Modifier.size(SwitchDefaults.IconSize)) }) },
                            onClick = { onMonochromePlayerControlsChange(!monochromePlayerControls) }
                        ))
                        add(Material3SettingsItem(
                            icon = painterResource(R.drawable.fullscreen),
                            title = { Text("Immersive player") },
                            description = { Text("Hide system bars while the player is expanded") },
                            trailingContent = { Switch(checked = immersivePlayer, onCheckedChange = onImmersivePlayerChange, thumbContent = { Icon(painterResource(if (immersivePlayer) R.drawable.check else R.drawable.close), null, modifier = Modifier.size(SwitchDefaults.IconSize)) }) },
                            onClick = { onImmersivePlayerChange(!immersivePlayer) }
                        ))
                        add(Material3SettingsItem(
                            icon = painterResource(R.drawable.hide_image),
                            title = { Text(stringResource(R.string.hide_player_thumbnail)) },
                            description = { Text(stringResource(R.string.hide_player_thumbnail_desc)) },
                            trailingContent = { Switch(checked = hidePlayerThumbnail, onCheckedChange = onHidePlayerThumbnailChange, thumbContent = { Icon(painterResource(if (hidePlayerThumbnail) R.drawable.check else R.drawable.close), null, modifier = Modifier.size(SwitchDefaults.IconSize)) }) },
                            onClick = { onHidePlayerThumbnailChange(!hidePlayerThumbnail) }
                        ))
                        add(Material3SettingsItem(
                            icon = painterResource(R.drawable.motion_photos_on),
                            title = { Text("Artwork") },
                            description = { Text("Canvas, animated covers, sources, and artist artwork") },
                            showChevron = true,
                            onClick = { navController.navigate("settings/appearance/artwork") }
                        ))
                        add(Material3SettingsItem(
                            icon = painterResource(R.drawable.motion_photos_on),
                            title = { Text(stringResource(R.string.m3play_canvas)) },
                            description = { Text(stringResource(R.string.m3play_canvas_desc)) },
                            trailingContent = { Switch(checked = archiveTuneCanvasEnabled, onCheckedChange = onM3PlayCanvasEnabledChange, thumbContent = { Icon(painterResource(if (archiveTuneCanvasEnabled) R.drawable.check else R.drawable.close), null, modifier = Modifier.size(SwitchDefaults.IconSize)) }) },
                            onClick = { onM3PlayCanvasEnabledChange(!archiveTuneCanvasEnabled) }
                        ))
                        add(Material3SettingsItem(
                            icon = painterResource(R.drawable.image),
                            title = { Text(stringResource(R.string.crop_thumbnail_to_square)) },
                            description = { Text(stringResource(R.string.crop_thumbnail_to_square_desc)) },
                            trailingContent = { Switch(checked = cropThumbnailToSquare, onCheckedChange = onCropThumbnailToSquareChange, thumbContent = { Icon(painterResource(if (cropThumbnailToSquare) R.drawable.check else R.drawable.close), null, modifier = Modifier.size(SwitchDefaults.IconSize)) }) },
                            onClick = { onCropThumbnailToSquareChange(!cropThumbnailToSquare) }
                        ))
                        add(Material3SettingsItem(
                            icon = painterResource(R.drawable.palette),
                            title = { Text(stringResource(R.string.player_buttons_style)) },
                            description = { Text(playerButtonsStyle.name) },
                            onClick = { showPlayerButtonsDialog = true }
                        ))
                        add(Material3SettingsItem(
                            icon = painterResource(R.drawable.sliders),
                            title = { Text(stringResource(R.string.player_slider_style)) },
                            description = { Text(sliderStyle.name) },
                            onClick = { showSliderOptionDialog = true }
                        ))
                        add(Material3SettingsItem(
                            icon = painterResource(R.drawable.swipe),
                            title = { Text(stringResource(R.string.enable_swipe_thumbnail)) },
                            trailingContent = { Switch(checked = swipeThumbnail, onCheckedChange = onSwipeThumbnailChange, thumbContent = { Icon(painterResource(if (swipeThumbnail) R.drawable.check else R.drawable.close), null, modifier = Modifier.size(SwitchDefaults.IconSize)) }) },
                            onClick = { onSwipeThumbnailChange(!swipeThumbnail) }
                        ))
                        if (swipeThumbnail) {
                            add(Material3SettingsItem(
                                icon = painterResource(R.drawable.tune),
                                title = { Text(stringResource(R.string.swipe_sensitivity)) },
                                description = { Text(stringResource(R.string.sensitivity_percentage, (swipeSensitivity * 100).roundToInt())) },
                                onClick = { showSensitivityDialog = true }
                            ))
                        }
                    }
                )
            }

            item {
                Material3SettingsGroup(
                    title = "Navigation & Library UI",
                    items = listOf(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.grid_view),
                            title = { Text(stringResource(R.string.new_library_design)) },
                            description = { Text(stringResource(R.string.new_library_design_description)) },
                            trailingContent = { Switch(checked = useNewLibraryDesign, onCheckedChange = onUseNewLibraryDesignChange, thumbContent = { Icon(painterResource(if (useNewLibraryDesign) R.drawable.check else R.drawable.close), null, modifier = Modifier.size(SwitchDefaults.IconSize)) }) },
                            onClick = { onUseNewLibraryDesignChange(!useNewLibraryDesign) }
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.nav_bar),
                            title = { Text(stringResource(R.string.default_open_tab)) },
                            description = { Text(defaultOpenTab.name) },
                            onClick = { showDefaultOpenTabDialog = true }
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.tab),
                            title = { Text(stringResource(R.string.default_lib_chips)) },
                            description = { Text(defaultChip.name) },
                            onClick = { showDefaultChipDialog = true }
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.home_outlined),
                            title = { Text(stringResource(R.string.show_home_category_chips)) },
                            description = { Text(stringResource(R.string.show_home_category_chips_desc)) },
                            trailingContent = { Switch(checked = showHomeCategoryChips, onCheckedChange = onShowHomeCategoryChipsChange, thumbContent = { Icon(painterResource(if (showHomeCategoryChips) R.drawable.check else R.drawable.close), null, modifier = Modifier.size(SwitchDefaults.IconSize)) }) },
                            onClick = { onShowHomeCategoryChipsChange(!showHomeCategoryChips) }
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.filter_alt),
                            title = { Text(stringResource(R.string.show_tags_in_library)) },
                            description = { Text(stringResource(R.string.show_tags_in_library_desc)) },
                            trailingContent = { Switch(checked = showTagsInLibrary, onCheckedChange = onShowTagsInLibraryChange, thumbContent = { Icon(painterResource(if (showTagsInLibrary) R.drawable.check else R.drawable.close), null, modifier = Modifier.size(SwitchDefaults.IconSize)) }) },
                            onClick = { onShowTagsInLibraryChange(!showTagsInLibrary) }
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.swipe),
                            title = { Text(stringResource(R.string.swipe_song_to_add)) },
                            trailingContent = { Switch(checked = swipeToSong, onCheckedChange = onSwipeToSongChange, thumbContent = { Icon(painterResource(if (swipeToSong) R.drawable.check else R.drawable.close), null, modifier = Modifier.size(SwitchDefaults.IconSize)) }) },
                            onClick = { onSwipeToSongChange(!swipeToSong) }
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.nav_bar),
                            title = { Text(stringResource(R.string.floating_navigation_style)) },
                            description = {
                                Text(
                                    if (navigationBarStyle == NavigationBarStyle.LIQUID_GLASS)
                                        "Liquid Glass Navigation"
                                    else "Classic Floating Navigation"
                                )
                            },
                            onClick = { showNavigationBarStyleDialog = true }
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.nav_bar),
                            title = { Text(stringResource(R.string.slim_navbar)) },
                            trailingContent = { Switch(checked = slimNav, onCheckedChange = onSlimNavChange, thumbContent = { Icon(painterResource(if (slimNav) R.drawable.check else R.drawable.close), null, modifier = Modifier.size(SwitchDefaults.IconSize)) }) },
                            onClick = { onSlimNavChange(!slimNav) }
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.grid_view),
                            title = { Text(stringResource(R.string.grid_cell_size)) },
                            description = { Text(gridItemSize.name) },
                            onClick = { showGridSizeDialog = true }
                        )
                    )
                )
            }

            item {
                Material3SettingsGroup(
                    title = stringResource(R.string.auto_playlists),
                    items = listOf(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.favorite),
                            title = { Text(stringResource(R.string.show_liked_playlist)) },
                            trailingContent = { Switch(checked = showLikedPlaylist, onCheckedChange = onShowLikedPlaylistChange, thumbContent = { Icon(painterResource(if (showLikedPlaylist) R.drawable.check else R.drawable.close), null, modifier = Modifier.size(SwitchDefaults.IconSize)) }) },
                            onClick = { onShowLikedPlaylistChange(!showLikedPlaylist) }
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.offline),
                            title = { Text(stringResource(R.string.show_downloaded_playlist)) },
                            trailingContent = { Switch(checked = showDownloadedPlaylist, onCheckedChange = onShowDownloadedPlaylistChange, thumbContent = { Icon(painterResource(if (showDownloadedPlaylist) R.drawable.check else R.drawable.close), null, modifier = Modifier.size(SwitchDefaults.IconSize)) }) },
                            onClick = { onShowDownloadedPlaylistChange(!showDownloadedPlaylist) }
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.trending_up),
                            title = { Text(stringResource(R.string.show_top_playlist)) },
                            trailingContent = { Switch(checked = showTopPlaylist, onCheckedChange = onShowTopPlaylistChange, thumbContent = { Icon(painterResource(if (showTopPlaylist) R.drawable.check else R.drawable.close), null, modifier = Modifier.size(SwitchDefaults.IconSize)) }) },
                            onClick = { onShowTopPlaylistChange(!showTopPlaylist) }
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.cached),
                            title = { Text(stringResource(R.string.show_cached_playlist)) },
                            trailingContent = { Switch(checked = showCachedPlaylist, onCheckedChange = onShowCachedPlaylistChange, thumbContent = { Icon(painterResource(if (showCachedPlaylist) R.drawable.check else R.drawable.close), null, modifier = Modifier.size(SwitchDefaults.IconSize)) }) },
                            onClick = { onShowCachedPlaylistChange(!showCachedPlaylist) }
                        )
                    )
                )
            }
        }
    }
}

enum class DarkMode { ON, OFF, AUTO }
enum class NavigationTab { HOME, SEARCH, LIBRARY }
enum class PlayerTextAlignment { SIDED, CENTER }

private fun playerBackgroundStyleLabel(style: PlayerBackgroundStyle): String = when (style) {
    PlayerBackgroundStyle.DEFAULT -> "Default"
    PlayerBackgroundStyle.GRADIENT -> "Gradient"
    PlayerBackgroundStyle.BLUR -> "Blur"
    PlayerBackgroundStyle.GALAXY_BLUR -> "Galaxy Blur"
    PlayerBackgroundStyle.COLORING -> "Coloring"
    PlayerBackgroundStyle.GLOW -> "Glow"
    PlayerBackgroundStyle.GLOW_ANIMATED -> "Animated Glow"
    PlayerBackgroundStyle.LIVE_MESH -> "Live Mesh"
    PlayerBackgroundStyle.LIQUID -> "Liquid"
    PlayerBackgroundStyle.LIQUID_GLASS -> "Liquid Glass"
}

private fun playerBackgroundStyleDescription(style: PlayerBackgroundStyle): String = when (style) {
    PlayerBackgroundStyle.DEFAULT -> "Clean surface matching your active theme"
    PlayerBackgroundStyle.GRADIENT -> "Smooth vertical blend from album artwork colors"
    PlayerBackgroundStyle.BLUR -> "Soft frosted album artwork backdrop"
    PlayerBackgroundStyle.GALAXY_BLUR -> "Deep starry sky with subtle ambient glow"
    PlayerBackgroundStyle.COLORING -> "Rich adaptive color wash from the cover art"
    PlayerBackgroundStyle.GLOW -> "Layered radial color aura behind controls"
    PlayerBackgroundStyle.GLOW_ANIMATED -> "Slowly drifting multi-point color glow"
    PlayerBackgroundStyle.LIVE_MESH -> "Saturated rotating fluid artwork mesh"
    PlayerBackgroundStyle.LIQUID -> "Smooth fluid rotating artwork shader"
    PlayerBackgroundStyle.LIQUID_GLASS -> "Translucent refractive glass backdrop"
}
