/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

package com.j.m3play.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.j.m3play.constants.LyricsAnimationStyle
import com.j.m3play.constants.LyricsAnimationStyleKey
import com.j.m3play.db.entities.LyricsEntity
import com.j.m3play.lyrics.LyricsEntry
import com.j.m3play.lyrics.LyricsUtils
import com.j.m3play.utils.rememberEnumPreference
import kotlinx.coroutines.isActive
import kotlin.math.sin

private val ActiveLyricsContextSpacing = 4.dp

@Composable
internal fun activeLyricsMinSlotHeight(): Dp {
    val lineHeight = MaterialTheme.typography.titleMedium.lineHeight
    return 16.dp + with(LocalDensity.current) { lineHeight.toDp() } * 2
}

/**
 * Metrolist-style active synced lyric block for Compact (above artwork with optional
 * previous/next context lines) and Fullscreen (bottom of artwork above title/controls).
 * Supports TTML, QRC, and LRC/Rich-LRC and renders word-by-word animation matching the
 * user's selected [LyricsAnimationStyle].
 */
@Composable
internal fun ActiveLyricsAboveArtwork(
    lyricsEntity: LyricsEntity?,
    songId: String?,
    songDurationSec: Int?,
    isPlaying: Boolean,
    isActive: Boolean,
    playbackPositionMs: Long,
    sliderPosition: Long?,
    positionProvider: () -> Long,
    textColor: Color,
    hasBackdrop: Boolean,
    aboveArtwork: Boolean,
    fillHeight: Boolean,
    onVisibleChange: (Boolean) -> Unit = {},
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val animationStyle by rememberEnumPreference(LyricsAnimationStyleKey, LyricsAnimationStyle.APPLE)

    val parsedResult = remember(lyricsEntity?.id, lyricsEntity?.lyrics, songDurationSec) {
        val raw = lyricsEntity?.lyrics?.trim().orEmpty()
        if (raw.isBlank() || raw == LyricsEntity.LYRICS_NOT_FOUND) {
            Triple(emptyList<LyricsEntry>(), false, 250L)
        } else {
            val isTtml = LyricsUtils.isTtml(raw)
            val isQrc = !isTtml && LyricsUtils.isQrc(raw)
            val parsed = runCatching {
                when {
                    isTtml -> LyricsUtils.parseTtml(raw, songDurationSec)
                    else -> LyricsUtils.parseLyrics(raw)
                }
            }.getOrDefault(emptyList())
            val hasTiming = parsed.isNotEmpty() &&
                (parsed.any { it.time > 0L } || parsed.any { !it.words.isNullOrEmpty() })
            val leadMs = if (isTtml || isQrc || parsed.any { !it.words.isNullOrEmpty() }) 0L else 250L
            Triple(if (hasTiming) parsed else emptyList(), hasTiming, leadMs)
        }
    }
    val lines = parsedResult.first
    val leadMs = parsedResult.third

    val currentPositionProvider by rememberUpdatedState(positionProvider)
    var syncedPositionMs by remember(songId) {
        mutableLongStateOf(currentPositionProvider().coerceAtLeast(0L))
    }

    LaunchedEffect(songId, playbackPositionMs, sliderPosition, isPlaying) {
        if (!isPlaying || sliderPosition != null) {
            syncedPositionMs = (sliderPosition ?: currentPositionProvider()).coerceAtLeast(0L)
        }
    }

    LaunchedEffect(songId, isPlaying, isActive, sliderPosition, lines) {
        syncedPositionMs = currentPositionProvider().coerceAtLeast(0L)
        if (lines.isEmpty() || !isActive || !isPlaying || sliderPosition != null) return@LaunchedEffect
        while (isActive) {
            withFrameMillis {
                syncedPositionMs = currentPositionProvider().coerceAtLeast(0L)
            }
        }
    }

    val currentLineIndex by remember(lines, leadMs) {
        derivedStateOf(structuralEqualityPolicy()) {
            findActiveLineIndex(lines, syncedPositionMs, leadMs)
        }
    }

    val firstSungTime = remember(lines) {
        lines.firstOrNull { it.text.isNotBlank() }?.time ?: 0L
    }

    val currentLine = lines.getOrNull(currentLineIndex)
    val nextLine = lines.getOrNull(currentLineIndex + 1)

    val previousSungLine = remember(lines, currentLineIndex) {
        if (currentLineIndex <= 0) {
            null
        } else {
            lines.take(currentLineIndex).lastOrNull { it.text.isNotBlank() }
        }
    }
    val nextSungLine = remember(lines, currentLineIndex) {
        if (currentLineIndex < 0) {
            null
        } else {
            lines.asSequence().drop(currentLineIndex + 1).firstOrNull { it.text.isNotBlank() }
        }
    }

    val lineEndTime = remember(currentLine, nextLine) {
        computeLineEndTimeMs(currentLine, nextLine)
    }

    val isVisible by remember(lines, currentLineIndex, currentLine, nextLine, lineEndTime, firstSungTime, leadMs) {
        derivedStateOf(structuralEqualityPolicy()) {
            if (lines.isEmpty()) return@derivedStateOf false
            val pos = syncedPositionMs
            val hasText = currentLine != null && currentLine.text.isNotBlank()
            val beforeFirst = firstSungTime > 4_000L && (pos + leadMs) < firstSungTime
            val inLongGap = currentLine != null &&
                nextLine != null &&
                pos > lineEndTime + 600L &&
                (nextLine.time - lineEndTime) > 5_000L
            val afterLast = currentLine != null &&
                nextLine == null &&
                pos > lineEndTime + 2_500L
            hasText && !beforeFirst && !inLongGap && !afterLast
        }
    }

    val currentOnVisibleChange by rememberUpdatedState(onVisibleChange)
    LaunchedEffect(isVisible) {
        currentOnVisibleChange(isVisible)
    }

    if (lines.isEmpty()) return

    val interactionSource = remember { MutableInteractionSource() }

    AnimatedVisibility(
        visible = isVisible,
        enter = if (fillHeight) fadeIn(tween(300, delayMillis = 220)) else expandVertically(tween(260)) + fadeIn(tween(240)),
        exit = if (fillHeight) fadeOut(tween(200)) else shrinkVertically(tween(220)) + fadeOut(tween(180)),
        modifier = modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
        ),
    ) {
        val style = MaterialTheme.typography.titleMedium.copy(
            fontSize = 17.sp,
            lineHeight = 23.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            shadow = if (hasBackdrop) {
                Shadow(
                    color = Color.Black.copy(alpha = 0.85f),
                    offset = Offset(0f, 2f),
                    blurRadius = 12f,
                )
            } else {
                null
            },
        )
        val lineHeightDp = with(LocalDensity.current) { style.lineHeight.toDp() }
        val reservedLineHeight = lineHeightDp * 2

        val activeContent = @Composable {
            AnimatedContent(
                targetState = currentLine,
                transitionSpec = {
                    (fadeIn(animationSpec = tween(360)) togetherWith fadeOut(animationSpec = tween(320)))
                        .using(null)
                },
                contentAlignment = Alignment.Center,
                label = "activeLyricLineSwitch",
                modifier = Modifier
                    .fillMaxWidth()
                    .sizeIn(minHeight = reservedLineHeight)
                    .wrapContentHeight(Alignment.CenterVertically),
            ) { line ->
                if (line != null && line.text.isNotBlank()) {
                    ActiveLyricAnimatedText(
                        line = line,
                        lineEndTimeMs = lineEndTime,
                        positionMs = syncedPositionMs,
                        textColor = textColor,
                        style = style,
                        animationStyle = animationStyle,
                    )
                }
            }
        }

        val contextLineContent = @Composable { contextLine: LyricsEntry?, alpha: Float ->
            AnimatedContent(
                targetState = contextLine,
                transitionSpec = {
                    (fadeIn(animationSpec = tween(360)) togetherWith fadeOut(animationSpec = tween(320)))
                        .using(null)
                },
                contentAlignment = Alignment.Center,
                label = "contextLyricLineSwitch",
                modifier = Modifier
                    .fillMaxWidth()
                    .sizeIn(minHeight = lineHeightDp),
            ) { line ->
                if (line != null && line.text.isNotBlank()) {
                    Text(
                        text = line.text,
                        style = style.copy(fontWeight = FontWeight.Medium),
                        color = textColor.copy(alpha = alpha),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = if (aboveArtwork) 0.dp else 8.dp,
                    bottom = if (aboveArtwork) 14.dp else 0.dp,
                ),
        ) {
            if (fillHeight) {
                Layout(
                    contents = listOf(
                        activeContent,
                        { if (nextSungLine != null) contextLineContent(nextSungLine, 0.5f) },
                        { if (previousSungLine != null) contextLineContent(previousSungLine, 0.35f) },
                    ),
                ) { (active, next, previous), constraints ->
                    val naturalConstraints = constraints.copy(
                        minWidth = 0,
                        minHeight = 0,
                        maxHeight = Constraints.Infinity,
                    )
                    val activePlaceable = active.single().measure(naturalConstraints)
                    val spacing = ActiveLyricsContextSpacing.roundToPx()
                    var remainingHeight = constraints.maxHeight - activePlaceable.height
                    val nextPlaceable = next.singleOrNull()
                        ?.measure(naturalConstraints)
                        ?.takeIf { it.height + spacing <= remainingHeight }
                    remainingHeight -= nextPlaceable?.let { it.height + spacing } ?: 0
                    val prevPlaceable = previous.singleOrNull()
                        ?.measure(naturalConstraints)
                        ?.takeIf {
                            (next.isEmpty() || nextPlaceable != null) && it.height + spacing <= remainingHeight
                        }
                    val ordered = listOfNotNull(prevPlaceable, activePlaceable, nextPlaceable)
                    val contentHeight = ordered.sumOf { it.height } + spacing * (ordered.size - 1).coerceAtLeast(0)
                    val width = constraints.maxWidth
                    val height = contentHeight.coerceIn(constraints.minHeight, constraints.maxHeight)
                    val startY = ((height - contentHeight) / 2).coerceAtLeast(0)
                    layout(width, height) {
                        var y = startY
                        ordered.forEach { placeable ->
                            placeable.placeRelative((width - placeable.width) / 2, y)
                            y += placeable.height + spacing
                        }
                    }
                }
            } else {
                activeContent()
            }
        }
    }
}

private fun findActiveLineIndex(
    lines: List<LyricsEntry>,
    positionMs: Long,
    leadMs: Long,
): Int {
    if (lines.isEmpty()) return -1
    val target = positionMs + leadMs
    var low = 0
    var high = lines.lastIndex
    while (low <= high) {
        val mid = (low + high).ushr(1)
        if (lines[mid].time <= target) {
            low = mid + 1
        } else {
            high = mid - 1
        }
    }
    return high
}

private fun computeLineEndTimeMs(
    currentLine: LyricsEntry?,
    nextLine: LyricsEntry?,
): Long {
    if (currentLine == null) return 0L
    val wordEndMs = currentLine.words
        ?.asSequence()
        ?.map { it.endTime }
        ?.filter { it.isFinite() && it > 0.0 }
        ?.maxOrNull()
        ?.let { (it * 1000.0).toLong() }
    return wordEndMs ?: nextLine?.time ?: (currentLine.time + 5_000L)
}

@Composable
private fun ActiveLyricAnimatedText(
    line: LyricsEntry,
    lineEndTimeMs: Long,
    positionMs: Long,
    textColor: Color,
    style: TextStyle,
    animationStyle: LyricsAnimationStyle,
) {
    val words = remember(line) {
        line.words
            .orEmpty()
            .filter { it.text.isNotEmpty() && it.startTime.isFinite() }
    }
    val hasWordTimings = words.size >= 2 || (words.size == 1 && words[0].endTime > words[0].startTime)
    val lineIsRtl = remember(line.text) { isRtlText(line.text) }

    if (!hasWordTimings || animationStyle == LyricsAnimationStyle.NONE) {
        Text(
            text = line.text,
            color = textColor,
            style = style,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }

    val hasBuiltInSpaces = remember(words) {
        words.any { it.text.endsWith(" ") || it.text.startsWith(" ") }
    }

    if (animationStyle == LyricsAnimationStyle.SLIDE) {
        val firstStartMs = (words.first().startTime * 1000.0).toLong()
        val lastEndMs = words.maxOf { (it.endTime * 1000.0).toLong() }.coerceAtLeast(lineEndTimeMs)
        val lineDuration = (lastEndMs - firstStartMs).coerceAtLeast(1L)
        when {
            positionMs >= lastEndMs -> {
                Text(
                    text = line.text,
                    color = textColor,
                    style = style.copy(fontWeight = FontWeight.Bold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            positionMs >= firstStartMs -> {
                val fillProgress = ((positionMs - firstStartMs).toFloat() / lineDuration.toFloat()).coerceIn(0f, 1f)
                val slideBrush = rtlAwareHorizontalGradient(
                    isRtl = lineIsRtl,
                    0.0f to textColor,
                    (fillProgress * 0.95f).coerceIn(0f, 1f) to textColor,
                    fillProgress to textColor.copy(alpha = 0.9f),
                    (fillProgress + 0.02f).coerceIn(0f, 1f) to textColor.copy(alpha = 0.5f),
                    (fillProgress + 0.08f).coerceIn(0f, 1f) to textColor.copy(alpha = 0.35f),
                    1.0f to textColor.copy(alpha = 0.35f),
                )
                val styled = buildAnnotatedString {
                    withStyle(SpanStyle(brush = slideBrush, fontWeight = FontWeight.ExtraBold)) {
                        append(line.text)
                    }
                }
                Text(
                    text = styled,
                    style = style,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            else -> {
                Text(
                    text = line.text,
                    color = textColor.copy(alpha = 0.35f),
                    style = style.copy(fontWeight = FontWeight.Medium),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        return
    }

    val styledText = buildAnnotatedString {
        words.forEachIndexed { index, word ->
            val wordStartMs = (word.startTime * 1000.0).toLong()
            val wordEndMs = (word.endTime * 1000.0).toLong().coerceAtLeast(wordStartMs + 1L)
            val wordDuration = (wordEndMs - wordStartMs).coerceAtLeast(1L)
            val isWordActive = positionMs in wordStartMs..wordEndMs
            val hasWordPassed = positionMs > wordEndMs

            val linear = when {
                hasWordPassed -> 1f
                isWordActive -> ((positionMs - wordStartMs).toFloat() / wordDuration.toFloat()).coerceIn(0f, 1f)
                else -> 0f
            }
            val smooth = linear * linear * (3f - 2f * linear)
            val bgScale = if (word.isBackground) 0.65f else 1f
            val bgFontSize = if (word.isBackground) style.fontSize * 0.78f else TextUnit.Unspecified

            val spanStyle = when (animationStyle) {
                LyricsAnimationStyle.APPLE -> {
                    val alpha = when {
                        hasWordPassed -> 1f
                        isWordActive -> 0.5f + (0.5f * smooth)
                        else -> 0.35f
                    } * bgScale
                    val weight = when {
                        isWordActive -> FontWeight.ExtraBold
                        hasWordPassed -> FontWeight.Bold
                        else -> FontWeight.Medium
                    }
                    SpanStyle(
                        color = textColor.copy(alpha = alpha),
                        fontWeight = weight,
                        fontSize = bgFontSize,
                    )
                }

                LyricsAnimationStyle.FADE -> {
                    val alpha = when {
                        hasWordPassed -> 1f
                        isWordActive -> 0.35f + (0.65f * smooth)
                        else -> 0.35f
                    } * bgScale
                    val weight = if (isWordActive || hasWordPassed) FontWeight.Bold else FontWeight.Medium
                    SpanStyle(
                        color = textColor.copy(alpha = alpha),
                        fontWeight = weight,
                        fontSize = bgFontSize,
                    )
                }

                LyricsAnimationStyle.GLOW -> {
                    val brightness = when {
                        hasWordPassed -> 1f
                        isWordActive -> 0.45f + (0.55f * smooth)
                        else -> 0.35f
                    } * bgScale
                    val glowIntensity = if (isWordActive) smooth * smooth else if (hasWordPassed) 0.25f else 0f
                    val glowShadow = if (glowIntensity > 0.05f) {
                        Shadow(
                            color = textColor.copy(alpha = (0.75f * glowIntensity).coerceIn(0f, 0.85f)),
                            offset = Offset.Zero,
                            blurRadius = 14f * glowIntensity + 4f,
                        )
                    } else {
                        style.shadow
                    }
                    val weight = when {
                        isWordActive -> FontWeight.ExtraBold
                        hasWordPassed -> FontWeight.Bold
                        else -> FontWeight.Medium
                    }
                    SpanStyle(
                        color = textColor.copy(alpha = brightness),
                        fontWeight = weight,
                        fontSize = bgFontSize,
                        shadow = glowShadow,
                    )
                }

                LyricsAnimationStyle.KARAOKE -> {
                    if (isWordActive) {
                        val breatheCycle = wordDuration.toFloat().coerceIn(400f, 2000f)
                        val breathePhase = ((positionMs - wordStartMs) % breatheCycle) / breatheCycle
                        val breathe = (sin(breathePhase * Math.PI.toFloat()) * 0.04f).coerceIn(0f, 0.04f)
                        val fill = (smooth + breathe).coerceIn(0f, 1f)
                        val wordBrush = rtlAwareHorizontalGradient(
                            isRtl = lineIsRtl,
                            0.0f to textColor.copy(alpha = bgScale),
                            (fill * 0.85f).coerceIn(0f, 0.99f) to textColor.copy(alpha = bgScale),
                            fill.coerceIn(0.01f, 0.99f) to textColor.copy(alpha = 0.85f * bgScale),
                            (fill + 0.02f).coerceIn(0.01f, 1f) to textColor.copy(alpha = 0.45f * bgScale),
                            (fill + 0.08f).coerceIn(0.01f, 1f) to textColor.copy(alpha = 0.30f * bgScale),
                            1.0f to textColor.copy(alpha = 0.30f * bgScale),
                        )
                        SpanStyle(
                            brush = wordBrush,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = bgFontSize,
                        )
                    } else if (hasWordPassed) {
                        SpanStyle(
                            color = textColor.copy(alpha = bgScale),
                            fontWeight = FontWeight.Bold,
                            fontSize = bgFontSize,
                        )
                    } else {
                        SpanStyle(
                            color = textColor.copy(alpha = 0.32f * bgScale),
                            fontWeight = FontWeight.Medium,
                            fontSize = bgFontSize,
                        )
                    }
                }

                LyricsAnimationStyle.NONE, LyricsAnimationStyle.SLIDE -> SpanStyle(
                    color = textColor.copy(alpha = bgScale),
                    fontWeight = FontWeight.Bold,
                    fontSize = bgFontSize,
                )
            }

            withStyle(spanStyle) {
                append(word.text)
            }
            if (!hasBuiltInSpaces && index < words.lastIndex) {
                val curLast = word.text.lastOrNull()
                val nextFirst = words[index + 1].text.firstOrNull()
                if (curLast != null && nextFirst != null && !isCjkChar(curLast) && !isCjkChar(nextFirst)) {
                    append(" ")
                }
            }
        }
    }

    Text(
        text = styledText,
        style = style,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth(),
    )
}

private fun isCjkChar(ch: Char): Boolean {
    val block = Character.UnicodeBlock.of(ch)
    return block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS ||
        block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A ||
        block == Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS ||
        block == Character.UnicodeBlock.HIRAGANA ||
        block == Character.UnicodeBlock.KATAKANA
}

private fun isRtlText(text: String): Boolean {
    for (ch in text) {
        when (Character.getDirectionality(ch)) {
            Character.DIRECTIONALITY_RIGHT_TO_LEFT,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> return true
            Character.DIRECTIONALITY_LEFT_TO_RIGHT -> return false
        }
    }
    return false
}

private fun rtlAwareHorizontalGradient(
    isRtl: Boolean,
    vararg colorStops: Pair<Float, Color>,
): Brush {
    if (!isRtl) return Brush.horizontalGradient(colorStops = colorStops)
    val reversed = colorStops
        .map { (stop, color) -> (1f - stop).coerceIn(0f, 1f) to color }
        .sortedBy { it.first }
        .toTypedArray()
    return Brush.horizontalGradient(colorStops = reversed)
}
