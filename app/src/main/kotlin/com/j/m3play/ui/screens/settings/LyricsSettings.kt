/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

package com.j.m3play.ui.screens.settings

import android.text.format.Formatter
import android.widget.Toast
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.j.m3play.LocalPlayerAwareWindowInsets
import com.j.m3play.R
import com.j.m3play.constants.*
import com.j.m3play.lyrics.M3PlayPhoneticProvider
import com.j.m3play.ui.component.*
import com.j.m3play.ui.utils.backToMain
import com.j.m3play.utils.rememberEnumPreference
import com.j.m3play.utils.rememberPreference
import com.mocharealm.accompanist.lyrics.phonetics.AndroidPackLoader
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

enum class LyricsPosition { LEFT, CENTER, RIGHT }

private const val V1_ONLY_NOTE = "Unavailable for Lyrics V2 • Available only for Lyrics V1"

private fun preferredProviderLabel(provider: PreferredLyricsProvider): String = when (provider) {
    PreferredLyricsProvider.LRCLIB -> "LrcLib"
    PreferredLyricsProvider.KUGOU -> "KuGou"
    PreferredLyricsProvider.BETTER_LYRICS -> "BetterLyrics"
    PreferredLyricsProvider.SIMPMUSIC -> "SimpMusic"
    PreferredLyricsProvider.YOULYPLUS -> "LyricsPlus (YouLy+)"
    PreferredLyricsProvider.UNISON -> "Unison"
    PreferredLyricsProvider.PAXSENIX -> "Paxsenix"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Display & Engine preferences
    val (useLyricsV2, onUseLyricsV2Change) = rememberPreference(UseLyricsV2Key, true)
    val (lyricsAboveArtwork, onLyricsAboveArtworkChange) = rememberPreference(ActiveLyricsAboveArtworkKey, false)
    val (lyricsPosition, onLyricsPositionChange) = rememberEnumPreference(LyricsTextPositionKey, LyricsPosition.LEFT)
    val (lyricsAnimation, onLyricsAnimationChange) = rememberEnumPreference(LyricsAnimationStyleKey, LyricsAnimationStyle.APPLE)
    val (lyricsClick, onLyricsClickChange) = rememberPreference(LyricsClickKey, true)
    val (lyricsScroll, onLyricsScrollChange) = rememberPreference(LyricsScrollKey, true)
    val (lyricsTextSize, onLyricsTextSizeChange) = rememberPreference(LyricsTextSizeKey, 26f)
    val (lyricsLineSpacing, onLyricsLineSpacingChange) = rememberPreference(LyricsLineSpacingKey, 1.3f)

    // Romanization & Translation preferences
    val (lyricsRomanizeAsMain, onLyricsRomanizeAsMainChange) = rememberPreference(LyricsRomanizeAsMainKey, false)
    val (lyricsRomanizeCyrillicByLine, onLyricsRomanizeCyrillicByLineChange) = rememberPreference(LyricsRomanizeCyrillicByLineKey, false)
    val (lyricsRomanizeJapanese, onLyricsRomanizeJapaneseChange) = rememberPreference(LyricsRomanizeJapaneseKey, true)
    val (lyricsRomanizeKorean, onLyricsRomanizeKoreanChange) = rememberPreference(LyricsRomanizeKoreanKey, true)
    val (lyricsRomanizeHindi, onLyricsRomanizeHindiChange) = rememberPreference(LyricsRomanizeHindiKey, true)
    val (lyricsRomanizePunjabi, onLyricsRomanizePunjabiChange) = rememberPreference(LyricsRomanizePunjabiKey, true)
    val (lyricsRomanizeRussian, onLyricsRomanizeRussianChange) = rememberPreference(LyricsRomanizeRussianKey, true)
    val (lyricsRomanizeUkrainian, onLyricsRomanizeUkrainianChange) = rememberPreference(LyricsRomanizeUkrainianKey, true)
    val (lyricsRomanizeSerbian, onLyricsRomanizeSerbianChange) = rememberPreference(LyricsRomanizeSerbianKey, true)
    val (lyricsRomanizeBulgarian, onLyricsRomanizeBulgarianChange) = rememberPreference(LyricsRomanizeBulgarianKey, true)
    val (lyricsRomanizeBelarusian, onLyricsRomanizeBelarusianChange) = rememberPreference(LyricsRomanizeBelarusianKey, true)
    val (lyricsRomanizeKyrgyz, onLyricsRomanizeKyrgyzChange) = rememberPreference(LyricsRomanizeKyrgyzKey, true)
    val (lyricsRomanizeMacedonian, onLyricsRomanizeMacedonianChange) = rememberPreference(LyricsRomanizeMacedonianKey, true)
    val (translateLyrics, onTranslateLyricsChange) = rememberPreference(TranslateLyricsKey, true)
    val (phoneticWifiOnly, onPhoneticWifiOnlyChange) = rememberPreference(PhoneticPacksWifiOnlyKey, false)

    // Providers & Preload preferences
    val (enableLrclib, onEnableLrclibChange) = rememberPreference(EnableLrcLibKey, true)
    val (enableMegalobiz, onEnableMegalobizChange) = rememberPreference(EnableMegalobizKey, true)
    val (enableKugou, onEnableKugouChange) = rememberPreference(EnableKugouKey, true)
    val (enableBetterLyrics, onEnableBetterLyricsChange) = rememberPreference(EnableBetterLyricsKey, true)
    val (enableSimpMusicLyrics, onEnableSimpMusicLyricsChange) = rememberPreference(EnableSimpMusicLyricsKey, true)
    val (enableYouLyPlus, onEnableYouLyPlusChange) = rememberPreference(EnableYouLyPlusKey, true)
    val (enableUnison, onEnableUnisonChange) = rememberPreference(EnableUnisonLyricsKey, true)
    val (enableYouTubeSubtitles, onEnableYouTubeSubtitlesChange) = rememberPreference(EnableYouTubeSubtitleLyricsKey, true)
    val (preferredProvider, onPreferredProviderChange) = rememberEnumPreference(PreferredLyricsProviderKey, PreferredLyricsProvider.LRCLIB)
    val (preloadQueueLyricsEnabled, onPreloadQueueLyricsEnabledChange) = rememberPreference(PreloadQueueLyricsEnabledKey, true)
    val (queueLyricsPreloadCount, onQueueLyricsPreloadCountChange) = rememberPreference(QueueLyricsPreloadCountKey, 1)

    // Dialog states
    var showLyricsPositionDialog by rememberSaveable { mutableStateOf(false) }
    var showLyricsAnimationDialog by rememberSaveable { mutableStateOf(false) }
    var showLyricsTextSizeDialog by rememberSaveable { mutableStateOf(false) }
    var showLyricsLineSpacingDialog by rememberSaveable { mutableStateOf(false) }
    var showPreferredProviderDialog by rememberSaveable { mutableStateOf(false) }
    var showPreloadCountDialog by rememberSaveable { mutableStateOf(false) }

    // Offline Phonetic Packs Manager state
    var refreshTrigger by remember { mutableIntStateOf(0) }
    val downloadingPacks = remember { mutableStateMapOf<String, Boolean>() }
    val cachedSizes = remember(refreshTrigger) {
        AndroidPackLoader.ALL_PACKS.associate { pack ->
            pack.packName to AndroidPackLoader.getCachedSizeBytes(context, pack.packName)
        }
    }
    val totalCachedBytes = remember(cachedSizes) { cachedSizes.values.sum() }
    val downloadedCount = remember(cachedSizes) { cachedSizes.values.count { it > 0L } }

    LaunchedEffect(phoneticWifiOnly) {
        AndroidPackLoader.setWifiOnly(context, phoneticWifiOnly)
    }

    if (showLyricsPositionDialog) {
        EnumDialog(
            onDismiss = { showLyricsPositionDialog = false },
            onSelect = { onLyricsPositionChange(it); showLyricsPositionDialog = false },
            title = stringResource(R.string.lyrics_text_position),
            current = lyricsPosition,
            values = LyricsPosition.values().toList(),
            valueText = { it.name },
        )
    }

    if (showLyricsAnimationDialog) {
        EnumDialog(
            onDismiss = { showLyricsAnimationDialog = false },
            onSelect = { onLyricsAnimationChange(it); showLyricsAnimationDialog = false },
            title = stringResource(R.string.lyrics_animation_style),
            current = lyricsAnimation,
            values = LyricsAnimationStyle.values().toList(),
            valueText = { it.name },
        )
    }

    if (showLyricsTextSizeDialog) {
        var tempTextSize by remember { mutableFloatStateOf(lyricsTextSize) }
        DefaultDialog(
            onDismiss = { showLyricsTextSizeDialog = false },
            buttons = {
                TextButton(onClick = { tempTextSize = 26f }) { Text(stringResource(R.string.reset)) }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = { showLyricsTextSizeDialog = false }) { Text(stringResource(android.R.string.cancel)) }
                TextButton(onClick = { onLyricsTextSizeChange(tempTextSize); showLyricsTextSizeDialog = false }) { Text(stringResource(android.R.string.ok)) }
            },
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
                Text(text = "${tempTextSize.roundToInt()} sp", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(bottom = 16.dp))
                M3PlaySlider(value = tempTextSize, onValueChange = { tempTextSize = it }, valueRange = 16f..36f, modifier = Modifier.fillMaxWidth())
            }
        }
    }

    if (showLyricsLineSpacingDialog) {
        var tempLineSpacing by remember { mutableFloatStateOf(lyricsLineSpacing) }
        DefaultDialog(
            onDismiss = { showLyricsLineSpacingDialog = false },
            buttons = {
                TextButton(onClick = { tempLineSpacing = 1.3f }) { Text(stringResource(R.string.reset)) }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = { showLyricsLineSpacingDialog = false }) { Text(stringResource(android.R.string.cancel)) }
                TextButton(onClick = { onLyricsLineSpacingChange(tempLineSpacing); showLyricsLineSpacingDialog = false }) { Text(stringResource(android.R.string.ok)) }
            },
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
                Text(text = "${String.format("%.1f", tempLineSpacing)}x", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(bottom = 16.dp))
                M3PlaySlider(value = tempLineSpacing, onValueChange = { tempLineSpacing = it }, valueRange = 1.0f..2.0f, modifier = Modifier.fillMaxWidth())
            }
        }
    }

    if (showPreferredProviderDialog) {
        EnumDialog(
            onDismiss = { showPreferredProviderDialog = false },
            onSelect = { onPreferredProviderChange(it); showPreferredProviderDialog = false },
            title = stringResource(R.string.set_first_lyrics_provider),
            current = preferredProvider,
            values = listOf(
                PreferredLyricsProvider.LRCLIB,
                PreferredLyricsProvider.KUGOU,
                PreferredLyricsProvider.BETTER_LYRICS,
                PreferredLyricsProvider.SIMPMUSIC,
                PreferredLyricsProvider.YOULYPLUS,
                PreferredLyricsProvider.UNISON,
                PreferredLyricsProvider.PAXSENIX,
            ),
            valueText = { preferredProviderLabel(it) },
        )
    }

    if (showPreloadCountDialog) {
        var tempCount by remember { mutableIntStateOf(queueLyricsPreloadCount) }
        DefaultDialog(
            onDismiss = { showPreloadCountDialog = false },
            buttons = {
                TextButton(onClick = { tempCount = 1 }) { Text(stringResource(R.string.reset)) }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = { showPreloadCountDialog = false }) { Text(stringResource(android.R.string.cancel)) }
                TextButton(onClick = { onQueueLyricsPreloadCountChange(tempCount); showPreloadCountDialog = false }) { Text(stringResource(android.R.string.ok)) }
            },
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
                Text(
                    text = if (tempCount == 0) "Off" else "$tempCount songs",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
                M3PlaySlider(
                    value = tempCount.toFloat(),
                    onValueChange = { tempCount = it.roundToInt() },
                    valueRange = 0f..10f,
                    steps = 9,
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
                title = { Text(stringResource(R.string.lyrics), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(
                        onClick = navController::navigateUp,
                        onLongClick = navController::backToMain,
                    ) {
                        Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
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
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // --- 1. DISPLAY & ENGINE ---
            item {
                Material3SettingsGroup(
                    title = "Display & Engine",
                    items = listOf(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.lyrics),
                            title = { Text(stringResource(R.string.lyrics_v2_experimental)) },
                            description = { Text(stringResource(R.string.lyrics_v2_description)) },
                            trailingContent = {
                                Switch(
                                    checked = useLyricsV2,
                                    onCheckedChange = onUseLyricsV2Change,
                                    thumbContent = {
                                        Icon(
                                            painterResource(if (useLyricsV2) R.drawable.check else R.drawable.close),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onUseLyricsV2Change(!useLyricsV2) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.lyrics),
                            title = { Text(stringResource(R.string.lyrics_above_artwork)) },
                            description = { Text(stringResource(R.string.lyrics_above_artwork_description)) },
                            trailingContent = {
                                Switch(
                                    checked = lyricsAboveArtwork,
                                    onCheckedChange = onLyricsAboveArtworkChange,
                                    thumbContent = {
                                        Icon(
                                            painterResource(if (lyricsAboveArtwork) R.drawable.check else R.drawable.close),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onLyricsAboveArtworkChange(!lyricsAboveArtwork) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.lyrics),
                            title = { Text(stringResource(R.string.lyrics_text_position)) },
                            description = { Text(if (useLyricsV2) V1_ONLY_NOTE else lyricsPosition.name) },
                            enabled = !useLyricsV2,
                            onClick = { showLyricsPositionDialog = true },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.animation),
                            title = { Text(stringResource(R.string.lyrics_animation_style)) },
                            description = { Text(if (useLyricsV2) V1_ONLY_NOTE else lyricsAnimation.name) },
                            enabled = !useLyricsV2,
                            onClick = { showLyricsAnimationDialog = true },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.text_fields),
                            title = { Text(stringResource(R.string.lyrics_text_size)) },
                            description = { Text(if (useLyricsV2) V1_ONLY_NOTE else "${lyricsTextSize.roundToInt()} sp") },
                            enabled = !useLyricsV2,
                            onClick = { showLyricsTextSizeDialog = true },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.text_fields),
                            title = { Text(stringResource(R.string.lyrics_line_spacing)) },
                            description = { Text(if (useLyricsV2) V1_ONLY_NOTE else "${String.format("%.1f", lyricsLineSpacing)}x") },
                            enabled = !useLyricsV2,
                            onClick = { showLyricsLineSpacingDialog = true },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.lyrics),
                            title = { Text(stringResource(R.string.lyrics_click_change)) },
                            trailingContent = {
                                Switch(
                                    checked = lyricsClick,
                                    onCheckedChange = onLyricsClickChange,
                                    thumbContent = {
                                        Icon(
                                            painterResource(if (lyricsClick) R.drawable.check else R.drawable.close),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onLyricsClickChange(!lyricsClick) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.lyrics),
                            title = { Text(stringResource(R.string.lyrics_auto_scroll)) },
                            trailingContent = {
                                Switch(
                                    checked = lyricsScroll,
                                    onCheckedChange = onLyricsScrollChange,
                                    thumbContent = {
                                        Icon(
                                            painterResource(if (lyricsScroll) R.drawable.check else R.drawable.close),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onLyricsScrollChange(!lyricsScroll) },
                        ),
                    ),
                )
            }

            // --- 2. ROMANIZATION & TRANSLATION ---
            item {
                val romanizeLanguageItems = listOf(
                    Triple(R.string.lyrics_romanize_japanese, lyricsRomanizeJapanese, onLyricsRomanizeJapaneseChange),
                    Triple(R.string.lyrics_romanize_korean, lyricsRomanizeKorean, onLyricsRomanizeKoreanChange),
                    Triple(R.string.lyrics_romanize_hindi, lyricsRomanizeHindi, onLyricsRomanizeHindiChange),
                    Triple(R.string.lyrics_romanize_punjabi, lyricsRomanizePunjabi, onLyricsRomanizePunjabiChange),
                    Triple(R.string.lyrics_romanize_russian, lyricsRomanizeRussian, onLyricsRomanizeRussianChange),
                    Triple(R.string.lyrics_romanize_ukrainian, lyricsRomanizeUkrainian, onLyricsRomanizeUkrainianChange),
                    Triple(R.string.lyrics_romanize_serbian, lyricsRomanizeSerbian, onLyricsRomanizeSerbianChange),
                    Triple(R.string.lyrics_romanize_bulgarian, lyricsRomanizeBulgarian, onLyricsRomanizeBulgarianChange),
                    Triple(R.string.lyrics_romanize_belarusian, lyricsRomanizeBelarusian, onLyricsRomanizeBelarusianChange),
                    Triple(R.string.lyrics_romanize_kyrgyz, lyricsRomanizeKyrgyz, onLyricsRomanizeKyrgyzChange),
                    Triple(R.string.lyrics_romanize_macedonian, lyricsRomanizeMacedonian, onLyricsRomanizeMacedonianChange),
                )
                val allLanguagesState = when {
                    romanizeLanguageItems.all { it.second } -> ToggleableState.On
                    romanizeLanguageItems.none { it.second } -> ToggleableState.Off
                    else -> ToggleableState.Indeterminate
                }

                Material3SettingsGroup(
                    title = "Romanization & Translation",
                    items = buildList {
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.queue_music),
                                title = { Text(stringResource(R.string.lyrics_romanize_as_main)) },
                                description = { Text(stringResource(R.string.lyrics_romanize_as_main_desc)) },
                                trailingContent = {
                                    Switch(
                                        checked = lyricsRomanizeAsMain,
                                        onCheckedChange = onLyricsRomanizeAsMainChange,
                                        thumbContent = {
                                            Icon(
                                                painterResource(if (lyricsRomanizeAsMain) R.drawable.check else R.drawable.close),
                                                contentDescription = null,
                                                modifier = Modifier.size(SwitchDefaults.IconSize),
                                            )
                                        },
                                    )
                                },
                                onClick = { onLyricsRomanizeAsMainChange(!lyricsRomanizeAsMain) },
                            )
                        )
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.info),
                                title = { Text(stringResource(R.string.line_by_line_option_title)) },
                                description = { Text(stringResource(R.string.line_by_line_option_desc)) },
                                trailingContent = {
                                    Switch(
                                        checked = lyricsRomanizeCyrillicByLine,
                                        onCheckedChange = onLyricsRomanizeCyrillicByLineChange,
                                        thumbContent = {
                                            Icon(
                                                painterResource(if (lyricsRomanizeCyrillicByLine) R.drawable.check else R.drawable.close),
                                                contentDescription = null,
                                                modifier = Modifier.size(SwitchDefaults.IconSize),
                                            )
                                        },
                                    )
                                },
                                onClick = { onLyricsRomanizeCyrillicByLineChange(!lyricsRomanizeCyrillicByLine) },
                            )
                        )
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.language),
                                title = { Text(stringResource(R.string.lyrics_romanize_all_languages)) },
                                trailingContent = {
                                    TriStateCheckbox(
                                        state = allLanguagesState,
                                        onClick = {
                                            val next = allLanguagesState != ToggleableState.On
                                            romanizeLanguageItems.forEach { (_, _, setter) -> setter(next) }
                                        },
                                    )
                                },
                                onClick = {
                                    val next = allLanguagesState != ToggleableState.On
                                    romanizeLanguageItems.forEach { (_, _, setter) -> setter(next) }
                                },
                            )
                        )
                        romanizeLanguageItems.forEach { (titleRes, checked, onChange) ->
                            add(
                                Material3SettingsItem(
                                    icon = painterResource(R.drawable.lyrics),
                                    title = { Text(stringResource(titleRes)) },
                                    trailingContent = {
                                        Switch(
                                            checked = checked,
                                            onCheckedChange = onChange,
                                            thumbContent = {
                                                Icon(
                                                    painterResource(if (checked) R.drawable.check else R.drawable.close),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(SwitchDefaults.IconSize),
                                                )
                                            },
                                        )
                                    },
                                    onClick = { onChange(!checked) },
                                )
                            )
                        }
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.translate),
                                title = { Text(stringResource(R.string.auto_translate_lyrics)) },
                                description = { Text(stringResource(R.string.auto_translate_lyrics_desc)) },
                                trailingContent = {
                                    Switch(
                                        checked = translateLyrics,
                                        onCheckedChange = onTranslateLyricsChange,
                                        thumbContent = {
                                            Icon(
                                                painterResource(if (translateLyrics) R.drawable.check else R.drawable.close),
                                                contentDescription = null,
                                                modifier = Modifier.size(SwitchDefaults.IconSize),
                                            )
                                        },
                                    )
                                },
                                onClick = { onTranslateLyricsChange(!translateLyrics) },
                            )
                        )
                    },
                )
            }

            // --- 3. OFFLINE PHONETIC PACKS ---
            item {
                Material3SettingsGroup(
                    title = "Offline Phonetic Packs",
                    items = buildList {
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.offline),
                                title = { Text("$downloadedCount / ${AndroidPackLoader.ALL_PACKS.size} packs downloaded") },
                                description = {
                                    Text(
                                        if (totalCachedBytes > 0L) {
                                            "Storage used: ${Formatter.formatShortFileSize(context, totalCachedBytes)}"
                                        } else {
                                            "Downloaded on demand when playing CJK lyrics"
                                        }
                                    )
                                },
                            )
                        )
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.wifi_proxy),
                                title = { Text(stringResource(R.string.auto_download_wifi_only)) },
                                description = { Text(stringResource(R.string.pause_background_packs_mobile)) },
                                trailingContent = {
                                    Switch(
                                        checked = phoneticWifiOnly,
                                        onCheckedChange = { enabled ->
                                            onPhoneticWifiOnlyChange(enabled)
                                            AndroidPackLoader.setWifiOnly(context, enabled)
                                        },
                                        thumbContent = {
                                            Icon(
                                                painterResource(if (phoneticWifiOnly) R.drawable.check else R.drawable.close),
                                                contentDescription = null,
                                                modifier = Modifier.size(SwitchDefaults.IconSize),
                                            )
                                        },
                                    )
                                },
                                onClick = {
                                    val next = !phoneticWifiOnly
                                    onPhoneticWifiOnlyChange(next)
                                    AndroidPackLoader.setWifiOnly(context, next)
                                },
                            )
                        )
                        AndroidPackLoader.ALL_PACKS.forEach { pack ->
                            val cachedBytes = cachedSizes[pack.packName] ?: 0L
                            val isDownloaded = cachedBytes > 0L
                            val isDownloading = downloadingPacks[pack.packName] == true
                            val displaySize = Formatter.formatShortFileSize(
                                context,
                                if (isDownloaded) cachedBytes else pack.approxBytes,
                            )
                            val statusText = when {
                                isDownloading -> "Downloading… (~$displaySize)"
                                isDownloaded -> "Ready offline • $displaySize"
                                else -> "Not downloaded • ~$displaySize"
                            }

                            add(
                                Material3SettingsItem(
                                    icon = painterResource(R.drawable.language),
                                    title = { Text(pack.title) },
                                    description = { Text("${pack.subtitle}\n$statusText") },
                                    trailingContent = {
                                        when {
                                            isDownloading -> {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(24.dp),
                                                    strokeWidth = 2.5.dp,
                                                )
                                            }
                                            isDownloaded -> {
                                                IconButton(
                                                    onClick = {
                                                        AndroidPackLoader.deletePack(context, pack.packName)
                                                        M3PlayPhoneticProvider.invalidatePackCache(pack.packName)
                                                        refreshTrigger++
                                                        Toast.makeText(context, "Removed ${pack.title}", Toast.LENGTH_SHORT).show()
                                                    },
                                                    onLongClick = {},
                                                ) {
                                                    Icon(
                                                        painter = painterResource(R.drawable.delete),
                                                        contentDescription = "Delete ${pack.title}",
                                                        tint = MaterialTheme.colorScheme.error,
                                                    )
                                                }
                                            }
                                            else -> {
                                                IconButton(
                                                    onClick = {
                                                        downloadingPacks[pack.packName] = true
                                                        scope.launch {
                                                            val result = withContext(Dispatchers.IO) {
                                                                runCatching {
                                                                    AndroidPackLoader.downloadPack(
                                                                        context = context,
                                                                        packName = pack.packName,
                                                                        bypassWifiCheck = true,
                                                                    )
                                                                    M3PlayPhoneticProvider.invalidatePackCache(pack.packName)
                                                                }
                                                            }
                                                            downloadingPacks.remove(pack.packName)
                                                            refreshTrigger++
                                                            if (result.isSuccess) {
                                                                Toast.makeText(context, "Downloaded ${pack.title}", Toast.LENGTH_SHORT).show()
                                                            } else {
                                                                Toast.makeText(
                                                                    context,
                                                                    "Download failed: ${result.exceptionOrNull()?.message ?: "Network error"}",
                                                                    Toast.LENGTH_SHORT,
                                                                ).show()
                                                            }
                                                        }
                                                    },
                                                    onLongClick = {},
                                                ) {
                                                    Icon(
                                                        painter = painterResource(R.drawable.download),
                                                        contentDescription = "Download ${pack.title}",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                    )
                                                }
                                            }
                                        }
                                    },
                                )
                            )
                        }
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.download),
                                title = { Text(stringResource(R.string.download_all_packs)) },
                                description = {
                                    Text(
                                        if (downloadedCount < AndroidPackLoader.ALL_PACKS.size) {
                                            "Download remaining ${AndroidPackLoader.ALL_PACKS.size - downloadedCount} phonetic pack(s)"
                                        } else {
                                            "All phonetic packs are ready offline"
                                        }
                                    )
                                },
                                enabled = downloadedCount < AndroidPackLoader.ALL_PACKS.size && downloadingPacks.isEmpty(),
                                onClick = {
                                    val missing = AndroidPackLoader.ALL_PACKS.filter { (cachedSizes[it.packName] ?: 0L) == 0L }
                                    if (missing.isEmpty()) return@Material3SettingsItem
                                    scope.launch {
                                        for (pack in missing) {
                                            if (downloadingPacks[pack.packName] == true) continue
                                            downloadingPacks[pack.packName] = true
                                            withContext(Dispatchers.IO) {
                                                runCatching {
                                                    AndroidPackLoader.downloadPack(context, pack.packName, bypassWifiCheck = true)
                                                    M3PlayPhoneticProvider.invalidatePackCache(pack.packName)
                                                }
                                            }
                                            downloadingPacks.remove(pack.packName)
                                            refreshTrigger++
                                        }
                                        Toast.makeText(context, context.getString(R.string.phonetic_packs_updated), Toast.LENGTH_SHORT).show()
                                    }
                                },
                            )
                        )
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.delete),
                                title = { Text(stringResource(R.string.delete_all_packs)) },
                                description = { Text(stringResource(R.string.free_up_offline_dictionary)) },
                                enabled = downloadedCount > 0 && downloadingPacks.isEmpty(),
                                onClick = {
                                    AndroidPackLoader.deleteAllPacks(context)
                                    M3PlayPhoneticProvider.invalidatePackCache(null)
                                    refreshTrigger++
                                    Toast.makeText(context, context.getString(R.string.cleared_offline_phonetic_packs), Toast.LENGTH_SHORT).show()
                                },
                            )
                        )
                    },
                )
            }

            // --- 4. PROVIDERS & PRIORITY ---
            item {
                Material3SettingsGroup(
                    title = "Providers & Priority",
                    items = listOf(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.lyrics),
                            title = { Text(stringResource(R.string.set_first_lyrics_provider)) },
                            description = { Text(preferredProviderLabel(preferredProvider)) },
                            onClick = { showPreferredProviderDialog = true },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.lyrics),
                            title = { Text(stringResource(R.string.enable_lrclib)) },
                            trailingContent = {
                                Switch(
                                    checked = enableLrclib,
                                    onCheckedChange = onEnableLrclibChange,
                                    thumbContent = {
                                        Icon(
                                            painterResource(if (enableLrclib) R.drawable.check else R.drawable.close),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onEnableLrclibChange(!enableLrclib) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.lyrics),
                            title = { Text("Megalobiz") },
                            trailingContent = {
                                Switch(
                                    checked = enableMegalobiz,
                                    onCheckedChange = onEnableMegalobizChange,
                                    thumbContent = {
                                        Icon(
                                            painterResource(if (enableMegalobiz) R.drawable.check else R.drawable.close),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onEnableMegalobizChange(!enableMegalobiz) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.lyrics),
                            title = { Text(stringResource(R.string.enable_kugou)) },
                            trailingContent = {
                                Switch(
                                    checked = enableKugou,
                                    onCheckedChange = onEnableKugouChange,
                                    thumbContent = {
                                        Icon(
                                            painterResource(if (enableKugou) R.drawable.check else R.drawable.close),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onEnableKugouChange(!enableKugou) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.lyrics),
                            title = { Text(stringResource(R.string.enable_betterlyrics)) },
                            trailingContent = {
                                Switch(
                                    checked = enableBetterLyrics,
                                    onCheckedChange = onEnableBetterLyricsChange,
                                    thumbContent = {
                                        Icon(
                                            painterResource(if (enableBetterLyrics) R.drawable.check else R.drawable.close),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onEnableBetterLyricsChange(!enableBetterLyrics) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.lyrics),
                            title = { Text(stringResource(R.string.enable_simpmusic_lyrics)) },
                            trailingContent = {
                                Switch(
                                    checked = enableSimpMusicLyrics,
                                    onCheckedChange = onEnableSimpMusicLyricsChange,
                                    thumbContent = {
                                        Icon(
                                            painterResource(if (enableSimpMusicLyrics) R.drawable.check else R.drawable.close),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onEnableSimpMusicLyricsChange(!enableSimpMusicLyrics) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.lyrics),
                            title = { Text(stringResource(R.string.enable_youlyplus)) },
                            trailingContent = {
                                Switch(
                                    checked = enableYouLyPlus,
                                    onCheckedChange = onEnableYouLyPlusChange,
                                    thumbContent = {
                                        Icon(
                                            painterResource(if (enableYouLyPlus) R.drawable.check else R.drawable.close),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onEnableYouLyPlusChange(!enableYouLyPlus) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.lyrics),
                            title = { Text("Unison") },
                            trailingContent = {
                                Switch(
                                    checked = enableUnison,
                                    onCheckedChange = onEnableUnisonChange,
                                    thumbContent = {
                                        Icon(
                                            painterResource(if (enableUnison) R.drawable.check else R.drawable.close),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onEnableUnisonChange(!enableUnison) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.lyrics),
                            title = { Text(stringResource(R.string.enable_youtube_subtitles)) },
                            description = { Text(stringResource(R.string.enable_youtube_subtitles_desc)) },
                            trailingContent = {
                                Switch(
                                    checked = enableYouTubeSubtitles,
                                    onCheckedChange = onEnableYouTubeSubtitlesChange,
                                    thumbContent = {
                                        Icon(
                                            painterResource(if (enableYouTubeSubtitles) R.drawable.check else R.drawable.close),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onEnableYouTubeSubtitlesChange(!enableYouTubeSubtitles) },
                        ),
                    ),
                )
            }

            // --- 5. QUEUE PRELOADING ---
            item {
                Material3SettingsGroup(
                    title = "Queue Preloading",
                    items = buildList {
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.lyrics),
                                title = { Text(stringResource(R.string.preload_queue_lyrics)) },
                                trailingContent = {
                                    Switch(
                                        checked = preloadQueueLyricsEnabled,
                                        onCheckedChange = onPreloadQueueLyricsEnabledChange,
                                        thumbContent = {
                                            Icon(
                                                painterResource(if (preloadQueueLyricsEnabled) R.drawable.check else R.drawable.close),
                                                contentDescription = null,
                                                modifier = Modifier.size(SwitchDefaults.IconSize),
                                            )
                                        },
                                    )
                                },
                                onClick = { onPreloadQueueLyricsEnabledChange(!preloadQueueLyricsEnabled) },
                            )
                        )
                        if (preloadQueueLyricsEnabled) {
                            add(
                                Material3SettingsItem(
                                    icon = painterResource(R.drawable.lyrics),
                                    title = { Text(stringResource(R.string.queue_lyrics_preload_count)) },
                                    description = { Text(if (queueLyricsPreloadCount == 0) "Off" else queueLyricsPreloadCount.toString()) },
                                    onClick = { showPreloadCountDialog = true },
                                )
                            )
                        }
                    },
                )
            }
        }
    }
}
