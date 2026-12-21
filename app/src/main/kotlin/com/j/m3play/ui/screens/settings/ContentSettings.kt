/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

package com.j.m3play.ui.screens.settings

import com.j.m3play.constants.ShowHomeSpeedDialKey
import com.j.m3play.constants.ShowHomeCommunityKey
import com.j.m3play.constants.ShowHomeChartsKey
import com.j.m3play.constants.ShowHomeMoodsKey
import com.j.m3play.constants.ShowHomeEndlessMoodFeedsKey

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.navigation.NavController
import com.j.m3play.LocalPlayerAwareWindowInsets
import com.j.m3play.R
import com.j.m3play.constants.*
import com.j.m3play.innertube.YouTube
import com.j.m3play.ui.component.*
import com.j.m3play.ui.utils.backToMain
import com.j.m3play.utils.rememberEnumPreference
import com.j.m3play.utils.rememberPreference
import com.j.m3play.utils.setAppLocale
import dev.chrisbanes.haze.rememberHazeState
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContentSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val context = LocalContext.current

    // General & Language preferences
    val (appLanguage, onAppLanguageChange) = rememberPreference(key = AppLanguageKey, defaultValue = SYSTEM_DEFAULT)
    val (contentLanguage, onContentLanguageChange) = rememberPreference(key = ContentLanguageKey, defaultValue = "system")
    val (contentCountry, onContentCountryChange) = rememberPreference(key = ContentCountryKey, defaultValue = "system")
    val (hideExplicit, onHideExplicitChange) = rememberPreference(key = HideExplicitKey, defaultValue = false)
    val (hideVideo, onHideVideoChange) = rememberPreference(key = HideVideoKey, defaultValue = false)

    // Home Feed & Discovery preferences
    val (lengthTop, onLengthTopChange) = rememberPreference(key = TopSize, defaultValue = "50")
    val (randomizeHomeOrder, onRandomizeHomeOrderChange) = rememberPreference(key = RandomizeHomeOrderKey, defaultValue = true)
    val (showHomeSpeedDial, onShowHomeSpeedDialChange) = rememberPreference(key = ShowHomeSpeedDialKey, defaultValue = true)
    val (showHomeCommunity, onShowHomeCommunityChange) = rememberPreference(key = ShowHomeCommunityKey, defaultValue = true)
    val (showHomeCharts, onShowHomeChartsChange) = rememberPreference(key = ShowHomeChartsKey, defaultValue = true)
    val (showHomeMoods, onShowHomeMoodsChange) = rememberPreference(key = ShowHomeMoodsKey, defaultValue = true)
    val (showHomeEndlessMoodFeeds, onShowHomeEndlessMoodFeedsChange) = rememberPreference(key = ShowHomeEndlessMoodFeedsKey, defaultValue = true)
    val (quickPicks, onQuickPicksChange) = rememberEnumPreference(key = QuickPicksKey, defaultValue = QuickPicks.QUICK_PICKS)

    // Dialog states
    var showContentLanguageDialog by rememberSaveable { mutableStateOf(false) }
    var showContentCountryDialog by rememberSaveable { mutableStateOf(false) }
    var showAppLanguageDialog by rememberSaveable { mutableStateOf(false) }
    var showTopLengthDialog by rememberSaveable { mutableStateOf(false) }
    var showQuickPicksDialog by rememberSaveable { mutableStateOf(false) }

    if (showContentLanguageDialog) {
        EnumDialog(
            onDismiss = { showContentLanguageDialog = false },
            onSelect = { newValue ->
                val locale = Locale.getDefault()
                val languageTag = locale.toLanguageTag().replace("-Hant", "")
                YouTube.locale = YouTube.locale.copy(
                    hl = newValue.takeIf { it != SYSTEM_DEFAULT }
                        ?: locale.language.takeIf { it in LanguageCodeToName }
                        ?: languageTag.takeIf { it in LanguageCodeToName }
                        ?: "en"
                )
                onContentLanguageChange(newValue)
                showContentLanguageDialog = false
            },
            title = stringResource(R.string.content_language),
            current = contentLanguage,
            values = listOf(SYSTEM_DEFAULT) + LanguageCodeToName.keys.toList(),
            valueText = { LanguageCodeToName.getOrElse(it) { stringResource(R.string.system_default) } },
        )
    }

    if (showContentCountryDialog) {
        EnumDialog(
            onDismiss = { showContentCountryDialog = false },
            onSelect = { newValue ->
                val locale = Locale.getDefault()
                YouTube.locale = YouTube.locale.copy(
                    gl = newValue.takeIf { it != SYSTEM_DEFAULT }
                        ?: locale.country.takeIf { it in CountryCodeToName }
                        ?: "US"
                )
                onContentCountryChange(newValue)
                showContentCountryDialog = false
            },
            title = stringResource(R.string.content_country),
            current = contentCountry,
            values = listOf(SYSTEM_DEFAULT) + CountryCodeToName.keys.toList(),
            valueText = { CountryCodeToName.getOrElse(it) { stringResource(R.string.system_default) } },
        )
    }

    if (showAppLanguageDialog) {
        EnumDialog(
            onDismiss = { showAppLanguageDialog = false },
            onSelect = { langTag ->
                val newLocale = langTag.takeUnless { it == SYSTEM_DEFAULT }?.let { Locale.forLanguageTag(it) } ?: Locale.getDefault()
                onAppLanguageChange(langTag)
                setAppLocale(context, newLocale)
                showAppLanguageDialog = false
            },
            title = stringResource(R.string.app_language),
            current = appLanguage,
            values = listOf(SYSTEM_DEFAULT) + LanguageCodeToName.keys.toList(),
            valueText = { LanguageCodeToName.getOrElse(it) { stringResource(R.string.system_default) } },
        )
    }

    if (showTopLengthDialog) {
        TextFieldDialog(
            icon = { Icon(painterResource(R.drawable.trending_up), contentDescription = null) },
            title = { Text(stringResource(R.string.top_length)) },
            initialTextFieldValue = TextFieldValue(
                text = lengthTop,
                selection = TextRange(lengthTop.length),
            ),
            isInputValid = { it.toIntOrNull()?.let { num -> num > 0 } == true },
            onDone = {
                onLengthTopChange(it)
                showTopLengthDialog = false
            },
            onDismiss = { showTopLengthDialog = false },
        )
    }

    if (showQuickPicksDialog) {
        EnumDialog(
            onDismiss = { showQuickPicksDialog = false },
            onSelect = {
                onQuickPicksChange(it)
                showQuickPicksDialog = false
            },
            title = stringResource(R.string.set_quick_picks),
            current = quickPicks,
            values = listOf(QuickPicks.QUICK_PICKS, QuickPicks.LAST_LISTEN),
            valueText = {
                when (it) {
                    QuickPicks.QUICK_PICKS -> stringResource(R.string.quick_picks)
                    QuickPicks.LAST_LISTEN -> stringResource(R.string.last_song_listened)
                }
            },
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
                title = { Text(stringResource(R.string.content), fontWeight = FontWeight.Bold) },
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
            // --- 1. GENERAL ---
            item {
                Material3SettingsGroup(
                    title = "General",
                    items = listOf(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.language),
                            title = { Text(stringResource(R.string.content_language)) },
                            description = {
                                Text(LanguageCodeToName.getOrElse(contentLanguage) { stringResource(R.string.system_default) })
                            },
                            onClick = { showContentLanguageDialog = true },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.location_on),
                            title = { Text(stringResource(R.string.content_country)) },
                            description = {
                                Text(CountryCodeToName.getOrElse(contentCountry) { stringResource(R.string.system_default) })
                            },
                            onClick = { showContentCountryDialog = true },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.explicit),
                            title = { Text(stringResource(R.string.hide_explicit)) },
                            trailingContent = {
                                Switch(
                                    checked = hideExplicit,
                                    onCheckedChange = onHideExplicitChange,
                                    thumbContent = {
                                        Icon(
                                            painterResource(if (hideExplicit) R.drawable.check else R.drawable.close),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onHideExplicitChange(!hideExplicit) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.slow_motion_video),
                            title = { Text(stringResource(R.string.hide_video)) },
                            trailingContent = {
                                Switch(
                                    checked = hideVideo,
                                    onCheckedChange = onHideVideoChange,
                                    thumbContent = {
                                        Icon(
                                            painterResource(if (hideVideo) R.drawable.check else R.drawable.close),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onHideVideoChange(!hideVideo) },
                        ),
                    ),
                )
            }

            // --- 2. APP LANGUAGE ---
            item {
                Material3SettingsGroup(
                    title = "App Language",
                    items = listOf(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.language),
                                title = { Text(stringResource(R.string.app_language)) },
                                onClick = {
                                    context.startActivity(
                                        Intent(Settings.ACTION_APP_LOCALE_SETTINGS, "package:${context.packageName}".toUri())
                                    )
                                },
                            )
                        } else {
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.language),
                                title = { Text(stringResource(R.string.app_language)) },
                                description = {
                                    Text(LanguageCodeToName.getOrElse(appLanguage) { stringResource(R.string.system_default) })
                                },
                                onClick = { showAppLanguageDialog = true },
                            )
                        }
                    ),
                )
            }

            // --- 3. HOME FEED & DISCOVERY ---
            item {
                Material3SettingsGroup(
                    title = "Home Feed & Discovery",
                    items = listOf(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.shuffle),
                            title = { Text(stringResource(R.string.randomize_home_order)) },
                            description = { Text(stringResource(R.string.randomize_home_order_desc)) },
                            trailingContent = {
                                Switch(
                                    checked = randomizeHomeOrder,
                                    onCheckedChange = onRandomizeHomeOrderChange,
                                    thumbContent = {
                                        Icon(
                                            painterResource(if (randomizeHomeOrder) R.drawable.check else R.drawable.close),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onRandomizeHomeOrderChange(!randomizeHomeOrder) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.bolt),
                            title = { Text(stringResource(R.string.show_home_speed_dial)) },
                            description = { Text(stringResource(R.string.show_home_speed_dial_desc)) },
                            trailingContent = {
                                Switch(
                                    checked = showHomeSpeedDial,
                                    onCheckedChange = onShowHomeSpeedDialChange,
                                    thumbContent = {
                                        Icon(
                                            painterResource(if (showHomeSpeedDial) R.drawable.check else R.drawable.close),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onShowHomeSpeedDialChange(!showHomeSpeedDial) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.queue_music),
                            title = { Text(stringResource(R.string.show_home_community)) },
                            description = { Text(stringResource(R.string.show_home_community_desc)) },
                            trailingContent = {
                                Switch(
                                    checked = showHomeCommunity,
                                    onCheckedChange = onShowHomeCommunityChange,
                                    thumbContent = {
                                        Icon(
                                            painterResource(if (showHomeCommunity) R.drawable.check else R.drawable.close),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onShowHomeCommunityChange(!showHomeCommunity) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.trending_up),
                            title = { Text(stringResource(R.string.show_home_charts)) },
                            description = { Text(stringResource(R.string.show_home_charts_desc)) },
                            trailingContent = {
                                Switch(
                                    checked = showHomeCharts,
                                    onCheckedChange = onShowHomeChartsChange,
                                    thumbContent = {
                                        Icon(
                                            painterResource(if (showHomeCharts) R.drawable.check else R.drawable.close),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onShowHomeChartsChange(!showHomeCharts) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.mood),
                            title = { Text(stringResource(R.string.show_home_moods)) },
                            description = { Text(stringResource(R.string.show_home_moods_desc)) },
                            trailingContent = {
                                Switch(
                                    checked = showHomeMoods,
                                    onCheckedChange = onShowHomeMoodsChange,
                                    thumbContent = {
                                        Icon(
                                            painterResource(if (showHomeMoods) R.drawable.check else R.drawable.close),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onShowHomeMoodsChange(!showHomeMoods) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.all_inclusive),
                            title = { Text(stringResource(R.string.show_home_endless_mood_feeds)) },
                            description = { Text(stringResource(R.string.show_home_endless_mood_feeds_desc)) },
                            trailingContent = {
                                Switch(
                                    checked = showHomeEndlessMoodFeeds,
                                    onCheckedChange = onShowHomeEndlessMoodFeedsChange,
                                    thumbContent = {
                                        Icon(
                                            painterResource(if (showHomeEndlessMoodFeeds) R.drawable.check else R.drawable.close),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onShowHomeEndlessMoodFeedsChange(!showHomeEndlessMoodFeeds) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.trending_up),
                            title = { Text(stringResource(R.string.top_length)) },
                            description = { Text(lengthTop) },
                            onClick = { showTopLengthDialog = true },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.home_outlined),
                            title = { Text(stringResource(R.string.set_quick_picks)) },
                            description = {
                                Text(
                                    when (quickPicks) {
                                        QuickPicks.QUICK_PICKS -> stringResource(R.string.quick_picks)
                                        QuickPicks.LAST_LISTEN -> stringResource(R.string.last_song_listened)
                                    }
                                )
                            },
                            onClick = { showQuickPicksDialog = true },
                        ),
                    ),
                )
            }
        }
    }
}
