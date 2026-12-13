/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.j.m3play.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.j.m3play.ui.screens.Screens
import com.kyant.backdrop.Backdrop

private data class ExpressiveFabAction(
    val title: String,
    val icon: ImageVector,
    val badgeContainer: Color,
    val badgeContent: Color,
    val onClick: () -> Unit,
)

@Composable
fun FloatingNavigationToolbar(
    items: List<Screens>,
    slim: Boolean = false,
    pureBlack: Boolean,
    modifier: Modifier = Modifier,
    backdrop: Backdrop,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    isSelected: (Screens) -> Boolean,
    onItemClick: (Screens, Boolean) -> Unit,
    onIdentifyClick: () -> Unit,
    onMoodClick: () -> Unit,
    onShuffleClick: () -> Unit,
) {
    @Suppress("UNUSED_VARIABLE")
    val unusedBackdrop = backdrop

    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    var fabMenuExpanded by rememberSaveable { mutableStateOf(false) }

    val barHeight = if (slim) 56.dp else 64.dp
    val fabSize = if (slim) 50.dp else 56.dp
    val barPadding = if (slim) 5.dp else 6.dp
    val islandGap = if (slim) 8.dp else 10.dp

    val pillContainerColor = if (pureBlack) {
        Color(0xFF101013)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }

    val pillRimBrush = if (pureBlack) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.20f),
                Color.White.copy(alpha = 0.06f),
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.16f),
            )
        )
    }

    val pillTopSheen = if (pureBlack) {
        Brush.verticalGradient(
            listOf(
                accentColor.copy(alpha = 0.08f),
                Color.Transparent,
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
                Color.Transparent,
            )
        )
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(islandGap, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Primary Material 3 Expressive Floating Pill Dock
        Surface(
            shape = CircleShape,
            color = pillContainerColor,
            shadowElevation = if (pureBlack) 2.dp else 6.dp,
            tonalElevation = if (pureBlack) 0.dp else 3.dp,
            modifier = Modifier
                .widthIn(max = 420.dp)
                .height(barHeight)
                .border(BorderStroke(1.dp, pillRimBrush), CircleShape),
        ) {
            Row(
                modifier = Modifier
                    .background(pillTopSheen)
                    .padding(horizontal = barPadding + 2.dp, vertical = barPadding),
                horizontalArrangement = Arrangement.spacedBy(if (slim) 4.dp else 6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEach { screen ->
                    val selected = isSelected(screen)
                    ExpressiveNavigationPillItem(
                        screen = screen,
                        selected = selected,
                        pureBlack = pureBlack,
                        slim = slim,
                        accentColor = accentColor,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (fabMenuExpanded) fabMenuExpanded = false
                            onItemClick(screen, selected)
                        },
                    )
                }
            }
        }

        // Companion Material 3 Expressive Morphing FAB + Staggered Floating Action Menu
        Box(contentAlignment = Alignment.Center) {
            val fabCornerRadius by animateDpAsState(
                targetValue = if (fabMenuExpanded) fabSize / 2 else 20.dp,
                animationSpec = spring(
                    dampingRatio = 0.72f,
                    stiffness = 420f,
                ),
                label = "expressive_fab_corner",
            )
            val fabShape = RoundedCornerShape(fabCornerRadius)

            val fabContainerColor by animateColorAsState(
                targetValue = when {
                    fabMenuExpanded -> MaterialTheme.colorScheme.primary
                    pureBlack -> Color(0xFF16161A)
                    else -> MaterialTheme.colorScheme.tertiaryContainer
                },
                animationSpec = tween(durationMillis = 220),
                label = "expressive_fab_container",
            )
            val fabContentColor by animateColorAsState(
                targetValue = when {
                    fabMenuExpanded -> MaterialTheme.colorScheme.onPrimary
                    pureBlack -> Color.White
                    else -> MaterialTheme.colorScheme.onTertiaryContainer
                },
                animationSpec = tween(durationMillis = 220),
                label = "expressive_fab_content",
            )

            val fabInteraction = remember { MutableInteractionSource() }
            val fabPressed by fabInteraction.collectIsPressedAsState()
            val fabScale by animateFloatAsState(
                targetValue = if (fabPressed) 0.90f else 1f,
                animationSpec = spring(
                    dampingRatio = 0.65f,
                    stiffness = 480f,
                ),
                label = "expressive_fab_scale",
            )

            val iconRotation by animateFloatAsState(
                targetValue = if (fabMenuExpanded) 90f else 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
                label = "expressive_fab_rotation",
            )

            Surface(
                shape = fabShape,
                color = fabContainerColor,
                contentColor = fabContentColor,
                shadowElevation = if (pureBlack) 2.dp else 6.dp,
                tonalElevation = if (pureBlack) 0.dp else 4.dp,
                modifier = Modifier
                    .size(fabSize)
                    .scale(fabScale)
                    .border(
                        BorderStroke(
                            1.dp,
                            if (pureBlack) Color.White.copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                        ),
                        fabShape
                    )
                    .clip(fabShape)
                    .clickable(
                        interactionSource = fabInteraction,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            fabMenuExpanded = !fabMenuExpanded
                        },
                    ),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = if (fabMenuExpanded) Icons.Rounded.Close else Icons.Rounded.MoreVert,
                        contentDescription = "Quick Actions",
                        modifier = Modifier
                            .size(24.dp)
                            .rotate(iconRotation),
                    )
                }
            }

            if (fabMenuExpanded) {
                val popupOffsetY = -with(density) { (fabSize + 12.dp).roundToPx() }
                val actions = listOf(
                    ExpressiveFabAction(
                        title = "Identify Music",
                        icon = Icons.Rounded.Search,
                        badgeContainer = MaterialTheme.colorScheme.primaryContainer,
                        badgeContent = MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = {
                            fabMenuExpanded = false
                            onIdentifyClick()
                        },
                    ),
                    ExpressiveFabAction(
                        title = "Mood & Genres",
                        icon = Icons.Rounded.List,
                        badgeContainer = MaterialTheme.colorScheme.secondaryContainer,
                        badgeContent = MaterialTheme.colorScheme.onSecondaryContainer,
                        onClick = {
                            fabMenuExpanded = false
                            onMoodClick()
                        },
                    ),
                    ExpressiveFabAction(
                        title = "Shuffle",
                        icon = Icons.Rounded.PlayArrow,
                        badgeContainer = MaterialTheme.colorScheme.tertiaryContainer,
                        badgeContent = MaterialTheme.colorScheme.onTertiaryContainer,
                        onClick = {
                            fabMenuExpanded = false
                            onShuffleClick()
                        },
                    ),
                )

                Popup(
                    alignment = Alignment.BottomEnd,
                    offset = IntOffset(x = 0, y = popupOffsetY),
                    onDismissRequest = { fabMenuExpanded = false },
                    properties = PopupProperties(focusable = true),
                ) {
                    var menuVisible by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { menuVisible = true }

                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(bottom = 2.dp),
                    ) {
                        actions.forEachIndexed { index, action ->
                            val reverseDelay = (actions.size - 1 - index) * 35
                            AnimatedVisibility(
                                visible = menuVisible,
                                enter = fadeIn(animationSpec = tween(180, delayMillis = reverseDelay)) +
                                    scaleIn(
                                        initialScale = 0.82f,
                                        transformOrigin = TransformOrigin(1f, 1f),
                                        animationSpec = spring(
                                            dampingRatio = 0.72f,
                                            stiffness = 420f,
                                        ),
                                    ) +
                                    slideInVertically(
                                        initialOffsetY = { it / 2 },
                                        animationSpec = spring(
                                            dampingRatio = 0.75f,
                                            stiffness = 400f,
                                        ),
                                    ),
                                exit = fadeOut(animationSpec = tween(120)) + scaleOut(targetScale = 0.85f),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (pureBlack) Color(0xFF141418) else MaterialTheme.colorScheme.surfaceContainerHighest,
                                    shadowElevation = 8.dp,
                                    tonalElevation = 6.dp,
                                    modifier = Modifier
                                        .border(
                                            BorderStroke(
                                                1.dp,
                                                if (pureBlack) Color.White.copy(alpha = 0.16f)
                                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)
                                            ),
                                            CircleShape
                                        )
                                        .clip(CircleShape)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            action.onClick()
                                        },
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.padding(start = 8.dp, end = 16.dp, top = 7.dp, bottom = 7.dp),
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(action.badgeContainer),
                                        ) {
                                            Icon(
                                                imageVector = action.icon,
                                                contentDescription = null,
                                                tint = action.badgeContent,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        Text(
                                            text = action.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (pureBlack) Color.White else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpressiveNavigationPillItem(
    screen: Screens,
    selected: Boolean,
    pureBlack: Boolean,
    slim: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
) {
    val pillShape = CircleShape
    val itemHeight = if (slim) 44.dp else 50.dp

    val containerColor by animateColorAsState(
        targetValue = when {
            selected && pureBlack -> accentColor.copy(alpha = 0.22f)
            selected -> MaterialTheme.colorScheme.secondaryContainer
            else -> Color.Transparent
        },
        animationSpec = spring(
            dampingRatio = 0.82f,
            stiffness = 420f,
        ),
        label = "expressive_nav_item_bg",
    )

    val contentColor by animateColorAsState(
        targetValue = when {
            selected && pureBlack -> Color.White
            selected -> MaterialTheme.colorScheme.onSecondaryContainer
            pureBlack -> Color.White.copy(alpha = 0.72f)
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(durationMillis = 200),
        label = "expressive_nav_item_fg",
    )

    val selectionBorderColor by animateColorAsState(
        targetValue = when {
            selected && pureBlack -> accentColor.copy(alpha = 0.50f)
            selected -> MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.12f)
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 200),
        label = "expressive_nav_item_border",
    )

    val iconPopScale by animateFloatAsState(
        targetValue = if (selected) 1.07f else 1.0f,
        animationSpec = spring(
            dampingRatio = 0.58f,
            stiffness = 420f,
        ),
        label = "expressive_nav_icon_pop",
    )

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.90f else 1f,
        animationSpec = spring(
            dampingRatio = 0.65f,
            stiffness = 480f,
        ),
        label = "expressive_nav_press_scale",
    )

    val showLabel = selected && !slim

    Row(
        modifier = Modifier
            .height(itemHeight)
            .scale(pressScale)
            .clip(pillShape)
            .background(color = containerColor, shape = pillShape)
            .border(BorderStroke(1.dp, selectionBorderColor), pillShape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Tab,
                onClick = onClick,
            )
            .widthIn(min = itemHeight)
            .padding(horizontal = if (showLabel) 16.dp else 13.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(if (selected) screen.iconIdActive else screen.iconIdInactive),
            contentDescription = stringResource(screen.titleId),
            tint = contentColor,
            modifier = Modifier
                .size(if (slim) 22.dp else 23.dp)
                .scale(iconPopScale),
        )

        AnimatedVisibility(
            visible = showLabel,
            enter = expandHorizontally(
                animationSpec = spring(
                    dampingRatio = 0.74f,
                    stiffness = 380f,
                ),
                expandFrom = Alignment.Start,
            ) + fadeIn(animationSpec = tween(180, delayMillis = 40)),
            exit = shrinkHorizontally(
                animationSpec = spring(
                    dampingRatio = 0.85f,
                    stiffness = 460f,
                ),
                shrinkTowards = Alignment.Start,
            ) + fadeOut(animationSpec = tween(110)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(screen.titleId),
                    color = contentColor,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
