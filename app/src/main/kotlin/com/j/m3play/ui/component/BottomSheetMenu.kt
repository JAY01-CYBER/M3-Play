/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

/*
 * M3Play Component Module
 *
 * Reusable UI building block
 * Signature: M3PLAY::COMPONENT::V1
 */

package com.j.m3play.ui.component

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.j.m3play.ui.theme.LocalBlurEnabled
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeSourceSelection
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import kotlinx.coroutines.launch

val LocalMenuState = compositionLocalOf { MenuState() }

@Stable
class MenuState(
    isVisible: Boolean = false,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    var isVisible by mutableStateOf(isVisible)
    var content by mutableStateOf(content)

    @OptIn(ExperimentalMaterial3Api::class)
    fun show(content: @Composable ColumnScope.() -> Unit) {
        isVisible = true
        this.content = content
    }

    @OptIn(ExperimentalMaterial3Api::class)
    fun dismiss() {
        isVisible = false
    }
}

@Composable
fun BottomSheetMenu(
    modifier: Modifier = Modifier,
    state: MenuState,
    background: Color = MaterialTheme.colorScheme.surface,
    hazeState: HazeState? = null,
) {
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val blurEnabled = LocalBlurEnabled.current && hazeState != null
    val isDarkGlass = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    val sheetOffsetY = remember { Animatable(0f) }
    val dismissThresholdPx = with(density) { 110.dp.toPx() }

    LaunchedEffect(state.isVisible) {
        if (state.isVisible) {
            sheetOffsetY.snapTo(0f)
            focusManager.clearFocus()
        }
    }

    // Subtle scrim that fades smoothly without dimming the display on close
    AnimatedVisibility(
        visible = state.isVisible,
        enter = fadeIn(animationSpec = tween(200)),
        exit = fadeOut(animationSpec = tween(160)),
    ) {
        BackHandler {
            state.dismiss()
        }

        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (isDarkGlass) 0.36f else 0.14f))
                .pointerInput(Unit) {
                    detectTapGestures {
                        state.dismiss()
                    }
                }
        )
    }

    // Frosted Glass Bottom Sheet container (slide-only exit prevents alpha-dimming flash)
    AnimatedVisibility(
        visible = state.isVisible,
        enter = slideInVertically(
            initialOffsetY = { it },
            animationSpec = tween(260, easing = FastOutSlowInEasing)
        ),
        exit = slideOutVertically(
            targetOffsetY = { it },
            animationSpec = tween(220, easing = FastOutSlowInEasing)
        ),
        modifier = modifier,
    ) {
        val sheetShape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
        val glassTint = if (isDarkGlass) Color(0xFF17161D) else Color(0xFFFDFBFF)
        val hazeStyle = remember(isDarkGlass) {
            HazeBlurStyle {
                blurRadius(34.dp)
                noiseFactor(0.02f)
                backgroundColor(glassTint)
                colorEffects(
                    listOf(
                        HazeColorEffect.tint(
                            glassTint.copy(alpha = if (isDarkGlass) 0.64f else 0.68f)
                        )
                    )
                )
            }
        }

        // Allow swiping down to dismiss even when inner LazyColumn reaches the top
        val sheetNestedScroll = remember {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (available.y < 0f && sheetOffsetY.value > 0f) {
                        val next = (sheetOffsetY.value + available.y).coerceAtLeast(0f)
                        val consumed = next - sheetOffsetY.value
                        scope.launch { sheetOffsetY.snapTo(next) }
                        return Offset(0f, consumed)
                    }
                    return Offset.Zero
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource
                ): Offset {
                    if (available.y > 0f) {
                        val next = (sheetOffsetY.value + available.y).coerceAtLeast(0f)
                        scope.launch { sheetOffsetY.snapTo(next) }
                        return Offset(0f, available.y)
                    }
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (sheetOffsetY.value > 0f) {
                        if (sheetOffsetY.value > dismissThresholdPx || available.y > 900f) {
                            state.dismiss()
                        } else {
                            sheetOffsetY.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = 600f))
                        }
                        return available
                    }
                    return Velocity.Zero
                }
            }
        }

        val glassBorderBrush = remember(isDarkGlass) {
            Brush.verticalGradient(
                listOf(
                    if (isDarkGlass) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.85f),
                    if (isDarkGlass) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.28f),
                    Color.Transparent
                )
            )
        }

        val baseScheme = MaterialTheme.colorScheme
        val frostedScheme = remember(baseScheme, isDarkGlass, blurEnabled) {
            if (!blurEnabled) {
                baseScheme
            } else {
                baseScheme.copy(
                    surface = Color.Transparent,
                    surfaceContainerLowest = Color.Transparent,
                    surfaceContainerLow = if (isDarkGlass) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.50f),
                    surfaceContainer = if (isDarkGlass) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.56f),
                    surfaceContainerHigh = if (isDarkGlass) Color.White.copy(alpha = 0.13f) else Color.White.copy(alpha = 0.64f),
                    surfaceContainerHighest = if (isDarkGlass) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.70f),
                    surfaceVariant = if (isDarkGlass) Color.White.copy(alpha = 0.11f) else Color.White.copy(alpha = 0.58f),
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
                .padding(top = 64.dp)
                .graphicsLayer {
                    translationY = sheetOffsetY.value
                }
                .clip(sheetShape)
                .then(
                    if (blurEnabled && hazeState != null) {
                        Modifier.hazeBlur(
                            input = HazeInput.Sources(
                                state = hazeState,
                                selection = HazeSourceSelection.Behind,
                            ),
                            style = hazeStyle,
                            performanceMode = HazePerformanceMode.Default,
                        )
                    } else {
                        Modifier.background(background)
                    }
                )
                .border(width = 1.dp, brush = glassBorderBrush, shape = sheetShape)
                .nestedScroll(sheetNestedScroll)
                .imePadding()
        ) {
            // Drag Handle Zone
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                scope.launch {
                                    if (sheetOffsetY.value > dismissThresholdPx) {
                                        state.dismiss()
                                    } else {
                                        sheetOffsetY.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = 600f))
                                    }
                                }
                            },
                            onDragCancel = {
                                scope.launch {
                                    sheetOffsetY.animateTo(0f, spring())
                                }
                            }
                        ) { change, dragAmount ->
                            change.consume()
                            val next = (sheetOffsetY.value + dragAmount).coerceAtLeast(0f)
                            scope.launch { sheetOffsetY.snapTo(next) }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .padding(vertical = 14.dp)
                        .size(width = 40.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f))
                )
            }

            MaterialTheme(colorScheme = frostedScheme) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp)
                ) {
                    state.content(this)
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }
}
