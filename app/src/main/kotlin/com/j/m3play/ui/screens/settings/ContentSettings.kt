/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

package com.j.m3play.ui.screens.settings

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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

    val (appLanguage, onAppLanguageChange) = rememberPreference(key = AppLanguageKey, defaultValue = SYSTEM_DEFAULT)
    val (contentLanguage, onContentLanguageChange) = rememberPreference(key = ContentLanguageKey, defaultValue = "system")
    val (contentCountry, onContentCountryChange) = rememberPreference(key = ContentCountryKey, defaultValue = "system")
    val (hideExplicit, onHideExplicitChange) = rememberPreference(key = HideExplicitKey, defaultValue = false)
    val (hideVideo, onHideVideoChange) = rememberPreference(key = HideVideoKey, defaultValue = false)
    val (lengthTop, onLengthTopChange) = rememberPreference(key = TopSize, defaultValue = "50")
    val (randomizeHomeOrder, onRandomizeHomeOrderChange) = rememberPreference(key = RandomizeHomeOrderKey, defaultValue = true)
    val (quickPicks, onQuickPicksChange) = rememberEnumPreference(key = QuickPicksKey, defaultValue = QuickPicks.QUICK_PICKS)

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
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // --- REGION & CONTENT FILTERS ---
            item {
                PreferenceGroupTitle(
                    title = stringResource(R.string.general),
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
                            title = { Text(stringResource(R.string.content_language)) },
                            icon = { Icon(painterResource(R.drawable.language), null) },
                            selectedValue = contentLanguage,
                            values = listOf(SYSTEM_DEFAULT) + LanguageCodeToName.keys.toList(),
                            valueText = { LanguageCodeToName.getOrElse(it) { stringResource(R.string.system_default) } },
                            onValueSelected = { newValue ->
                                val locale = Locale.getDefault()
                                val languageTag = locale.toLanguageTag().replace("-Hant", "")
                                YouTube.locale = YouTube.locale.copy(
                                    hl = newValue.takeIf { it != SYSTEM_DEFAULT }
                                        ?: locale.language.takeIf { it in LanguageCodeToName }
                                        ?: languageTag.takeIf { it in LanguageCodeToName }
                                        ?: "en"
                                )
                                onContentLanguageChange(newValue)
                            },
                        )
                        ListPreference(
                            title = { Text(stringResource(R.string.content_country)) },
                            icon = { Icon(painterResource(R.drawable.location_on), null) },
                            selectedValue = contentCountry,
                            values = listOf(SYSTEM_DEFAULT) + CountryCodeToName.keys.toList(),
                            valueText = { CountryCodeToName.getOrElse(it) { stringResource(R.string.system_default) } },
                            onValueSelected = { newValue ->
                                val locale = Locale.getDefault()
                                YouTube.locale = YouTube.locale.copy(
                                    gl = newValue.takeIf { it != SYSTEM_DEFAULT }
                                        ?: locale.country.takeIf { it in CountryCodeToName }
                                        ?: "US"
                                )
                                onContentCountryChange(newValue)
                            },
                        )
                        SwitchPreference(
                            title = { Text(stringResource(R.string.hide_explicit)) },
                            icon = { Icon(painterResource(R.drawable.explicit), null) },
                            checked = hideExplicit,
                            onCheckedChange = onHideExplicitChange,
                        )
                        SwitchPreference(
                            title = { Text(stringResource(R.string.hide_video)) },
                            icon = { Icon(painterResource(R.drawable.slow_motion_video), null) },
                            checked = hideVideo,
                            onCheckedChange = onHideVideoChange,
                        )
                    }
                }
            }

            // --- APP LANGUAGE ---
            item {
                PreferenceGroupTitle(
                    title = stringResource(R.string.app_language),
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
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            PreferenceEntry(
                                title = { Text(stringResource(R.string.app_language)) },
                                icon = { Icon(painterResource(R.drawable.language), null) },
                                onClick = {
                                    context.startActivity(
                                        Intent(Settings.ACTION_APP_LOCALE_SETTINGS, "package:${context.packageName}".toUri())
                                    )
                                },
                            )
                        } else {
                            ListPreference(
                                title = { Text(stringResource(R.string.app_language)) },
                                icon = { Icon(painterResource(R.drawable.language), null) },
                                selectedValue = appLanguage,
                                values = listOf(SYSTEM_DEFAULT) + LanguageCodeToName.keys.toList(),
                                valueText = { LanguageCodeToName.getOrElse(it) { stringResource(R.string.system_default) } },
                                onValueSelected = { langTag ->
                                    val newLocale = langTag.takeUnless { it == SYSTEM_DEFAULT }?.let { Locale.forLanguageTag(it) } ?: Locale.getDefault()
                                    onAppLanguageChange(langTag)
                                    setAppLocale(context, newLocale)
                                },
                            )
                        }
                    }
                }
            }

            // --- HOME FEED & DISCOVERY ---
            item {
                PreferenceGroupTitle(
                    title = "Home Feed & Discovery",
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
                            title = { Text(stringResource(R.string.randomize_home_order)) },
                            description = stringResource(R.string.randomize_home_order_desc),
                            icon = { Icon(painterResource(R.drawable.shuffle), null) },
                            checked = randomizeHomeOrder,
                            onCheckedChange = onRandomizeHomeOrderChange,
                        )
                        EditTextPreference(
                            title = { Text(stringResource(R.string.top_length)) },
                            icon = { Icon(painterResource(R.drawable.trending_up), null) },
                            value = lengthTop,
                            isInputValid = { it.toIntOrNull()?.let { num -> num > 0 } == true },
                            onValueChange = onLengthTopChange,
                        )
                        ListPreference(
                            title = { Text(stringResource(R.string.set_quick_picks)) },
                            icon = { Icon(painterResource(R.drawable.home_outlined), null) },
                            selectedValue = quickPicks,
                            values = listOf(QuickPicks.QUICK_PICKS, QuickPicks.LAST_LISTEN),
                            valueText = {
                                when (it) {
                                    QuickPicks.QUICK_PICKS -> stringResource(R.string.quick_picks)
                                    QuickPicks.LAST_LISTEN -> stringResource(R.string.last_song_listened)
                                }
                            },
                            onValueSelected = onQuickPicksChange,
                        )
                    }
                }
            }
        }
    }
}
