/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

package com.j.m3play.ui.screens.settings

import com.j.m3play.constants.AppleMusicAlbumVideoResolutionKey

import com.j.m3play.constants.AppleMusicAlbumVideosKey

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.j.m3play.LocalPlayerAwareWindowInsets
import com.j.m3play.R
import com.j.m3play.constants.AnimatedCoverResolution
import com.j.m3play.constants.AnimatedCoverResolutionKey
import com.j.m3play.constants.AppleMusicArtistImagesKey
import com.j.m3play.constants.AppleMusicArtistVideoResolutionKey
import com.j.m3play.constants.AppleMusicArtistVideosKey
import com.j.m3play.constants.ArtworkSource
import com.j.m3play.constants.ArtworkSourcesEnabledKey
import com.j.m3play.constants.ArtworkSourcesOrderKey
import com.j.m3play.constants.DisableAnimatedArtworkOnMobileDataKey
import com.j.m3play.constants.EnableAnimatedCoversKey
import com.j.m3play.constants.M3PlayCanvasKey
import com.j.m3play.constants.YouTubeCanvasQuality
import com.j.m3play.constants.YouTubeCanvasQualityKey
import com.j.m3play.ui.component.EnumDialog
import com.j.m3play.ui.component.IconButton as M3PlayIconButton
import com.j.m3play.ui.component.Material3SettingsGroup
import com.j.m3play.ui.component.Material3SettingsItem
import com.j.m3play.ui.component.hazeGlassTopBarColors
import com.j.m3play.ui.component.hazeTopBarGlass
import com.j.m3play.ui.component.hazeTopBarSource
import com.j.m3play.ui.utils.backToMain
import com.j.m3play.utils.MetrolistArtworkService
import com.j.m3play.utils.rememberEnumPreference
import com.j.m3play.utils.rememberPreference
import dev.chrisbanes.haze.rememberHazeState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtworkSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val (canvasEnabled, onCanvasEnabledChange) = rememberPreference(M3PlayCanvasKey, false)
    val (enableAnimatedCovers, onEnableAnimatedCoversChange) = rememberPreference(EnableAnimatedCoversKey, false)
    val (disableOnMobileData, onDisableOnMobileDataChange) = rememberPreference(DisableAnimatedArtworkOnMobileDataKey, false)
    val (animatedCoverResolution, onAnimatedCoverResolutionChange) = rememberEnumPreference(
        AnimatedCoverResolutionKey,
        AnimatedCoverResolution.HIGH_1080,
    )
    val (sourcesOrderCsv, onSourcesOrderCsvChange) = rememberPreference(
        ArtworkSourcesOrderKey,
        MetrolistArtworkService.DEFAULT_SOURCE_ORDER,
    )
    val (sourcesEnabledCsv, onSourcesEnabledCsvChange) = rememberPreference(
        ArtworkSourcesEnabledKey,
        MetrolistArtworkService.DEFAULT_SOURCES_ENABLED,
    )
    val (youtubeCanvasQuality, onYoutubeCanvasQualityChange) = rememberEnumPreference(
        YouTubeCanvasQualityKey,
        YouTubeCanvasQuality.P1080,
    )
    val (appleMusicArtistImages, onAppleMusicArtistImagesChange) = rememberPreference(
        AppleMusicArtistImagesKey,
        false,
    )
    val (appleMusicArtistVideos, onAppleMusicArtistVideosChange) = rememberPreference(
        AppleMusicArtistVideosKey,
        false,
    )
    val (artistVideoResolution, onArtistVideoResolutionChange) = rememberEnumPreference(
        AppleMusicArtistVideoResolutionKey,
        AnimatedCoverResolution.ORIGINAL,
    )
    val (appleMusicAlbumVideos, onAppleMusicAlbumVideosChange) = rememberPreference(
        AppleMusicAlbumVideosKey,
        true,
    )
    val (albumVideoResolution, onAlbumVideoResolutionChange) = rememberEnumPreference(
        AppleMusicAlbumVideoResolutionKey,
        AnimatedCoverResolution.ORIGINAL,
    )

    val orderedSources = remember(sourcesOrderCsv) {
        MetrolistArtworkService.parseSourceOrder(sourcesOrderCsv)
    }
    val enabledSources = remember(sourcesEnabledCsv) {
        MetrolistArtworkService.parseEnabledSources(sourcesEnabledCsv)
    }
    val anyAnimatedEnabled = canvasEnabled || enableAnimatedCovers
    val youtubeCanvasEnabled = canvasEnabled && ArtworkSource.YOUTUBE_VIDEO in enabledSources

    var showCoverQualityDialog by remember { mutableStateOf(false) }
    var showYouTubeQualityDialog by remember { mutableStateOf(false) }
    var showArtistVideoQualityDialog by remember { mutableStateOf(false) }
    var showAlbumVideoQualityDialog by remember { mutableStateOf(false) }

    if (showCoverQualityDialog) {
        EnumDialog(
            onDismiss = { showCoverQualityDialog = false },
            onSelect = {
                onAnimatedCoverResolutionChange(it)
                showCoverQualityDialog = false
            },
            title = "Animated cover quality",
            current = animatedCoverResolution,
            values = AnimatedCoverResolution.entries,
            valueText = { it.displayLabel },
        )
    }

    if (showYouTubeQualityDialog) {
        EnumDialog(
            onDismiss = { showYouTubeQualityDialog = false },
            onSelect = {
                onYoutubeCanvasQualityChange(it)
                showYouTubeQualityDialog = false
            },
            title = "YouTube canvas quality",
            current = youtubeCanvasQuality,
            values = YouTubeCanvasQuality.entries,
            valueText = { it.displayLabel },
        )
    }

    if (showArtistVideoQualityDialog) {
        EnumDialog(
            onDismiss = { showArtistVideoQualityDialog = false },
            onSelect = {
                onArtistVideoResolutionChange(it)
                showArtistVideoQualityDialog = false
            },
            title = "Artist profile video quality",
            current = artistVideoResolution,
            values = AnimatedCoverResolution.entries,
            valueText = { it.displayLabel },
        )
    }

    if (showAlbumVideoQualityDialog) {
        EnumDialog(
            onDismiss = { showAlbumVideoQualityDialog = false },
            onSelect = {
                onAlbumVideoResolutionChange(it)
                showAlbumVideoQualityDialog = false
            },
            title = "Album video quality",
            current = albumVideoResolution,
            values = AnimatedCoverResolution.entries,
            valueText = { it.displayLabel },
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
                title = { Text("Artwork", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    M3PlayIconButton(onClick = navController::navigateUp, onLongClick = navController::backToMain) {
                        Icon(
                            painter = painterResource(R.drawable.arrow_back),
                            contentDescription = null,
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = hazeGlassTopBarColors(),
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
    ) { innerPadding ->
        val bottomInsets = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .hazeTopBarSource(topBarHazeState)
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal)),
            contentPadding = PaddingValues(top = innerPadding.calculateTopPadding() + 8.dp, bottom = bottomInsets + 40.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Material3SettingsGroup(
                    title = "Playback",
                    items = listOf(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.motion_photos_on),
                            title = { Text("Canvas") },
                            description = {
                                Text("Play Spotify and YouTube Canvas videos behind the expanded player when available. Uses more storage and mobile data.")
                            },
                            trailingContent = {
                                SettingsSwitch(
                                    checked = canvasEnabled,
                                    onCheckedChange = onCanvasEnabledChange,
                                )
                            },
                            onClick = { onCanvasEnabledChange(!canvasEnabled) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.auto_awesome),
                            title = { Text("Enable animated covers") },
                            description = {
                                Text("Show animated covers from Apple Music inside the album artwork when available. Uses more storage and mobile data.")
                            },
                            trailingContent = {
                                SettingsSwitch(
                                    checked = enableAnimatedCovers,
                                    onCheckedChange = onEnableAnimatedCoversChange,
                                )
                            },
                            onClick = { onEnableAnimatedCoversChange(!enableAnimatedCovers) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.hide_image),
                            title = { Text("Disable animated artwork on mobile data") },
                            description = {
                                Text("Show static artwork on mobile data, even when animations are cached")
                            },
                            enabled = anyAnimatedEnabled,
                            trailingContent = {
                                SettingsSwitch(
                                    checked = disableOnMobileData,
                                    enabled = anyAnimatedEnabled,
                                    onCheckedChange = onDisableOnMobileDataChange,
                                )
                            },
                            onClick = { onDisableOnMobileDataChange(!disableOnMobileData) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.tune),
                            title = { Text("Animated cover quality") },
                            description = {
                                Text("${animatedCoverResolution.displayLabel} • Single-resolution clips use their original resolution")
                            },
                            enabled = enableAnimatedCovers,
                            onClick = { showCoverQualityDialog = true },
                        ),
                    ),
                )
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (anyAnimatedEnabled) 1f else 0.5f),
                ) {
                    Text(
                        text = "Artwork sources",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
                    )
                    Text(
                        text = "Choose which animated artwork source the app tries first",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 14.dp),
                    )
                    Surface(
                        shape = RoundedCornerShape(32.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            orderedSources.forEachIndexed { index, source ->
                                val isChecked = source in enabledSources
                                val canMoveUp = index > 0
                                val canMoveDown = index < orderedSources.lastIndex

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        text = source.displayLabel,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        enabled = anyAnimatedEnabled && canMoveUp,
                                        onClick = {
                                            val updated = orderedSources.toMutableList()
                                            val tmp = updated[index - 1]
                                            updated[index - 1] = updated[index]
                                            updated[index] = tmp
                                            onSourcesOrderCsvChange(MetrolistArtworkService.serializeSourceOrder(updated))
                                        },
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.expand_less),
                                            contentDescription = "Move up",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                                alpha = if (canMoveUp) 1f else 0.3f,
                                            ),
                                        )
                                    }
                                    IconButton(
                                        enabled = anyAnimatedEnabled && canMoveDown,
                                        onClick = {
                                            val updated = orderedSources.toMutableList()
                                            val tmp = updated[index + 1]
                                            updated[index + 1] = updated[index]
                                            updated[index] = tmp
                                            onSourcesOrderCsvChange(MetrolistArtworkService.serializeSourceOrder(updated))
                                        },
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.expand_more),
                                            contentDescription = "Move down",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                                alpha = if (canMoveDown) 1f else 0.3f,
                                            ),
                                        )
                                    }
                                    SettingsSwitch(
                                        checked = isChecked,
                                        enabled = anyAnimatedEnabled,
                                        onCheckedChange = { checked ->
                                            val updated = enabledSources.toMutableSet()
                                            if (checked) updated.add(source) else updated.remove(source)
                                            onSourcesEnabledCsvChange(MetrolistArtworkService.serializeEnabledSources(updated))
                                        },
                                    )
                                }
                                if (index < orderedSources.lastIndex) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                        modifier = Modifier.padding(horizontal = 20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Material3SettingsGroup(
                    title = "YouTube video canvas",
                    items = listOf(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.slow_motion_video),
                            title = { Text("YouTube canvas quality") },
                            description = {
                                Text("${youtubeCanvasQuality.displayLabel} • Resolution for YouTube music videos used as canvas backgrounds")
                            },
                            enabled = youtubeCanvasEnabled,
                            onClick = { showYouTubeQualityDialog = true },
                        ),
                    ),
                )
            }

            item {
                Material3SettingsGroup(
                    title = "Artist artwork sources",
                    items = listOf(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.artist),
                            title = { Text("Apple Music artist images") },
                            description = {
                                Text("Use high-resolution Apple Music profile images on artist pages")
                            },
                            trailingContent = {
                                SettingsSwitch(
                                    checked = appleMusicArtistImages,
                                    onCheckedChange = onAppleMusicArtistImagesChange,
                                )
                            },
                            onClick = { onAppleMusicArtistImagesChange(!appleMusicArtistImages) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.motion_photos_on),
                            title = { Text("Apple Music artist profile videos") },
                            description = {
                                Text("Play animated Apple Music profile videos on artist pages when available")
                            },
                            trailingContent = {
                                SettingsSwitch(
                                    checked = appleMusicArtistVideos,
                                    onCheckedChange = onAppleMusicArtistVideosChange,
                                )
                            },
                            onClick = { onAppleMusicArtistVideosChange(!appleMusicArtistVideos) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.tune),
                            title = { Text("Artist profile video quality") },
                            description = {
                                Text("${artistVideoResolution.displayLabel} • Maximum resolution for animated artist profile videos")
                            },
                            enabled = appleMusicArtistVideos,
                            onClick = { showArtistVideoQualityDialog = true },
                        ),
                    ),
                )
            }

            item {
                Material3SettingsGroup(
                    title = "Album artwork sources",
                    items = listOf(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.motion_photos_on),
                            title = { Text("Apple Music album videos") },
                            description = {
                                Text("Play animated Apple Music album videos on album pages when available")
                            },
                            trailingContent = {
                                SettingsSwitch(
                                    checked = appleMusicAlbumVideos,
                                    onCheckedChange = onAppleMusicAlbumVideosChange,
                                )
                            },
                            onClick = { onAppleMusicAlbumVideosChange(!appleMusicAlbumVideos) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.tune),
                            title = { Text("Album video quality") },
                            description = {
                                Text("${albumVideoResolution.displayLabel} • Maximum resolution for animated album videos")
                            },
                            enabled = appleMusicAlbumVideos,
                            onClick = { showAlbumVideoQualityDialog = true },
                        ),
                    ),
                )
            }
        }
    }
}
