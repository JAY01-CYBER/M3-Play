/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

package com.j.m3play.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.j.m3play.LocalPlayerAwareWindowInsets
import com.j.m3play.R
import com.j.m3play.constants.*
import com.j.m3play.innertube.YouTube
import com.j.m3play.ui.component.*
import com.j.m3play.ui.utils.backToMain
import com.j.m3play.utils.rememberEnumPreference
import com.j.m3play.utils.rememberPreference
import dev.chrisbanes.haze.rememberHazeState
import java.net.Proxy

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworkSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val (proxyEnabled, onProxyEnabledChange) = rememberPreference(key = ProxyEnabledKey, defaultValue = false)
    val (proxyType, onProxyTypeChange) = rememberEnumPreference(key = ProxyTypeKey, defaultValue = Proxy.Type.HTTP)
    val (proxyUrl, onProxyUrlChange) = rememberPreference(key = ProxyUrlKey, defaultValue = "host:port")
    val (streamBypassProxy, onStreamBypassProxyChange) = rememberPreference(key = StreamBypassProxyKey, defaultValue = false)

    val topBarHazeState = rememberHazeState()

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                modifier = Modifier.hazeTopBarGlass(topBarHazeState),
                title = { Text(stringResource(R.string.proxy), fontWeight = FontWeight.Bold) },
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
            item {
                PreferenceGroupTitle(
                    title = stringResource(R.string.proxy),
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
                            title = { Text(stringResource(R.string.enable_proxy)) },
                            icon = { Icon(painterResource(R.drawable.wifi_proxy), null) },
                            checked = proxyEnabled,
                            onCheckedChange = onProxyEnabledChange,
                        )
                        AnimatedVisibility(
                            visible = proxyEnabled,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut(),
                        ) {
                            Column {
                                ListPreference(
                                    title = { Text(stringResource(R.string.proxy_type)) },
                                    selectedValue = proxyType,
                                    values = listOf(Proxy.Type.HTTP, Proxy.Type.SOCKS),
                                    valueText = { it.name },
                                    onValueSelected = onProxyTypeChange,
                                )
                                EditTextPreference(
                                    title = { Text(stringResource(R.string.proxy_url)) },
                                    value = proxyUrl,
                                    onValueChange = onProxyUrlChange,
                                )
                                SwitchPreference(
                                    title = { Text(stringResource(R.string.stream_bypass_proxy)) },
                                    description = stringResource(R.string.stream_bypass_proxy_desc),
                                    icon = { Icon(painterResource(R.drawable.wifi_proxy), null) },
                                    checked = streamBypassProxy,
                                    onCheckedChange = {
                                        onStreamBypassProxyChange(it)
                                        YouTube.streamBypassProxy = it
                                    },
                                )
                            }
                        }
                    }
                }
            }

            item {
                Material3SettingsGroup(
                    title = stringResource(R.string.po_token_generation),
                    items = listOf(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.token),
                            title = { Text(stringResource(R.string.po_token_generation)) },
                            description = { Text(stringResource(R.string.po_token_generation_subtitle)) },
                            showChevron = true,
                            onClick = { navController.navigate("settings/po_token") },
                        ),
                    ),
                )
            }
        }
    }
}
