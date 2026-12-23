/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

/*
 * ╭────────────────────────────────────────────╮
 * │             M3Play UI System               │
 * │--------------------------------------------│
 * │  Crafted for expressive music experience   │
 * │                                            │
 * │  Signature: M3PLAY::UI::EXPRESSIVE::V1     │
 * ╰────────────────────────────────────────────╯
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.j.m3play.ui.screens.musicrecognition

import com.j.m3play.innertube.models.Artist
import com.j.m3play.ui.component.ExpressiveBottomSheet
import com.j.m3play.utils.RecognitionHistoryStore
import com.j.m3play.utils.RecognizedTrackEntry
import com.j.m3play.utils.RecentSearchItemsStore
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.ui.draw.scale

import androidx.compose.runtime.collectAsState
import com.j.m3play.LocalPlayerConnection
import com.j.m3play.extensions.togglePlayPause
import com.j.m3play.innertube.YouTube
import com.j.m3play.innertube.models.SongItem
import com.j.m3play.innertube.models.WatchEndpoint
import com.j.m3play.models.toMediaMetadata
import com.j.m3play.playback.queues.YouTubeQueue

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import com.j.m3play.LocalPlayerAwareWindowInsets
import com.j.m3play.R
import com.j.m3play.shazamkit.Shazam
import com.j.m3play.shazamkit.ShazamSignatureGenerator
import com.j.m3play.shazamkit.models.RecognitionResult
import com.j.m3play.ui.component.hazeGlassTopBarColors
import com.j.m3play.ui.component.hazeTopBarGlass
import com.j.m3play.ui.component.hazeTopBarSource
import com.j.m3play.ui.utils.toPolygonShape
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

const val MusicRecognitionRoute = "music_recognition"

private val RecognitionPolygons: List<RoundedPolygon> = listOf(
    MaterialShapes.SoftBurst,
    MaterialShapes.Cookie9Sided,
    MaterialShapes.Sunny,
    MaterialShapes.Clover8Leaf,
    MaterialShapes.Cookie12Sided,
    MaterialShapes.Puffy,
    MaterialShapes.Cookie7Sided,
    MaterialShapes.Cookie6Sided,
    MaterialShapes.Cookie4Sided,
)

private val RecognitionMorphs: List<Morph> = List(RecognitionPolygons.size) { index ->
    Morph(
        RecognitionPolygons[index],
        RecognitionPolygons[(index + 1) % RecognitionPolygons.size],
    )
}

private data class SoundWaveRipple(
    var age: Float = 0f,
    val maxAge: Float,
    val morphIndex: Int,
    val morphProgress: Float,
    val startRotation: Float,
    val spinRate: Float,
    val strength: Float,
    val useTertiary: Boolean,
)

@Composable
fun MusicRecognitionScreen(
    navController: NavHostController,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var state by remember { mutableStateOf<MusicRecognitionState>(MusicRecognitionState.Ready) }
    var recognitionJob by remember { mutableStateOf<Job?>(null) }
    val audioLevelFlow = remember { MutableStateFlow(0f) }
    val playerConnection = LocalPlayerConnection.current
    val isPlayerPlaying = playerConnection?.isPlaying?.collectAsState()?.value ?: false
    val currentMediaId = playerConnection?.mediaMetadata?.collectAsState()?.value?.id

    var matchedSong by remember { mutableStateOf<SongItem?>(null) }
    var isResolvingSong by remember { mutableStateOf(false) }
    var autoPlayOnResolve by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        RecognitionHistoryStore.ensureLoaded(context)
    }
    val historyItems by RecognitionHistoryStore.items.collectAsState()
    var resolvingHistoryId by remember { mutableStateOf<String?>(null) }
    var showClearHistorySheet by remember { mutableStateOf(false) }

    fun playHistoryEntry(entry: RecognizedTrackEntry) {
        val conn = playerConnection
        val query = "${entry.title} ${entry.artist}".trim()
        if (conn == null) {
            navController.navigate("search/${Uri.encode(query)}")
            return
        }
        val cachedVid = entry.videoId
        if (!cachedVid.isNullOrBlank()) {
            if (currentMediaId == cachedVid) {
                conn.player.togglePlayPause()
            } else {
                val song = SongItem(
                    id = cachedVid,
                    title = entry.title,
                    artists = listOf(Artist(name = entry.artist, id = null)),
                    album = null,
                    duration = entry.duration,
                    thumbnail = entry.thumbnailUrl.orEmpty(),
                    explicit = false,
                    endpoint = WatchEndpoint(videoId = cachedVid),
                )
                RecentSearchItemsStore.add(context, song)
                conn.playQueue(
                    YouTubeQueue(
                        WatchEndpoint(videoId = cachedVid),
                        song.toMediaMetadata(),
                    ),
                )
            }
            return
        }
        if (resolvingHistoryId == entry.id) return
        scope.launch {
            resolvingHistoryId = entry.id
            val found = withContext(Dispatchers.IO) {
                resolveYouTubeSong(query, entry.title, entry.artist)
            }
            resolvingHistoryId = null
            if (found != null) {
                RecognitionHistoryStore.attachMatchedSong(context, entry.title, entry.artist, found)
                RecentSearchItemsStore.add(context, found)
                conn.playQueue(
                    YouTubeQueue(
                        found.endpoint ?: WatchEndpoint(videoId = found.id),
                        found.toMediaMetadata(),
                    ),
                )
            } else {
                navController.navigate("search/${Uri.encode(query)}")
            }
        }
    }

    LaunchedEffect(state) {
        val success = state as? MusicRecognitionState.Success
        if (success == null) {
            matchedSong = null
            isResolvingSong = false
            autoPlayOnResolve = false
            return@LaunchedEffect
        }
        RecognitionHistoryStore.record(
            context = context,
            title = success.result.title,
            artist = success.result.artist,
            album = success.result.album,
            thumbnailUrl = success.result.coverArtHqUrl,
        )
        matchedSong = null
        isResolvingSong = true
        val query = "${success.result.title} ${success.result.artist}".trim()
        val found = withContext(Dispatchers.IO) {
            resolveYouTubeSong(query, success.result.title, success.result.artist)
        }
        if (found != null) {
            RecognitionHistoryStore.attachMatchedSong(context, success.result.title, success.result.artist, found)
        }
        matchedSong = found
        isResolvingSong = false
        if (autoPlayOnResolve) {
            autoPlayOnResolve = false
            if (found != null && playerConnection != null) {
                playerConnection.playQueue(
                    YouTubeQueue(
                        found.endpoint ?: WatchEndpoint(videoId = found.id),
                        found.toMediaMetadata(),
                    ),
                )
            } else {
                navController.navigate("search/${Uri.encode(query)}")
            }
        }
    }

    fun playRecognizedSong(result: RecognitionResult) {
        val conn = playerConnection
        val query = "${result.title} ${result.artist}".trim()
        if (conn == null) {
            navController.navigate("search/${Uri.encode(query)}")
            return
        }
        val ready = matchedSong
        if (ready != null) {
            if (currentMediaId == ready.id) {
                conn.player.togglePlayPause()
            } else {
                conn.playQueue(
                    YouTubeQueue(
                        ready.endpoint ?: WatchEndpoint(videoId = ready.id),
                        ready.toMediaMetadata(),
                    ),
                )
            }
            return
        }
        if (isResolvingSong) {
            autoPlayOnResolve = true
            return
        }
        scope.launch {
            isResolvingSong = true
            val found = withContext(Dispatchers.IO) {
                resolveYouTubeSong(query, result.title, result.artist)
            }
            matchedSong = found
            isResolvingSong = false
            if (found != null) {
                conn.playQueue(
                    YouTubeQueue(
                        found.endpoint ?: WatchEndpoint(videoId = found.id),
                        found.toMediaMetadata(),
                    ),
                )
            } else {
                navController.navigate("search/${Uri.encode(query)}")
            }
        }
    }

    val strings = remember {
        MusicRecognitionStrings(
            signatureFailed = context.getString(R.string.music_recognition_signature_failed),
            noMatchFallback = context.getString(R.string.music_recognition_no_match),
            recognitionFailedFallback = context.getString(R.string.music_recognition_recognition_failed),
        )
    }

    fun launchRecognition() {
        recognitionJob?.cancel()
        audioLevelFlow.value = 0f
        recognitionJob = scope.launch {
            try {
                runRecognitionFlow(
                    strings = strings,
                    onState = { state = it },
                    onAudioLevel = { level -> audioLevelFlow.value = level },
                    onHaptic = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                )
            } finally {
                audioLevelFlow.value = 0f
            }
        }
    }

    val requestPermissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                launchRecognition()
            } else {
                state = MusicRecognitionState.PermissionRequired
            }
        }

    fun startOrRequestPermission() {
        val permission = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (permission) {
            launchRecognition()
        } else {
            requestPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun stopListening() {
        recognitionJob?.cancel()
        recognitionJob = null
        audioLevelFlow.value = 0f
        state = MusicRecognitionState.Ready
    }

    DisposableEffect(Unit) {
        onDispose {
            recognitionJob?.cancel()
            audioLevelFlow.value = 0f
        }
    }

    val topBarHazeState = rememberHazeState()
    val playerBottomInset = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()

    if (showClearHistorySheet) {
        ExpressiveBottomSheet(
            onDismiss = { showClearHistorySheet = false },
        ) {
            Text(
                text = stringResource(R.string.clear_recognition_history_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.clear_recognition_history_confirm),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { showClearHistorySheet = false },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.cancel_button))
                }
                Button(
                    onClick = {
                        RecognitionHistoryStore.clear(context)
                        showClearHistorySheet = false
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.clear_all))
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                modifier = Modifier.hazeTopBarGlass(topBarHazeState),
                title = {
                    Text(
                        text = stringResource(R.string.music_recognition),
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                navigationIcon = {
                    Surface(
                        modifier = Modifier
                            .padding(horizontal = 8.dp)
                            .size(40.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        onClick = navController::navigateUp,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.arrow_back),
                                contentDescription = stringResource(R.string.back_button_desc),
                            )
                        }
                    }
                },
                colors = hazeGlassTopBarColors(),
            )
        },
        containerColor = Color.Transparent,
        modifier = Modifier.fillMaxSize(),
    ) { padding ->
        val primary = MaterialTheme.colorScheme.primary
        val tertiary = MaterialTheme.colorScheme.tertiary
        val isListening = state is MusicRecognitionState.Listening
        val isProcessing = state is MusicRecognitionState.Processing
        val isBusy = isListening || isProcessing

        val ambientAlpha by animateFloatAsState(
            targetValue = when {
                isListening -> 0.42f
                isProcessing -> 0.34f
                else -> 0.24f
            },
            animationSpec = tween(450),
            label = "ambientAlpha",
        )

        val infinite = rememberInfiniteTransition(label = "bgDrift")
        val drift by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(8000, easing = LinearEasing), RepeatMode.Reverse),
            label = "driftVal",
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            primary.copy(alpha = ambientAlpha),
                            tertiary.copy(alpha = ambientAlpha * 0.52f),
                            Color.Transparent,
                        ),
                        center = Offset(0.5f + 0.14f * drift, 0.30f + 0.10f * (1f - drift)),
                        radius = 1150f,
                    ),
                )
                .padding(padding)
                .statusBarsPadding(),
        ) {
            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .hazeTopBarSource(topBarHazeState)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(modifier = Modifier.height(14.dp))

                AnimatedContent(
                    targetState = state,
                    transitionSpec = {
                        (fadeIn(tween(240)) + scaleIn(tween(240), initialScale = 0.96f))
                            .togetherWith(fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 1.03f))
                    },
                    label = "headerAnim",
                ) { target ->
                    when (target) {
                        is MusicRecognitionState.Success -> {
                            ResultHeader(
                                title = target.result.title,
                                subtitle = target.result.artist,
                                metadata = buildMetadata(target.result),
                            )
                        }
                        else -> {
                            IdleHeader(
                                isListening = target is MusicRecognitionState.Listening,
                                isProcessing = target is MusicRecognitionState.Processing,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                val successResult = (state as? MusicRecognitionState.Success)?.result
                val successCover = successResult?.let { it.coverArtHqUrl ?: it.coverArtUrl }
                val isCurrentRecognizedPlaying =
                    matchedSong != null && currentMediaId == matchedSong?.id && isPlayerPlaying

                ExpressiveRecognitionVisualizer(
                    modifier = Modifier.size(310.dp),
                    isListening = isListening,
                    isProcessing = isProcessing,
                    successCoverUrl = successCover,
                    isRecognizedPlaying = isCurrentRecognizedPlaying,
                    isResolvingPlayback = isResolvingSong && autoPlayOnResolve,
                    audioLevelFlow = audioLevelFlow,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        when {
                            isListening -> stopListening()
                            isProcessing -> Unit
                            successResult != null -> playRecognizedSong(successResult)
                            else -> startOrRequestPermission()
                        }
                    },
                )

                Spacer(modifier = Modifier.height(14.dp))

                AnimatedContent(
                    targetState = state,
                    transitionSpec = { fadeIn(tween(200)).togetherWith(fadeOut(tween(120))) },
                    label = "statusAnim",
                ) { target ->
                    when (target) {
                        MusicRecognitionState.Ready -> {
                            StatusPill(
                                label = stringResource(R.string.music_recognition_tap_to_listen),
                                iconRes = R.drawable.mic,
                            )
                        }
                        MusicRecognitionState.Listening -> {
                            ListeningLivePill(
                                label = stringResource(R.string.music_recognition_listening),
                                audioLevelFlow = audioLevelFlow,
                            )
                        }
                        MusicRecognitionState.Processing -> {
                            StatusPill(
                                label = stringResource(R.string.music_recognition_processing),
                                iconRes = R.drawable.cached,
                                showSpinner = true,
                            )
                        }
                        MusicRecognitionState.PermissionRequired -> {
                            PermissionCard(
                                onAllow = { requestPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                            )
                        }
                        is MusicRecognitionState.NoMatch -> {
                            FailureCard(
                                title = stringResource(R.string.music_recognition_no_match),
                                message = target.message,
                                actionLabel = stringResource(R.string.music_recognition_listen_again),
                                onAction = { startOrRequestPermission() },
                            )
                        }
                        is MusicRecognitionState.Error -> {
                            FailureCard(
                                title = stringResource(R.string.music_recognition_error),
                                message = target.message,
                                actionLabel = stringResource(R.string.music_recognition_listen_again),
                                onAction = { startOrRequestPermission() },
                            )
                        }
                        is MusicRecognitionState.Success -> {
                            SuccessActions(
                                result = target.result,
                                isPlayingSong = matchedSong != null && currentMediaId == matchedSong?.id && isPlayerPlaying,
                                isLoadingSong = isResolvingSong && autoPlayOnResolve,
                                onPlay = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    playRecognizedSong(target.result)
                                },
                                onSearch = {
                                    val query = "${target.result.title} ${target.result.artist}".trim()
                                    navController.navigate("search/${Uri.encode(query)}")
                                },
                                onListenAgain = { startOrRequestPermission() },
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                AnimatedVisibility(
                    visible = state is MusicRecognitionState.Success,
                    enter = fadeIn(tween(240)) + scaleIn(tween(240), initialScale = 0.97f),
                    exit = fadeOut(tween(150)),
                ) {
                    val result = (state as? MusicRecognitionState.Success)?.result
                    if (result != null) {
                        ResultCard(result = result)
                    }
                }

                AnimatedVisibility(
                    visible = historyItems.isNotEmpty() && !isBusy,
                    enter = fadeIn(tween(240)),
                    exit = fadeOut(tween(150)),
                ) {
                    RecognitionHistorySection(
                        items = historyItems,
                        currentMediaId = currentMediaId,
                        isPlayerPlaying = isPlayerPlaying,
                        resolvingId = resolvingHistoryId,
                        onPlay = { entry ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            playHistoryEntry(entry)
                        },
                        onRemove = { entry ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            RecognitionHistoryStore.remove(context, entry.id)
                        },
                        onClearAll = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showClearHistorySheet = true
                        },
                    )
                }

                Spacer(modifier = Modifier.height(playerBottomInset + 24.dp))
            }
        }
    }
}

private sealed interface MusicRecognitionState {
    data object Ready : MusicRecognitionState
    data object Listening : MusicRecognitionState
    data object Processing : MusicRecognitionState
    data object PermissionRequired : MusicRecognitionState
    data class Success(val result: RecognitionResult) : MusicRecognitionState
    data class NoMatch(val message: String) : MusicRecognitionState
    data class Error(val message: String) : MusicRecognitionState
}

private data class MusicRecognitionStrings(
    val signatureFailed: String,
    val noMatchFallback: String,
    val recognitionFailedFallback: String,
)

private suspend fun runRecognitionFlow(
    strings: MusicRecognitionStrings,
    onState: (MusicRecognitionState) -> Unit,
    onAudioLevel: (Float) -> Unit,
    onHaptic: () -> Unit,
) {
    onHaptic()
    onState(MusicRecognitionState.Listening)

    val samples = withContext(Dispatchers.IO) {
        recordMicPcm16Mono(
            sampleRateHz = 16000,
            recordMs = 4600L,
            onAudioLevel = onAudioLevel,
        ).first
    }

    onAudioLevel(0f)
    onState(MusicRecognitionState.Processing)

    val signature = withContext(Dispatchers.Default) {
        ShazamSignatureGenerator().apply {
            feedPcm16Mono(samples)
        }.nextSignatureOrNull()
    }

    if (signature == null) {
        onState(MusicRecognitionState.Error(strings.signatureFailed))
        return
    }

    val result = withContext(Dispatchers.IO) {
        Shazam.recognize(signature.uri, signature.sampleDurationMs)
    }

    result.fold(
        onSuccess = {
            onHaptic()
            onState(MusicRecognitionState.Success(it))
        },
        onFailure = { e ->
            val msg = e.message?.trim().orEmpty()
            when {
                msg.contains("no match", ignoreCase = true) || msg.contains("404") -> {
                    onState(MusicRecognitionState.NoMatch(msg.ifEmpty { strings.noMatchFallback }))
                }
                else -> onState(MusicRecognitionState.Error(msg.ifEmpty { strings.recognitionFailedFallback }))
            }
        },
    )
}

private suspend fun resolveYouTubeSong(
    query: String,
    title: String,
    artist: String,
): SongItem? {
    if (query.isBlank()) return null
    val titleLow = title.trim().lowercase()
    val artistTokens = artist
        .lowercase()
        .split(",", "&", "feat.", "ft.", "x")
        .map { it.trim() }
        .filter { it.length >= 2 }

    fun pickBest(items: List<SongItem>): SongItem? {
        if (items.isEmpty()) return null
        return items.take(6).maxByOrNull { item ->
            var score = 0
            val t = item.title.lowercase()
            val a = item.artists.joinToString(" ") { it.name }.lowercase()
            if (t == titleLow) score += 6
            else if (titleLow.isNotBlank() && (t.contains(titleLow) || titleLow.contains(t))) score += 3
            if (artistTokens.any { token -> a.contains(token) || t.contains(token) }) score += 3
            if (item.duration != null && item.duration!! > 30) score += 1
            score
        } ?: items.first()
    }

    val songs = YouTube.search(query, YouTube.SearchFilter.FILTER_SONG)
        .getOrNull()
        ?.items
        ?.filterIsInstance<SongItem>()
        .orEmpty()
    pickBest(songs)?.let { return it }

    val videos = YouTube.search(query, YouTube.SearchFilter.FILTER_VIDEO)
        .getOrNull()
        ?.items
        ?.filterIsInstance<SongItem>()
        .orEmpty()
    return pickBest(videos)
}

private fun buildMetadata(result: RecognitionResult): String {
    val pieces = listOfNotNull(
        result.album?.takeIf { it.isNotBlank() },
        result.genre?.takeIf { it.isNotBlank() },
        result.releaseDate?.takeIf { it.isNotBlank() },
    )
    return pieces.joinToString(" • ")
}

@SuppressLint("MissingPermission")
private suspend fun recordMicPcm16Mono(
    sampleRateHz: Int,
    recordMs: Long,
    onAudioLevel: (Float) -> Unit,
): Pair<ShortArray, Int> = withContext(Dispatchers.IO) {
    val channel = AudioFormat.CHANNEL_IN_MONO
    val encoding = AudioFormat.ENCODING_PCM_16BIT
    val minBuffer = AudioRecord.getMinBufferSize(sampleRateHz, channel, encoding).coerceAtLeast(4096)
    val record = AudioRecord(
        MediaRecorder.AudioSource.MIC,
        sampleRateHz,
        channel,
        encoding,
        minBuffer,
    )

    val totalSamples = ((recordMs / 1000.0) * sampleRateHz).toInt().coerceAtLeast(sampleRateHz)
    val output = ShortArray(totalSamples)
    val chunkSize = 512 // ~32ms at 16kHz for responsive live sound waves
    val buffer = ShortArray(chunkSize)

    try {
        record.startRecording()

        var written = 0
        while (written < output.size && isActive) {
            val toRead = minOf(buffer.size, output.size - written)
            val read = record.read(buffer, 0, toRead)
            if (read > 0) {
                System.arraycopy(buffer, 0, output, written, read)
                written += read

                var sumSq = 0.0
                for (i in 0 until read) {
                    val sample = buffer[i].toDouble() / 32768.0
                    sumSq += sample * sample
                }
                val rms = sqrt(sumSq / read).toFloat()
                val normalized = ((rms - 0.005f) / 0.20f).coerceIn(0f, 1f)
                onAudioLevel(sqrt(normalized))
            }
        }

        if (written <= 0) {
            ShortArray(0) to sampleRateHz
        } else {
            output.copyOf(written) to sampleRateHz
        }
    } finally {
        onAudioLevel(0f)
        runCatching { record.stop() }
        runCatching { record.release() }
    }
}

private fun buildCenteredPolygonPath(
    sourcePath: Path,
    center: Offset,
    diameter: Float,
): Path {
    val bounds = sourcePath.getBounds()
    val out = Path().apply { addPath(sourcePath) }
    if (bounds.width > 0f && bounds.height > 0f && diameter > 0f) {
        val scale = diameter / maxOf(bounds.width, bounds.height)
        out.translate(-bounds.center)
        out.transform(Matrix().apply { scale(scale, scale) })
        out.translate(center)
    }
    return out
}

@Composable
private fun ExpressiveRecognitionVisualizer(
    modifier: Modifier,
    isListening: Boolean,
    isProcessing: Boolean,
    successCoverUrl: String?,
    isRecognizedPlaying: Boolean,
    isResolvingPlayback: Boolean,
    audioLevelFlow: StateFlow<Float>,
    onClick: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val tertiary = MaterialTheme.colorScheme.tertiary
    val surfaceHigh = MaterialTheme.colorScheme.surfaceContainerHigh
    val onPrimaryContainer = MaterialTheme.colorScheme.onPrimaryContainer

    var rotationDeg by remember { mutableFloatStateOf(0f) }
    var morphIndex by remember { mutableIntStateOf(0) }
    var morphProgress by remember { mutableFloatStateOf(0f) }
    var smoothedLevel by remember { mutableFloatStateOf(0f) }
    var elapsedSec by remember { mutableFloatStateOf(0f) }
    var frameTick by remember { mutableLongStateOf(0L) }
    val ripples = remember { mutableListOf<SoundWaveRipple>() }

    LaunchedEffect(isListening, isProcessing) {
        var lastNanos = 0L
        var rippleCooldown = 0f
        var toggleColor = false

        while (isActive) {
            withFrameNanos { now ->
                if (lastNanos == 0L) {
                    lastNanos = now
                    return@withFrameNanos
                }
                val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNanos = now
                elapsedSec += dt

                val targetLevel = if (isListening) audioLevelFlow.value else 0f
                val blend = if (targetLevel > smoothedLevel) 0.30f else 0.10f
                smoothedLevel += (targetLevel - smoothedLevel) * blend

                // Rotation: reacts dramatically to live voice/music while listening
                val spinSpeed = when {
                    isListening -> 20f + smoothedLevel * 135f
                    isProcessing -> 82f
                    else -> 8f
                }
                rotationDeg = (rotationDeg + dt * spinSpeed) % 360f

                // Shape morphing through all Material 3 Expressive shapes
                val morphSpeed = when {
                    isListening -> 0.42f + smoothedLevel * 0.95f
                    isProcessing -> 0.85f
                    else -> 0.16f
                }
                morphProgress += dt * morphSpeed
                if (morphProgress >= 1f) {
                    morphProgress -= 1f
                    morphIndex = (morphIndex + 1) % RecognitionMorphs.size
                }

                // Spawn expanding expressive sound-wave ripples (tarange)
                rippleCooldown -= dt
                if (isListening) {
                    val soundActive = smoothedLevel > 0.08f
                    val interval = if (soundActive) {
                        (0.46f - smoothedLevel * 0.28f).coerceAtLeast(0.16f)
                    } else {
                        0.92f
                    }
                    if (rippleCooldown <= 0f) {
                        rippleCooldown = interval
                        toggleColor = !toggleColor
                        ripples.add(
                            SoundWaveRipple(
                                age = 0f,
                                maxAge = if (soundActive) 1.25f else 1.55f,
                                morphIndex = morphIndex,
                                morphProgress = morphProgress,
                                startRotation = rotationDeg,
                                spinRate = if (toggleColor) 18f else -14f,
                                strength = (0.28f + smoothedLevel * 0.95f).coerceIn(0.28f, 1.2f),
                                useTertiary = toggleColor,
                            ),
                        )
                        if (ripples.size > 10) ripples.removeAt(0)
                    }
                } else if (isProcessing && rippleCooldown <= 0f) {
                    rippleCooldown = 0.65f
                    toggleColor = !toggleColor
                    ripples.add(
                        SoundWaveRipple(
                            age = 0f,
                            maxAge = 1.35f,
                            morphIndex = morphIndex,
                            morphProgress = morphProgress,
                            startRotation = rotationDeg,
                            spinRate = 24f,
                            strength = 0.45f,
                            useTertiary = true,
                        ),
                    )
                    if (ripples.size > 8) ripples.removeAt(0)
                }

                // Advance & prune active wave ripples
                var i = ripples.size - 1
                while (i >= 0) {
                    val r = ripples[i]
                    r.age += dt
                    if (r.age >= r.maxAge) {
                        ripples.removeAt(i)
                    }
                    i--
                }

                frameTick = now
            }
        }
    }

    val coreScale by animateFloatAsState(
        targetValue = when {
            isListening -> 1.0f + smoothedLevel * 0.14f
            isProcessing -> 0.97f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "coreScale",
    )

    val interactionSource = remember { MutableInteractionSource() }
    val activeAccent = if (isProcessing) tertiary else primary

    Box(
        modifier = modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
        ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Tie DrawScope to live 60/120fps frame ticker
            @Suppress("UNUSED_VARIABLE")
            val tick = frameTick

            val center = Offset(size.width / 2f, size.height / 2f)
            val maxDim = size.minDimension
            val baseDiameter = maxDim * 0.56f * coreScale

            // 1. Soft reactive ambient halo behind the expressive shape
            val haloRadius = (baseDiameter * 0.72f) + (smoothedLevel * maxDim * 0.14f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        activeAccent.copy(alpha = if (isListening) 0.26f + smoothedLevel * 0.20f else 0.16f),
                        tertiary.copy(alpha = if (isListening) 0.12f + smoothedLevel * 0.10f else 0.06f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = haloRadius,
                ),
                radius = haloRadius,
                center = center,
            )

            // 2. Expanding shaped sound-waves (tarange) radiating out of the polygon
            for (ripple in ripples) {
                val p = (ripple.age / ripple.maxAge).coerceIn(0f, 1f)
                val eased = 1f - (1f - p).pow(2.1f)
                val rippleDiameter = baseDiameter * (0.94f + eased * (0.78f + ripple.strength * 0.30f))
                val rippleAlpha = ((1f - p).pow(1.45f) * (0.58f * ripple.strength)).coerceIn(0f, 0.78f)
                val rippleColor = if (ripple.useTertiary) tertiary else primary
                val rippleRawPath = RecognitionMorphs[ripple.morphIndex].toPath(ripple.morphProgress)
                val ripplePath = buildCenteredPolygonPath(rippleRawPath, center, rippleDiameter)
                val rippleRot = ripple.startRotation + ripple.age * ripple.spinRate

                rotate(degrees = rippleRot, pivot = center) {
                    // Soft glow wave
                    drawPath(
                        path = ripplePath,
                        color = rippleColor.copy(alpha = rippleAlpha * 0.26f),
                        style = Stroke(width = (12.dp.toPx() * (1f - p * 0.5f)).coerceAtLeast(2f)),
                    )
                    // Crisp wave outline
                    drawPath(
                        path = ripplePath,
                        color = rippleColor.copy(alpha = rippleAlpha),
                        style = Stroke(width = (3.dp.toPx() * (0.7f + ripple.strength * 0.6f) * (1f - p * 0.45f)).coerceAtLeast(1.2f)),
                    )
                }
            }

            // 3. Live radial sound-wave rays around perimeter when listening
            if (isListening || isProcessing) {
                val barCount = 36
                val innerR = baseDiameter * 0.55f
                val maxBarLen = maxDim * (if (isListening) (0.045f + smoothedLevel * 0.13f) else 0.045f)
                for (i in 0 until barCount) {
                    val angleRad = ((i.toFloat() / barCount) * 2f * PI).toFloat() + (rotationDeg * PI.toFloat() / 180f)
                    val harmonic = (
                        sin(elapsedSec * 7.5f + i * 0.72f) * 0.55f +
                            cos(elapsedSec * 5.2f - i * 1.15f) * 0.45f
                        ) * 0.5f + 0.5f
                    val barLen = maxBarLen * (0.28f + 0.72f * harmonic)
                    val start = Offset(
                        x = center.x + cos(angleRad) * innerR,
                        y = center.y + sin(angleRad) * innerR,
                    )
                    val end = Offset(
                        x = center.x + cos(angleRad) * (innerR + barLen),
                        y = center.y + sin(angleRad) * (innerR + barLen),
                    )
                    drawLine(
                        color = (if (i % 2 == 0) primary else tertiary).copy(
                            alpha = if (isListening) (0.22f + smoothedLevel * 0.52f) else 0.25f,
                        ),
                        start = start,
                        end = end,
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }

            // 4. Secondary counter-rotating layered expressive silhouette for rich M3 depth
            val backMorphIdx = (morphIndex + 3) % RecognitionMorphs.size
            val backPath = buildCenteredPolygonPath(
                sourcePath = RecognitionMorphs[backMorphIdx].toPath(morphProgress),
                center = center,
                diameter = baseDiameter * (1.07f + smoothedLevel * 0.06f),
            )
            rotate(degrees = -rotationDeg * 0.55f, pivot = center) {
                drawPath(
                    path = backPath,
                    color = primaryContainer.copy(alpha = if (isListening) 0.55f else 0.36f),
                )
            }

            // 5. Primary rotating & morphing Expressive Shape
            val mainRawPath = RecognitionMorphs[morphIndex].toPath(morphProgress)
            val mainPath = buildCenteredPolygonPath(mainRawPath, center, baseDiameter)
            rotate(degrees = rotationDeg, pivot = center) {
                drawPath(
                    path = mainPath,
                    brush = Brush.radialGradient(
                        colors = listOf(
                            activeAccent.copy(alpha = if (isListening) 0.42f + smoothedLevel * 0.22f else 0.30f),
                            primaryContainer.copy(alpha = 0.88f),
                            surfaceHigh.copy(alpha = 0.96f),
                        ),
                        center = center,
                        radius = baseDiameter * 0.62f,
                    ),
                )
                drawPath(
                    path = mainPath,
                    color = activeAccent.copy(alpha = if (isListening) 0.55f else 0.28f),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }

        // Center content: Album Art inside Expressive Shape on Success, or reactive Mic/Listening/Sync icon
        if (!successCoverUrl.isNullOrBlank() && !isListening && !isProcessing) {
            val coverShape = MaterialShapes.Cookie9Sided.toPolygonShape()
            Box(
                modifier = Modifier
                    .size(164.dp)
                    .graphicsLayer {
                        val breathe = 1f + sin(elapsedSec * 2.0f) * 0.015f
                        scaleX = breathe
                        scaleY = breathe
                    }
                    .clip(coverShape)
                    .background(surfaceHigh),
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(successCoverUrl)
                        .allowHardware(false)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.90f),
                    shadowElevation = 4.dp,
                    modifier = Modifier.size(54.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isResolvingPlayback) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Icon(
                                painter = painterResource(if (isRecognizedPlaying) R.drawable.pause else R.drawable.play),
                                contentDescription = stringResource(if (isRecognizedPlaying) R.string.pause else R.string.play),
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                }
            }
        } else {
            val iconRes = when {
                isProcessing -> R.drawable.cached
                isListening -> R.drawable.listening
                else -> R.drawable.mic
            }
            val iconScale = 1f + smoothedLevel * 0.18f
            val iconSpin = if (isProcessing) -rotationDeg * 1.4f else 0f

            Surface(
                shape = CircleShape,
                color = activeAccent.copy(alpha = if (isListening) 0.18f else 0.12f),
                modifier = Modifier
                    .size(76.dp)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = onPrimaryContainer,
                        modifier = Modifier
                            .size(38.dp)
                            .graphicsLayer { rotationZ = iconSpin },
                    )
                }
            }
        }
    }
}

@Composable
private fun ListeningLivePill(
    label: String,
    audioLevelFlow: StateFlow<Float>,
) {
    var phase by remember { mutableFloatStateOf(0f) }
    var level by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var last = 0L
        while (isActive) {
            withFrameNanos { now ->
                if (last == 0L) {
                    last = now
                    return@withFrameNanos
                }
                val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                last = now
                phase += dt * 9f
                val target = audioLevelFlow.value
                level += (target - level) * 0.25f
            }
        }
    }

    val barColor = MaterialTheme.colorScheme.primary
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
        tonalElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Canvas(modifier = Modifier.size(width = 24.dp, height = 16.dp)) {
                val bars = 4
                val gap = size.width / bars
                val barW = gap * 0.55f
                for (i in 0 until bars) {
                    val wave = (sin(phase + i * 1.25f) * 0.5f + 0.5f)
                    val h = size.height * (0.28f + (0.22f + level * 0.50f) * wave).coerceIn(0.22f, 1f)
                    val x = i * gap + gap * 0.5f
                    drawLine(
                        color = barColor,
                        start = Offset(x, (size.height - h) / 2f),
                        end = Offset(x, (size.height + h) / 2f),
                        strokeWidth = barW,
                        cap = StrokeCap.Round,
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun IdleHeader(
    isListening: Boolean,
    isProcessing: Boolean,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = when {
                isListening -> stringResource(R.string.music_recognition_listening)
                isProcessing -> stringResource(R.string.music_recognition_processing)
                else -> stringResource(R.string.music_recognition)
            },
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.music_recognition_tap_to_listen),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ResultHeader(
    title: String,
    subtitle: String,
    metadata: String,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (metadata.isNotBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            StatusPill(label = metadata, iconRes = R.drawable.info)
        }
    }
}

@Composable
private fun StatusPill(
    label: String,
    iconRes: Int,
    showSpinner: Boolean = false,
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showSpinner) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PermissionCard(
    onAllow: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = stringResource(R.string.music_recognition_permission_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.music_recognition_permission_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = onAllow,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            ) {
                Text(stringResource(R.string.music_recognition_permission_action))
            }
        }
    }
}

@Composable
private fun FailureCard(
    title: String,
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (message.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            FilledTonalButton(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun SuccessActions(
    result: RecognitionResult,
    isPlayingSong: Boolean,
    isLoadingSong: Boolean,
    onPlay: () -> Unit,
    onSearch: () -> Unit,
    onListenAgain: () -> Unit,
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Button(
            onClick = onPlay,
            enabled = !isLoadingSong,
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            if (isLoadingSong) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                Icon(
                    painter = painterResource(if (isPlayingSong) R.drawable.pause else R.drawable.play),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(if (isPlayingSong) R.string.pause else R.string.play),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                softWrap = false,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilledTonalButton(
                onClick = onListenAgain,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.replay),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.music_recognition_listen_again),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = false,
                )
            }

            FilledTonalButton(
                onClick = onSearch,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.search),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.search),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = false,
                )
            }
        }

        if (!result.shazamUrl.isNullOrBlank()) {
            FilledTonalButton(
                onClick = {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(result.shazamUrl)),
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.arrow_forward),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.music_recognition_open_shazam),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun ResultCard(
    result: RecognitionResult,
) {
    val context = LocalContext.current

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            val cover = result.coverArtHqUrl ?: result.coverArtUrl
            val title = result.title
            val artist = result.artist

            val primary = MaterialTheme.colorScheme.primary
            val tertiary = MaterialTheme.colorScheme.tertiary
            val heroColors = remember(primary, tertiary) {
                listOf(
                    primary.copy(alpha = 0.24f),
                    tertiary.copy(alpha = 0.14f),
                    Color.Transparent,
                )
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(colors = heroColors))
                    .padding(16.dp),
            ) {
                val isCompact = maxWidth < 380.dp

                if (isCompact) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CoverArt(
                                coverUrl = cover,
                                modifier = Modifier.size(84.dp),
                            )

                            Spacer(modifier = Modifier.width(14.dp))

                            Column(modifier = Modifier.weight(1f, fill = true)) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = artist,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        FlowChips(
                            album = result.album,
                            genre = result.genre,
                            releaseDate = result.releaseDate,
                            isrc = result.isrc,
                        )

                        if (!result.shazamUrl.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedButton(
                                onClick = {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(result.shazamUrl)),
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 44.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.link),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.music_recognition_open_shazam),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CoverArt(
                            coverUrl = cover,
                            modifier = Modifier.size(92.dp),
                        )

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f, fill = true)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = artist,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )

                            Spacer(modifier = Modifier.height(10.dp))
                            FlowChips(
                                album = result.album,
                                genre = result.genre,
                                releaseDate = result.releaseDate,
                                isrc = result.isrc,
                            )
                        }

                        if (!result.shazamUrl.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(result.shazamUrl)),
                                    )
                                },
                                modifier = Modifier.heightIn(min = 40.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.link),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            val lyrics = result.lyrics?.takeIf { it.isNotEmpty() }?.take(6)?.joinToString("\n")
            val label = result.label?.takeIf { it.isNotBlank() }

            if (!lyrics.isNullOrBlank() || label != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

                Column(modifier = Modifier.padding(16.dp)) {
                    if (!lyrics.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.lyrics),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.music_recognition_lyrics_preview),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            Text(
                                text = lyrics,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp),
                                maxLines = 6,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (label != null) {
                        if (!lyrics.isNullOrBlank()) Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.info),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoverArt(
    coverUrl: String?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Surface(
        modifier = modifier,
        shape = MaterialShapes.Cookie9Sided.toPolygonShape(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
    ) {
        if (!coverUrl.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(coverUrl)
                    .allowHardware(false)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.music_note),
                    contentDescription = null,
                    modifier = Modifier.size(34.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun FlowChips(
    album: String?,
    genre: String?,
    releaseDate: String?,
    isrc: String?,
) {
    val items = remember(album, genre, releaseDate, isrc) {
        buildList {
            album?.takeIf { it.isNotBlank() }?.let { add(ChipData(R.drawable.album, it)) }
            genre?.takeIf { it.isNotBlank() }?.let { add(ChipData(R.drawable.info, it)) }
            releaseDate?.takeIf { it.isNotBlank() }?.let { add(ChipData(R.drawable.calendar_today, it)) }
            isrc?.takeIf { it.isNotBlank() }?.let { add(ChipData(R.drawable.link, it)) }
        }
    }

    if (items.isEmpty()) return

    val containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { chip ->
            AssistChip(
                onClick = {},
                label = {
                    Text(
                        text = chip.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false,
                    )
                },
                leadingIcon = {
                    Icon(
                        painter = painterResource(chip.iconRes),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = containerColor,
                    labelColor = labelColor,
                    leadingIconContentColor = labelColor,
                ),
                border = null,
            )
        }
    }
}

private data class ChipData(
    val iconRes: Int,
    val label: String,
)

private fun formatRelativeRecognitionTime(timestampMs: Long): String {
    val diffSec = ((System.currentTimeMillis() - timestampMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60 -> "Just now"
        diffSec < 3600 -> "${diffSec / 60}m ago"
        diffSec < 86400 -> "${diffSec / 3600}h ago"
        diffSec < 172800 -> "Yesterday"
        else -> "${diffSec / 86400}d ago"
    }
}

@Composable
private fun RecognitionHistorySection(
    items: List<RecognizedTrackEntry>,
    currentMediaId: String?,
    isPlayerPlaying: Boolean,
    resolvingId: String?,
    onPlay: (RecognizedTrackEntry) -> Unit,
    onRemove: (RecognizedTrackEntry) -> Unit,
    onClearAll: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(18.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.recent_identifications),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Surface(
                onClick = onClearAll,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Text(
                    text = stringResource(R.string.clear_all),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                items.forEachIndexed { idx, entry ->
                    val isCurrent = !entry.videoId.isNullOrBlank() && currentMediaId == entry.videoId
                    val isEntryPlaying = isCurrent && isPlayerPlaying
                    val isLoading = resolvingId == entry.id
                    val interactionSource = remember { MutableInteractionSource() }
                    val isPressed by interactionSource.collectIsPressedAsState()
                    val rowScale by animateFloatAsState(
                        targetValue = if (isPressed) 0.985f else 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                        label = "rec_history_scale",
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .scale(rowScale)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                onClick = { onPlay(entry) },
                            )
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.listening),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                                modifier = Modifier.size(22.dp),
                            )
                            val validThumb = entry.thumbnailUrl?.takeIf {
                                it.startsWith("http://", ignoreCase = true) ||
                                    it.startsWith("https://", ignoreCase = true)
                            }
                            if (validThumb != null) {
                                AsyncImage(
                                    model = validThumb,
                                    contentDescription = entry.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }

                        Spacer(Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            val sub = listOfNotNull(
                                entry.artist.takeIf { it.isNotBlank() },
                                formatRelativeRecognitionTime(entry.recognizedAt),
                            ).joinToString(" • ")
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Spacer(Modifier.width(6.dp))

                        FilledTonalIconButton(
                            onClick = { onPlay(entry) },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = if (isCurrent) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = if (isCurrent) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                            modifier = Modifier.size(36.dp),
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    painter = painterResource(if (isEntryPlaying) R.drawable.pause else R.drawable.play),
                                    contentDescription = stringResource(if (isEntryPlaying) R.string.pause else R.string.play),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        IconButton(
                            onClick = { onRemove(entry) },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.close),
                                contentDescription = stringResource(R.string.remove),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    if (idx < items.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                        )
                    }
                }
            }
        }
    }
}
