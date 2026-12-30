/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * Enhanced lyrics renderer adapted to M3Play's existing lyrics/player pipeline.
 * The rendering/animation engine is vendored from the supplied Accompanist Lyrics UI
 * reference used by ArchiveTune; M3Play remains responsible for playback, providers,
 * parsing and timing.
 */
package com.j.m3play.ui.component

import androidx.compose.ui.res.stringResource
import com.j.m3play.R

import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.mocharealm.accompanist.lyrics.core.model.synced.UncheckedSyncedLine
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.j.m3play.LocalPlayerConnection
import com.j.m3play.constants.LyricsClickKey
import com.j.m3play.constants.LyricsRomanizeAsMainKey
import com.j.m3play.constants.LyricsRomanizeBelarusianKey
import com.j.m3play.constants.LyricsRomanizeBulgarianKey
import com.j.m3play.constants.LyricsRomanizeCyrillicByLineKey
import com.j.m3play.constants.LyricsRomanizeHindiKey
import com.j.m3play.constants.LyricsRomanizeJapaneseKey
import com.j.m3play.constants.LyricsRomanizeKoreanKey
import com.j.m3play.constants.LyricsRomanizeKyrgyzKey
import com.j.m3play.constants.LyricsRomanizeMacedonianKey
import com.j.m3play.constants.LyricsRomanizePunjabiKey
import com.j.m3play.constants.LyricsRomanizeRussianKey
import com.j.m3play.constants.LyricsRomanizeSerbianKey
import com.j.m3play.constants.LyricsRomanizeUkrainianKey
import com.j.m3play.lyrics.LyricsUtils
import com.j.m3play.constants.TranslateLyricsKey
import com.j.m3play.constants.LyricsTextSizeKey
import com.j.m3play.constants.PlayerBackgroundStyle
import com.j.m3play.constants.PlayerBackgroundStyleKey
import com.j.m3play.db.entities.LyricsEntity.Companion.LYRICS_NOT_FOUND
import com.j.m3play.lyrics.LyricsEntry
import com.j.m3play.lyrics.M3PlayPhoneticProvider
import com.j.m3play.lyrics.WordTimestamp
import com.j.m3play.lyrics.LyricsUtils.findCurrentLineIndex
import com.j.m3play.lyrics.LyricsUtils.isChinese
import com.j.m3play.lyrics.LyricsUtils.isJapanese
import com.j.m3play.lyrics.LyricsUtils.isHindi
import com.j.m3play.lyrics.LyricsUtils.isKorean
import com.j.m3play.lyrics.LyricsUtils.isTtml
import com.j.m3play.lyrics.LyricsUtils.isQrc
import com.j.m3play.lyrics.LyricsUtils.isSyncedLyrics
import com.j.m3play.lyrics.LyricsUtils.parseLyrics
import com.j.m3play.lyrics.LyricsUtils.parseTtml
import com.j.m3play.lyrics.LyricsUtils.romanizeJapanese
import com.j.m3play.lyrics.LyricsUtils.romanizeHindi
import com.j.m3play.lyrics.LyricsUtils.romanizeKorean
import me.bush.translator.Language
import me.bush.translator.Translator
import com.j.m3play.ui.component.shimmer.ShimmerHost
import com.j.m3play.ui.component.shimmer.TextPlaceholder
import com.j.m3play.utils.rememberEnumPreference
import com.j.m3play.utils.rememberPreference
import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import com.mocharealm.accompanist.lyrics.core.utils.withPhonetics
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeSyllable
import com.mocharealm.accompanist.lyrics.core.model.synced.SyncedLine
import com.mocharealm.accompanist.lyrics.ui.composable.list.rememberLyricsLazyListState
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.KaraokeLyricsView
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private const val LRC_LEAD_MS = 300L
private const val TTML_LEAD_MS = 0L
private const val DRIFT_FORWARD_MS = 250L
private const val DRIFT_BACKWARD_MS = 250L
private const val DRIFT_CORRECTION = 0.08
private const val MAX_FRAME_CORRECTION_MS = 2.0

@Composable
fun LyricsV2(
    sliderPositionProvider: () -> Long?,
    modifier: Modifier = Modifier,
    textColorOverride: Color? = null,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val player = playerConnection.player
    val currentLyrics by playerConnection.currentLyrics.collectAsState(initial = null)
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val playbackParameters by playerConnection.playbackParameters.collectAsState()

    val (lyricsClick) = rememberPreference(LyricsClickKey, defaultValue = true)
    val (lyricsTextSize) = rememberPreference(LyricsTextSizeKey, defaultValue = 34f)
    val (romanizeJapanesePref) = rememberPreference(LyricsRomanizeJapaneseKey, defaultValue = true)
    val (romanizeKoreanPref) = rememberPreference(LyricsRomanizeKoreanKey, defaultValue = true)
    val (romanizeHindiPref) = rememberPreference(LyricsRomanizeHindiKey, defaultValue = true)
    val (romanizePunjabiPref) = rememberPreference(LyricsRomanizePunjabiKey, defaultValue = true)
    val (romanizeRussianPref) = rememberPreference(LyricsRomanizeRussianKey, defaultValue = true)
    val (romanizeUkrainianPref) = rememberPreference(LyricsRomanizeUkrainianKey, defaultValue = true)
    val (romanizeSerbianPref) = rememberPreference(LyricsRomanizeSerbianKey, defaultValue = true)
    val (romanizeBulgarianPref) = rememberPreference(LyricsRomanizeBulgarianKey, defaultValue = true)
    val (romanizeBelarusianPref) = rememberPreference(LyricsRomanizeBelarusianKey, defaultValue = true)
    val (romanizeKyrgyzPref) = rememberPreference(LyricsRomanizeKyrgyzKey, defaultValue = true)
    val (romanizeMacedonianPref) = rememberPreference(LyricsRomanizeMacedonianKey, defaultValue = true)
    val (romanizeAsMainPref) = rememberPreference(LyricsRomanizeAsMainKey, defaultValue = false)
    val (romanizeCyrillicByLinePref) = rememberPreference(LyricsRomanizeCyrillicByLineKey, defaultValue = false)
    val (translateLyricsPref) = rememberPreference(TranslateLyricsKey, defaultValue = true)

    val enabledCyrillicLanguages = remember(
        romanizeRussianPref, romanizeUkrainianPref, romanizeSerbianPref,
        romanizeBulgarianPref, romanizeBelarusianPref, romanizeKyrgyzPref, romanizeMacedonianPref,
    ) {
        buildSet {
            if (romanizeRussianPref) add("Russian")
            if (romanizeUkrainianPref) add("Ukrainian")
            if (romanizeSerbianPref) add("Serbian")
            if (romanizeBulgarianPref) add("Bulgarian")
            if (romanizeBelarusianPref) add("Belarusian")
            if (romanizeKyrgyzPref) add("Kyrgyz")
            if (romanizeMacedonianPref) add("Macedonian")
        }
    }
    val rawPlayerBackground by rememberEnumPreference(PlayerBackgroundStyleKey, PlayerBackgroundStyle.DEFAULT)
    val playerBackground = if (rawPlayerBackground == PlayerBackgroundStyle.LIQUID_GLASS) PlayerBackgroundStyle.DEFAULT else rawPlayerBackground
    val textColor = textColorOverride ?: if (playerBackground == PlayerBackgroundStyle.DEFAULT) {
        MaterialTheme.colorScheme.onBackground
    } else Color.White

    val lyricsText = currentLyrics?.lyrics
    if (lyricsText == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            ShimmerHost { repeat(6) { TextPlaceholder() } }
        }
        return
    }
    if (lyricsText == LYRICS_NOT_FOUND) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.lyrics_not_found), color = textColor.copy(alpha = 0.6f))
        }
        return
    }

    val isTtmlFormat = remember(lyricsText) { isTtml(lyricsText) }
    val isQrcFormat = remember(lyricsText) { isQrc(lyricsText) }
    val parsedEntries = remember(lyricsText, currentLyrics?.provider) {
        val parsed = when {
            isTtmlFormat -> parseTtml(lyricsText)
            lyricsText.startsWith("[") || isQrcFormat -> parseLyrics(lyricsText)
            else -> lyricsText.lines()
                .filter { it.isNotBlank() }
                .map { LyricsEntry(time = -1L, text = it.trim()) }
        }
        parsed
    }

    val haptic = LocalHapticFeedback.current
    var shareCardLines by remember { mutableStateOf<List<String>?>(null) }
    var shareCardInitialIndex by remember { mutableIntStateOf(0) }

    val currentMetadata = mediaMetadata
    if (shareCardLines != null && currentMetadata != null) {
        ShareLyricCardDialog(
            allLines = shareCardLines!!,
            initialIndex = shareCardInitialIndex,
            mediaMetadata = currentMetadata,
            onDismiss = { shareCardLines = null },
        )
    }

    val songCyrillicLanguage = remember(lyricsText, romanizeCyrillicByLinePref, enabledCyrillicLanguages) {
        if (romanizeCyrillicByLinePref || enabledCyrillicLanguages.isEmpty()) null
        else LyricsUtils.detectCyrillicLanguage(lyricsText)
    }

    M3PlayPhoneticProvider.enableJapanese = romanizeJapanesePref
    M3PlayPhoneticProvider.enableHangul = romanizeKoreanPref
    M3PlayPhoneticProvider.enableDevanagari = romanizeHindiPref
    M3PlayPhoneticProvider.enableGurmukhi = romanizePunjabiPref
    M3PlayPhoneticProvider.enabledCyrillicLanguages = enabledCyrillicLanguages
    M3PlayPhoneticProvider.songCyrillicLanguage = songCyrillicLanguage

    val romanizeConfigKey = listOf(
        romanizeJapanesePref, romanizeKoreanPref, romanizeHindiPref, romanizePunjabiPref,
        enabledCyrillicLanguages, romanizeAsMainPref, romanizeCyrillicByLinePref,
    )

    val isSynced = isSyncedLyrics(lyricsText) && parsedEntries.any { it.time >= 0L }
    if (!isSynced) {
        LaunchedEffect(parsedEntries, romanizeConfigKey) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                parsedEntries.forEach { entry ->
                    if (entry.text.isNotBlank()) {
                        val value = when {
                            romanizeJapanesePref && isJapanese(entry.text) && !isChinese(entry.text) -> romanizeJapanese(entry.text)
                            romanizeKoreanPref && isKorean(entry.text) -> romanizeKorean(entry.text)
                            romanizeHindiPref && isHindi(entry.text) -> romanizeHindi(entry.text)
                            romanizePunjabiPref && LyricsUtils.isPunjabi(entry.text) -> LyricsUtils.romanizePunjabi(entry.text)
                            enabledCyrillicLanguages.isNotEmpty() && LyricsUtils.isCyrillic(entry.text) ->
                                LyricsUtils.romanizeCyrillicLineSync(entry.text, enabledCyrillicLanguages, songCyrillicLanguage)?.lowercase(java.util.Locale.ROOT)
                            else -> null
                        }
                        entry.romanizedTextFlow.value = value
                    }
                }
            }
        }
        PlainLyricsFallback(
            entries = parsedEntries,
            color = textColor,
            textSize = lyricsTextSize,
            romanizeAsMain = romanizeAsMainPref,
            modifier = modifier,
            onLineLongClick = { index ->
                if (mediaMetadata != null) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    shareCardLines = parsedEntries.map { it.text }
                    shareCardInitialIndex = index
                }
            },
        )
        return
    }

    // Preserve genuine provider timing. Fabricating syllables from line timestamps
    // kept a line highlighted until the next line even after its vocal ended.
    // Preserve real word timings only; fabricated word timings cause false karaoke highlights.
    val entriesWithWords = parsedEntries
    LaunchedEffect(entriesWithWords, romanizeConfigKey) {
        if (romanizeJapanesePref || romanizeKoreanPref || romanizeHindiPref || romanizePunjabiPref || enabledCyrillicLanguages.isNotEmpty()) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                entriesWithWords.forEach { entry ->
                    if (entry.text.isNotBlank()) {
                        val value = when {
                            romanizeJapanesePref && isJapanese(entry.text) && !isChinese(entry.text) -> romanizeJapanese(entry.text)
                            romanizeKoreanPref && isKorean(entry.text) -> romanizeKorean(entry.text)
                            romanizeHindiPref && isHindi(entry.text) -> romanizeHindi(entry.text)
                            romanizePunjabiPref && LyricsUtils.isPunjabi(entry.text) -> LyricsUtils.romanizePunjabi(entry.text)
                            enabledCyrillicLanguages.isNotEmpty() && LyricsUtils.isCyrillic(entry.text) ->
                                LyricsUtils.romanizeCyrillicLineSync(entry.text, enabledCyrillicLanguages, songCyrillicLanguage)?.lowercase(java.util.Locale.ROOT)
                            else -> null
                        }
                        entry.romanizedTextFlow.value = value
                    }
                }
            }
        } else {
            entriesWithWords.forEach { it.romanizedTextFlow.value = null }
        }
    }

    val translatedLinesState = remember(entriesWithWords, translateLyricsPref) {
        mutableStateOf(emptyMap<Int, String>())
    }
    val translatedLinesMap = translatedLinesState.value
    LaunchedEffect(entriesWithWords, translateLyricsPref) {
        if (!translateLyricsPref) {
            translatedLinesState.value = emptyMap()
            return@LaunchedEffect
        }
        val cacheKey = "${mediaMetadata?.id.orEmpty()}_${lyricsText.hashCode()}"
        LyricsV2TranslationCache.get(cacheKey)?.let { cached ->
            translatedLinesState.value = cached
            return@LaunchedEffect
        }
        val candidates = entriesWithWords.mapIndexedNotNull { idx, e ->
            val t = e.text.trim()
            if (t.isBlank() || e.providerTranslationText != null) null else idx to t
        }
        if (candidates.isEmpty() || isLikelyAlreadyEnglish(candidates.map { it.second })) {
            translatedLinesState.value = emptyMap()
            return@LaunchedEffect
        }
        translatedLinesState.value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val translator = Translator()
                val sep = " <<<M3SEP>>> "
                val result = mutableMapOf<Int, String>()
                var cursor = 0
                while (cursor < candidates.size) {
                    val batch = mutableListOf<Pair<Int, String>>()
                    var chars = 0
                    while (cursor < candidates.size && batch.size < 40) {
                        val item = candidates[cursor]
                        if (batch.isNotEmpty() && chars + item.second.length + sep.length > 3500) break
                        batch.add(item)
                        chars += item.second.length + sep.length
                        cursor++
                    }
                    val joined = batch.joinToString(sep) { it.second }
                    val translatedJoined = translator.translateBlocking(joined, Language.ENGLISH).translatedText
                    val parts = translatedJoined.split("<<<M3SEP>>>").map { it.trim() }
                    if (parts.size == batch.size) {
                        for (i in batch.indices) {
                            val orig = batch[i].second
                            val tr = parts[i]
                            if (tr.isNotBlank() && !tr.equals(orig, ignoreCase = true)) {
                                result[batch[i].first] = tr
                            }
                        }
                    } else {
                        for ((idx, orig) in batch) {
                            val tr = runCatching {
                                translator.translateBlocking(orig, Language.ENGLISH).translatedText.trim()
                            }.getOrNull().orEmpty()
                            if (tr.isNotBlank() && !tr.equals(orig, ignoreCase = true)) {
                                result[idx] = tr
                            }
                        }
                    }
                }
                LyricsV2TranslationCache.put(cacheKey, result)
                result
            }.getOrDefault(emptyMap())
        }
    }

    val isWordSynced = entriesWithWords.any { !it.words.isNullOrEmpty() }
    val baseSyncedLyrics = remember(entriesWithWords, isWordSynced, translatedLinesMap) {
        buildArchiveSyncedLyrics(entriesWithWords, isWordSynced, translatedLinesMap)
    }
    val syncedLyrics by androidx.compose.runtime.produceState(
        initialValue = baseSyncedLyrics,
        key1 = baseSyncedLyrics,
        key2 = romanizeConfigKey,
    ) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val enriched = runCatching { baseSyncedLyrics.withPhonetics(M3PlayPhoneticProvider) }
                .getOrDefault(baseSyncedLyrics)
            if (!romanizeAsMainPref) {
                enriched
            } else {
                SyncedLyrics(
                    lines = enriched.lines.map { line ->
                        when (line) {
                            is SyncedLine -> {
                                val rom = line.phonetic?.takeIf { it.isNotBlank() && it != line.content }
                                if (rom != null) line.copy(content = rom, phonetic = line.content) else line
                            }
                            is UncheckedSyncedLine -> {
                                val rom = line.phonetic?.takeIf { it.isNotBlank() && it != line.content }
                                if (rom != null) line.copy(content = rom, phonetic = line.content) else line
                            }
                            is KaraokeLine.MainKaraokeLine -> {
                                val orig = line.syllables.joinToString("") { it.content }
                                val rom = line.phonetic?.takeIf { it.isNotBlank() && it != orig }
                                if (rom != null) {
                                    SyncedLine(
                                        content = rom,
                                        translation = line.translation,
                                        start = line.start,
                                        end = line.end,
                                        phonetic = orig,
                                        languageTag = line.languageTag,
                                    )
                                } else line
                            }
                            else -> line
                        }
                    },
                    title = enriched.title,
                    id = enriched.id,
                    artists = enriched.artists,
                )
            }
        }
    }
    if (syncedLyrics.lines.isEmpty()) {
        PlainLyricsFallback(
            entries = entriesWithWords,
            color = textColor,
            textSize = lyricsTextSize,
            romanizeAsMain = romanizeAsMainPref,
            modifier = modifier,
            onLineLongClick = { index ->
                if (mediaMetadata != null) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    shareCardLines = entriesWithWords.map { it.text }
                    shareCardInitialIndex = index
                }
            },
        )
        return
    }

    var playbackPositionMs by remember { mutableLongStateOf(player.currentPosition.coerceAtLeast(0L)) }
    LaunchedEffect(player, playbackParameters.speed, sliderPositionProvider, entriesWithWords) {
        var smoothed = player.currentPosition.coerceAtLeast(0L).toDouble()
        var previousFrame = 0L
        while (isActive) {
            val slider = sliderPositionProvider()
            val raw = (slider ?: player.currentPosition).coerceAtLeast(0L)
            if (slider != null || !player.isPlaying) {
                smoothed = raw.toDouble()
                previousFrame = 0L
                playbackPositionMs = raw
                if (slider == null) delay(80L) else withFrameNanos { }
                continue
            }
            val frame = withFrameNanos { it }
            if (previousFrame == 0L) {
                previousFrame = frame
                smoothed = raw.toDouble()
            } else {
                val elapsed = (frame - previousFrame).coerceAtLeast(0L) / 1_000_000.0
                previousFrame = frame
                smoothed += elapsed * playbackParameters.speed.toDouble()
                val drift = raw - smoothed
                if (kotlin.math.abs(drift) > DRIFT_FORWARD_MS || kotlin.math.abs(drift) > DRIFT_BACKWARD_MS) {
                    smoothed = raw.toDouble()
                } else {
                    smoothed += (drift * DRIFT_CORRECTION).coerceIn(-MAX_FRAME_CORRECTION_MS, MAX_FRAME_CORRECTION_MS)
                }
                playbackPositionMs = smoothed.roundToLong().coerceAtLeast(0L)
            }
        }
    }

    key(mediaMetadata?.id, lyricsText.hashCode()) {
        val listState = rememberLyricsLazyListState()
        KaraokeLyricsView(
            listState = listState,
            lyrics = syncedLyrics,
            currentPosition = { playbackPositionMs.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt() },
            onLineClicked = { line ->
                if (lyricsClick && line.start > 0) player.seekTo(line.start.toLong())
            },
            onLinePressed = { pressedLine ->
                if (mediaMetadata != null) {
                    val plainLines = syncedLyrics.lines.map { line ->
                        when (line) {
                            is SyncedLine -> line.content
                            is UncheckedSyncedLine -> line.content
                            is KaraokeLine -> line.syllables.joinToString("") { it.content }
                            else -> ""
                        }
                    }
                    val idx = syncedLyrics.lines.indexOf(pressedLine).takeIf { it >= 0 }
                        ?: syncedLyrics.lines.indexOfFirst { it.start == pressedLine.start }.coerceAtLeast(0)
                    if (plainLines.any { it.isNotBlank() }) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        shareCardLines = plainLines
                        shareCardInitialIndex = idx
                    }
                }
            },
            textColor = textColor,
            normalLineTextStyle = MaterialTheme.typography.headlineMedium.copy(
                fontSize = lyricsTextSize.sp,
                fontWeight = FontWeight.Bold,
                textMotion = TextMotion.Animated,
            ),
            accompanimentLineTextStyle = MaterialTheme.typography.titleLarge.copy(
                fontSize = (lyricsTextSize * 0.82f).sp,
                fontWeight = FontWeight.Bold,
                textMotion = TextMotion.Animated,
            ),
            phoneticTextStyle = MaterialTheme.typography.bodyMedium.copy(
                fontSize = (lyricsTextSize * 0.55f).sp,
            ),
            blendMode = androidx.compose.ui.graphics.BlendMode.SrcOver,
            useBlurEffect = false,
            showTranslation = true,
            showPhonetic = true,
            itemSpacing = 16.dp,
            scrollAnimationSpec = tween(650, easing = FastOutSlowInEasing),
            autoScrollResumeDelayMillis = 2500L,
            modifier = modifier.fillMaxSize(),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlainLyricsFallback(
    entries: List<LyricsEntry>,
    color: Color,
    textSize: Float,
    romanizeAsMain: Boolean = false,
    modifier: Modifier,
    onLineLongClick: (Int) -> Unit = {},
) {
    androidx.compose.foundation.lazy.LazyColumn(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(entries.size) { index ->
            val entry = entries[index]
            val rom by entry.romanizedTextFlow.collectAsState()
            val hasRom = !rom.isNullOrBlank()
            val primaryText = if (romanizeAsMain && hasRom) rom!! else entry.text
            val secondaryText = if (romanizeAsMain && hasRom) entry.text else rom
            androidx.compose.foundation.layout.Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .combinedClickable(
                        onClick = {},
                        onLongClick = { onLineLongClick(index) },
                    )
                    .padding(horizontal = 20.dp, vertical = 6.dp),
            ) {
                Text(
                    primaryText,
                    color = color,
                    fontSize = textSize.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                if (!secondaryText.isNullOrBlank()) {
                    Text(secondaryText, color = color.copy(alpha = 0.55f), fontSize = (textSize * 0.55f).sp)
                }
            }
        }
    }
}

private fun prepareWordTiming(entries: List<LyricsEntry>): List<LyricsEntry> =
    entries.mapIndexed { index, entry ->
        if (entry.words != null || entry.time < 0L || entry.text.isBlank()) return@mapIndexed entry
        val next = entries.getOrNull(index + 1)?.time ?: (entry.time + 5000L)
        val duration = (next - entry.time).coerceAtLeast(500L)
        val cjk = isJapanese(entry.text) || isChinese(entry.text) || isKorean(entry.text)
        val tokens = if (cjk) {
            entry.text.flatMap { ch ->
                if (ch.isWhitespace()) listOf(ch.toString()) else listOf(ch.toString())
            }
        } else entry.text.split(Regex("\\s+")).filter(String::isNotBlank)
        if (tokens.isEmpty()) return@mapIndexed entry
        val total = tokens.sumOf { it.length }.coerceAtLeast(1)
        var elapsed = 0.0
        val words = tokens.mapIndexed { i, token ->
            val dur = duration * token.length.toDouble() / total
            val start = entry.time / 1000.0 + elapsed / 1000.0
            val end = start + dur / 1000.0
            elapsed += dur
            WordTimestamp(if (!cjk && i < tokens.lastIndex) "$token " else token, start, end)
        }
        entry.copy(words = words)
    }

private fun String?.isSecondarySingerAgent(): Boolean {
    val normalized = this?.trim()?.lowercase()?.replace(Regex("[^a-z0-9]"), "").orEmpty()
    if (normalized.isBlank()) return false
    if (normalized in setOf("v1", "1", "singer1", "voice1", "agent1", "main", "primary")) return false
    return normalized in setOf("v2", "2", "singer2", "voice2", "agent2", "secondary", "backing", "background") ||
        Regex("^(v|agent|singer|voice)0*2$").matches(normalized) ||
        normalized.contains("background") ||
        normalized.contains("backing") ||
        normalized.contains("secondary")
}

private fun buildArchiveSyncedLyrics(entries: List<LyricsEntry>, wordSynced: Boolean, translatedMap: Map<Int, String> = emptyMap()): SyncedLyrics {
    val lines = entries.mapIndexedNotNull { index, entry ->
        if (entry.time < 0L || entry.text.isBlank()) return@mapIndexedNotNull null
        if (wordSynced && !entry.words.isNullOrEmpty()) {
            val main = entry.words.filterNot(WordTimestamp::isBackground)
            val bg = entry.words.filter(WordTimestamp::isBackground)
            val words = if (main.isNotEmpty()) main else entry.words
            val syllables = words.map { it.toSyllable() }
            if (syllables.isEmpty()) return@mapIndexedNotNull null
            val start = entry.time.toInt().coerceAtLeast(0)
            val nextStart = entries.getOrNull(index + 1)?.time?.toInt()
            // For karaoke lines, the final word's end time controls when the line
            // stops being active. Do not keep the whole line active until the next
            // lyric's start; that causes the previous line to remain bright in gaps.
            val finalWordEnd = syllables.maxOf(KaraokeSyllable::end)
            val end = maxOf(start + 1, finalWordEnd)
            // Keep secondary/alternate vocalist lines aligned from the opposite side.
            val alignment = if (entry.agent.isSecondarySingerAgent()) KaraokeAlignment.End else KaraokeAlignment.Start
            val accompaniment = if (bg.isNotEmpty()) {
                val bs = bg.map { it.toSyllable() }
                listOf(KaraokeLine.AccompanimentKaraokeLine(bs, null, alignment, bs.minOf(KaraokeSyllable::start), bs.maxOf(KaraokeSyllable::end)))
            } else null
            KaraokeLine.MainKaraokeLine(
                syllables,
                entry.providerTranslationText ?: translatedMap[index],
                alignment,
                start,
                end,
                entry.romanizedTextFlow.value,
                accompaniment,
            )
        } else {
            val next = entries.getOrNull(index + 1)?.time ?: (entry.time + 5000L)
            SyncedLine(
                entry.text,
                entry.providerTranslationText ?: translatedMap[index],
                entry.time.toInt().coerceAtLeast(0),
                maxOf(entry.time.toInt() + 1, next.toInt()),
                languageTag = inferLyricsLanguageTag(entry.text),
            )
        }
    }
    return SyncedLyrics(lines)
}

private fun WordTimestamp.toSyllable(): KaraokeSyllable =
    KaraokeSyllable(
        content = text,
        start = (startTime * 1000.0).roundToInt().coerceAtLeast(0),
        end = (endTime * 1000.0).roundToInt().coerceAtLeast((startTime * 1000.0).roundToInt() + 1),
        languageTag = inferLyricsLanguageTag(text),
    )

private fun inferLyricsLanguageTag(text: String): String? = when {
    isJapanese(text) -> "ja"
    isKorean(text) -> "ko"
    isHindi(text) -> "hi"
    LyricsUtils.isPunjabi(text) -> "pa"
    LyricsUtils.isCyrillic(text) -> "ru"
    isChinese(text) -> {
        val locale = java.util.Locale.getDefault()
        if (locale.country.equals("TW", ignoreCase = true) || locale.country.equals("HK", ignoreCase = true)) "zh-TW"
        else "zh-CN"
    }
    else -> null
}


private object LyricsV2TranslationCache {
    private val map = java.util.concurrent.ConcurrentHashMap<String, Map<Int, String>>()
    fun get(key: String): Map<Int, String>? = map[key]
    fun put(key: String, value: Map<Int, String>) {
        if (map.size > 40) map.clear()
        map[key] = value
    }
}

private val COMMON_ENGLISH_WORDS = setOf(
    "the", "and", "you", "i", "me", "my", "your", "we", "are", "is", "was", "were",
    "in", "on", "to", "of", "for", "with", "that", "this", "it", "its", "it's", "i'm",
    "don't", "can't", "won't", "love", "know", "like", "just", "all", "so", "be", "have",
    "what", "when", "where", "why", "how", "but", "not", "no", "yes", "up", "down", "out"
)

private fun isLikelyAlreadyEnglish(lines: List<String>): Boolean {
    val sample = lines.take(24).joinToString(" ")
    if (sample.any { it.code > 0x007F }) return false
    val words = sample.lowercase().split(Regex("[^a-z']+")).filter { it.isNotBlank() }
    if (words.size < 6) return false
    val englishHits = words.count { it in COMMON_ENGLISH_WORDS }
    return englishHits.toDouble() / words.size.toDouble() >= 0.32
}
