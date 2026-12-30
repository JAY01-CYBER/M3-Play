/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * Apple Music player design with Apple Music-only animated covers,
 * pause-shrink rounded card artwork, spring micro-animations, vibrancy,
 * inline lyrics, and inline Playing Next queue.
 */

@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.j.m3play.ui.player

import android.Manifest
import android.annotation.SuppressLint
import android.app.UiModeManager
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.j.m3play.LocalPlayerConnection
import com.j.m3play.R
import com.j.m3play.canvas.CanvasArtwork
import com.j.m3play.constants.AnimatedCoverResolution
import com.j.m3play.constants.AnimatedCoverResolutionKey
import com.j.m3play.constants.AutoLoadMoreKey
import com.j.m3play.constants.DisableAnimatedArtworkOnMobileDataKey
import com.j.m3play.constants.EnableAnimatedCoversKey
import com.j.m3play.constants.M3PlayCanvasKey
import com.j.m3play.constants.QueueEditLockKey
import com.j.m3play.constants.UseLyricsV2Key
import com.j.m3play.db.entities.FormatEntity
import com.j.m3play.db.entities.LyricsEntity
import com.j.m3play.extensions.metadata
import com.j.m3play.models.MediaMetadata
import com.j.m3play.ui.component.BottomSheetState
import com.j.m3play.ui.component.LocalBottomSheetPageState
import com.j.m3play.ui.component.LocalMenuState
import com.j.m3play.ui.component.Lyrics
import com.j.m3play.ui.component.LyricsV2
import com.j.m3play.ui.component.MenuState
import com.j.m3play.ui.menu.LyricsMenu
import com.j.m3play.ui.menu.PlayerMenu
import com.j.m3play.ui.utils.ShowMediaInfo
import com.j.m3play.utils.MetrolistArtworkService
import com.j.m3play.utils.makeTimeString
import com.j.m3play.utils.rememberEnumPreference
import com.j.m3play.utils.rememberPreference
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val AppleMusicGutter = 26.dp
private val LyricsBottomFade = 48.dp
private val LyricsHandoverEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private const val LYRICS_HANDOVER_COVER_MS = 320
private const val LYRICS_HANDOVER_REVEAL_MS = 460
private const val LYRICS_HANDOVER_REVEAL_DELAY_MS = 60

// =========================================================================
// Output Device Detection (Bluetooth Earbuds / Headphones / Car)
// =========================================================================

internal enum class AmOutputDeviceType(val isProduct: Boolean, val defaultName: String) {
    Bluetooth(true, "Bluetooth"),
    Usb(true, "USB"),
    Headset(false, "Headset"),
    Hdmi(false, "HDMI"),
    BuiltinSpeaker(false, "Speaker"),
    Unknown(false, "Speaker"),
    ;

    companion object {
        fun from(info: AudioDeviceInfo?): AmOutputDeviceType = when (info?.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_HEARING_AID -> Bluetooth

            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_ACCESSORY -> Usb

            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> Headset

            AudioDeviceInfo.TYPE_HDMI,
            AudioDeviceInfo.TYPE_HDMI_ARC,
            AudioDeviceInfo.TYPE_HDMI_EARC -> Hdmi

            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE,
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> BuiltinSpeaker

            else -> Unknown
        }
    }
}

@Immutable
internal enum class AmBluetoothCategory { Earbuds, Headphones, Car }

@Immutable
internal data class AmActiveOutputDevice(
    val type: AmOutputDeviceType,
    val name: String,
    val bluetoothCategory: AmBluetoothCategory = AmBluetoothCategory.Earbuds,
)

private val AM_CAR_KEYWORDS = listOf(
    "carplay", "android auto", "car audio", "car multimedia", "car stereo", "car bt",
    "carkit", "car kit", "my car", "handsfree link", "handsfreelink", "uconnect",
    "idrive", "mbux", "entune", "mylink", "carlinkit", "aawireless", "toyota",
    "honda", "hyundai", "kia", "mazda", "nissan", "subaru", "ford", "chevrolet",
    "volkswagen", "audi", "bmw", "mercedes", "porsche", "lexus", "volvo", "tesla",
    "suzuki", "maruti", "mahindra", "skoda", "renault", "peugeot", "jeep", "pioneer",
)

private val AM_EARBUDS_KEYWORDS = listOf(
    "airpods", "earbuds", "earbud", "earpods", "buds", "wf-", "tws", "nothing ear",
    "linkbuds", "beats fit", "powerbeats", "freebuds", "encobuds", "jabra elite",
    "neckband", "bullets", "airdopes", "space a40", "liberty ",
)

private val AM_HEADPHONES_KEYWORDS = listOf(
    "airpods max", "headphones", "headphone", "wh-", "xm3", "xm4", "xm5", "xm6",
    "ult wear", "ch510", "ch520", "ch700", "ch710", "ch720", "quietcomfort",
    "bose qc", "bose 700", "bose nc", "beats studio", "beats solo", "beats pro",
    "momentum", "accentum", "hd 350", "hd 450", "space q", "space one", "life q",
    "soundcore q", "anker q", "crusher", "hesh", "major ", "monitor ", "ath-m",
    "px7", "px8", "bathys", "sonos ace", "jbl tune 5", "jbl tune 6", "jbl tune 7",
    "jbl live 4", "jbl live 6", "jbl live 7", "rockerz 4", "rockerz 5", "rockerz 6",
)

private fun classifyAmBluetoothCategory(
    deviceName: String?,
    bluetoothDeviceClass: Int?,
    isCarUiMode: Boolean,
): AmBluetoothCategory {
    if (isCarUiMode || bluetoothDeviceClass == BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO) {
        return AmBluetoothCategory.Car
    }
    val normalized = deviceName?.trim()?.lowercase(Locale.ROOT).orEmpty()
    if (normalized.isNotEmpty()) {
        if (normalized.contains("airpods max")) return AmBluetoothCategory.Headphones
        if (AM_CAR_KEYWORDS.any { normalized.contains(it) }) return AmBluetoothCategory.Car
        if (AM_EARBUDS_KEYWORDS.any { normalized.contains(it) }) return AmBluetoothCategory.Earbuds
        if (AM_HEADPHONES_KEYWORDS.any { normalized.contains(it) }) return AmBluetoothCategory.Headphones
    }
    if (bluetoothDeviceClass == BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES) {
        return AmBluetoothCategory.Headphones
    }
    return AmBluetoothCategory.Earbuds
}

@SuppressLint("MissingPermission")
private fun resolveAmActiveOutputDevice(context: Context, audioManager: AudioManager?): AmActiveOutputDevice {
    if (audioManager == null) {
        return AmActiveOutputDevice(AmOutputDeviceType.BuiltinSpeaker, AmOutputDeviceType.BuiltinSpeaker.defaultName)
    }
    val device: AudioDeviceInfo? = run {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            val routed = runCatching { audioManager.getAudioDevicesForAttributes(attrs) }.getOrNull()
            routed?.firstOrNull { AmOutputDeviceType.from(it) != AmOutputDeviceType.Unknown }?.let { return@run it }
        }
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        outputs.firstOrNull { AmOutputDeviceType.from(it) == AmOutputDeviceType.Bluetooth }
            ?: outputs.firstOrNull { AmOutputDeviceType.from(it) == AmOutputDeviceType.Usb }
            ?: outputs.firstOrNull { AmOutputDeviceType.from(it) == AmOutputDeviceType.Headset }
            ?: outputs.firstOrNull { AmOutputDeviceType.from(it) == AmOutputDeviceType.Hdmi }
            ?: outputs.firstOrNull { AmOutputDeviceType.from(it) == AmOutputDeviceType.BuiltinSpeaker }
    }

    val type = AmOutputDeviceType.from(device)
    val rawProductName = device?.productName?.toString()?.trim()?.takeIf { it.isNotEmpty() }

    if (type == AmOutputDeviceType.Bluetooth) {
        var btName: String? = null
        var btClass: Int? = null
        val canReadBt = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        if (canReadBt) {
            runCatching {
                val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
                val bonded = adapter?.bondedDevices.orEmpty()
                val addr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    device?.address?.trim()?.takeIf { it.isNotEmpty() && it != "02:00:00:00:00:00" }
                } else null
                val matched: BluetoothDevice? =
                    (if (addr != null) bonded.firstOrNull { it.address.equals(addr, ignoreCase = true) } else null)
                        ?: rawProductName?.let { raw ->
                            bonded.firstOrNull { b ->
                                val alias = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) b.alias else b.name
                                alias.equals(raw, ignoreCase = true) || b.name.equals(raw, ignoreCase = true)
                            }
                        }
                if (matched != null) {
                    btName = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) matched.alias else matched.name)
                        ?.trim()?.takeIf { it.isNotEmpty() } ?: matched.name?.trim()
                    btClass = matched.bluetoothClass?.deviceClass
                }
            }
        }
        val resolvedName = btName
            ?: rawProductName?.takeUnless { it.equals(Build.MODEL, ignoreCase = true) }
            ?: rawProductName
            ?: type.defaultName
        val isCarUiMode = runCatching {
            context.getSystemService(UiModeManager::class.java)?.currentModeType == Configuration.UI_MODE_TYPE_CAR
        }.getOrDefault(false)
        val category = classifyAmBluetoothCategory(resolvedName, btClass, isCarUiMode)
        return AmActiveOutputDevice(type = type, name = resolvedName, bluetoothCategory = category)
    }

    val name = if (type.isProduct) rawProductName ?: type.defaultName else type.defaultName
    return AmActiveOutputDevice(type = type, name = name)
}

@Composable
internal fun rememberAmActiveOutputDevice(): AmActiveOutputDevice {
    val context = LocalContext.current
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    var activeDevice by remember(audioManager) {
        mutableStateOf(resolveAmActiveOutputDevice(context, audioManager))
    }
    DisposableEffect(context, audioManager) {
        val am = audioManager ?: return@DisposableEffect onDispose {}
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                activeDevice = resolveAmActiveOutputDevice(context, am)
            }
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                activeDevice = resolveAmActiveOutputDevice(context, am)
            }
        }
        am.registerAudioDeviceCallback(callback, null)
        activeDevice = resolveAmActiveOutputDevice(context, am)
        onDispose { am.unregisterAudioDeviceCallback(callback) }
    }
    return activeDevice
}

private fun openSystemOutputSwitcher(context: Context) {
    val launched = runCatching {
        val intent = Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG").apply {
            setPackage("com.android.systemui")
            putExtra("package_name", context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.sendBroadcast(intent)
        true
    }.getOrDefault(false)

    if (!launched || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
        runCatching {
            val panel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Intent(Settings.Panel.ACTION_VOLUME)
            } else {
                Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(panel)
        }
    }
}

// =========================================================================
// Codec Pill Badge helper (Apple Music Lossless / Hi-Res / OPUS / AAC style)
// =========================================================================

private fun formatAppleMusicCodecBadge(format: FormatEntity): String {
    val codec = when {
        format.codecs.contains("flac", ignoreCase = true) -> "Lossless"
        format.codecs.contains("alac", ignoreCase = true) -> "Lossless"
        format.codecs.contains("opus", ignoreCase = true) -> "OPUS"
        format.codecs.contains("mp4a", ignoreCase = true) || format.mimeType.contains("mp4", ignoreCase = true) -> "AAC"
        format.codecs.contains("vorbis", ignoreCase = true) -> "VORBIS"
        format.codecs.contains("mp3", ignoreCase = true) || format.mimeType.contains("mpeg", ignoreCase = true) -> "MP3"
        format.codecs.isNotBlank() -> format.codecs.substringBefore(".").uppercase(Locale.ROOT)
        else -> format.mimeType.substringAfter("/").substringBefore(";").uppercase(Locale.ROOT)
    }
    val bitrateStr = format.bitrate.takeIf { it > 0 }?.let { "${(it / 1000.0).roundToInt()} kbps" }
    val sampleRateStr = format.sampleRate?.takeIf { it > 0 }?.let {
        String.format(Locale.US, "%.1f kHz", it / 1000f)
    }
    return listOfNotNull(codec.takeIf { it.isNotBlank() }, bitrateStr, sampleRateStr).joinToString(" • ")
}

// =========================================================================
// Apple Music Flat Pill Slider (Scrub Glow + Rubber-Band Edge Stretch)
// =========================================================================

@Composable
private fun AppleMusicFlatSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    activeColor: Color,
    inactiveColor: Color,
    trackHeight: Dp,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val safeStart = valueRange.start
    val safeEnd = valueRange.endInclusive.coerceAtLeast(safeStart + 0.0001f)
    val fraction = ((value - safeStart) / (safeEnd - safeStart)).coerceIn(0f, 1f)

    var isPressed by remember { mutableStateOf(false) }
    var overscrollPx by remember { mutableFloatStateOf(0f) }

    val targetHeight = if (isPressed) maxOf(trackHeight, 10.dp) else trackHeight
    val animatedHeight by animateDpAsState(
        targetValue = targetHeight,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "amSliderHeight",
    )
    val resolvedActiveColor by animateColorAsState(
        targetValue = if (isPressed) Color.White else activeColor,
        animationSpec = tween(durationMillis = 150),
        label = "amSliderActiveColor",
    )
    val resolvedInactiveColor by animateColorAsState(
        targetValue = if (isPressed) Color.White.copy(alpha = 0.30f) else inactiveColor,
        animationSpec = tween(durationMillis = 150),
        label = "amSliderInactiveColor",
    )
    val stretchScaleX by animateFloatAsState(
        targetValue = 1f + (abs(overscrollPx) / 260f).coerceAtMost(0.045f),
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 460f),
        label = "amSliderStretch",
    )
    val stretchShiftX by animateFloatAsState(
        targetValue = (overscrollPx * 0.08f).coerceIn(-12f, 12f),
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 460f),
        label = "amSliderShift",
    )

    val latestStart by rememberUpdatedState(safeStart)
    val latestEnd by rememberUpdatedState(safeEnd)
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestOnFinished by rememberUpdatedState(onValueChangeFinished)
    val latestEnabled by rememberUpdatedState(enabled)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(28.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!latestEnabled || size.width <= 0) return@awaitEachGesture
                    down.consume()
                    isPressed = true

                    fun emitForX(x: Float) {
                        val w = size.width.toFloat()
                        overscrollPx = when {
                            x < 0f -> x
                            x > w -> x - w
                            else -> 0f
                        }
                        val f = (x / w).coerceIn(0f, 1f)
                        latestOnChange(latestStart + f * (latestEnd - latestStart))
                    }

                    emitForX(down.position.x)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            change.consume()
                            emitForX(change.position.x)
                        }
                    } finally {
                        isPressed = false
                        overscrollPx = 0f
                        latestOnFinished()
                    }
                }
            },
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(animatedHeight)
                .graphicsLayer {
                    scaleX = stretchScaleX
                    translationX = stretchShiftX
                },
        ) {
            val h = size.height
            val w = size.width
            if (w <= 0f || h <= 0f) return@Canvas
            val radius = CornerRadius(h / 2f, h / 2f)
            val pillPath = Path().apply {
                addRoundRect(RoundRect(0f, 0f, w, h, radius))
            }
            clipPath(pillPath) {
                drawRoundRect(
                    color = resolvedInactiveColor,
                    size = Size(w, h),
                    cornerRadius = radius,
                )
                if (fraction > 0f) {
                    val activeW = (w * fraction).coerceAtLeast(h)
                    drawRoundRect(
                        color = resolvedActiveColor,
                        size = Size(activeW.coerceAtMost(w), h),
                        cornerRadius = radius,
                    )
                }
            }
        }
    }
}

// =========================================================================
// Main Apple Music Portrait Content
// =========================================================================

@Composable
internal fun AppleMusicPlayerPortrait(
    mediaMetadata: MediaMetadata,
    currentLyrics: LyricsEntity?,
    lyricsOpen: Boolean,
    onToggleLyrics: () -> Unit,
    onCloseLyrics: () -> Unit,
    queueOpen: Boolean,
    onToggleQueue: () -> Unit,
    onCloseQueue: () -> Unit,
    playbackState: Int,
    isPlaying: Boolean,
    isLoading: Boolean,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    currentSongLiked: Boolean,
    sliderPosition: Long?,
    position: Long,
    duration: Long,
    currentFormat: FormatEntity?,
    foreground: Color,
    menuState: MenuState,
    navController: NavController,
    playerBottomSheetState: BottomSheetState,
    onShowDetailsDialog: () -> Unit,
    onToggleLike: () -> Unit,
    onPreviousClick: () -> Unit,
    onNextClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onSliderValueChange: (Long) -> Unit,
    onSliderValueChangeFinished: () -> Unit,
    onShowLyricsScreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val rootView = LocalView.current
    val (useLyricsV2) = rememberPreference(UseLyricsV2Key, defaultValue = true)

    // Strictly Apple Music-only animated cover preferences (never Spotify or YouTube canvas)
    val (canvasEnabled) = rememberPreference(M3PlayCanvasKey, false)
    val (animatedCoversEnabled) = rememberPreference(EnableAnimatedCoversKey, false)
    val (disableOnMobileData) = rememberPreference(DisableAnimatedArtworkOnMobileDataKey, false)
    val (animatedCoverResolution) = rememberEnumPreference(
        AnimatedCoverResolutionKey,
        AnimatedCoverResolution.HIGH_1080,
    )
    val allowAppleAnimatedCover = canvasEnabled || animatedCoversEnabled

    var appleAnimatedArtwork by remember(mediaMetadata.id) { mutableStateOf<CanvasArtwork?>(null) }
    var appleVideoReady by remember(mediaMetadata.id) { mutableStateOf(false) }

    LaunchedEffect(
        mediaMetadata.id,
        mediaMetadata.title,
        mediaMetadata.album?.title,
        allowAppleAnimatedCover,
        disableOnMobileData,
        animatedCoverResolution,
    ) {
        appleVideoReady = false
        if (!allowAppleAnimatedCover) {
            appleAnimatedArtwork = null
            return@LaunchedEffect
        }
        if (disableOnMobileData && MetrolistArtworkService.isOnMobileData(context)) {
            appleAnimatedArtwork = null
            return@LaunchedEffect
        }
        appleAnimatedArtwork = MetrolistArtworkService.resolveAppleMusicAnimatedCoverOnly(
            mediaId = mediaMetadata.id,
            songTitle = mediaMetadata.title,
            artistName = mediaMetadata.artists.joinToString(", ") { it.name },
            albumName = mediaMetadata.album?.title,
            resolution = animatedCoverResolution,
            preferTall = true,
        )
    }

    // Prefetch next upcoming song's Apple Music animated cover so track switches are instant
    val prefetchConn = LocalPlayerConnection.current
    val prefetchWindows by (prefetchConn?.queueWindows ?: remember { kotlinx.coroutines.flow.MutableStateFlow(emptyList()) }).collectAsState()
    val prefetchIdx by (prefetchConn?.currentWindowIndex ?: remember { kotlinx.coroutines.flow.MutableStateFlow(-1) }).collectAsState()
    val nextMeta = remember(prefetchWindows, prefetchIdx) {
        prefetchWindows.getOrNull(prefetchIdx + 1)?.mediaItem?.metadata
    }
    LaunchedEffect(nextMeta?.id, allowAppleAnimatedCover, disableOnMobileData, animatedCoverResolution) {
        val next = nextMeta ?: return@LaunchedEffect
        if (!allowAppleAnimatedCover) return@LaunchedEffect
        if (disableOnMobileData && MetrolistArtworkService.isOnMobileData(context)) return@LaunchedEffect
        MetrolistArtworkService.resolveAppleMusicAnimatedCoverOnly(
            mediaId = next.id,
            songTitle = next.title,
            artistName = next.artists.joinToString(", ") { it.name },
            albumName = next.album?.title,
            resolution = animatedCoverResolution,
            preferTall = true,
        )
    }

    val hasAppleMotionUrl = !appleAnimatedArtwork?.animated.isNullOrBlank() ||
        !appleAnimatedArtwork?.videoUrl.isNullOrBlank()
    val hasActiveMotionCover = hasAppleMotionUrl && appleVideoReady

    // Smoothly transitions between Apple Music rounded static card (0f) and full-bleed motion cover (1f)
    val motionBlend by animateFloatAsState(
        targetValue = if (hasActiveMotionCover) 1f else 0f,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "amMotionBlend",
    )
    val motionBlendProvider = rememberUpdatedState(motionBlend)

    // Real Apple Music pause-shrink / play-spring-bounce for static album artwork
    val staticPlayScale by animateFloatAsState(
        targetValue = if (isPlaying || lyricsOpen || queueOpen) 1f else 0.80f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 360f),
        label = "amStaticPlayScale",
    )
    val staticPlayScaleProvider = rememberUpdatedState(staticPlayScale)


    val statusTop = maxOf(
        WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding(),
        WindowInsets.displayCutout.asPaddingValues().calculateTopPadding(),
        with(density) {
            (rootView.rootWindowInsets?.displayCutout?.safeInsetTop ?: 0).toDp()
        },
    )

    val collapse by animateFloatAsState(
        targetValue = if (lyricsOpen || queueOpen) 1f else 0f,
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "appleMusicLyricsCollapse",
    )
    val collapseProvider = rememberUpdatedState(collapse)
    val p: () -> Float = { collapseProvider.value }

    var controlsVisible by remember { mutableStateOf(true) }
    var controlsPoke by remember { mutableIntStateOf(0) }
    LaunchedEffect(lyricsOpen, queueOpen) {
        controlsVisible = true
        if (!lyricsOpen) controlsPoke = 0
    }
    LaunchedEffect(lyricsOpen, controlsPoke, sliderPosition != null) {
        if (!lyricsOpen) return@LaunchedEffect
        controlsVisible = true
        if (sliderPosition != null) return@LaunchedEffect
        delay(5_000L)
        controlsVisible = false
    }

    var controlsHoldSpace by remember { mutableStateOf(true) }
    val lyricsCover = remember { Animatable(1f) }
    LaunchedEffect(controlsVisible) {
        if (controlsVisible) {
            lyricsCover.animateTo(
                targetValue = 1f,
                animationSpec = tween(LYRICS_HANDOVER_COVER_MS, easing = LyricsHandoverEasing),
            )
            controlsHoldSpace = true
        } else {
            controlsHoldSpace = false
            lyricsCover.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = LYRICS_HANDOVER_REVEAL_MS,
                    delayMillis = LYRICS_HANDOVER_REVEAL_DELAY_MS,
                    easing = LyricsHandoverEasing,
                ),
            )
        }
    }

    val controlsAlpha by animateFloatAsState(
        targetValue = if (controlsVisible) 1f else 0f,
        animationSpec = tween(if (controlsVisible) 180 else 140),
        label = "appleMusicControlsAlpha",
    )

    // System media volume synced with hardware volume keys
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    var volume by remember(audioManager) {
        val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
        val curVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: maxVol
        mutableFloatStateOf((curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f))
    }
    var isDraggingVolume by remember { mutableStateOf(false) }

    DisposableEffect(context, audioManager) {
        val am = audioManager ?: return@DisposableEffect onDispose {}
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                if (!isDraggingVolume) {
                    val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                    val curVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                    volume = (curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
                }
            }
        }
        val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                context.registerReceiver(receiver, filter)
            }
        }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    val latestMetadata = rememberUpdatedState(mediaMetadata)
    val showLyricsMenu = {
        menuState.show {
            LyricsMenu(
                lyricsProvider = { currentLyrics },
                mediaMetadataProvider = { latestMetadata.value },
                onDismiss = menuState::dismiss,
            )
        }
    }
    val showTrackMenu = {
        menuState.show {
            PlayerMenu(
                mediaMetadata = latestMetadata.value,
                navController = navController,
                playerBottomSheetState = playerBottomSheetState,
                onShowDetailsDialog = onShowDetailsDialog,
                onDismiss = menuState::dismiss,
            )
        }
    }

    val thumb = 56.dp
    val thumbStart = AppleMusicGutter
    val thumbTop = 16.dp
    val miniHeaderHeight = statusTop + thumbTop + thumb + 8.dp
    val artUrl = remember(mediaMetadata.thumbnailUrl) {
        highResArtworkUrl(mediaMetadata.thumbnailUrl) ?: mediaMetadata.thumbnailUrl
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(lyricsOpen) {
                if (!lyricsOpen) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    controlsPoke++
                }
            },
    ) {
        val compactHeight = maxHeight < 720.dp
        val gap = if (compactHeight) 8.dp else 16.dp
        val fullArt = maxWidth

        var controlsHeightPx by remember { mutableIntStateOf(0) }
        var controlsMetadataHeightPx by remember { mutableIntStateOf(0) }
        val controlsHeight = with(density) { controlsHeightPx.toDp() }
        val controlsReserve = (controlsHeight - with(density) { controlsMetadataHeightPx.toDp() }).coerceAtLeast(0.dp)

        // Full-bleed motion cover height (only used when Apple Music animated cover is active)
        val fullBleedArtHeight = if (controlsHeightPx == 0) {
            fullArt
        } else {
            maxOf(fullArt, maxHeight - controlsHeight + 56.dp).coerceAtMost(maxHeight)
        }

        // Centered rounded square artwork card geometry (real Apple Music static cover behavior)
        val grabberTopClearance = statusTop + 36.dp
        val availableStaticHeight = if (controlsHeightPx == 0) {
            (maxWidth - AppleMusicGutter * 2).coerceAtLeast(180.dp)
        } else {
            (maxHeight - controlsHeight - grabberTopClearance - 22.dp).coerceAtLeast(180.dp)
        }
        val staticCardMax = minOf(maxWidth - AppleMusicGutter * 2, availableStaticHeight).coerceAtLeast(160.dp)

        // Artwork container: smoothly morphs between static rounded card (with pause-shrink),
        // full-bleed Apple Music animated cover, and 56dp mini header thumbnail.
        val cornerRadiusDp = lerp(lerp(14.dp, 0.dp, motionBlend), 8.dp, collapse)
        val cardElevationDp = lerp(
            if (isPlaying) 24.dp else 10.dp,
            0.dp,
            maxOf(motionBlend, collapse),
        )

        Box(
            modifier = Modifier
                .layout { measurable, _ ->
                    val t = p()
                    val m = motionBlendProvider.value
                    val playScale = staticPlayScaleProvider.value

                    val staticSize = staticCardMax * playScale
                    val staticX = (maxWidth - staticSize) / 2f
                    val staticY = grabberTopClearance + ((availableStaticHeight - staticSize) / 2f).coerceAtLeast(0.dp)

                    val expandedW = lerp(staticSize, fullArt, m)
                    val expandedH = lerp(staticSize, fullBleedArtHeight, m)
                    val expandedX = lerp(staticX, 0.dp, m)
                    val expandedY = lerp(staticY, 0.dp, m)

                    val w = lerp(expandedW, thumb, t).roundToPx().coerceAtLeast(1)
                    val h = lerp(expandedH, thumb, t).roundToPx().coerceAtLeast(1)
                    val placeable = measurable.measure(Constraints.fixed(w, h))
                    layout(w, h) {
                        placeable.place(
                            lerp(expandedX, thumbStart, t).roundToPx(),
                            lerp(expandedY, statusTop + thumbTop, t).roundToPx(),
                        )
                    }
                }
                .then(
                    if (cardElevationDp > 0.5.dp) {
                        Modifier.shadow(
                            elevation = cardElevationDp,
                            shape = RoundedCornerShape(cornerRadiusDp),
                            ambientColor = Color.Black.copy(alpha = 0.55f),
                            spotColor = Color.Black.copy(alpha = 0.65f),
                        )
                    } else {
                        Modifier
                    }
                )
                .graphicsLayer {
                    val t = p()
                    val m = motionBlendProvider.value
                    shape = RoundedCornerShape(lerp(lerp(14.dp, 0.dp, m), 8.dp, t))
                    clip = true
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    drawContent()
                    // Bottom dissolve fade ONLY for full-bleed Apple Music animated cover (fades into backdrop)
                    val t = p()
                    val m = motionBlendProvider.value
                    val fadeStrength = m * (1f - t)
                    if (fadeStrength > 0.01f) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to Color.Black,
                                0.70f to Color.Black,
                                1f to Color.Black.copy(alpha = 1f - fadeStrength),
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                },
        ) {
            AsyncImage(
                model = artUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (hasAppleMotionUrl) {
                val videoAlpha by animateFloatAsState(
                    targetValue = if (appleVideoReady) 1f else 0f,
                    animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
                    label = "amVideoFadeIn",
                )
                CanvasArtworkPlayer(
                    primaryUrl = appleAnimatedArtwork?.animated,
                    fallbackUrl = appleAnimatedArtwork?.videoUrl,
                    isPlaying = isPlaying && collapse < 0.95f,
                    onVideoReadyChanged = { ready -> appleVideoReady = ready },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = videoAlpha },
                )
            }
        }

        // Real Apple Music top translucent grabber pill (tap to collapse player)
        if (collapse < 0.5f) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = statusTop + 6.dp)
                    .width(68.dp)
                    .height(22.dp)
                    .graphicsLayer {
                        alpha = (1f - p() * 2.2f).coerceIn(0f, 1f)
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { playerBottomSheetState.collapseSoft() },
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.36f)),
                )
            }
        }

        // Mini header beside collapsed 56dp thumbnail
        if (collapse > 0f) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(
                        start = thumbStart + thumb + 12.dp,
                        end = AppleMusicGutter - 6.dp,
                        top = statusTop + thumbTop,
                    )
                    .height(thumb)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val t = p()
                        alpha = ((t - 0.4f) / 0.6f).coerceIn(0f, 1f)
                        translationY = (1f - t) * 24.dp.toPx()
                    },
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { if (queueOpen) onCloseQueue() else onCloseLyrics() },
                        ),
                ) {
                    Text(
                        text = mediaMetadata.title,
                        color = foreground,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.basicMarquee(),
                    )
                    Text(
                        text = mediaMetadata.artists.joinToString { it.name },
                        color = foreground.copy(alpha = 0.68f),
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                AppleMusicBounceIcon(
                    iconRes = if (currentSongLiked) R.drawable.star_filled else R.drawable.am_star,
                    tint = if (currentSongLiked) Color(0xFFFFC83D) else foreground.copy(alpha = 0.9f),
                    iconSize = 18.dp,
                    boxSize = 32.dp,
                    pillBackground = true,
                    onClick = onToggleLike,
                )
                Spacer(Modifier.width(8.dp))
                AppleMusicBounceIcon(
                    iconRes = R.drawable.am_more_horiz,
                    tint = foreground.copy(alpha = 0.9f),
                    iconSize = 18.dp,
                    boxSize = 32.dp,
                    pillBackground = true,
                    onClick = { if (lyricsOpen) showLyricsMenu() else showTrackMenu() },
                )
            }
        }

        // Inline Lyrics pane (uses user's selected LyricsV2 / Lyrics animation, crisp white)
        val lyricsAlphaState = animateFloatAsState(
            targetValue = if (lyricsOpen) 1f else 0f,
            animationSpec = tween(
                durationMillis = if (lyricsOpen) 340 else 240,
                easing = FastOutSlowInEasing,
            ),
            label = "appleMusicInlineLyricsAlpha",
        )
        val isLyricsVisible by remember { derivedStateOf { lyricsAlphaState.value > 0.001f } }

        if (lyricsOpen || isLyricsVisible) {
            val lyricsReserve = if (controlsHoldSpace) controlsReserve else 0.dp
            val fadeLayerPaint = remember { Paint() }
            val latestSliderPos = rememberUpdatedState(sliderPosition)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val a = lyricsAlphaState.value.coerceIn(0f, 1f)
                        alpha = a
                        translationY = (1f - a) * 10.dp.toPx()
                    }
                    .padding(top = miniHeaderHeight)
                    .drawWithContent {
                        if (lyricsAlphaState.value <= 0.001f) return@drawWithContent
                        val h = size.height.coerceAtLeast(1f)
                        val coverPx = (controlsReserve * lyricsCover.value).toPx()
                        val edgeY = (h - coverPx).coerceIn(0f, h)
                        val stripTop = (edgeY - LyricsBottomFade.toPx()).coerceAtLeast(0f)
                        clipRect(bottom = stripTop) {
                            this@drawWithContent.drawContent()
                        }
                        if (edgeY > stripTop) {
                            clipRect(top = stripTop) {
                                drawIntoCanvas { canvas ->
                                    canvas.saveLayer(Rect(0f, stripTop, size.width, h), fadeLayerPaint)
                                    clipRect(bottom = edgeY) {
                                        this@drawWithContent.drawContent()
                                    }
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            0f to Color.Black,
                                            1f to Color.Transparent,
                                            startY = stripTop,
                                            endY = edgeY,
                                        ),
                                        blendMode = BlendMode.DstIn,
                                    )
                                    canvas.restore()
                                }
                            }
                        }
                    }
                    .padding(bottom = lyricsReserve)
                    .padding(horizontal = AppleMusicGutter - 16.dp),
            ) {
                if (useLyricsV2) {
                    LyricsV2(
                        sliderPositionProvider = { latestSliderPos.value },
                        textColorOverride = Color.White,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Lyrics(
                        sliderPositionProvider = { latestSliderPos.value },
                        textColorOverride = Color.White,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        // Inline Queue pane ("Playing Next" — hides controls on scroll down like Apple Music)
        AnimatedVisibility(
            visible = queueOpen,
            enter = fadeIn(tween(400, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(300, easing = FastOutSlowInEasing)),
        ) {
            var queueReady by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                delay(140L)
                queueReady = true
            }
            val queueBottomReserve by animateDpAsState(
                targetValue = if (controlsVisible) controlsReserve else 0.dp,
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                label = "amQueueBottomReserve",
            )
            if (queueReady) {
                AppleMusicQueuePane(
                    navController = navController,
                    playerBottomSheetState = playerBottomSheetState,
                    onSetControlsVisible = { visible -> controlsVisible = visible },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = miniHeaderHeight, bottom = queueBottomReserve),
                )
            }
        }

        // Bottom controls column (unmounted when fully hidden so queue/lyrics can be scrolled & tapped all the way down)
        if (controlsVisible || controlsAlpha > 0.02f) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged { if (it.height > 0) controlsHeightPx = it.height }
                    .graphicsLayer {
                        alpha = controlsAlpha
                        translationY = (1f - controlsAlpha) * 24.dp.toPx()
                    }
                    .padding(horizontal = AppleMusicGutter),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .onSizeChanged { controlsMetadataHeightPx = it.height }
                        .graphicsLayer {
                            val t = p()
                            alpha = (1f - t / 0.6f).coerceIn(0f, 1f)
                            translationY = -t * 24.dp.toPx()
                        },
                ) {
                    AppleMusicMetadataRow(
                        title = mediaMetadata.title,
                        artists = mediaMetadata.artists,
                        liked = currentSongLiked,
                        foreground = foreground,
                        interactive = collapse < 0.5f,
                        onToggleLike = onToggleLike,
                        onTitleClick = {
                            mediaMetadata.album?.id?.let { albumId ->
                                navController.navigate("album/$albumId")
                                playerBottomSheetState.collapseSoft()
                            } ?: onShowLyricsScreen()
                        },
                        onArtistClick = { artistId ->
                            navController.navigate("artist/$artistId")
                            playerBottomSheetState.collapseSoft()
                        },
                        onMenuClick = showTrackMenu,
                    )
                }
                Spacer(Modifier.height(if (compactHeight) 10.dp else 14.dp))
                AppleMusicProgress(
                    sliderPosition = sliderPosition,
                    position = position,
                    duration = duration,
                    currentFormat = currentFormat,
                    foreground = foreground,
                    onCodecBadgeClick = onShowDetailsDialog,
                    onSliderValueChange = onSliderValueChange,
                    onSliderValueChangeFinished = onSliderValueChangeFinished,
                )
                Spacer(Modifier.height(gap))
                AppleMusicTransport(
                    isPlaying = isPlaying,
                    isLoading = isLoading,
                    canSkipPrevious = canSkipPrevious,
                    canSkipNext = canSkipNext,
                    foreground = foreground,
                    onPreviousClick = onPreviousClick,
                    onPlayPauseClick = onPlayPauseClick,
                    onNextClick = onNextClick,
                )
                Spacer(Modifier.height(gap))
                AppleMusicVolume(
                    volume = volume,
                    foreground = foreground,
                    onVolumeChange = { newVol ->
                        isDraggingVolume = true
                        val clamped = newVol.coerceIn(0f, 1f)
                        volume = clamped
                        audioManager?.let { am ->
                            val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                            am.setStreamVolume(
                                AudioManager.STREAM_MUSIC,
                                (clamped * maxVol).roundToInt().coerceIn(0, maxVol),
                                0,
                            )
                        }
                    },
                    onVolumeChangeFinished = { isDraggingVolume = false },
                )
                Spacer(Modifier.height(2.dp))
            }
        }
    }
}

@Composable
private fun AppleMusicMetadataRow(
    title: String,
    artists: List<MediaMetadata.Artist>,
    liked: Boolean,
    foreground: Color,
    interactive: Boolean,
    onToggleLike: () -> Unit,
    onTitleClick: () -> Unit,
    onArtistClick: (artistId: String) -> Unit,
    onMenuClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = foreground,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .basicMarquee()
                    .clickable(
                        enabled = interactive,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onTitleClick,
                    ),
            )
            Text(
                text = artists.joinToString { it.name },
                color = foreground.copy(alpha = 0.68f),
                fontSize = 18.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .basicMarquee()
                    .clickable(
                        enabled = interactive,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { artists.firstOrNull()?.id?.let(onArtistClick) },
            )
        }
        Spacer(Modifier.width(10.dp))
        AppleMusicBounceIcon(
            iconRes = if (liked) R.drawable.star_filled else R.drawable.am_star,
            tint = if (liked) Color(0xFFFFC83D) else foreground.copy(alpha = 0.92f),
            iconSize = 18.dp,
            boxSize = 32.dp,
            pillBackground = true,
            enabled = interactive,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onToggleLike()
            },
        )
        Spacer(Modifier.width(10.dp))
        AppleMusicBounceIcon(
            iconRes = R.drawable.am_more_horiz,
            tint = foreground.copy(alpha = 0.92f),
            iconSize = 18.dp,
            boxSize = 32.dp,
            pillBackground = true,
            enabled = interactive,
            onClick = onMenuClick,
        )
    }
}

@Composable
private fun AppleMusicBounceIcon(
    iconRes: Int,
    tint: Color,
    iconSize: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    boxSize: Dp = 40.dp,
    pillBackground: Boolean = false,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.84f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 520f),
        label = "amBounceScale",
    )
    val bgAlpha by animateFloatAsState(
        targetValue = when {
            pressed && enabled -> if (pillBackground) 0.28f else 0.20f
            pillBackground -> 0.14f
            else -> 0f
        },
        animationSpec = tween(durationMillis = if (pressed) 80 else 220),
        label = "amBounceBg",
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(boxSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(Color.White.copy(alpha = bgAlpha))
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = if (enabled) tint else tint.copy(alpha = 0.3f),
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
private fun AppleMusicProgress(
    sliderPosition: Long?,
    position: Long,
    duration: Long,
    currentFormat: FormatEntity?,
    foreground: Color,
    onCodecBadgeClick: () -> Unit,
    onSliderValueChange: (Long) -> Unit,
    onSliderValueChangeFinished: () -> Unit,
) {
    val safeDuration = if (duration <= 0L || duration == C.TIME_UNSET) 0f else duration.toFloat()
    val current = (sliderPosition ?: position).coerceAtLeast(0L)
    val safeValue = current.toFloat().coerceIn(0f, safeDuration.coerceAtLeast(0f))
    val scrubbing = sliderPosition != null
    val timeColor by animateColorAsState(
        targetValue = foreground.copy(alpha = if (scrubbing) 0.95f else 0.58f),
        animationSpec = tween(150),
        label = "amTimeColor",
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        AppleMusicFlatSlider(
            value = safeValue,
            valueRange = 0f..safeDuration.coerceAtLeast(1f),
            activeColor = foreground.copy(alpha = 0.85f),
            inactiveColor = foreground.copy(alpha = 0.22f),
            trackHeight = if (scrubbing) 10.dp else 6.dp,
            onValueChange = { onSliderValueChange(it.toLong()) },
            onValueChangeFinished = onSliderValueChangeFinished,
            enabled = safeDuration > 0f,
            modifier = Modifier.fillMaxWidth(),
        )
        Box(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text(
                text = makeTimeString(current),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = timeColor,
                modifier = Modifier.align(Alignment.CenterStart),
            )
            if (currentFormat != null) {
                val label = remember(
                    currentFormat.mimeType,
                    currentFormat.codecs,
                    currentFormat.bitrate,
                    currentFormat.sampleRate,
                ) {
                    formatAppleMusicCodecBadge(currentFormat)
                }
                if (label.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.White.copy(alpha = 0.13f))
                            .clickable(onClick = onCodecBadgeClick)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = label,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = foreground.copy(alpha = 0.78f),
                            maxLines = 1,
                        )
                    }
                }
            }
            Text(
                text = if (safeDuration > 0f) "-" + makeTimeString((duration - current).coerceAtLeast(0L)) else "",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = timeColor,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

@Composable
private fun AppleMusicTransport(
    isPlaying: Boolean,
    isLoading: Boolean,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    foreground: Color,
    onPreviousClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppleMusicBounceIcon(
            iconRes = R.drawable.am_skip_previous,
            tint = foreground,
            iconSize = 40.dp,
            boxSize = 72.dp,
            enabled = canSkipPrevious,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onPreviousClick()
            },
        )

        val playInteraction = remember { MutableInteractionSource() }
        val playPressed by playInteraction.collectIsPressedAsState()
        val playScale by animateFloatAsState(
            targetValue = if (playPressed) 0.84f else 1f,
            animationSpec = spring(dampingRatio = 0.52f, stiffness = 500f),
            label = "amPlayScale",
        )
        val playGlow by animateFloatAsState(
            targetValue = if (playPressed) 0.22f else 0f,
            animationSpec = tween(durationMillis = if (playPressed) 70 else 220),
            label = "amPlayGlow",
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(80.dp)
                .graphicsLayer {
                    scaleX = playScale
                    scaleY = playScale
                }
                .clip(CircleShape)
                .background(Color.White.copy(alpha = playGlow))
                .clickable(
                    enabled = !isLoading,
                    interactionSource = playInteraction,
                    indication = null,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onPlayPauseClick()
                    },
                ),
        ) {
            if (isLoading) {
                CircularProgressIndicator(color = foreground, strokeWidth = 3.dp, modifier = Modifier.size(40.dp))
            } else {
                AnimatedContent(
                    targetState = isPlaying,
                    transitionSpec = {
                        (fadeIn(tween(140)) + scaleIn(initialScale = 0.72f, animationSpec = spring(dampingRatio = 0.65f, stiffness = 480f)))
                            .togetherWith(fadeOut(tween(110)) + scaleOut(targetScale = 0.72f, animationSpec = tween(110)))
                    },
                    label = "amPlayPauseMorph",
                ) { playing ->
                    Icon(
                        painter = painterResource(if (playing) R.drawable.am_pause else R.drawable.am_play),
                        contentDescription = null,
                        tint = foreground,
                        modifier = Modifier.size(54.dp),
                    )
                }
            }
        }

        AppleMusicBounceIcon(
            iconRes = R.drawable.am_skip_next,
            tint = foreground,
            iconSize = 40.dp,
            boxSize = 72.dp,
            enabled = canSkipNext,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onNextClick()
            },
        )
    }
}

@Composable
private fun AppleMusicVolume(
    volume: Float,
    foreground: Color,
    onVolumeChange: (Float) -> Unit,
    onVolumeChangeFinished: () -> Unit,
) {
    val dimmed = foreground.copy(alpha = 0.58f)
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.am_volume_off), null, tint = dimmed, modifier = Modifier.size(16.dp))
        AppleMusicFlatSlider(
            value = volume.coerceIn(0f, 1f),
            valueRange = 0f..1f,
            activeColor = foreground.copy(alpha = 0.85f),
            inactiveColor = foreground.copy(alpha = 0.22f),
            trackHeight = 6.dp,
            onValueChange = onVolumeChange,
            onValueChangeFinished = onVolumeChangeFinished,
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
        )
        Icon(painterResource(R.drawable.am_volume_up), null, tint = dimmed, modifier = Modifier.size(18.dp))
    }
}

// =========================================================================
// Inline Apple Music Queue Pane ("Playing Next")
// =========================================================================

private val Timeline.Window.amQueueKey: Long
    get() = (uid.hashCode().toLong() shl Int.SIZE_BITS) xor
        (mediaItem.mediaId.hashCode().toLong() and UInt.MAX_VALUE.toLong())

@Composable
private fun AppleMusicQueuePane(
    navController: NavController,
    playerBottomSheetState: BottomSheetState,
    onSetControlsVisible: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val player = playerConnection.player
    val menuState = LocalMenuState.current
    val bottomSheetPageState = LocalBottomSheetPageState.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var undoJob by remember { mutableStateOf<Job?>(null) }

    val queueWindows by playerConnection.queueWindows.collectAsState()
    val currentWindowIndex by playerConnection.currentWindowIndex.collectAsState()
    val queueTitle by playerConnection.queueTitle.collectAsState()
    val shuffleOn by playerConnection.shuffleModeEnabled.collectAsState()
    val repeatMode by playerConnection.repeatMode.collectAsState()
    val isPlayingNow by playerConnection.isPlaying.collectAsState()
    val automix by playerConnection.service.automixItems.collectAsState()
    val automixLoading by playerConnection.service.automixLoading.collectAsState()
    var autoplay by rememberPreference(AutoLoadMoreKey, defaultValue = true)
    var locked by rememberPreference(QueueEditLockKey, defaultValue = true)

    val upcoming = remember { mutableStateListOf<Timeline.Window>() }
    var dragStartKey by remember { mutableStateOf<Long?>(null) }
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(
        lazyListState = listState,
        scrollThresholdPadding = PaddingValues(top = 56.dp, bottom = 56.dp),
    ) { from, to ->
        val f = from.index - 1
        val t = (to.index - 1).coerceIn(0, upcoming.lastIndex.coerceAtLeast(0))
        if (f in upcoming.indices && t in upcoming.indices && f != t) {
            if (dragStartKey == null) dragStartKey = upcoming[f].amQueueKey
            upcoming.add(t, upcoming.removeAt(f))
        }
    }

    LaunchedEffect(queueWindows, currentWindowIndex, reorderState.isAnyItemDragging) {
        if (reorderState.isAnyItemDragging) return@LaunchedEffect
        val key = dragStartKey
        if (key != null) {
            dragStartKey = null
            val from = queueWindows.indexOfFirst { it.amQueueKey == key }
            val newLocal = upcoming.indexOfFirst { it.amQueueKey == key }
            val to = (currentWindowIndex + 1 + newLocal).coerceIn(0, queueWindows.lastIndex.coerceAtLeast(0))
            if (from >= 0 && newLocal >= 0 && from != to && to in queueWindows.indices) {
                runCatching {
                    if (!player.shuffleModeEnabled) {
                        player.moveMediaItem(from, to)
                    } else {
                        val order = queueWindows.map { it.firstPeriodIndex }.toMutableList()
                        order.add(to, order.removeAt(from))
                        player.setShuffleOrder(
                            DefaultShuffleOrder(order.toIntArray(), System.currentTimeMillis()),
                        )
                    }
                }
                return@LaunchedEffect
            }
        }
        upcoming.clear()
        upcoming.addAll(queueWindows.drop((currentWindowIndex + 1).coerceAtLeast(0)))
    }

    val latestSetControlsVisible by rememberUpdatedState(onSetControlsVisible)
    val queueScrollConnection = remember(reorderState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && !reorderState.isAnyItemDragging) {
                    if (available.y < -10f) {
                        latestSetControlsVisible(false)
                    } else if (available.y > 16f) {
                        latestSetControlsVisible(true)
                    }
                }
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) {
            latestSetControlsVisible(true)
        }
    }

    fun removeWithUndo(window: Timeline.Window) {
        val removeIdx = window.firstPeriodIndex
        runCatching { player.removeMediaItem(removeIdx) }
        undoJob?.cancel()
        undoJob = scope.launch {
            val title = window.mediaItem.metadata?.title ?: "Track"
            val result = snackbarHostState.showSnackbar(
                message = "Removed $title from queue",
                actionLabel = "Undo",
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                runCatching {
                    player.addMediaItem(window.mediaItem)
                    player.moveMediaItem(player.mediaItemCount - 1, removeIdx.coerceAtMost(player.mediaItemCount - 1))
                }
            }
        }
    }

    Box(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppleMusicGutter)
                    .padding(top = 8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Playing Next",
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (!queueTitle.isNullOrBlank()) {
                        Text(
                            text = "From $queueTitle",
                            color = Color.White.copy(alpha = 0.58f),
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (locked) 0.14f else 0.9f))
                        .clickable { locked = !locked },
                ) {
                    Crossfade(locked, label = "amQueueLock") { isLocked ->
                        Icon(
                            painter = painterResource(if (isLocked) R.drawable.am_lock else R.drawable.am_lock_open),
                            contentDescription = null,
                            tint = if (isLocked) Color.White.copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.75f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppleMusicGutter),
            ) {
                @Composable
                fun Pill(icon: Int, active: Boolean, onClick: () -> Unit) {
                    val bg by animateColorAsState(
                        if (active) Color.White.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.14f),
                        label = "amQueuePill",
                    )
                    val fg by animateColorAsState(
                        if (active) Color.Black.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.88f),
                        label = "amQueuePillFg",
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(bg)
                            .clickable(onClick = onClick),
                    ) {
                        Icon(painterResource(icon), null, tint = fg, modifier = Modifier.size(20.dp))
                    }
                }

                Pill(R.drawable.am_shuffle, shuffleOn) {
                    player.shuffleModeEnabled = !shuffleOn
                }
                Pill(
                    icon = if (repeatMode == Player.REPEAT_MODE_ONE) R.drawable.am_repeat_one else R.drawable.am_repeat,
                    active = repeatMode != Player.REPEAT_MODE_OFF,
                ) {
                    player.repeatMode = when (repeatMode) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                }
                Box(Modifier.weight(1f)) {
                    Row(Modifier.fillMaxWidth()) {
                        Pill(R.drawable.am_all_inclusive, autoplay) {
                            val next = !autoplay
                            autoplay = next
                            if (next) {
                                if (automix.isEmpty() && upcoming.size <= 3) {
                                    playerConnection.service.startRadioSeamlessly()
                                }
                            } else {
                                playerConnection.service.clearAutomix()
                            }
                        }
                    }
                    if (automixLoading && autoplay) {
                        CircularProgressIndicator(
                            color = Color.Black.copy(alpha = 0.65f),
                            strokeWidth = 2.dp,
                            modifier = Modifier.align(Alignment.Center).size(16.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(queueScrollConnection)
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.04f to Color.Black,
                                0.94f to Color.Black,
                                1f to Color.Transparent,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            ) {
                item(key = "am_now_playing") {
                    val nowMeta = queueWindows.getOrNull(currentWindowIndex)?.mediaItem?.metadata
                    if (nowMeta != null) {
                        Column(Modifier.fillMaxWidth()) {
                            Text(
                                text = "Now Playing",
                                color = Color.White.copy(alpha = 0.58f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = AppleMusicGutter, vertical = 4.dp),
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AppleMusicGutter - 8.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .padding(horizontal = 8.dp, vertical = 7.dp),
                            ) {
                                AsyncImage(
                                    model = nowMeta.thumbnailUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(6.dp)),
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = nowMeta.title,
                                        color = Color.White,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = nowMeta.artists.joinToString { it.name },
                                        color = Color.White.copy(alpha = 0.65f),
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    painter = painterResource(if (isPlayingNow) R.drawable.am_volume_up else R.drawable.am_pause),
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            if (upcoming.isNotEmpty()) {
                                Text(
                                    text = "Up Next",
                                    color = Color.White.copy(alpha = 0.58f),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(
                                        start = AppleMusicGutter,
                                        end = AppleMusicGutter,
                                        top = 14.dp,
                                        bottom = 2.dp,
                                    ),
                                )
                            }
                        }
                    }
                }

                items(upcoming.size, key = { upcoming[it].amQueueKey }) { idx ->
                    val window = upcoming[idx]
                    val itemKey = window.amQueueKey
                    ReorderableItem(reorderState, key = itemKey) { dragging ->
                        val currentWindow by rememberUpdatedState(window)
                        val meta = window.mediaItem.metadata
                        val lift by animateFloatAsState(if (dragging) 1f else 0f, label = "amQueueLift")
                        val dismissState = rememberSwipeToDismissBoxState(
                            positionalThreshold = { it * 0.45f },
                        )
                        LaunchedEffect(dismissState.currentValue) {
                            if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) {
                                removeWithUndo(currentWindow)
                            }
                        }

                        val openItemMenu = {
                            if (meta != null) {
                                menuState.show {
                                    PlayerMenu(
                                        mediaMetadata = meta,
                                        navController = navController,
                                        playerBottomSheetState = playerBottomSheetState,
                                        isQueueTrigger = true,
                                        onShowDetailsDialog = {
                                            bottomSheetPageState.show {
                                                ShowMediaInfo(window.mediaItem.mediaId)
                                            }
                                        },
                                        onDismiss = menuState::dismiss,
                                    )
                                }
                            }
                        }

                        val rowContent: @Composable () -> Unit = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        scaleX = 1f + 0.03f * lift
                                        scaleY = 1f + 0.03f * lift
                                    }
                                    .background(
                                        Color.White.copy(alpha = 0.12f * lift),
                                        RoundedCornerShape(10.dp),
                                    )
                                    .combinedClickable(
                                        onClick = {
                                            val targetIndex = window.firstPeriodIndex
                                            player.seekToDefaultPosition(targetIndex)
                                            player.playWhenReady = true
                                        },
                                        onLongClick = { openItemMenu() },
                                    )
                                    .padding(start = AppleMusicGutter, end = AppleMusicGutter - 10.dp, top = 7.dp, bottom = 7.dp),
                            ) {
                                AsyncImage(
                                    model = meta?.thumbnailUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color.White.copy(alpha = 0.08f)),
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = meta?.title ?: window.mediaItem.mediaMetadata.title?.toString().orEmpty(),
                                        color = Color.White,
                                        fontSize = 16.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val artistText = meta?.artists?.joinToString { it.name }.orEmpty()
                                    val subtitle = if (meta != null && meta.duration > 0) {
                                        "$artistText • ${makeTimeString(meta.duration * 1000L)}"
                                    } else {
                                        artistText
                                    }
                                    Text(
                                        text = subtitle,
                                        color = Color.White.copy(alpha = 0.58f),
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .clickable { openItemMenu() },
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.am_more_horiz),
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.72f),
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    if (!locked) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .draggableHandle(
                                                    onDragStarted = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        dragStartKey = itemKey
                                                    },
                                                ),
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.am_drag_handle),
                                                contentDescription = null,
                                                tint = Color.White.copy(alpha = 0.55f),
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (!locked) {
                            SwipeToDismissBox(
                                state = dismissState,
                                enableDismissFromStartToEnd = false,
                                enableDismissFromEndToStart = !reorderState.isAnyItemDragging,
                                backgroundContent = {
                                    val swiping = dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart
                                    if (swiping) {
                                        Box(
                                            contentAlignment = Alignment.CenterEnd,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color.White.copy(alpha = 0.14f))
                                                .padding(end = AppleMusicGutter),
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.delete),
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }
                                    }
                                },
                                content = { rowContent() },
                            )
                        } else {
                            rowContent()
                        }
                    }
                }

                // Infinite Autoplay section (shown when ♾️ is enabled and automix items are ready/loading)
                if (autoplay && (automix.isNotEmpty() || automixLoading)) {
                    item(key = "am_autoplay_header") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = AppleMusicGutter,
                                    end = AppleMusicGutter,
                                    top = 18.dp,
                                    bottom = 4.dp,
                                ),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.am_all_inclusive),
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.62f),
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Autoplay",
                                color = Color.White.copy(alpha = 0.62f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (automixLoading) {
                                Spacer(Modifier.width(8.dp))
                                CircularProgressIndicator(
                                    color = Color.White.copy(alpha = 0.6f),
                                    strokeWidth = 1.5.dp,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                    }
                    items(automix.size, key = { "am_automix_${automix[it].mediaId}_$it" }) { idx ->
                        val item = automix[idx]
                        val meta = item.metadata
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    playerConnection.service.addToQueueAutomix(item, idx)
                                    val target = (player.mediaItemCount - 1).coerceAtLeast(0)
                                    player.seekToDefaultPosition(target)
                                    player.playWhenReady = true
                                }
                                .padding(start = AppleMusicGutter, end = AppleMusicGutter - 10.dp, top = 7.dp, bottom = 7.dp),
                        ) {
                            AsyncImage(
                                model = meta?.thumbnailUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.White.copy(alpha = 0.08f)),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = meta?.title ?: item.mediaMetadata.title?.toString().orEmpty(),
                                    color = Color.White.copy(alpha = 0.92f),
                                    fontSize = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val artistText = meta?.artists?.joinToString { it.name }.orEmpty()
                                val subtitle = if (meta != null && meta.duration > 0) {
                                    "$artistText • ${makeTimeString(meta.duration * 1000L)}"
                                } else {
                                    artistText
                                }
                                Text(
                                    text = subtitle,
                                    color = Color.White.copy(alpha = 0.55f),
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (meta != null) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            menuState.show {
                                                PlayerMenu(
                                                    mediaMetadata = meta,
                                                    navController = navController,
                                                    playerBottomSheetState = playerBottomSheetState,
                                                    isQueueTrigger = true,
                                                    onShowDetailsDialog = {
                                                        bottomSheetPageState.show {
                                                            ShowMediaInfo(item.mediaId)
                                                        }
                                                    },
                                                    onDismiss = menuState::dismiss,
                                                )
                                            }
                                        },
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.am_more_horiz),
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.72f),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

// =========================================================================
// Apple Music Bottom Bar (Lyrics | Live Output Device | Queue)
// =========================================================================

@Composable
internal fun AppleMusicBottomBar(
    textBackgroundColor: Color,
    lyricsOpen: Boolean,
    queueOpen: Boolean,
    onToggleLyrics: () -> Unit,
    onExpandQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val device = rememberAmActiveOutputDevice()
    val tint = textBackgroundColor.copy(alpha = 0.72f)
    val isBluetooth = device.type == AmOutputDeviceType.Bluetooth
    val deviceIconRes = if (isBluetooth) {
        when (device.bluetoothCategory) {
            AmBluetoothCategory.Car -> R.drawable.am_car
            AmBluetoothCategory.Headphones -> R.drawable.am_airpods_max
            AmBluetoothCategory.Earbuds -> R.drawable.am_airpods
        }
    } else {
        R.drawable.am_airplay_audio
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.Top,
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = 20.dp,
                end = 20.dp,
                top = 4.dp,
                bottom = if (isBluetooth) 6.dp else 16.dp,
            )
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
            .padding(
                bottom = (WindowInsets.systemBars.asPaddingValues().calculateBottomPadding() - 4.dp)
                    .coerceAtLeast(0.dp),
            ),
    ) {
        @Composable
        fun Plain(onClick: () -> Unit, active: Boolean = false, content: @Composable () -> Unit) {
            val bg by animateColorAsState(
                if (active) Color.White.copy(alpha = 0.22f) else Color.Transparent,
                label = "amButtonBg",
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(bg)
                    .clickable(onClick = onClick),
            ) { content() }
        }

        Plain(onToggleLyrics, active = lyricsOpen) {
            Crossfade(lyricsOpen, label = "amLyricsIcon") { open ->
                Icon(
                    painter = painterResource(if (open) R.drawable.am_quote_bubble_fill else R.drawable.am_quote_bubble),
                    contentDescription = null,
                    tint = if (open) Color.White else tint,
                    modifier = Modifier.size(25.dp),
                )
            }
        }

        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier.width(112.dp),
        ) {
            if (isBluetooth) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { openSystemOutputSwitcher(context) }
                        .padding(top = 9.5.dp, bottom = 2.dp, start = 4.dp, end = 4.dp),
                ) {
                    Icon(
                        painter = painterResource(deviceIconRes),
                        contentDescription = device.name,
                        tint = tint,
                        modifier = Modifier.size(25.dp),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = device.name,
                        color = tint,
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                Plain(onClick = { openSystemOutputSwitcher(context) }) {
                    Icon(
                        painter = painterResource(R.drawable.am_airplay_audio),
                        contentDescription = device.name,
                        tint = tint,
                        modifier = Modifier.size(25.dp),
                    )
                }
            }
        }

        Plain(onExpandQueue, active = queueOpen) {
            Icon(
                painter = painterResource(R.drawable.am_list_bullet),
                contentDescription = null,
                tint = if (queueOpen) Color.White else tint,
                modifier = Modifier.size(25.dp),
            )
        }
    }
}
