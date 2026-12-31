/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 */

package com.j.m3play.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import com.j.m3play.ui.component.hazeGlassTopBarColors
import com.j.m3play.ui.component.hazeTopBarGlass
import com.j.m3play.ui.component.hazeTopBarSource
import com.j.m3play.ui.utils.backToMain
import com.j.m3play.utils.rememberEnumPreference
import com.j.m3play.utils.rememberPreference
import dev.chrisbanes.haze.rememberHazeState
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerStyleSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val (playerDesignStyle, onPlayerDesignStyleChange) = rememberEnumPreference(PlayerDesignStyleKey, PlayerDesignStyle.V4)
    val (playerThumbnailStyle, onPlayerThumbnailStyleChange) = rememberEnumPreference(PlayerThumbnailStyleKey, PlayerThumbnailStyle.COMPACT)
    val (playerBackground, onPlayerBackgroundChange) = rememberEnumPreference(PlayerBackgroundStyleKey, PlayerBackgroundStyle.DEFAULT)
    val (playerActionsAtBottom, onPlayerActionsAtBottomChange) = rememberPreference(PlayerActionsAtBottomKey, true)
    val (useRoundedRectPlayButton, onUseRoundedRectPlayButtonChange) = rememberPreference(RoundedRectPlayButtonKey, false)
    val (monochromePlayerControls, onMonochromePlayerControlsChange) = rememberPreference(MonochromePlayerControlsKey, true)
    val (immersivePlayer, onImmersivePlayerChange) = rememberPreference(ImmersivePlayerKey, false)
    val (hidePlayerThumbnail, onHidePlayerThumbnailChange) = rememberPreference(HidePlayerThumbnailKey, false)
    val (cropThumbnailToSquare, onCropThumbnailToSquareChange) = rememberPreference(CropThumbnailToSquareKey, false)
    val (playerButtonsStyle, onPlayerButtonsStyleChange) = rememberEnumPreference(PlayerButtonsStyleKey, PlayerButtonsStyle.DEFAULT)
    val (sliderStyle, onSliderStyleChange) = rememberEnumPreference(SliderStyleKey, SliderStyle.Standard)
    val (swipeThumbnail, onSwipeThumbnailChange) = rememberPreference(SwipeThumbnailKey, true)
    val (swipeSensitivity, onSwipeSensitivityChange) = rememberPreference(SwipeSensitivityKey, 0.73f)

    val effectivePlayerBg = playerBackground.takeUnless { it == PlayerBackgroundStyle.LIQUID_GLASS } ?: PlayerBackgroundStyle.DEFAULT
    val isClassicLayout = playerDesignStyle == PlayerDesignStyle.CLASSIC

    var showPlayerDesignDialog by rememberSaveable { mutableStateOf(false) }
    var showPlayerThumbnailStyleDialog by rememberSaveable { mutableStateOf(false) }
    var showPlayerBackgroundDialog by rememberSaveable { mutableStateOf(false) }
    var showPlayerButtonsDialog by rememberSaveable { mutableStateOf(false) }
    var showSliderOptionDialog by rememberSaveable { mutableStateOf(false) }
    var showSensitivityDialog by rememberSaveable { mutableStateOf(false) }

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
            valueText = { playerDesignStyleLabel(it) },
        )
    }

    if (showPlayerThumbnailStyleDialog) {
        EnumDialog(
            onDismiss = { showPlayerThumbnailStyleDialog = false },
            onSelect = { onPlayerThumbnailStyleChange(it); showPlayerThumbnailStyleDialog = false },
            title = "Thumbnail",
            current = playerThumbnailStyle,
            values = PlayerThumbnailStyle.entries,
            valueText = { playerThumbnailStyleLabel(it) },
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
            current = effectivePlayerBg,
            values = PlayerBackgroundStyle.values().filter { it != PlayerBackgroundStyle.LIQUID_GLASS },
            valueText = { playerBackgroundStyleLabel(it) },
            valueDescription = { playerBackgroundStyleDescription(it) },
        )
    }

    if (showPlayerButtonsDialog) {
        EnumDialog(
            onDismiss = { showPlayerButtonsDialog = false },
            onSelect = { onPlayerButtonsStyleChange(it); showPlayerButtonsDialog = false },
            title = stringResource(R.string.player_buttons_style),
            current = playerButtonsStyle,
            values = PlayerButtonsStyle.values().toList(),
            valueText = { it.name.lowercase().replaceFirstChar { c -> c.uppercase() } },
        )
    }

    if (showSliderOptionDialog) {
        EnumDialog(
            onDismiss = { showSliderOptionDialog = false },
            onSelect = { onSliderStyleChange(it); showSliderOptionDialog = false },
            title = stringResource(R.string.player_slider_style),
            current = sliderStyle,
            values = SliderStyle.values().toList(),
            valueText = { it.name },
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
            },
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "${(tempSensitivity * 100).roundToInt()}%",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
                M3PlaySlider(
                    value = tempSensitivity,
                    onValueChange = { tempSensitivity = it },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    val topBarHazeState = rememberHazeState()

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                modifier = Modifier.hazeTopBarGlass(topBarHazeState),
                title = { Text("Player style", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = navController::navigateUp, onLongClick = navController::backToMain) {
                        Icon(painterResource(R.drawable.arrow_back), null)
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = hazeGlassTopBarColors(),
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
    ) { paddingValues ->
        val bottomInsets = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .hazeTopBarSource(topBarHazeState)
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal)),
            contentPadding = PaddingValues(top = paddingValues.calculateTopPadding() + 8.dp, bottom = bottomInsets + 40.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Material3SettingsGroup(
                    title = "Layout",
                    items = buildList {
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.palette),
                                title = { Text(stringResource(R.string.player_design_style)) },
                                description = { Text(playerDesignStyleLabel(playerDesignStyle)) },
                                onClick = { showPlayerDesignDialog = true },
                            )
                        )
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.image),
                                title = { Text("Thumbnail") },
                                description = { Text(playerThumbnailStyleLabel(playerThumbnailStyle)) },
                                onClick = { showPlayerThumbnailStyleDialog = true },
                            )
                        )
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.tune),
                                title = { Text("Player actions at the bottom") },
                                description = {
                                    Text(
                                        if (isClassicLayout) {
                                            "Classic style keeps collapse at the top bar"
                                        } else {
                                            "Move collapse into the bottom controls, within reach of your thumb"
                                        }
                                    )
                                },
                                enabled = !isClassicLayout,
                                trailingContent = {
                                    SettingsSwitch(
                                        checked = playerActionsAtBottom && !isClassicLayout,
                                        enabled = !isClassicLayout,
                                        onCheckedChange = onPlayerActionsAtBottomChange,
                                    )
                                },
                                onClick = { onPlayerActionsAtBottomChange(!playerActionsAtBottom) },
                            )
                        )
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.fullscreen),
                                title = { Text("Immersive player") },
                                description = { Text("Hide system bars while the player is expanded") },
                                trailingContent = {
                                    SettingsSwitch(
                                        checked = immersivePlayer,
                                        onCheckedChange = onImmersivePlayerChange,
                                    )
                                },
                                onClick = { onImmersivePlayerChange(!immersivePlayer) },
                            )
                        )
                        if (playerDesignStyle != PlayerDesignStyle.CLASSIC) {
                            add(
                                Material3SettingsItem(
                                    icon = painterResource(R.drawable.play),
                                    title = { Text("Rounded rectangle play button") },
                                    description = { Text("Use a softly rounded rectangle instead of a circle") },
                                    trailingContent = {
                                        SettingsSwitch(
                                            checked = useRoundedRectPlayButton,
                                            onCheckedChange = onUseRoundedRectPlayButtonChange,
                                        )
                                    },
                                    onClick = { onUseRoundedRectPlayButtonChange(!useRoundedRectPlayButton) },
                                )
                            )
                        }
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.palette),
                                title = { Text("Monochrome player controls") },
                                description = { Text("Use white buttons on dark/artwork backdrops and black buttons in light mode") },
                                trailingContent = {
                                    SettingsSwitch(
                                        checked = monochromePlayerControls,
                                        onCheckedChange = onMonochromePlayerControlsChange,
                                    )
                                },
                                onClick = { onMonochromePlayerControlsChange(!monochromePlayerControls) },
                            )
                        )
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.hide_image),
                                title = { Text(stringResource(R.string.hide_player_thumbnail)) },
                                description = { Text(stringResource(R.string.hide_player_thumbnail_desc)) },
                                trailingContent = {
                                    SettingsSwitch(
                                        checked = hidePlayerThumbnail,
                                        onCheckedChange = onHidePlayerThumbnailChange,
                                    )
                                },
                                onClick = { onHidePlayerThumbnailChange(!hidePlayerThumbnail) },
                            )
                        )
                        if (!hidePlayerThumbnail && playerThumbnailStyle == PlayerThumbnailStyle.COMPACT) {
                            add(
                                Material3SettingsItem(
                                    icon = painterResource(R.drawable.image),
                                    title = { Text(stringResource(R.string.crop_thumbnail_to_square)) },
                                    description = { Text(stringResource(R.string.crop_thumbnail_to_square_desc)) },
                                    trailingContent = {
                                        SettingsSwitch(
                                            checked = cropThumbnailToSquare,
                                            onCheckedChange = onCropThumbnailToSquareChange,
                                        )
                                    },
                                    onClick = { onCropThumbnailToSquareChange(!cropThumbnailToSquare) },
                                )
                            )
                        }
                    },
                )
            }

            item {
                Material3SettingsGroup(
                    title = "Background",
                    items = listOf(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.gradient),
                            title = { Text(stringResource(R.string.player_background_style)) },
                            description = { Text("${playerBackgroundStyleLabel(effectivePlayerBg)} • ${playerBackgroundStyleDescription(effectivePlayerBg)}") },
                            onClick = { showPlayerBackgroundDialog = true },
                        ),
                    ),
                )
            }

            item {
                Material3SettingsGroup(
                    title = "Progress bar & Controls",
                    items = buildList {
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.sliders),
                                title = { Text(stringResource(R.string.player_slider_style)) },
                                description = { Text(sliderStyle.name) },
                                onClick = { showSliderOptionDialog = true },
                            )
                        )
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.palette),
                                title = { Text(stringResource(R.string.player_buttons_style)) },
                                description = { Text(playerButtonsStyle.name.lowercase().replaceFirstChar { it.uppercase() }) },
                                onClick = { showPlayerButtonsDialog = true },
                            )
                        )
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.swipe),
                                title = { Text(stringResource(R.string.enable_swipe_thumbnail)) },
                                trailingContent = {
                                    SettingsSwitch(
                                        checked = swipeThumbnail,
                                        onCheckedChange = onSwipeThumbnailChange,
                                    )
                                },
                                onClick = { onSwipeThumbnailChange(!swipeThumbnail) },
                            )
                        )
                        if (swipeThumbnail) {
                            add(
                                Material3SettingsItem(
                                    icon = painterResource(R.drawable.tune),
                                    title = { Text(stringResource(R.string.swipe_sensitivity)) },
                                    description = { Text(stringResource(R.string.sensitivity_percentage, (swipeSensitivity * 100).roundToInt())) },
                                    onClick = { showSensitivityDialog = true },
                                )
                            )
                        }
                    },
                )
            }
        }
    }
}

@Composable
internal fun SettingsSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        thumbContent = {
            Icon(
                painter = painterResource(if (checked) R.drawable.check else R.drawable.close),
                contentDescription = null,
                modifier = Modifier.size(SwitchDefaults.IconSize),
            )
        },
    )
}
