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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
    val (lyricsPosition, onLyricsPositionChange) = rememberEnumPreference(LyricsTextPositionKey, LyricsPosition.LEFT)
    val (lyricsAnimation, onLyricsAnimationChange) = rememberEnumPreference(LyricsAnimationStyleKey, LyricsAnimationStyle.APPLE)
    val (lyricsClick, onLyricsClickChange) = rememberPreference(LyricsClickKey, true)
    val (lyricsScroll, onLyricsScrollChange) = rememberPreference(LyricsScrollKey, true)
    val (lyricsTextSize, onLyricsTextSizeChange) = rememberPreference(LyricsTextSizeKey, 26f)
    val (lyricsLineSpacing, onLyricsLineSpacingChange) = rememberPreference(LyricsLineSpacingKey, 1.3f)

    // Romanization & Translation preferences
    val (lyricsRomanizeJapanese, onLyricsRomanizeJapaneseChange) = rememberPreference(LyricsRomanizeJapaneseKey, true)
    val (lyricsRomanizeKorean, onLyricsRomanizeKoreanChange) = rememberPreference(LyricsRomanizeKoreanKey, true)
    val (lyricsRomanizeHindi, onLyricsRomanizeHindiChange) = rememberPreference(LyricsRomanizeHindiKey, true)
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
    val (preferredProvider, onPreferredProviderChange) = rememberEnumPreference(PreferredLyricsProviderKey, PreferredLyricsProvider.LRCLIB)
    val (preloadQueueLyricsEnabled, onPreloadQueueLyricsEnabledChange) = rememberPreference(PreloadQueueLyricsEnabledKey, true)
    val (queueLyricsPreloadCount, onQueueLyricsPreloadCountChange) = rememberPreference(QueueLyricsPreloadCountKey, 1)

    // Dialog states
    var showLyricsPositionDialog by rememberSaveable { mutableStateOf(false) }
    var showLyricsAnimationDialog by rememberSaveable { mutableStateOf(false) }
    var showLyricsTextSizeDialog by rememberSaveable { mutableStateOf(false) }
    var showLyricsLineSpacingDialog by rememberSaveable { mutableStateOf(false) }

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
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // --- 1. LYRICS DISPLAY & ENGINE ---
            item {
                Material3SettingsGroup(
                    title = "Display & Engine",
                    items = listOf(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.lyrics),
                            title = { Text("Lyrics V2 (Experimental)") },
                            description = { Text("Use the fluid word-synced lyrics engine") },
                            trailingContent = {
                                Switch(
                                    checked = useLyricsV2,
                                    onCheckedChange = onUseLyricsV2Change,
                                    thumbContent = { Icon(painterResource(if (useLyricsV2) R.drawable.check else R.drawable.close), null, modifier = Modifier.size(SwitchDefaults.IconSize)) },
                                )
                            },
                            onClick = { onUseLyricsV2Change(!useLyricsV2) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.lyrics),
                            title = { Text(stringResource(R.string.lyrics_text_position)) },
                            description = { Text(lyricsPosition.name) },
                            onClick = { showLyricsPositionDialog = true },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.animation),
                            title = { Text(stringResource(R.string.lyrics_animation_style)) },
                            description = { Text(lyricsAnimation.name) },
                            onClick = { showLyricsAnimationDialog = true },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.text_fields),
                            title = { Text(stringResource(R.string.lyrics_text_size)) },
                            description = { Text("${lyricsTextSize.roundToInt()} sp") },
                            onClick = { showLyricsTextSizeDialog = true },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.text_fields),
                            title = { Text(stringResource(R.string.lyrics_line_spacing)) },
                            description = { Text("${String.format("%.1f", lyricsLineSpacing)}x") },
                            onClick = { showLyricsLineSpacingDialog = true },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.lyrics),
                            title = { Text(stringResource(R.string.lyrics_click_change)) },
                            trailingContent = {
                                Switch(
                                    checked = lyricsClick,
                                    onCheckedChange = onLyricsClickChange,
                                    thumbContent = { Icon(painterResource(if (lyricsClick) R.drawable.check else R.drawable.close), null, modifier = Modifier.size(SwitchDefaults.IconSize)) },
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
                                    thumbContent = { Icon(painterResource(if (lyricsScroll) R.drawable.check else R.drawable.close), null, modifier = Modifier.size(SwitchDefaults.IconSize)) },
                                )
                            },
                            onClick = { onLyricsScrollChange(!lyricsScroll) },
                        ),
                    ),
                )
            }

            // --- 2. ROMANIZATION & TRANSLATION ---
            item {
                PreferenceGroupTitle(
                    title = "Romanization & Translation",
                    modifier = Modifier.padding(start = 24.dp, bottom = 4.dp),
                )
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(26.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f)),
                    elevation = CardDefaults.cardElevation(0.dp),
                ) {
                    Column(Modifier.padding(vertical = 12.dp)) {
                        SwitchPreference(
                            title = { Text(stringResource(R.string.lyrics_romanize_japanese)) },
                            icon = { Icon(painterResource(R.drawable.lyrics), null) },
                            checked = lyricsRomanizeJapanese,
                            onCheckedChange = onLyricsRomanizeJapaneseChange,
                        )
                        SwitchPreference(
                            title = { Text(stringResource(R.string.lyrics_romanize_korean)) },
                            icon = { Icon(painterResource(R.drawable.lyrics), null) },
                            checked = lyricsRomanizeKorean,
                            onCheckedChange = onLyricsRomanizeKoreanChange,
                        )
                        SwitchPreference(
                            title = { Text(stringResource(R.string.lyrics_romanize_hindi)) },
                            icon = { Icon(painterResource(R.drawable.lyrics), null) },
                            checked = lyricsRomanizeHindi,
                            onCheckedChange = onLyricsRomanizeHindiChange,
                        )
                        SwitchPreference(
                            title = { Text(stringResource(R.string.auto_translate_lyrics)) },
                            description = stringResource(R.string.auto_translate_lyrics_desc),
                            icon = { Icon(painterResource(R.drawable.translate), null) },
                            checked = translateLyrics,
                            onCheckedChange = onTranslateLyricsChange,
                        )
                    }
                }
            }

            // --- 3. OFFLINE PHONETIC PACKS MANAGER ---
            item {
                PreferenceGroupTitle(
                    title = "Offline Phonetic Packs",
                    modifier = Modifier.padding(start = 24.dp, bottom = 4.dp),
                )
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(26.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f)),
                    elevation = CardDefaults.cardElevation(0.dp),
                ) {
                    Column(Modifier.padding(vertical = 12.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.offline),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "$downloadedCount / ${AndroidPackLoader.ALL_PACKS.size} packs downloaded",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = if (totalCachedBytes > 0L) {
                                        "Storage used: ${Formatter.formatShortFileSize(context, totalCachedBytes)}"
                                    } else {
                                        "Downloaded on demand when playing CJK lyrics"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        SwitchPreference(
                            title = { Text("Auto-download on Wi-Fi only") },
                            description = "Pause automatic background pack downloads on mobile data",
                            icon = { Icon(painterResource(R.drawable.wifi_proxy), null) },
                            checked = phoneticWifiOnly,
                            onCheckedChange = { enabled ->
                                onPhoneticWifiOnlyChange(enabled)
                                AndroidPackLoader.setWifiOnly(context, enabled)
                            },
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        )

                        AndroidPackLoader.ALL_PACKS.forEach { pack ->
                            val cachedBytes = cachedSizes[pack.packName] ?: 0L
                            val isDownloaded = cachedBytes > 0L
                            val isDownloading = downloadingPacks[pack.packName] == true
                            val displaySize = Formatter.formatShortFileSize(
                                context,
                                if (isDownloaded) cachedBytes else pack.approxBytes,
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = pack.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = pack.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = when {
                                            isDownloading -> "Downloading… (~$displaySize)"
                                            isDownloaded -> "Ready offline • $displaySize"
                                            else -> "Not downloaded • ~$displaySize"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isDownloaded) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(top = 2.dp),
                                    )
                                }

                                Spacer(Modifier.width(12.dp))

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
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val missing = AndroidPackLoader.ALL_PACKS.filter { (cachedSizes[it.packName] ?: 0L) == 0L }
                                    if (missing.isEmpty()) return@OutlinedButton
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
                                        Toast.makeText(context, "Phonetic packs updated", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                enabled = downloadedCount < AndroidPackLoader.ALL_PACKS.size && downloadingPacks.isEmpty(),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(painterResource(R.drawable.download), null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Download All")
                            }

                            OutlinedButton(
                                onClick = {
                                    AndroidPackLoader.deleteAllPacks(context)
                                    M3PlayPhoneticProvider.invalidatePackCache(null)
                                    refreshTrigger++
                                    Toast.makeText(context, "Cleared offline phonetic packs", Toast.LENGTH_SHORT).show()
                                },
                                enabled = downloadedCount > 0 && downloadingPacks.isEmpty(),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(painterResource(R.drawable.delete), null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Delete All")
                            }
                        }
                    }
                }
            }

            // --- 4. LYRICS PROVIDERS & PRIORITY ---
            item {
                PreferenceGroupTitle(
                    title = "Providers & Priority",
                    modifier = Modifier.padding(start = 24.dp, bottom = 4.dp),
                )
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(26.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f)),
                    elevation = CardDefaults.cardElevation(0.dp),
                ) {
                    Column(Modifier.padding(vertical = 12.dp)) {
                        ListPreference(
                            title = { Text(stringResource(R.string.set_first_lyrics_provider)) },
                            icon = { Icon(painterResource(R.drawable.lyrics), null) },
                            selectedValue = preferredProvider,
                            values = listOf(
                                PreferredLyricsProvider.LRCLIB,
                                PreferredLyricsProvider.KUGOU,
                                PreferredLyricsProvider.BETTER_LYRICS,
                                PreferredLyricsProvider.SIMPMUSIC,
                                PreferredLyricsProvider.YOULYPLUS,
                                PreferredLyricsProvider.UNISON,
                                PreferredLyricsProvider.PAXSENIX,
                            ),
                            valueText = {
                                when (it) {
                                    PreferredLyricsProvider.LRCLIB -> "LrcLib"
                                    PreferredLyricsProvider.KUGOU -> "KuGou"
                                    PreferredLyricsProvider.BETTER_LYRICS -> "BetterLyrics"
                                    PreferredLyricsProvider.SIMPMUSIC -> "SimpMusic"
                                    PreferredLyricsProvider.YOULYPLUS -> "LyricsPlus (YouLy+)"
                                    PreferredLyricsProvider.UNISON -> "Unison"
                                    PreferredLyricsProvider.PAXSENIX -> "Paxsenix"
                                }
                            },
                            onValueSelected = onPreferredProviderChange,
                        )
                        SwitchPreference(
                            title = { Text(stringResource(R.string.enable_lrclib)) },
                            icon = { Icon(painterResource(R.drawable.lyrics), null) },
                            checked = enableLrclib,
                            onCheckedChange = onEnableLrclibChange,
                        )
                        SwitchPreference(
                            title = { Text("Megalobiz") },
                            icon = { Icon(painterResource(R.drawable.lyrics), null) },
                            checked = enableMegalobiz,
                            onCheckedChange = onEnableMegalobizChange,
                        )
                        SwitchPreference(
                            title = { Text(stringResource(R.string.enable_kugou)) },
                            icon = { Icon(painterResource(R.drawable.lyrics), null) },
                            checked = enableKugou,
                            onCheckedChange = onEnableKugouChange,
                        )
                        SwitchPreference(
                            title = { Text(stringResource(R.string.enable_betterlyrics)) },
                            icon = { Icon(painterResource(R.drawable.lyrics), null) },
                            checked = enableBetterLyrics,
                            onCheckedChange = onEnableBetterLyricsChange,
                        )
                        SwitchPreference(
                            title = { Text(stringResource(R.string.enable_simpmusic_lyrics)) },
                            icon = { Icon(painterResource(R.drawable.lyrics), null) },
                            checked = enableSimpMusicLyrics,
                            onCheckedChange = onEnableSimpMusicLyricsChange,
                        )
                        SwitchPreference(
                            title = { Text("Enable YouLyPlus") },
                            icon = { Icon(painterResource(R.drawable.lyrics), null) },
                            checked = enableYouLyPlus,
                            onCheckedChange = onEnableYouLyPlusChange,
                        )
                        SwitchPreference(
                            title = { Text("Unison") },
                            icon = { Icon(painterResource(R.drawable.lyrics), null) },
                            checked = enableUnison,
                            onCheckedChange = onEnableUnisonChange,
                        )
                    }
                }
            }

            // --- 5. QUEUE PRELOADING ---
            item {
                PreferenceGroupTitle(
                    title = "Queue Preloading",
                    modifier = Modifier.padding(start = 24.dp, bottom = 4.dp),
                )
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(26.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f)),
                    elevation = CardDefaults.cardElevation(0.dp),
                ) {
                    Column(Modifier.padding(vertical = 12.dp)) {
                        SwitchPreference(
                            title = { Text(stringResource(R.string.preload_queue_lyrics)) },
                            icon = { Icon(painterResource(R.drawable.lyrics), null) },
                            checked = preloadQueueLyricsEnabled,
                            onCheckedChange = onPreloadQueueLyricsEnabledChange,
                        )
                        AnimatedVisibility(
                            visible = preloadQueueLyricsEnabled,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut(),
                        ) {
                            NumberPickerPreference(
                                title = { Text(stringResource(R.string.queue_lyrics_preload_count)) },
                                icon = { Icon(painterResource(R.drawable.lyrics), null) },
                                value = queueLyricsPreloadCount,
                                onValueChange = onQueueLyricsPreloadCountChange,
                                minValue = 0,
                                maxValue = 10,
                                valueText = { if (it == 0) "Off" else it.toString() },
                            )
                        }
                    }
                }
            }
        }
    }
}
