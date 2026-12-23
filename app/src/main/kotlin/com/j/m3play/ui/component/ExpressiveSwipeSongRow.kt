/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.ui.component

import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.j.m3play.LocalDatabase
import com.j.m3play.LocalPlayerConnection
import com.j.m3play.LocalSyncUtils
import com.j.m3play.R
import com.j.m3play.db.entities.Song
import com.j.m3play.db.entities.SongEntity
import com.j.m3play.extensions.toMediaItem
import com.j.m3play.innertube.models.SongItem
import com.j.m3play.models.toMediaMetadata
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ExpressiveSwipeSongRow(
    song: SongItem,
    dragSurfaceColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current
    val syncUtils = LocalSyncUtils.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val librarySong by database.song(song.id).collectAsState(initial = null)
    val isLiked = librarySong?.song?.liked == true

    val triggerPx = with(density) { 86.dp.toPx() }
    val maxDragPx = with(density) { 128.dp.toPx() }
    val offsetX = remember { Animatable(0f) }
    var crossedThreshold by remember { mutableStateOf(false) }

    val dragState = rememberDraggableState { delta ->
        val rawNext = offsetX.value + delta
        val resisted = if (abs(rawNext) > triggerPx) {
            val extra = (abs(rawNext) - triggerPx) * 0.35f
            (if (rawNext > 0f) 1f else -1f) * (triggerPx + extra).coerceAtMost(maxDragPx)
        } else {
            rawNext.coerceIn(-maxDragPx, maxDragPx)
        }
        val nowCrossed = abs(resisted) >= triggerPx
        if (nowCrossed && !crossedThreshold) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        crossedThreshold = nowCrossed
        scope.launch { offsetX.snapTo(resisted) }
    }

    val currentOffset = offsetX.value
    val isDragging = abs(currentOffset) > 0.5f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            .draggable(
                orientation = Orientation.Horizontal,
                state = dragState,
                onDragStopped = {
                    val finalOffset = offsetX.value
                    crossedThreshold = false
                    when {
                        finalOffset >= triggerPx -> {
                            playerConnection?.playNext(listOf(song.toMediaItem()))
                            Toast.makeText(context, R.string.play_next, Toast.LENGTH_SHORT).show()
                        }
                        finalOffset <= -triggerPx -> {
                            val willLike = !isLiked
                            database.transaction {
                                val existing = librarySong
                                val updated: SongEntity = if (existing == null) {
                                    insert(song.toMediaMetadata(), SongEntity::toggleLike)
                                    song.toMediaMetadata().toSongEntity().let(SongEntity::toggleLike)
                                } else {
                                    existing.song.toggleLike().also { update(it) }
                                }
                                syncUtils.likeSong(updated)
                            }
                            Toast.makeText(
                                context,
                                if (willLike) R.string.action_like else R.string.action_remove_like,
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                    scope.launch {
                        offsetX.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        )
                    }
                },
            ),
    ) {
        if (isDragging) {
            val swipingRight = currentOffset > 0f
            val progress = (abs(currentOffset) / triggerPx).coerceIn(0f, 1f)
            val iconScale = 0.8f + (0.28f * progress)
            val bgColor = if (swipingRight) {
                MaterialTheme.colorScheme.secondaryContainer
            } else if (isLiked) {
                MaterialTheme.colorScheme.surfaceContainerHighest
            } else {
                MaterialTheme.colorScheme.errorContainer
            }
            val fgColor = if (swipingRight) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else if (isLiked) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onErrorContainer
            }
            val iconRes = when {
                swipingRight -> R.drawable.playlist_play
                isLiked -> R.drawable.favorite_border
                else -> R.drawable.favorite
            }
            val labelRes = when {
                swipingRight -> R.string.play_next
                isLiked -> R.string.action_remove_like
                else -> R.string.action_like
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (swipingRight) Arrangement.Start else Arrangement.End,
                modifier = Modifier
                    .matchParentSize()
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(bgColor.copy(alpha = 0.45f + 0.55f * progress))
                    .padding(horizontal = 18.dp),
            ) {
                if (swipingRight) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = fgColor,
                        modifier = Modifier.size(22.dp).scale(iconScale),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = fgColor,
                    )
                } else {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = fgColor,
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = fgColor,
                        modifier = Modifier.size(22.dp).scale(iconScale),
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .background(if (isDragging) dragSurfaceColor else Color.Transparent),
            content = content,
        )
    }
}

@Composable
fun ExpressiveSwipeLocalSongRow(
    song: Song,
    dragSurfaceColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current
    val syncUtils = LocalSyncUtils.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val liveSong by database.song(song.id).collectAsState(initial = song)
    val currentSong = liveSong ?: song
    val isLiked = currentSong.song.liked

    val triggerPx = with(density) { 86.dp.toPx() }
    val maxDragPx = with(density) { 128.dp.toPx() }
    val offsetX = remember { Animatable(0f) }
    var crossedThreshold by remember { mutableStateOf(false) }

    val dragState = rememberDraggableState { delta ->
        val rawNext = offsetX.value + delta
        val resisted = if (abs(rawNext) > triggerPx) {
            val extra = (abs(rawNext) - triggerPx) * 0.35f
            (if (rawNext > 0f) 1f else -1f) * (triggerPx + extra).coerceAtMost(maxDragPx)
        } else {
            rawNext.coerceIn(-maxDragPx, maxDragPx)
        }
        val nowCrossed = abs(resisted) >= triggerPx
        if (nowCrossed && !crossedThreshold) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        crossedThreshold = nowCrossed
        scope.launch { offsetX.snapTo(resisted) }
    }

    val currentOffset = offsetX.value
    val isDragging = abs(currentOffset) > 0.5f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            .draggable(
                orientation = Orientation.Horizontal,
                state = dragState,
                onDragStopped = {
                    val finalOffset = offsetX.value
                    crossedThreshold = false
                    when {
                        finalOffset >= triggerPx -> {
                            playerConnection?.playNext(listOf(currentSong.toMediaItem()))
                            Toast.makeText(context, R.string.play_next, Toast.LENGTH_SHORT).show()
                        }
                        finalOffset <= -triggerPx -> {
                            val willLike = !isLiked
                            database.transaction {
                                val updated = currentSong.song.toggleLike()
                                update(updated)
                                syncUtils.likeSong(updated)
                            }
                            Toast.makeText(
                                context,
                                if (willLike) R.string.action_like else R.string.action_remove_like,
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                    scope.launch {
                        offsetX.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        )
                    }
                },
            ),
    ) {
        if (isDragging) {
            val swipingRight = currentOffset > 0f
            val progress = (abs(currentOffset) / triggerPx).coerceIn(0f, 1f)
            val iconScale = 0.8f + (0.28f * progress)
            val bgColor = if (swipingRight) {
                MaterialTheme.colorScheme.secondaryContainer
            } else if (isLiked) {
                MaterialTheme.colorScheme.surfaceContainerHighest
            } else {
                MaterialTheme.colorScheme.errorContainer
            }
            val fgColor = if (swipingRight) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else if (isLiked) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onErrorContainer
            }
            val iconRes = when {
                swipingRight -> R.drawable.playlist_play
                isLiked -> R.drawable.favorite_border
                else -> R.drawable.favorite
            }
            val labelRes = when {
                swipingRight -> R.string.play_next
                isLiked -> R.string.action_remove_like
                else -> R.string.action_like
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (swipingRight) Arrangement.Start else Arrangement.End,
                modifier = Modifier
                    .matchParentSize()
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(bgColor.copy(alpha = 0.45f + 0.55f * progress))
                    .padding(horizontal = 18.dp),
            ) {
                if (swipingRight) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = fgColor,
                        modifier = Modifier.size(22.dp).scale(iconScale),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = fgColor,
                    )
                } else {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = fgColor,
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = fgColor,
                        modifier = Modifier.size(22.dp).scale(iconScale),
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .background(if (isDragging) dragSurfaceColor else Color.Transparent),
            content = content,
        )
    }
}
