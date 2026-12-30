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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.sizeIn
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import com.j.m3play.db.entities.LyricsEntity
import com.j.m3play.lyrics.LyricsEntry
import com.j.m3play.lyrics.LyricsUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Metrolist-style active synced lyric line rendered cleanly above the player artwork.
 * Supports smooth line transitions, word-by-word highlighting when word timestamps are
 * available, and automatic fade-out during long instrumental breaks.
 */
@Composable
internal fun ActiveLyricsAboveArtwork(
    lyricsEntity: LyricsEntity?,
    songId: String?,
    isPlaying: Boolean,
    isActive: Boolean,
    sliderPosition: Long?,
    positionProvider: () -> Long,
    textColor: Color,
    hasBackdrop: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lines = remember(lyricsEntity?.id, lyricsEntity?.lyrics) {
        val raw = lyricsEntity?.lyrics?.trim().orEmpty()
        if (raw.isBlank() || raw == LyricsEntity.LYRICS_NOT_FOUND) {
            emptyList()
        } else {
            val parsed = LyricsUtils.parseLyrics(raw)
            if (parsed.any { it.time > 0L }) parsed else emptyList()
        }
    }

    if (lines.isEmpty()) return

    val currentPositionProvider by rememberUpdatedState(positionProvider)
    var syncedPositionMs by remember(songId) {
        mutableLongStateOf(currentPositionProvider().coerceAtLeast(0L))
    }

    LaunchedEffect(songId, isPlaying, isActive, sliderPosition) {
        syncedPositionMs = currentPositionProvider().coerceAtLeast(0L)
        if (!isActive || !isPlaying || sliderPosition != null) return@LaunchedEffect
        while (isActive) {
            delay(80L)
            syncedPositionMs = currentPositionProvider().coerceAtLeast(0L)
        }
    }

    val currentLineIndex by remember(lines) {
        derivedStateOf(structuralEqualityPolicy()) {
            LyricsUtils.findCurrentLineIndex(lines, syncedPositionMs)
        }
    }

    val firstSungTime = remember(lines) {
        lines.firstOrNull { it.text.isNotBlank() }?.time ?: 0L
    }

    val currentLine = lines.getOrNull(currentLineIndex)
    val nextLine = lines.getOrNull(currentLineIndex + 1)

    val lineEndTime = remember(currentLine, nextLine) {
        if (currentLine == null) {
            0L
        } else {
            val wordEndMs = currentLine.words
                ?.asSequence()
                ?.map { it.endTime }
                ?.filter { it.isFinite() && it > 0.0 }
                ?.maxOrNull()
                ?.let { (it * 1000.0).toLong() }
            wordEndMs ?: nextLine?.time ?: (currentLine.time + 5_000L)
        }
    }

    val isVisible by remember(lines, currentLineIndex, currentLine, nextLine, lineEndTime, firstSungTime) {
        derivedStateOf(structuralEqualityPolicy()) {
            val pos = syncedPositionMs
            val hasText = currentLine != null && currentLine.text.isNotBlank()
            val beforeFirst = firstSungTime > 3_000L && pos + 300L < firstSungTime
            val inLongGap = currentLine != null &&
                nextLine != null &&
                pos > lineEndTime &&
                (nextLine.time - lineEndTime) > 5_000L
            val afterLast = currentLine != null &&
                nextLine == null &&
                pos > lineEndTime + 2_500L
            hasText && !beforeFirst && !inLongGap && !afterLast
        }
    }

    AnimatedVisibility(
        visible = isVisible,
        enter = expandVertically(animationSpec = tween(280)) + fadeIn(animationSpec = tween(260)),
        exit = shrinkVertically(animationSpec = tween(240)) + fadeOut(animationSpec = tween(200)),
        modifier = modifier,
    ) {
        val style = MaterialTheme.typography.titleMedium.copy(
            fontSize = 17.sp,
            lineHeight = 23.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            shadow = if (hasBackdrop) {
                Shadow(
                    color = Color.Black.copy(alpha = 0.78f),
                    offset = Offset(0f, 2f),
                    blurRadius = 10f,
                )
            } else {
                null
            },
        )
        val minLineBoxHeight = with(LocalDensity.current) { (style.lineHeight * 2).toDp() }
        val interactionSource = remember { MutableInteractionSource() }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .sizeIn(minHeight = minLineBoxHeight)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                ),
        ) {
            AnimatedContent(
                targetState = currentLine,
                transitionSpec = {
                    (fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 4 }) togetherWith
                        (fadeOut(tween(180)) + slideOutVertically(tween(180)) { -it / 4 })
                },
                contentAlignment = Alignment.Center,
                label = "activeLyricAboveArtwork",
            ) { line ->
                if (line != null && line.text.isNotBlank()) {
                    ActiveLyricStyledText(
                        line = line,
                        positionMs = syncedPositionMs,
                        textColor = textColor,
                        style = style,
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveLyricStyledText(
    line: LyricsEntry,
    positionMs: Long,
    textColor: Color,
    style: androidx.compose.ui.text.TextStyle,
) {
    val words = remember(line) {
        line.words
            .orEmpty()
            .filter { !it.isBackground && it.text.isNotBlank() && it.startTime.isFinite() }
    }

    if (words.isEmpty()) {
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
    val posSec = positionMs / 1000.0
    val annotated = buildAnnotatedString {
        words.forEachIndexed { index, word ->
            val reached = posSec >= (word.startTime - 0.08)
            val color = if (reached) textColor else textColor.copy(alpha = 0.45f)
            withStyle(SpanStyle(color = color)) {
                append(word.text)
                if (!hasBuiltInSpaces && index < words.lastIndex) {
                    append(" ")
                }
            }
        }
    }

    Text(
        text = annotated,
        style = style,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth(),
    )
}
