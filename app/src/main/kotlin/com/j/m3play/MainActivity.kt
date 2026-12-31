/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

/*
 * M3Play - Modern Music Player
 *
 * Copyright (c) 2026 JAY01-CYBER
 * Signature: M3PLAY::GENERAL::V1
 */

package com.j.m3play

import com.j.m3play.ui.theme.LocalBlurEnabled

import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut

import com.j.m3play.constants.SelectedAppIconKey
import com.j.m3play.constants.SyncThemeWithAppIconKey

import com.j.m3play.constants.LastSeenVersionKey

import com.j.m3play.ui.component.ExpressiveBottomSheet

import com.j.m3play.R

import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import com.j.m3play.ui.theme.appBackdropSource
import com.j.m3play.ui.component.rememberBackdrop
import com.j.m3play.ui.component.layerBackdrop

import android.annotation.SuppressLint
import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.core.content.ContextCompat
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastAny
import androidx.compose.ui.util.fastFirstOrNull
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.datastore.preferences.core.edit
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.window.core.layout.WindowSizeClass
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.valentinilk.shimmer.LocalShimmerTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.j.m3play.utils.PreferenceStore
import kotlinx.coroutines.withContext
import com.j.m3play.constants.AppBarHeight
import com.j.m3play.constants.AppLanguageKey
import com.j.m3play.constants.CustomThemeColorKey
import com.j.m3play.constants.DarkModeKey
import com.j.m3play.constants.DefaultOpenTabKey
import com.j.m3play.constants.DisableScreenshotKey
import com.j.m3play.constants.DynamicThemeKey
import com.j.m3play.constants.FloatingToolbarBottomPadding
import com.j.m3play.constants.FloatingToolbarHeight
import com.j.m3play.constants.FloatingToolbarHorizontalPadding
import com.j.m3play.constants.HasPressedStarKey
import com.j.m3play.constants.LaunchCountKey
import com.j.m3play.constants.MiniPlayerBottomSpacing
import com.j.m3play.constants.MiniPlayerHeight
import com.j.m3play.constants.MiniPlayerLastAnchorKey
import com.j.m3play.constants.NavigationBarAnimationSpec
import com.j.m3play.constants.PauseSearchHistoryKey
import com.j.m3play.constants.PureBlackKey
import com.j.m3play.constants.ThemePaletteStyle
import com.j.m3play.constants.ThemePaletteStyleKey
import com.j.m3play.constants.RemindAfterKey
import com.j.m3play.constants.SYSTEM_DEFAULT
import com.j.m3play.constants.SearchSource
import com.j.m3play.constants.SearchSourceKey
import com.j.m3play.constants.SlimFloatingToolbarHeight
import com.j.m3play.constants.SlimNavBarKey
import com.j.m3play.constants.NavigationBarStyle
import com.j.m3play.constants.NavigationBarStyleKey
import com.j.m3play.constants.StopMusicOnTaskClearKey
import com.j.m3play.constants.UseNewMiniPlayerDesignKey
import com.j.m3play.constants.UseSystemFontKey
import com.j.m3play.db.MusicDatabase
import com.j.m3play.db.entities.SearchHistory
import com.j.m3play.db.entities.Album
import com.j.m3play.db.entities.Artist
import com.j.m3play.db.entities.Playlist
import com.j.m3play.db.entities.Song
import com.j.m3play.innertube.YouTube
import com.j.m3play.innertube.models.AlbumItem
import com.j.m3play.innertube.models.ArtistItem
import com.j.m3play.innertube.models.PlaylistItem
import com.j.m3play.innertube.models.SongItem
import com.j.m3play.extensions.toMediaItem
import com.j.m3play.models.toMediaMetadata
import com.j.m3play.playback.DownloadUtil
import com.j.m3play.playback.MusicService
import com.j.m3play.playback.MusicService.MusicBinder
import com.j.m3play.playback.PlayerConnection
import com.j.m3play.playback.queues.LocalAlbumRadio
import com.j.m3play.playback.queues.ListQueue
import com.j.m3play.playback.queues.YouTubeAlbumRadio
import com.j.m3play.playback.queues.YouTubeQueue
import com.j.m3play.ui.component.AccountSettingsDialog
import com.j.m3play.ui.component.BottomSheetMenu
import com.j.m3play.ui.component.BottomSheetPage
import com.j.m3play.ui.component.COLLAPSED_ANCHOR
import com.j.m3play.ui.component.DISMISSED_ANCHOR
import com.j.m3play.ui.component.EXPANDED_ANCHOR
import com.j.m3play.ui.component.AdaptiveFloatingNavigationToolbar
import com.j.m3play.ui.component.IconButton
import com.j.m3play.ui.component.LocalBottomSheetPageState
import com.j.m3play.ui.component.LocalMenuState
import com.j.m3play.ui.component.StarDialog
import com.mikepenz.markdown.m3.Markdown
import com.j.m3play.ui.component.TopSearch
import com.j.m3play.ui.component.rememberBottomSheetState
import com.j.m3play.ui.component.shimmer.ShimmerTheme
import com.j.m3play.ui.menu.YouTubeSongMenu
import com.j.m3play.ui.player.BottomSheetPlayer
import com.j.m3play.ui.screens.LOGIN_URL_ARGUMENT
import com.j.m3play.ui.screens.Screens
import com.j.m3play.ui.screens.buildLoginRoute
import com.j.m3play.ui.screens.LOGIN_ROUTE
import com.j.m3play.ui.screens.navigationBuilder
import com.j.m3play.ui.screens.search.LocalSearchScreen
import com.j.m3play.ui.screens.search.OnlineSearchScreen
import com.j.m3play.ui.screens.settings.DarkMode
import com.j.m3play.ui.screens.settings.DiscordPresenceManager
import com.j.m3play.ui.screens.settings.NavigationTab
import com.j.m3play.ui.theme.M3PlayTheme
import com.j.m3play.ui.theme.ColorSaver
import com.j.m3play.ui.theme.DefaultThemeColor
import com.j.m3play.ui.theme.extractThemeColor
import com.j.m3play.ui.utils.appBarScrollBehavior
import com.j.m3play.ui.utils.backToMain
import com.j.m3play.ui.utils.resetHeightOffset
import com.j.m3play.utils.SyncUtils
import com.j.m3play.utils.Updater
import com.j.m3play.utils.dataStore
import com.j.m3play.utils.get
import com.j.m3play.utils.getAsync
import com.j.m3play.utils.rememberEnumPreference
import com.j.m3play.utils.rememberPreference
import com.j.m3play.utils.reportException
import com.j.m3play.utils.setAppLocale
import com.j.m3play.viewmodels.HomeViewModel
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import javax.inject.Inject
import kotlin.random.Random

@Suppress("DEPRECATION", "ASSIGNED_BUT_NEVER_ACCESSED_VARIABLE")
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var database: MusicDatabase

    @Inject
    lateinit var downloadUtil: DownloadUtil

    @Inject
    lateinit var syncUtils: SyncUtils

    private lateinit var navController: NavHostController
    private var pendingIntent: Intent? = null
    private var pendingDeepLinkSong: PendingDeepLinkSong? = null
    private var pendingTogetherJoinLink: String? = null
    private var latestVersionName by mutableStateOf(BuildConfig.VERSION_NAME)

    private var playerConnection by mutableStateOf<PlayerConnection?>(null)
    private var isMusicServiceBound = false

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        val castHandler = playerConnection?.service?.castConnectionHandler
        if (castHandler?.isCasting?.value == true) {
            when (keyCode) {
                android.view.KeyEvent.KEYCODE_VOLUME_UP -> {
                    castHandler.setVolume((castHandler.castVolume.value + 0.05f).coerceIn(0f, 1f))
                    return true
                }
                android.view.KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    castHandler.setVolume((castHandler.castVolume.value - 0.05f).coerceIn(0f, 1f))
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }
    
    private val serviceConnection =
        object : ServiceConnection {
            override fun onServiceConnected(
                name: ComponentName?,
                service: IBinder?,
            ) {
                isMusicServiceBound = true
                if (service is MusicBinder) {
                    playerConnection =
                        PlayerConnection(this@MainActivity, service, database, lifecycleScope)
                    playPendingDeepLinkSongIfReady()
                    joinPendingTogetherIfReady()
                }
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                isMusicServiceBound = false
                playerConnection?.dispose()
                playerConnection = null
            }
        }

    private data class PendingDeepLinkSong(
        val mediaItem: MediaItem,
    )

    private fun playPendingDeepLinkSongIfReady() {
        val pending = pendingDeepLinkSong ?: return
        val connection = playerConnection ?: return
        pendingDeepLinkSong = null
        connection.playQueue(ListQueue(items = listOf(pending.mediaItem)))
    }

    private val localNetworkPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) joinPendingTogetherIfReady()
        else {
            pendingTogetherJoinLink = null
            android.widget.Toast.makeText(this, R.string.local_network_permission_required, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    private fun joinPendingTogetherIfReady() {
        val pending = pendingTogetherJoinLink ?: return
        val connection = playerConnection ?: return
        if (Build.VERSION.SDK_INT >= 37 && ContextCompat.checkSelfPermission(
                this, "android.permission.ACCESS_LOCAL_NETWORK",
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            localNetworkPermission.launch("android.permission.ACCESS_LOCAL_NETWORK")
            return
        }
        pendingTogetherJoinLink = null
        lifecycleScope.launch(Dispatchers.IO) {
            val displayName =
                runCatching { dataStore.data.first()[com.j.m3play.constants.TogetherDisplayNameKey] }
                    .getOrNull()
                    ?.trim()
                    .orEmpty()
                    .ifBlank { Build.MODEL ?: getString(R.string.app_name) }
            withContext(Dispatchers.Main) {
                connection.service.joinTogether(pending, displayName)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val serviceIntent = Intent(this, MusicService::class.java)
        if (!MusicService.isRunning) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                val activeIcon = com.j.m3play.ui.component.AppIconManager.getCurrentIcon(this)
                splashScreen.setSplashScreenTheme(activeIcon.splashThemeRes ?: 0)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    androidx.core.content.ContextCompat.startForegroundService(this, serviceIntent)
                } else {
                    startService(serviceIntent)
                }
            }.onFailure { reportException(it) }
        }
        if (!isMusicServiceBound) {
            isMusicServiceBound =
                bindService(
                    serviceIntent,
                    serviceConnection,
                    Context.BIND_AUTO_CREATE
                )
        }
        playPendingDeepLinkSongIfReady()
    }

    private fun safeUnbindMusicService() {
        if (!isMusicServiceBound) return
        try {
            unbindService(serviceConnection)
        } catch (e: IllegalArgumentException) {
        } catch (e: Exception) {
            reportException(e)
        } finally {
            isMusicServiceBound = false
        }
    }

    override fun onStop() {
        super.onStop()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing && !isChangingConfigurations) {
            try { DiscordPresenceManager.stop() } catch (_: Exception) {}
        }

        val shouldStopOnTaskClear =
            if (!isFinishing) {
                false
            } else {
                dataStore.get(StopMusicOnTaskClearKey, false)
            }

        if (shouldStopOnTaskClear) {
            safeUnbindMusicService()
            stopService(Intent(this, MusicService::class.java))
            playerConnection = null
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (::navController.isInitialized) {
            handleDeepLinkIntent(intent, navController)
        } else {
            pendingIntent = intent
        }
    }

    @SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { splashScreenView ->
                runCatching {
                    val remainingMs = runCatching {
                        val start = splashScreenView.iconAnimationStart
                        val duration = splashScreenView.iconAnimationDuration
                        if (start != null && duration != null) {
                            val elapsed = java.time.Duration.between(start, java.time.Instant.now()).toMillis()
                            (duration.toMillis() - elapsed).coerceIn(0L, 620L)
                        } else {
                            0L
                        }
                    }.getOrDefault(0L)

                    splashScreenView.iconView?.animate()
                        ?.scaleX(1.18f)
                        ?.scaleY(1.18f)
                        ?.alpha(0f)
                        ?.setStartDelay(remainingMs)
                        ?.setDuration(240L)
                        ?.start()

                    splashScreenView.animate()
                        .alpha(0f)
                        .setStartDelay(remainingMs)
                        .setDuration(260L)
                        .withEndAction { splashScreenView.remove() }
                        .start()
                }.onFailure {
                    splashScreenView.remove()
                }
            }
        }
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_LTR
        WindowCompat.setDecorFitsSystemWindows(window, false)

        // NAYA CODE: App start hote hi update manager ko initialize karein
        if (BuildConfig.UPDATER_AVAILABLE) {
            com.j.m3play.utils.UpdateNotificationManager.checkForUpdates(this)
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            val initialLocale = PreferenceStore.get(AppLanguageKey)
                ?.takeUnless { it == SYSTEM_DEFAULT }
                ?.let { Locale.forLanguageTag(it) }
                ?: Locale.getDefault()
            setAppLocale(this, initialLocale)

            lifecycleScope.launch(Dispatchers.IO) {
                runCatching {
                    dataStore.data.first()[AppLanguageKey]
                }.onSuccess { lang ->
                    val targetLocale = lang
                        ?.takeUnless { it == SYSTEM_DEFAULT }
                        ?.let { Locale.forLanguageTag(it) }
                        ?: Locale.getDefault()
                    if (targetLocale != initialLocale) {
                        withContext(Dispatchers.Main) {
                            setAppLocale(this@MainActivity, targetLocale)
                            recreate()
                        }
                    }
                }
            }
        }
        
        lifecycleScope.launch(Dispatchers.IO) {
            dataStore.data
                .map { it[DisableScreenshotKey] ?: false }
                .distinctUntilChanged()
                .collectLatest {
                    withContext(Dispatchers.Main) {
                        if (it) {
                            window.setFlags(
                                WindowManager.LayoutParams.FLAG_SECURE,
                                WindowManager.LayoutParams.FLAG_SECURE,
                            )
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        }
                    }
                }
        }

        setContent {
            val notificationPermissionLauncher =
                rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
                    if (isGranted) {
                        playerConnection?.service?.refreshPlaybackNotification()
                    }
                }

            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            val bottomSheetPageState = remember { com.j.m3play.ui.component.BottomSheetPageState() }
            val menuState = remember { com.j.m3play.ui.component.MenuState() }

            val enableDynamicTheme by rememberPreference(DynamicThemeKey, defaultValue = true)
            val customThemeColorValue by rememberPreference(CustomThemeColorKey, defaultValue = "default")
            val syncThemeWithAppIcon by rememberPreference(SyncThemeWithAppIconKey, defaultValue = false)
            val selectedAppIconName by rememberPreference(SelectedAppIconKey, defaultValue = "")
            val activeAppIcon = remember(selectedAppIconName) {
                com.j.m3play.ui.component.AppIconOption.entries.firstOrNull { it.name == selectedAppIconName }
                    ?: com.j.m3play.ui.component.AppIconManager.getCurrentIcon(this@MainActivity)
            }
            val darkTheme by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.AUTO)
            val useSystemFont by rememberPreference(UseSystemFontKey, defaultValue = false)
            val isSystemInDarkTheme = isSystemInDarkTheme()
            val useDarkTheme =
                remember(darkTheme, isSystemInDarkTheme) {
                    if (darkTheme == DarkMode.AUTO) isSystemInDarkTheme else darkTheme == DarkMode.ON
                }
            LaunchedEffect(useDarkTheme) {
                setSystemBarAppearance(useDarkTheme)
            }
            val pureBlackEnabled by rememberPreference(PureBlackKey, defaultValue = false)
            val themePaletteStyle by rememberEnumPreference(ThemePaletteStyleKey, defaultValue = ThemePaletteStyle.TONAL_SPOT)
            val pureBlack = pureBlackEnabled && useDarkTheme

            val customThemeSeedPalette = remember(customThemeColorValue) {
                if (customThemeColorValue.startsWith("#")) {
                    null
                } else if (customThemeColorValue.startsWith("seedPalette:")) {
                    com.j.m3play.ui.theme.ThemeSeedPaletteCodec.decodeFromPreference(customThemeColorValue)
                } else {
                    com.j.m3play.ui.screens.settings.ThemePalettes
                        .findById(customThemeColorValue)
                        ?.let {
                            com.j.m3play.ui.theme.ThemeSeedPalette(
                                primary = it.primary,
                                secondary = it.secondary,
                                tertiary = it.tertiary,
                                neutral = it.neutral,
                            )
                        }
                }
            }

            val customThemeColor = remember(customThemeColorValue, customThemeSeedPalette) {
                if (customThemeColorValue.startsWith("#")) {
                    try {
                        val colorString = customThemeColorValue.removePrefix("#")
                        Color(android.graphics.Color.parseColor("#$colorString"))
                    } catch (e: Exception) {
                        DefaultThemeColor
                    }
                } else {
                    customThemeSeedPalette?.primary ?: DefaultThemeColor
                }
            }

            var themeColor by rememberSaveable(stateSaver = ColorSaver) {
                mutableStateOf(DefaultThemeColor)
            }

            LaunchedEffect(
                playerConnection,
                enableDynamicTheme,
                isSystemInDarkTheme,
                customThemeColor,
                syncThemeWithAppIcon,
                activeAppIcon,
            ) {
                if (syncThemeWithAppIcon) {
                    themeColor = activeAppIcon.themeColor
                    return@LaunchedEffect
                }
                val playerConnection = playerConnection
                if (!enableDynamicTheme || playerConnection == null) {
                    themeColor = if (!enableDynamicTheme) customThemeColor else DefaultThemeColor
                    return@LaunchedEffect
                }
                playerConnection.service.currentMediaMetadata.collectLatest { song ->
                    if (song != null) {
                        withContext(Dispatchers.Default) {
                            try {
                                val result = imageLoader.execute(
                                    ImageRequest
                                        .Builder(this@MainActivity)
                                        .data(song.thumbnailUrl)
                                        .allowHardware(false)
                                        .build(),
                                )
                                val extractedColor = result.image?.toBitmap()?.extractThemeColor()
                                withContext(Dispatchers.Main) {
                                    themeColor = extractedColor ?: DefaultThemeColor
                                }
                            } catch (e: Exception) {
                                withContext(Dispatchers.Main) {
                                    themeColor = DefaultThemeColor
                                }
                            }
                        }
                    } else {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            themeColor = DefaultThemeColor
                        } else {
                            themeColor = customThemeColor
                        }
                    }
                }
            }

            M3PlayTheme(
                darkTheme = useDarkTheme,
                pureBlack = pureBlack,
                themeColor = if (syncThemeWithAppIcon) activeAppIcon.themePalette.primary else themeColor,
                seedPalette = when {
                    syncThemeWithAppIcon -> activeAppIcon.themePalette
                    !enableDynamicTheme -> customThemeSeedPalette
                    else -> null
                },
                paletteStyle = if (syncThemeWithAppIcon) activeAppIcon.themePaletteStyle else themePaletteStyle,
                useSystemFont = useSystemFont,
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            if (pureBlack) Color.Black else MaterialTheme.colorScheme.surface
                        )
                ) {
                    // Backdrop capture for the floating liquid-glass navigation surface.
                    val navigationLiquidBackdrop = rememberBackdrop(if (pureBlack) Color.Black else MaterialTheme.colorScheme.surface)
                    val accountDialogHazeState = rememberHazeState()
                    val focusManager = LocalFocusManager.current
                    val density = LocalDensity.current
                    val windowsInsets = WindowInsets.systemBars
                    val bottomInset = with(density) { windowsInsets.getBottom(density).toDp() }
                    val bottomInsetDp = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding()
                        
                    val useRail = currentWindowAdaptiveInfo().windowSizeClass
                        .isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)

                    val navController = rememberNavController()
                    val homeViewModel: HomeViewModel = hiltViewModel()
                    val accountImageUrl by homeViewModel.accountImageUrl.collectAsState()
                    val allLocalItems by homeViewModel.allLocalItems.collectAsState()
                    val allYtItems by homeViewModel.allYtItems.collectAsState()
                    val navBackStackEntry by navController.currentBackStackEntryAsState()
                    val (previousTab) = rememberSaveable { mutableStateOf("home") }
                    val currentRoute = navBackStackEntry?.destination?.route
                    val isYearInMusicScreen = currentRoute == "year_in_music"

                    val navigationItems = remember { Screens.MainScreens }
                    val (slimNav) = rememberPreference(SlimNavBarKey, defaultValue = false)
                    val navigationBarStyle by rememberEnumPreference(NavigationBarStyleKey, NavigationBarStyle.CLASSIC)
                    val (useNewMiniPlayerDesign) = rememberPreference(UseNewMiniPlayerDesignKey, defaultValue = true)
                    val (savedMiniPlayerAnchor, setSavedMiniPlayerAnchor) = rememberPreference(
                        MiniPlayerLastAnchorKey,
                        defaultValue = COLLAPSED_ANCHOR
                    )
                    val defaultOpenTab by rememberEnumPreference(DefaultOpenTabKey, NavigationTab.HOME)
                    val pauseSearchHistory by rememberPreference(PauseSearchHistoryKey, defaultValue = false)
                    val tabOpenedFromShortcut =
                        remember {
                            when (intent?.action) {
                                ACTION_LIBRARY -> NavigationTab.LIBRARY
                                ACTION_SEARCH -> NavigationTab.SEARCH
                                else -> null
                            }
                        }

                    val topLevelScreens =
                        listOf(
                            Screens.Home.route,
                            Screens.Search.route,
                            Screens.MoodAndGenres.route,
                            Screens.Library.route,
                            "settings",
                        )

                    val (query, onQueryChange) =
                        rememberSaveable(stateSaver = TextFieldValue.Saver) {
                            mutableStateOf(TextFieldValue())
                        }

                    var active by rememberSaveable {
                        mutableStateOf(false)
                    }

                    val onActiveChange: (Boolean) -> Unit = { newActive ->
                        active = newActive
                        if (!newActive) {
                            focusManager.clearFocus()
                            if (navigationItems.fastAny { it.route == navBackStackEntry?.destination?.route }) {
                                onQueryChange(TextFieldValue())
                            }
                        }
                    }

                    var searchSource by rememberEnumPreference(SearchSourceKey, SearchSource.ONLINE)

                    val searchBarFocusRequester = remember { FocusRequester() }

                    val onSearch: (String) -> Unit = {
                        if (it.isNotEmpty()) {
                            onActiveChange(false)
                            navController.navigate("search/${URLEncoder.encode(it, "UTF-8")}")
                            if (!pauseSearchHistory) {
                                database.query {
                                    insert(SearchHistory(query = it))
                                }
                            }
                        }
                    }

                    var openSearchImmediately: Boolean by remember {
                        mutableStateOf(intent?.action == ACTION_SEARCH)
                    }

                    val shouldShowSearchBar =
                        remember(active, navBackStackEntry) {
                            active || navigationItems.fastAny { it.route == navBackStackEntry?.destination?.route } ||
                                    navBackStackEntry?.destination?.route?.startsWith("search/") == true
                        }

                    val shouldShowNavigationBar =
                        remember(navBackStackEntry, active) {
                            navBackStackEntry?.destination?.route == null || navigationItems.fastAny { it.route == navBackStackEntry?.destination?.route } &&
                                    !active
                        }

                    val shouldShowHomeShuffleButton =
                        currentRoute == Screens.Home.route &&
                            (allLocalItems.isNotEmpty() || allYtItems.isNotEmpty())

                    fun getBottomNavPadding(): Dp {
                        return if (shouldShowNavigationBar && !useRail) {
                            if (slimNav) SlimFloatingToolbarHeight else FloatingToolbarHeight
                        } else {
                            0.dp
                        }
                    }

                    val floatingBarsBottomPadding = FloatingToolbarBottomPadding
                    val navVisibleHeight = if (slimNav) SlimFloatingToolbarHeight else FloatingToolbarHeight

                    val bottomNavigationBarHeight by animateDpAsState(
                        targetValue = if (shouldShowNavigationBar && !useRail) navVisibleHeight else 0.dp,
                        animationSpec = NavigationBarAnimationSpec,
                        label = "",
                    )

                    val playerBottomSheetState =
                        rememberBottomSheetState(
                            dismissedBound = 0.dp,
                            collapsedBound =
                                bottomInset +
                                    (if (shouldShowNavigationBar && !useRail) floatingBarsBottomPadding else 0.dp) +
                                    getBottomNavPadding() +
                                    (if (useNewMiniPlayerDesign) MiniPlayerBottomSpacing else 0.dp) +
                                    MiniPlayerHeight,
                            expandedBound = maxHeight,
                        )

                    val miniPlayerAnchor by remember {
                        derivedStateOf {
                            when {
                                playerBottomSheetState.isExpanded -> EXPANDED_ANCHOR
                                playerBottomSheetState.isDismissed -> DISMISSED_ANCHOR
                                else -> COLLAPSED_ANCHOR
                            }
                        }
                    }

                    var miniPlayerAnchorPersistenceEnabled by remember(playerConnection) {
                        mutableStateOf(false)
                    }

                    LaunchedEffect(miniPlayerAnchor, isYearInMusicScreen, miniPlayerAnchorPersistenceEnabled) {
                        if (!isYearInMusicScreen && miniPlayerAnchorPersistenceEnabled) {
                            val anchorToSave =
                                if (miniPlayerAnchor == EXPANDED_ANCHOR) COLLAPSED_ANCHOR else miniPlayerAnchor
                            setSavedMiniPlayerAnchor(anchorToSave)
                        }
                    }

                    var yearInMusicSavedPlayerAnchor by rememberSaveable { mutableStateOf(-1) }

                    LaunchedEffect(isYearInMusicScreen) {
                        val controller = WindowCompat.getInsetsController(window, window.decorView)
                        if (isYearInMusicScreen) {
                            controller.systemBarsBehavior =
                                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                            controller.hide(WindowInsetsCompat.Type.statusBars())
                        } else {
                            controller.show(WindowInsetsCompat.Type.statusBars())
                        }
                    }

                    LaunchedEffect(isYearInMusicScreen, playerConnection) {
                        val player = playerConnection?.player ?: return@LaunchedEffect

                        if (isYearInMusicScreen) {
                            if (yearInMusicSavedPlayerAnchor == -1) {
                                yearInMusicSavedPlayerAnchor =
                                    when {
                                        playerBottomSheetState.isExpanded -> EXPANDED_ANCHOR
                                        playerBottomSheetState.isCollapsed -> COLLAPSED_ANCHOR
                                        playerBottomSheetState.isDismissed -> DISMISSED_ANCHOR
                                        else -> COLLAPSED_ANCHOR
                                    }
                            }

                            if (!playerBottomSheetState.isDismissed) {
                                playerBottomSheetState.dismiss()
                            }
                        } else if (yearInMusicSavedPlayerAnchor != -1) {
                            val anchorToRestore = yearInMusicSavedPlayerAnchor
                            yearInMusicSavedPlayerAnchor = -1

                            if (player.currentMediaItem == null) {
                                playerBottomSheetState.dismiss()
                            } else {
                                when (anchorToRestore) {
                                    EXPANDED_ANCHOR -> playerBottomSheetState.expandSoft()
                                    COLLAPSED_ANCHOR -> playerBottomSheetState.collapseSoft()
                                    DISMISSED_ANCHOR -> playerBottomSheetState.dismiss()
                                    else -> playerBottomSheetState.collapseSoft()
                                }
                            }
                        }
                    }

                    val playerAwareWindowInsets =
                        remember(
                            useRail,
                            bottomInset,
                            shouldShowNavigationBar,
                            playerBottomSheetState.isDismissed,
                        ) {
                            var bottom = bottomInset
                            if (shouldShowNavigationBar && !useRail) bottom += getBottomNavPadding()
                            if (!playerBottomSheetState.isDismissed) bottom += MiniPlayerHeight
                            windowsInsets
                                .only((if(useRail) {
                                    WindowInsetsSides.Right
                                } else WindowInsetsSides.Horizontal) + WindowInsetsSides.Top)
                                .add(WindowInsets(top = AppBarHeight, bottom = bottom))
                        }

                    appBarScrollBehavior(
                        canScroll = {
                            navBackStackEntry?.destination?.route?.startsWith("search/") == false &&
                                    (playerBottomSheetState.isCollapsed || playerBottomSheetState.isDismissed)
                        }
                    )

                    val searchBarScrollBehavior =
                        appBarScrollBehavior(
                            canScroll = {
                                navBackStackEntry?.destination?.route?.startsWith("search/") == false &&
                                        (playerBottomSheetState.isCollapsed || playerBottomSheetState.isDismissed)
                            },
                        )
                    val topAppBarScrollBehavior =
                        appBarScrollBehavior(
                            canScroll = {
                                navBackStackEntry?.destination?.route?.startsWith("search/") == false &&
                                        (playerBottomSheetState.isCollapsed || playerBottomSheetState.isDismissed)
                            },
                        )

                    var previousRoute by rememberSaveable { mutableStateOf<String?>(null) }

                    LaunchedEffect(navBackStackEntry) {
                        val currentRoute = navBackStackEntry?.destination?.route
                        val wasOnNonTopLevelScreen = previousRoute != null &&
                            previousRoute !in topLevelScreens &&
                            previousRoute?.startsWith("search/") != true
                        val isReturningToHomeOrLibrary = currentRoute == Screens.Home.route || currentRoute == Screens.Library.route

                        if (wasOnNonTopLevelScreen && isReturningToHomeOrLibrary) {
                            searchBarScrollBehavior.state.resetHeightOffset()
                            topAppBarScrollBehavior.state.resetHeightOffset()
                        }

                        previousRoute = currentRoute

                        if (navBackStackEntry?.destination?.route?.startsWith("search/") == true) {
                            val searchQuery =
                                withContext(Dispatchers.IO) {
                                    if (navBackStackEntry?.arguments?.getString("query",)!!.contains("%",)) {
                                        navBackStackEntry?.arguments?.getString("query",)!!
                                    } else {
                                        URLDecoder.decode(navBackStackEntry?.arguments?.getString("query")!!, "UTF-8")
                                    }
                                }
                            onQueryChange(
                                TextFieldValue(searchQuery, TextRange(searchQuery.length))
                            )
                        } else if (navigationItems.fastAny { it.route == navBackStackEntry?.destination?.route } || navBackStackEntry?.destination?.route in topLevelScreens) {
                            onQueryChange(TextFieldValue())
                            if (navBackStackEntry?.destination?.route != Screens.Home.route) {
                                searchBarScrollBehavior.state.resetHeightOffset()
                                topAppBarScrollBehavior.state.resetHeightOffset()
                            }
                        }
                    }
                    LaunchedEffect(active) {
                        if (active) {
                            searchBarScrollBehavior.state.resetHeightOffset()
                            topAppBarScrollBehavior.state.resetHeightOffset()
                            searchBarFocusRequester.requestFocus()
                        }
                    }

                    var restoredMiniPlayerAnchor by remember(playerConnection) { mutableStateOf(false) }

                    LaunchedEffect(playerConnection, savedMiniPlayerAnchor, isYearInMusicScreen) {
                        if (restoredMiniPlayerAnchor) return@LaunchedEffect
                        val player = playerConnection?.player ?: return@LaunchedEffect
                        val connection = playerConnection ?: return@LaunchedEffect
                        connection.queueRestoreCompleted.first { it }
                        if (player.currentMediaItem == null) {
                            if (!playerBottomSheetState.isDismissed) {
                                playerBottomSheetState.dismiss()
                            }
                        } else {
                            if (!isYearInMusicScreen) {
                                // Persist queue should always restore in MiniPlayer, never Full Player
                                playerBottomSheetState.collapseSoft()
                                setSavedMiniPlayerAnchor(COLLAPSED_ANCHOR)
                            }
                        }
                        restoredMiniPlayerAnchor = true
                        miniPlayerAnchorPersistenceEnabled = true
                    }

                    DisposableEffect(playerConnection, playerBottomSheetState) {
                        val player = playerConnection?.player ?: return@DisposableEffect onDispose { }
                        val listener =
                            object : Player.Listener {
                                override fun onMediaItemTransition(
                                    mediaItem: MediaItem?,
                                    reason: Int,
                                ) {
                                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED &&
                                        mediaItem != null &&
                                        playerBottomSheetState.isDismissed &&
                                        !isYearInMusicScreen
                                    ) {
                                        playerBottomSheetState.collapseSoft()
                                    }
                                }
                            }
                        player.addListener(listener)
                        onDispose {
                            player.removeListener(listener)
                        }
                    }

                    var shouldShowTopBar by rememberSaveable { mutableStateOf(false) }

                    LaunchedEffect(navBackStackEntry) {
                        val route = navBackStackEntry?.destination?.route
                        shouldShowTopBar =
                            !active && route in topLevelScreens && route != "settings" && route != Screens.Search.route
                    }

                    val coroutineScope = rememberCoroutineScope()
                    var sharedSong: SongItem? by remember { mutableStateOf(null) }

                    LaunchedEffect(Unit) {
                        // NAYA CODE: Notification click se aane wale navigation route ko handle karein
                        intent?.getStringExtra("navigate_to")?.let { route ->
                            navController.navigate(route)
                            intent?.removeExtra("navigate_to") // Ek baar use hone ke baad clear kar dein
                        }
                        
                        if (pendingIntent != null) {
                            handleDeepLinkIntent(pendingIntent!!, navController)
                            pendingIntent = null
                        } else {
                            handleDeepLinkIntent(intent, navController)
                        }
                    }

                    var showStarDialog by remember { mutableStateOf(false) }

                    LaunchedEffect(Unit) {
                        kotlinx.coroutines.delay(3000)
                        withContext(Dispatchers.IO) {
                            val current = dataStore[LaunchCountKey] ?: 0
                            val newCount = current + 1
                            dataStore.edit { prefs ->
                                prefs[LaunchCountKey] = newCount
                            }
                        }

                        val shouldShow = withContext(Dispatchers.IO) {
                            val hasPressed = dataStore[HasPressedStarKey] ?: false
                            val remindAfter = dataStore[RemindAfterKey] ?: 3
                            !hasPressed && (dataStore[LaunchCountKey] ?: 0) >= remindAfter
                        }

                        if (shouldShow) {
                            var waited = 0L
                            val waitStep = 500L
                            val maxWait = 30_000L
                            while (bottomSheetPageState.isVisible && waited < maxWait) {
                                delay(waitStep)
                                waited += waitStep
                            }
                            showStarDialog = true
                        }
                    }

                    if (showStarDialog) {
                        StarDialog(
                            onDismissRequest = { showStarDialog = false },
                            onDonate = {
                                showStarDialog = false
                                coroutineScope.launch {
                                    try {
                                        val launch = withContext(Dispatchers.IO) { dataStore[LaunchCountKey] ?: 0 }
                                        withContext(Dispatchers.IO) {
                                            dataStore.edit { prefs ->
                                                prefs[RemindAfterKey] = launch + 10
                                            }
                                        }
                                    } catch (e: Exception) {
                                        reportException(e)
                                    }
                                }
                                navController.navigate("settings/donate") {
                                    launchSingleTop = true
                                }
                            },
                            onStar = {
                                coroutineScope.launch {
                                    try {
                                        withContext(Dispatchers.IO) {
                                            dataStore.edit { prefs ->
                                                prefs[HasPressedStarKey] = true
                                                prefs[RemindAfterKey] = Int.MAX_VALUE
                                            }
                                        }
                                    } catch (e: Exception) {
                                        reportException(e)
                                    } finally {
                                        showStarDialog = false
                                    }
                                }
                            },
                            onLater = {
                                coroutineScope.launch {
                                    try {
                                        val launch = withContext(Dispatchers.IO) { dataStore[LaunchCountKey] ?: 0 }
                                        withContext(Dispatchers.IO) {
                                            dataStore.edit { prefs ->
                                                prefs[RemindAfterKey] = launch + 10
                                            }
                                        }
                                    } catch (e: Exception) {
                                        reportException(e)
                                    } finally {
                                        showStarDialog = false
                                    }
                                }
                            }
                        )
                    }

                    val currentTitleRes = remember(navBackStackEntry) {
                        when (navBackStackEntry?.destination?.route) {
                            Screens.Home.route -> R.string.home
                            Screens.Search.route -> R.string.search
                            Screens.Library.route -> R.string.filter_library
                            else -> null
                        }
                    }

                    var showAccountDialog by remember { mutableStateOf(false) }

                    val showChangelog = rememberSaveable { mutableStateOf(false) }
                    LaunchedEffect(Unit) {
                        val lastSeenVersion = runCatching {
                            dataStore.data.first()[LastSeenVersionKey]
                        }.getOrNull() ?: ""
                        val currentVersion = BuildConfig.VERSION_NAME
                        if (lastSeenVersion != currentVersion) {
                            showChangelog.value = true
                            lifecycleScope.launch(Dispatchers.IO) {
                                runCatching {
                                    dataStore.edit { prefs ->
                                        prefs[LastSeenVersionKey] = currentVersion
                                    }
                                }
                            }
                        }
                    }
                    CompositionLocalProvider(
                        LocalDatabase provides database,
                        LocalContentColor provides if (pureBlack) Color.White else contentColorFor(MaterialTheme.colorScheme.surface),
                        LocalPlayerConnection provides playerConnection,
                        LocalPlayerAwareWindowInsets provides playerAwareWindowInsets,
                        LocalDownloadUtil provides downloadUtil,
                        LocalShimmerTheme provides ShimmerTheme,
                        LocalSyncUtils provides syncUtils,
                        LocalChangelogState provides showChangelog,
                        com.j.m3play.ui.component.LocalBottomSheetPageState provides bottomSheetPageState,
                        com.j.m3play.ui.component.LocalMenuState provides menuState,
                    ) {
                        if (showChangelog.value) {
                            com.j.m3play.ui.screens.settings.ChangelogScreen(
                                onDismiss = {
                                    showChangelog.value = false
                                    lifecycleScope.launch(Dispatchers.IO) {
                                        runCatching {
                                            dataStore.edit { prefs ->
                                                prefs[LastSeenVersionKey] = BuildConfig.VERSION_NAME
                                            }
                                        }
                                    }
                                },
                            )
                        }
                        @OptIn(ExperimentalSharedTransitionApi::class)
                        SharedTransitionLayout {
                            CompositionLocalProvider(
                                LocalSharedTransitionScope provides this@SharedTransitionLayout
                            ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (LocalBlurEnabled.current && (LocalMenuState.current.isVisible || LocalBottomSheetPageState.current.isVisible)) Modifier.hazeSource(state = accountDialogHazeState) else Modifier)
                                .background(if (pureBlack) Color.Black else MaterialTheme.colorScheme.surface)
                        ) {
                            AnimatedVisibility(useRail && shouldShowNavigationBar) {
                                NavigationRail(
                                    containerColor = if(pureBlack) Color.Black else MaterialTheme.colorScheme.surfaceContainer,
                                    contentColor = if(pureBlack) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    header = { Spacer(Modifier.height(24.dp)) }
                                ) {
                                    val railItems = navigationItems.filter { it.route != Screens.MoodAndGenres.route }
                                    
                                    railItems.fastForEach { screen ->
                                        val isSelected = navBackStackEntry?.destination?.hierarchy?.any { it.route == screen.route } == true
                                        NavigationRailItem(
                                            selected = isSelected,
                                            icon = {
                                                Icon(
                                                    painter = painterResource(id = if (isSelected) screen.iconIdActive else screen.iconIdInactive),
                                                    contentDescription = null,
                                                )
                                            },
                                            label = {
                                                if (!slimNav) {
                                                    Text(text = stringResource(screen.titleId), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                            },
                                            onClick = {
                                                val wasPlayerActive = playerBottomSheetState.isExpanded
                                                if(wasPlayerActive) { playerBottomSheetState.collapse(spring()) }
                                                
                                                if (isSelected) {
                                                    if(wasPlayerActive) return@NavigationRailItem
                                                    navController.currentBackStackEntry?.savedStateHandle?.set("scrollToTop", true)
                                                    coroutineScope.launch { searchBarScrollBehavior.state.resetHeightOffset() }
                                                } else {
                                                    // FIX FOR HOME BUTTON IN RAIL NAV
                                                    if (screen.route == Screens.Home.route) {
                                                        navController.popBackStack(navController.graph.startDestinationId, inclusive = false)
                                                    } else {
                                                        navController.navigate(screen.route) {
                                                            popUpTo(navController.graph.startDestinationId) { saveState = true }
                                                            launchSingleTop = true
                                                            restoreState = true
                                                        }
                                                    }
                                                }
                                            },
                                        )
                                    }

                                    Spacer(Modifier.weight(1f))

                                    var railMenuExpanded by rememberSaveable { mutableStateOf(false) }

                                    Box {
                                        NavigationRailItem(
                                            selected = false,
                                            onClick = { railMenuExpanded = true },
                                            icon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.MoreVert,
                                                    contentDescription = "More"
                                                )
                                            },
                                            label = {
                                                if (!slimNav) {
                                                    Text(text = stringResource(R.string.more), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                        )

                                        DropdownMenu(
                                            expanded = railMenuExpanded,
                                            onDismissRequest = { railMenuExpanded = false },
                                            shape = RoundedCornerShape(24.dp),
                                            containerColor = if (pureBlack) Color.Black else MaterialTheme.colorScheme.surfaceContainerHigh,
                                            tonalElevation = 6.dp,
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.identify_music)) },
                                                onClick = {
                                                    railMenuExpanded = false
                                                    navController.navigate(com.j.m3play.ui.screens.musicrecognition.MusicRecognitionRoute)
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Search, 
                                                        contentDescription = null,
                                                        tint = if (pureBlack) Color.White.copy(alpha = 0.82f) else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                },
                                                colors = MenuDefaults.itemColors(
                                                    textColor = if (pureBlack) Color.White else MaterialTheme.colorScheme.onSurface
                                                )
                                            )
                                            
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.mood_and_genres)) },
                                                onClick = {
                                                    railMenuExpanded = false
                                                    // FIX FOR MOOD & GENRES IN RAIL NAV
                                                    navController.navigate(Screens.MoodAndGenres.route) {
                                                        popUpTo(navController.graph.startDestinationId) { saveState = true }
                                                        launchSingleTop = true
                                                        restoreState = true
                                                    }
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Rounded.List, 
                                                        contentDescription = null,
                                                        tint = if (pureBlack) Color.White.copy(alpha = 0.82f) else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                },
                                                colors = MenuDefaults.itemColors(
                                                    textColor = if (pureBlack) Color.White else MaterialTheme.colorScheme.onSurface
                                                )
                                            )

                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.shuffle)) },
                                                onClick = {
                                                    railMenuExpanded = false
                                                    
                                                    if (allLocalItems.isEmpty() && allYtItems.isEmpty()) return@DropdownMenuItem
                                                    
                                                    val useLocalSource = when {
                                                        allLocalItems.isNotEmpty() && allYtItems.isNotEmpty() -> kotlin.random.Random.nextFloat() < 0.5f
                                                        allLocalItems.isNotEmpty() -> true
                                                        else -> false
                                                    }
                                                    
                                                    coroutineScope.launch(Dispatchers.Main) {
                                                        if (useLocalSource) {
                                                            when (val luckyItem = allLocalItems.random()) {
                                                                is Song -> { playerConnection?.playQueue(YouTubeQueue.radio(luckyItem.toMediaMetadata())) }
                                                                is Album -> {
                                                                    val albumWithSongs = withContext(Dispatchers.IO) { database.albumWithSongs(luckyItem.id).first() }
                                                                    albumWithSongs?.let { playerConnection?.playQueue(LocalAlbumRadio(it)) }
                                                                }
                                                                is Artist -> Unit
                                                                is Playlist -> Unit
                                                            }
                                                        } else {
                                                            when (val luckyItem = allYtItems.random()) {
                                                                is SongItem -> { playerConnection?.playQueue(YouTubeQueue.radio(luckyItem.toMediaMetadata())) }
                                                                is AlbumItem -> { playerConnection?.playQueue(YouTubeAlbumRadio(luckyItem.playlistId)) }
                                                                is ArtistItem -> { luckyItem.radioEndpoint?.let { playerConnection?.playQueue(YouTubeQueue(it)) } }
                                                                is PlaylistItem -> { luckyItem.playEndpoint?.let { playerConnection?.playQueue(YouTubeQueue(it)) } }
                                                            }
                                                        }
                                                    }
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Rounded.PlayArrow, 
                                                        contentDescription = null,
                                                        tint = if (pureBlack) Color.White.copy(alpha = 0.82f) else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                },
                                                colors = MenuDefaults.itemColors(
                                                    textColor = if (pureBlack) Color.White else MaterialTheme.colorScheme.onSurface
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                             
                            Scaffold(
                                topBar = {
                                    if (shouldShowTopBar) {
                                        val shouldUseFloatingTopBar = remember(navBackStackEntry) {
                                            navBackStackEntry?.destination?.route == Screens.Home.route ||
                                                navBackStackEntry?.destination?.route == Screens.MoodAndGenres.route ||
                                                navBackStackEntry?.destination?.route == Screens.Library.route
                                        }
                                        val shouldShowBlurBackground = remember(navBackStackEntry) { shouldUseFloatingTopBar }
                                        val surfaceColor = MaterialTheme.colorScheme.surface
                                        
                                        Box(
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            if (shouldShowBlurBackground) {
                                                val gradientColors = if (pureBlack) {
                                                    listOf(
                                                        Color.Black,
                                                        Color.Black.copy(alpha = 0.98f),
                                                        Color.Black.copy(alpha = 0.90f),
                                                        Color.Black.copy(alpha = 0.70f),
                                                        Color.Black.copy(alpha = 0.40f),
                                                        Color.Black.copy(alpha = 0.10f),
                                                        Color.Transparent
                                                    )
                                                } else {
                                                    listOf(
                                                        surfaceColor,
                                                        surfaceColor.copy(alpha = 0.98f),
                                                        surfaceColor.copy(alpha = 0.90f),
                                                        surfaceColor.copy(alpha = 0.70f),
                                                        surfaceColor.copy(alpha = 0.40f),
                                                        surfaceColor.copy(alpha = 0.10f),
                                                        Color.Transparent
                                                    )
                                                }

                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(AppBarHeight + with(LocalDensity.current) { WindowInsets.systemBars.getTop(LocalDensity.current).toDp() } + 48.dp)
                                                        .background(Brush.verticalGradient(colors = gradientColors))
                                                )
                                            }

                                            com.j.m3play.ui.component.HomeTopBar(
                                                accountImageUrl = accountImageUrl,
                                                onHistoryClick = { navController.navigate("history") },
                                                onStatsClick = { navController.navigate("stats") },
                                                onNewReleaseClick = { navController.navigate("new_release") },
                                                onProfileClick = { showAccountDialog = true },
                                                useRail = useRail,
                                                backdrop = navigationLiquidBackdrop
                                            )
                                        }
                                    }
                                    
                                    AnimatedVisibility(
                                        visible = active,
                                        enter = fadeIn(animationSpec = tween(durationMillis = 300)),
                                        exit = fadeOut(animationSpec = tween(durationMillis = 200))
                                    ) {
                                        TopSearch(
                                            query = query,
                                            onQueryChange = onQueryChange,
                                            onSearch = onSearch,
                                            active = active,
                                            onActiveChange = onActiveChange,
                                            placeholder = {
                                                Text(
                                                    text = stringResource(when (searchSource) { SearchSource.LOCAL -> R.string.search_library; SearchSource.ONLINE -> R.string.search_yt_music }),
                                                )
                                            },
                                            leadingIcon = {
                                                IconButton(
                                                    onClick = {
                                                        when {
                                                            active -> onActiveChange(false)
                                                            !navigationItems.fastAny { it.route == navBackStackEntry?.destination?.route } -> { navController.navigateUp() }
                                                            else -> onActiveChange(true)
                                                        }
                                                    },
                                                    onLongClick = {
                                                        when {
                                                            active -> {}
                                                            !navigationItems.fastAny { it.route == navBackStackEntry?.destination?.route } -> { navController.backToMain() }
                                                            else -> {}
                                                        }
                                                    },
                                                ) {
                                                    Icon(
                                                        painterResource(if (active || !navigationItems.fastAny { it.route == navBackStackEntry?.destination?.route }) { R.drawable.arrow_back } else { R.drawable.search }),
                                                        contentDescription = null,
                                                    )
                                                }
                                            },
                                            trailingIcon = {
                                                Row {
                                                    if (active) {
                                                        if (query.text.isNotEmpty()) {
                                                            IconButton(onClick = { onQueryChange(TextFieldValue("")) }) {
                                                                Icon(painter = painterResource(R.drawable.close), contentDescription = null)
                                                            }
                                                        }
                                                        IconButton(onClick = { searchSource = if (searchSource == SearchSource.ONLINE) SearchSource.LOCAL else SearchSource.ONLINE }) {
                                                            Icon(
                                                                painter = painterResource(when (searchSource) { SearchSource.LOCAL -> R.drawable.library_music; SearchSource.ONLINE -> R.drawable.language }),
                                                                contentDescription = null,
                                                            )
                                                        }
                                                    }
                                                }
                                            },
                                            modifier = Modifier.focusRequester(searchBarFocusRequester).let { with(this@BoxWithConstraints) { it.align(Alignment.TopCenter) } },
                                            focusRequester = searchBarFocusRequester,
                                            colors = if (pureBlack && active) {
                                                SearchBarDefaults.colors(
                                                    containerColor = Color.Black,
                                                    dividerColor = Color.DarkGray,
                                                    inputFieldColors = TextFieldDefaults.colors(
                                                        focusedTextColor = Color.White, unfocusedTextColor = Color.Gray, focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, cursorColor = Color.White, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                                                    )
                                                )
                                            } else {
                                                SearchBarDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                                            }
                                        ) {
                                            Crossfade(
                                                targetState = searchSource,
                                                label = "",
                                                modifier = Modifier.fillMaxSize().padding(bottom = if(!playerBottomSheetState.isDismissed) MiniPlayerHeight else 0.dp).navigationBarsPadding(),
                                            ) { searchSource ->
                                                when (searchSource) {
                                                    SearchSource.LOCAL -> LocalSearchScreen(query = query.text, navController = navController, onDismiss = { onActiveChange(false) }, pureBlack = pureBlack)
                                                    SearchSource.ONLINE -> OnlineSearchScreen(
                                                        query = query.text, onQueryChange = onQueryChange, navController = navController,
                                                        onSearch = {
                                                            navController.navigate("search/${URLEncoder.encode(it, "UTF-8")}")
                                                            if (!pauseSearchHistory) { database.query { insert(SearchHistory(query = it)) } }
                                                        },
                                                        onDismiss = { onActiveChange(false) }, pureBlack = pureBlack
                                                    )
                                                }
                                            }
                                        }
                                    }
                                },
                                bottomBar = {
                                    Box {
                                        BottomSheetPlayer(
                                            state = playerBottomSheetState,
                                            navController = navController,
                                            pureBlack = pureBlack,
                                            backdrop = navigationLiquidBackdrop
                                        )

                                        if(useRail) return@Box

                                        val navSlideDistance = bottomInset + floatingBarsBottomPadding + navVisibleHeight

                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .offset {
                                                    if (bottomNavigationBarHeight == 0.dp) {
                                                        IntOffset(x = 0, y = navSlideDistance.roundToPx())
                                                    } else {
                                                        val slideOffset = navSlideDistance * playerBottomSheetState.progress.coerceIn(0f, 1f)
                                                        val hideOffset = navSlideDistance * (1 - bottomNavigationBarHeight.coerceAtMost(navVisibleHeight) / navVisibleHeight)
                                                        IntOffset(x = 0, y = (slideOffset + hideOffset).roundToPx())
                                                    }
                                                },
                                        ) {
                                            AdaptiveFloatingNavigationToolbar(
                                                items = navigationItems.filter { it.route != Screens.MoodAndGenres.route },
                                                slim = slimNav,
                                                pureBlack = pureBlack,
                                                style = navigationBarStyle,
                                                backdrop = navigationLiquidBackdrop,
                                                accentColor = themeColor,
                                                modifier = Modifier
                                                    .align(Alignment.BottomCenter)
                                                    .padding(
                                                        start = FloatingToolbarHorizontalPadding,
                                                        end = FloatingToolbarHorizontalPadding,
                                                        bottom = bottomInset + floatingBarsBottomPadding,
                                                    ),
                                                isSelected = { screen -> navBackStackEntry?.destination?.hierarchy?.any { it.route == screen.route } == true },
                                                onItemClick = { screen, isSelected ->
                                                    if (isSelected) {
                                                        navController.currentBackStackEntry?.savedStateHandle?.set("scrollToTop", true)
                                                        coroutineScope.launch { searchBarScrollBehavior.state.resetHeightOffset() }
                                                    } else {
                                                        // FIX FOR HOME BUTTON IN BOTTOM NAV
                                                        if (screen.route == Screens.Home.route) {
                                                            navController.popBackStack(navController.graph.startDestinationId, inclusive = false)
                                                        } else {
                                                            navController.navigate(screen.route) {
                                                                popUpTo(navController.graph.startDestinationId) { saveState = true }
                                                                launchSingleTop = true
                                                                restoreState = true
                                                            }
                                                        }
                                                    }
                                                },
                                                onIdentifyClick = {
                                                    navController.navigate(com.j.m3play.ui.screens.musicrecognition.MusicRecognitionRoute)
                                                },
                                                onMoodClick = {
                                                    // FIX FOR MOOD & GENRES IN BOTTOM NAV FAB
                                                    navController.navigate(Screens.MoodAndGenres.route) {
                                                        popUpTo(navController.graph.startDestinationId) { saveState = true }
                                                        launchSingleTop = true
                                                        restoreState = true
                                                    }
                                                },
                                                onShuffleClick = {
                                                    if (allLocalItems.isEmpty() && allYtItems.isEmpty()) return@AdaptiveFloatingNavigationToolbar
                                                    
                                                    val useLocalSource = when {
                                                        allLocalItems.isNotEmpty() && allYtItems.isNotEmpty() -> kotlin.random.Random.nextFloat() < 0.5f
                                                        allLocalItems.isNotEmpty() -> true
                                                        else -> false
                                                    }
                                                    
                                                    coroutineScope.launch(Dispatchers.Main) {
                                                        if (useLocalSource) {
                                                            when (val luckyItem = allLocalItems.random()) {
                                                                is Song -> { playerConnection?.playQueue(YouTubeQueue.radio(luckyItem.toMediaMetadata())) }
                                                                is Album -> {
                                                                    val albumWithSongs = withContext(Dispatchers.IO) { database.albumWithSongs(luckyItem.id).first() }
                                                                    albumWithSongs?.let { playerConnection?.playQueue(LocalAlbumRadio(it)) }
                                                                }
                                                                is Artist -> Unit
                                                                is Playlist -> Unit
                                                            }
                                                        } else {
                                                            when (val luckyItem = allYtItems.random()) {
                                                                is SongItem -> { playerConnection?.playQueue(YouTubeQueue.radio(luckyItem.toMediaMetadata())) }
                                                                is AlbumItem -> { playerConnection?.playQueue(YouTubeAlbumRadio(luckyItem.playlistId)) }
                                                                is ArtistItem -> { luckyItem.radioEndpoint?.let { playerConnection?.playQueue(YouTubeQueue(it)) } }
                                                                is PlaylistItem -> { luckyItem.playEndpoint?.let { playerConnection?.playQueue(YouTubeQueue(it)) } }
                                                            }
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .nestedScroll(searchBarScrollBehavior.nestedScrollConnection)
                            ) {
                                var transitionDirection = AnimatedContentTransitionScope.SlideDirection.Left
                                if (navigationItems.fastAny { it.route == navBackStackEntry?.destination?.route }) {
                                    if (navigationItems.fastAny { it.route == previousTab }) {
                                        val curIndex = navigationItems.indexOf(navigationItems.fastFirstOrNull { it.route == navBackStackEntry?.destination?.route })
                                        val prevIndex = navigationItems.indexOf(navigationItems.fastFirstOrNull { it.route == previousTab })
                                        if (prevIndex > curIndex) AnimatedContentTransitionScope.SlideDirection.Right.also { transitionDirection = it }
                                    }
                                }

                                NavHost(
                                    navController = navController,
                                    startDestination = when (tabOpenedFromShortcut ?: defaultOpenTab) { NavigationTab.HOME -> Screens.Home; NavigationTab.LIBRARY -> Screens.Library; else -> Screens.Home }.route,
                                    enterTransition = {
                                        val initialRoute = initialState.destination.route
                                        val targetRoute = targetState.destination.route
                                        if (initialRoute in topLevelScreens && targetRoute in topLevelScreens) {
                                            val initialIndex = topLevelScreens.indexOf(initialRoute)
                                            val targetIndex = topLevelScreens.indexOf(targetRoute)
                                            fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                                slideInHorizontally(animationSpec = tween(300, easing = FastOutSlowInEasing), initialOffsetX = { if (targetIndex >= initialIndex) it / 5 else -it / 5 })
                                        } else {
                                            fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                                                slideInHorizontally(animationSpec = tween(320, easing = FastOutSlowInEasing)) { it / 5 } +
                                                scaleIn(animationSpec = tween(320, easing = FastOutSlowInEasing), initialScale = 0.96f)
                                        }
                                    },
                                    exitTransition = {
                                        val initialRoute = initialState.destination.route
                                        val targetRoute = targetState.destination.route
                                        if (initialRoute in topLevelScreens && targetRoute in topLevelScreens) {
                                            val initialIndex = topLevelScreens.indexOf(initialRoute)
                                            val targetIndex = topLevelScreens.indexOf(targetRoute)
                                            fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                                                slideOutHorizontally(animationSpec = tween(300, easing = FastOutSlowInEasing), targetOffsetX = { if (targetIndex >= initialIndex) -it / 6 else it / 6 })
                                        } else {
                                            fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                                                slideOutHorizontally(animationSpec = tween(320, easing = FastOutSlowInEasing)) { -it / 6 } +
                                                scaleOut(animationSpec = tween(320, easing = FastOutSlowInEasing), targetScale = 0.96f)
                                        }
                                    },
                                    popEnterTransition = {
                                        val initialRoute = initialState.destination.route
                                        val targetRoute = targetState.destination.route
                                        if ((initialRoute in topLevelScreens || initialRoute?.startsWith("search/") == true) && targetRoute in topLevelScreens) {
                                            val initialIndex = topLevelScreens.indexOf(initialRoute)
                                            val targetIndex = topLevelScreens.indexOf(targetRoute)
                                            fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                                slideInHorizontally(animationSpec = tween(300, easing = FastOutSlowInEasing), initialOffsetX = { if (targetIndex >= initialIndex) it / 5 else -it / 5 })
                                        } else {
                                            fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                                                slideInHorizontally(animationSpec = tween(320, easing = FastOutSlowInEasing)) { -it / 6 } +
                                                scaleIn(animationSpec = tween(320, easing = FastOutSlowInEasing), initialScale = 0.96f)
                                        }
                                    },
                                    popExitTransition = {
                                        val initialRoute = initialState.destination.route
                                        val targetRoute = targetState.destination.route
                                        if ((initialRoute in topLevelScreens || initialRoute?.startsWith("search/") == true) && targetRoute in topLevelScreens) {
                                            val initialIndex = topLevelScreens.indexOf(initialRoute)
                                            val targetIndex = topLevelScreens.indexOf(targetRoute)
                                            fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                                                slideOutHorizontally(animationSpec = tween(300, easing = FastOutSlowInEasing), targetOffsetX = { if (targetIndex >= initialIndex) -it / 6 else it / 6 })
                                        } else {
                                            fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                                                slideOutHorizontally(animationSpec = tween(320, easing = FastOutSlowInEasing)) { it / 5 } +
                                                scaleOut(animationSpec = tween(320, easing = FastOutSlowInEasing), targetScale = 0.96f)
                                        }
                                    },
                                    modifier = Modifier.then(
                                        if (navBackStackEntry?.destination?.route?.let { it == LOGIN_ROUTE || it.startsWith("$LOGIN_ROUTE?") || it == "settings/discord/login" } == true) Modifier
                                        else if (LocalBlurEnabled.current) Modifier.layerBackdrop(navigationLiquidBackdrop).appBackdropSource() else Modifier
                                    ).nestedScroll(if (navigationItems.fastAny { it.route == navBackStackEntry?.destination?.route } || navBackStackEntry?.destination?.route?.startsWith("search/") == true) { searchBarScrollBehavior.nestedScrollConnection } else { topAppBarScrollBehavior.nestedScrollConnection })
                                ) {
                                    navigationBuilder(navController, topAppBarScrollBehavior, latestVersionName)
                                }
                            }
                        }

                        BottomSheetMenu(
                            state = LocalMenuState.current,
                            hazeState = accountDialogHazeState,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )

                        BottomSheetPage(
                            state = LocalBottomSheetPageState.current,
                            hazeState = accountDialogHazeState,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )

                        if (showAccountDialog) {
                            AccountSettingsDialog(
                                navController = navController,
                                onDismiss = { showAccountDialog = false },
                                latestVersionName = latestVersionName,
                                hazeState = accountDialogHazeState
                            )
                        }

                        sharedSong?.let { song ->
                            playerConnection?.let {
                                ExpressiveBottomSheet(
                                    onDismiss = { sharedSong = null },
                                ) {
                                    YouTubeSongMenu(
                                        song = song,
                                        navController = navController,
                                        onDismiss = { sharedSong = null },
                                    )
                                }
                            }
                        }
                            }
                        }
                    }

                    LaunchedEffect(openSearchImmediately) {
                        if (openSearchImmediately) {
                            navController.navigate(Screens.Search.route)
                            openSearchImmediately = false
                        }
                    }
                }
            }
        }
    }

    private fun handleDeepLinkIntent(intent: Intent, navController: NavHostController) {
        intent.getStringExtra("navigate_to")?.let { route ->
            intent.removeExtra("navigate_to")
            navController.navigate(route) { launchSingleTop = true }
            return
        }
        val uri = intent.data ?: intent.extras?.getString(Intent.EXTRA_TEXT)?.toUri() ?: return
        val coroutineScope = lifecycleScope

        val authority = uri.authority?.lowercase()
        if (uri.scheme.equals("m3play", ignoreCase = true) && authority == "together") {
            pendingTogetherJoinLink = uri.toString()
            startMusicServiceSafely()
            joinPendingTogetherIfReady()
            return
        }

        if (uri.scheme.equals("m3play", ignoreCase = true) && authority == "login") {
            navController.navigate(buildLoginRoute(uri.getQueryParameter(LOGIN_URL_ARGUMENT)))
            return
        }

        when (val path = uri.pathSegments.firstOrNull()) {
            "playlist" -> uri.getQueryParameter("list")?.let { playlistId ->
                if (playlistId.startsWith("OLAK5uy_")) {
                    coroutineScope.launch {
                        YouTube.albumSongs(playlistId).onSuccess { songs ->
                            songs.firstOrNull()?.album?.id?.let { browseId ->
                                navController.navigate("album/$browseId")
                            }
                        }.onFailure { reportException(it) }
                    }
                } else {
                    navController.navigate("online_playlist/$playlistId")
                }
            }

            "browse" -> uri.lastPathSegment?.let { browseId -> navController.navigate("album/$browseId") }
            "channel", "c" -> uri.lastPathSegment?.let { artistId -> navController.navigate("artist/$artistId") }
            else -> {
                val videoId = when {
                    path == "watch" -> uri.getQueryParameter("v")
                    uri.host == "youtu.be" -> uri.pathSegments.firstOrNull()
                    else -> null
                }
                
                val playlistId = uri.getQueryParameter("list")

                videoId?.let { vid ->
                    coroutineScope.launch {
                        val result = withContext(Dispatchers.IO) { YouTube.queue(listOf(vid), playlistId) }
                        result.onSuccess { queued ->
                            val mediaItem = queued.firstOrNull { it.id == vid }?.toMediaItem() ?: queued.firstOrNull()?.toMediaItem() ?: MediaItem.Builder().setMediaId(vid).setUri(vid).setCustomCacheKey(vid).build()
                            pendingDeepLinkSong = PendingDeepLinkSong(mediaItem = mediaItem)
                            startMusicServiceSafely()
                            playPendingDeepLinkSongIfReady()
                        }.onFailure { reportException(it) }
                    }
                }
            }
        }
    }

    private fun startMusicServiceSafely() {
        runCatching { startService(Intent(this, com.j.m3play.playback.MusicService::class.java)) }
            .onFailure { reportException(it) }
    }

    @SuppressLint("ObsoleteSdkInt")
    private fun setSystemBarAppearance(isDark: Boolean) {
        WindowCompat.getInsetsController(window, window.decorView.rootView).apply {
            isAppearanceLightStatusBars = !isDark
            isAppearanceLightNavigationBars = !isDark
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            window.statusBarColor = (if (isDark) Color.Transparent else Color.Black.copy(alpha = 0.2f)).toArgb()
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            window.navigationBarColor = (if (isDark) Color.Transparent else Color.Black.copy(alpha = 0.2f)).toArgb()
        }
    }

    companion object {
        const val ACTION_SEARCH = "com.j.m3play.action.SEARCH"
        const val ACTION_LIBRARY = "com.j.m3play.action.LIBRARY"
    }
}

val LocalDatabase = staticCompositionLocalOf<MusicDatabase> { error("No database provided") }
val LocalPlayerConnection = staticCompositionLocalOf<PlayerConnection?> { error("No PlayerConnection provided") }
val LocalPlayerAwareWindowInsets = compositionLocalOf<WindowInsets> { error("No WindowInsets provided") }
val LocalDownloadUtil = staticCompositionLocalOf<DownloadUtil> { error("No DownloadUtil provided") }
val LocalSyncUtils = staticCompositionLocalOf<SyncUtils> { error("No SyncUtils provided") }
val LocalChangelogState = staticCompositionLocalOf<androidx.compose.runtime.MutableState<Boolean>> { error("No LocalChangelogState provided") }
