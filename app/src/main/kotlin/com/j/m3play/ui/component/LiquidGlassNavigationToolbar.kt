/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * Floating Liquid Glass navigation. The rendering pipeline follows Kyant0's
 * LiquidBottomTabs (Backdrop + combined tab backdrop + refractive selection),
 * with Glossy's damped drag/press interaction and Exterless-inspired rim glare.
 */
package com.j.m3play.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.j.m3play.ui.screens.Screens
import com.j.m3play.ui.theme.LocalBlurEnabled
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private data class LiquidMoreMenuItem(
    val title: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

@Composable
fun LiquidGlassNavigationToolbar(
    items: List<Screens>,
    pureBlack: Boolean,
    modifier: Modifier = Modifier,
    backdrop: Backdrop,
    isSelected: (Screens) -> Boolean,
    onItemClick: (Screens, Boolean) -> Unit,
    onIdentifyClick: () -> Unit,
    onMoodClick: () -> Unit,
    onShuffleClick: () -> Unit,
) {
    if (items.isEmpty()) return

    val blurEnabled = LocalBlurEnabled.current
    val dark = pureBlack || MaterialTheme.colorScheme.surface.luminanceCompat() < 0.5f
    val labelColor = if (dark) Color.White.copy(alpha = 0.92f) else Color(0xFF20242C)
    val accent = MaterialTheme.colorScheme.primary
    var menuExpanded by rememberSaveable { mutableStateOf(false) }
    val selectedIndex = items.indexOfFirst(isSelected).let { if (it < 0) 0 else it }
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val tabsBackdrop = rememberLayerBackdrop()
    val combinedBackdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop)
    val glassLayer = rememberGraphicsLayer()
    val barInteraction = rememberGlassInteraction()
    val barHeight = 64.dp
    val barInset = 6.dp
    val capsule = RoundedCornerShape(percent = 50)
    val blobShape = RoundedCornerShape(percent = 50)
    val selection = remember(items.size) { Animatable(selectedIndex.toFloat()) }
    val press = remember { Animatable(0f) }
    var dragging by remember { mutableStateOf(false) }
    var lastHapticTab by remember { mutableIntStateOf(selectedIndex) }

    LaunchedEffect(selectedIndex) {
        if (!dragging && selectedIndex >= 0) {
            lastHapticTab = selectedIndex
            selection.animateTo(selectedIndex.toFloat(), spring(dampingRatio = 0.72f, stiffness = 1000f))
        }
    }

    val moreItems = remember(onIdentifyClick, onMoodClick, onShuffleClick) {
        listOf(
            LiquidMoreMenuItem("Identify Music", Icons.Rounded.Search, onIdentifyClick),
            LiquidMoreMenuItem("Mood & Genres", Icons.Rounded.List, onMoodClick),
            LiquidMoreMenuItem("Shuffle", Icons.Rounded.PlayArrow, onShuffleClick),
        )
    }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        // Transparent outside-tap dismiss overlay when the Liquid Glass More menu is open
        if (menuExpanded) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { menuExpanded = false }
                    )
            )
        }

        // Frosted Liquid Glass popup menu with real backdrop blur + swipe-to-select
        AnimatedVisibility(
            visible = menuExpanded,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = barHeight + 12.dp),
            enter = fadeIn(tween(180)) + scaleIn(
                initialScale = 0.86f,
                transformOrigin = TransformOrigin(0.88f, 1f),
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 720f)
            ),
            exit = fadeOut(tween(140)) + scaleOut(
                targetScale = 0.90f,
                transformOrigin = TransformOrigin(0.88f, 1f),
                animationSpec = tween(140)
            ),
        ) {
            val menuShape = RoundedCornerShape(24.dp)
            val menuItemHeight = 48.dp
            val menuPadding = 6.dp
            val menuSelection = remember { Animatable(0f) }
            val menuPress = remember { Animatable(0f) }
            var menuDragging by remember { mutableStateOf(false) }
            var lastMenuHaptic by remember { mutableIntStateOf(0) }

            Box(
                modifier = Modifier
                    .width(214.dp)
                    .clip(menuShape)
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { menuShape },
                        effects = {
                            vibrancy()
                            colorControls(brightness = 0.04f, contrast = 1.04f, saturation = 1.45f)
                            if (blurEnabled) {
                                blur(22.dp.toPx())
                                lens(10.dp.toPx(), 16.dp.toPx(), chromaticAberration = true)
                            }
                        },
                        highlight = { Highlight.Default.copy(alpha = 0.62f) },
                        shadow = { Shadow(radius = 12.dp, alpha = 0.30f) },
                        innerShadow = { InnerShadow(radius = 6.dp, alpha = 0.14f) },
                        onDrawSurface = {
                            drawRect(
                                if (dark) Color.Black.copy(alpha = 0.38f)
                                else Color.White.copy(alpha = 0.54f)
                            )
                            drawRect(Color.White.copy(alpha = 0.06f))
                        },
                    )
                    .exterlessGlassRim(dark = dark, radius = 24.dp, strength = 1f)
                    .pointerInput(moreItems.size) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                menuDragging = true
                                val itemPx = with(density) { menuItemHeight.toPx() }
                                val padPx = with(density) { menuPadding.toPx() }
                                val startIdx = ((offset.y - padPx) / itemPx)
                                    .toInt()
                                    .coerceIn(0, moreItems.lastIndex)
                                lastMenuHaptic = startIdx
                                scope.launch {
                                    menuSelection.snapTo(startIdx.toFloat())
                                    menuPress.animateTo(1f, spring(dampingRatio = 0.58f, stiffness = 900f))
                                }
                            },
                            onDragEnd = {
                                val target = menuSelection.value.roundToInt().coerceIn(0, moreItems.lastIndex)
                                menuDragging = false
                                scope.launch {
                                    menuSelection.animateTo(target.toFloat(), spring(dampingRatio = 0.65f, stiffness = 950f))
                                    menuPress.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 750f))
                                }
                                menuExpanded = false
                                moreItems[target].onClick()
                            },
                            onDragCancel = {
                                menuDragging = false
                                scope.launch { menuPress.animateTo(0f, spring()) }
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                val itemPx = with(density) { menuItemHeight.toPx() }
                                val next = (menuSelection.value + amount.y / itemPx)
                                    .coerceIn(0f, moreItems.lastIndex.toFloat())
                                val hovered = next.roundToInt().coerceIn(0, moreItems.lastIndex)
                                if (hovered != lastMenuHaptic) {
                                    lastMenuHaptic = hovered
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                scope.launch { menuSelection.snapTo(next) }
                            }
                        )
                    }
                    .padding(menuPadding)
            ) {
                // Sliding Liquid Glass highlight pill for menu swipe-to-select
                val highlightAlpha by animateFloatAsState(
                    targetValue = if (menuDragging) 1f else 0f,
                    animationSpec = tween(140),
                    label = "menu_drag_pill_alpha"
                )
                if (highlightAlpha > 0.01f) {
                    val itemHeightPx = with(density) { menuItemHeight.toPx() }
                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                translationY = menuSelection.value * itemHeightPx
                                scaleX = 1f + menuPress.value * 0.03f
                                alpha = highlightAlpha
                            }
                            .fillMaxWidth()
                            .height(menuItemHeight)
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                if (dark) Color.White.copy(alpha = 0.14f)
                                else accent.copy(alpha = 0.16f)
                            )
                    )
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    moreItems.forEachIndexed { idx, item ->
                        val hovered = menuDragging && menuSelection.value.roundToInt() == idx
                        val itemTint = if (hovered) accent else labelColor
                        val rowScale by animateFloatAsState(
                            targetValue = if (hovered) 1.03f else 1f,
                            animationSpec = spring(dampingRatio = 0.55f, stiffness = 700f),
                            label = "menu_item_scale_$idx"
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(menuItemHeight)
                                .graphicsLayer {
                                    scaleX = rowScale
                                    scaleY = rowScale
                                }
                                .clip(RoundedCornerShape(18.dp))
                                .clickable {
                                    menuExpanded = false
                                    item.onClick()
                                }
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.title,
                                tint = itemTint,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = item.title,
                                color = itemTint,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (hovered) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Main Liquid Glass Navigation Bar + Detached More Button
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .height(barHeight)
                    .clip(capsule)
                    .drawInteractiveGlass(
                        isDark = dark,
                        backdrop = backdrop,
                        layer = glassLayer,
                        luminanceAnimation = 0.5f,
                        shape = capsule,
                        interaction = barInteraction,
                    )
                    .pointerInput(items.size) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                dragging = true
                                val insetPx = with(density) { barInset.toPx() }
                                val usableWidth = (size.width.toFloat() - insetPx * 2f).coerceAtLeast(1f)
                                val segment = usableWidth / items.size
                                val touchIdx = ((offset.x - insetPx) / segment)
                                    .toInt()
                                    .coerceIn(0, items.lastIndex)
                                lastHapticTab = touchIdx
                                scope.launch {
                                    press.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 900f))
                                }
                            },
                            onDragEnd = {
                                val target = selection.value.roundToInt().coerceIn(0, items.lastIndex)
                                dragging = false
                                scope.launch {
                                    selection.animateTo(target.toFloat(), spring(dampingRatio = 0.62f, stiffness = 1000f))
                                    press.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 700f))
                                }
                                onItemClick(items[target], isSelected(items[target]))
                            },
                            onDragCancel = {
                                dragging = false
                                scope.launch {
                                    selection.animateTo(selectedIndex.toFloat(), spring())
                                    press.animateTo(0f, spring())
                                }
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                val insetPx = with(density) { barInset.toPx() }
                                val usableWidth = (size.width.toFloat() - insetPx * 2f).coerceAtLeast(1f)
                                val segment = usableWidth / items.size
                                val rawNext = selection.value + amount.x / segment
                                // Subtle rubber-band resistance at the edges
                                val clampedNext = when {
                                    rawNext < 0f -> (rawNext * 0.25f).coerceAtLeast(-0.18f)
                                    rawNext > items.lastIndex.toFloat() ->
                                        items.lastIndex + ((rawNext - items.lastIndex) * 0.25f).coerceAtMost(0.18f)
                                    else -> rawNext
                                }
                                val hoveredTab = clampedNext.roundToInt().coerceIn(0, items.lastIndex)
                                if (hoveredTab != lastHapticTab) {
                                    lastHapticTab = hoveredTab
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                scope.launch { selection.snapTo(clampedNext) }
                            },
                        )
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                val segmentWidth = (maxWidth - barInset * 2) / items.size
                val segmentWidthPx = with(density) { segmentWidth.toPx() }

                // Capture capsule as a layer, then combine with live page backdrop for the moving lens
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(0f)
                        .layerBackdrop(tabsBackdrop)
                        .drawBackdrop(
                            backdrop = backdrop,
                            shape = { capsule },
                            effects = { vibrancy(); if (blurEnabled) blur(8.dp.toPx()) },
                        )
                        .padding(horizontal = barInset, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items.forEach { screen ->
                        LiquidNavigationTabContent(screen, false, labelColor, Modifier.weight(1f))
                    }
                }

                // Refractive selected liquid glass lens
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = selection.value * segmentWidthPx + with(density) { barInset.toPx() }
                            scaleX = 1f + press.value * 0.18f
                            scaleY = 1f + press.value * 0.12f
                        }
                        .width(segmentWidth)
                        .height(56.dp)
                        .drawBackdrop(
                            backdrop = combinedBackdrop,
                            shape = { blobShape },
                            effects = {
                                vibrancy()
                                colorControls(brightness = 0.05f, contrast = 1f, saturation = 1.5f)
                                if (blurEnabled) {
                                    blur(8.dp.toPx())
                                    lens(10.dp.toPx() * press.value, 14.dp.toPx() * press.value, chromaticAberration = true)
                                }
                            },
                            highlight = { Highlight.Default.copy(alpha = 0.6f) },
                            shadow = { Shadow(radius = 4.dp, alpha = 0.4f) },
                            innerShadow = { InnerShadow(radius = 8.dp * press.value, alpha = press.value) },
                            onDrawSurface = {
                                val darken = if (dark) 0.22f else 0.08f
                                drawRect(Color.Black.copy(alpha = darken))
                            },
                        ),
                )

                val visualActiveIndex = if (dragging) {
                    selection.value.roundToInt().coerceIn(0, items.lastIndex)
                } else {
                    selectedIndex
                }

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = barInset, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items.forEachIndexed { index, screen ->
                        val active = index == visualActiveIndex
                        val color = if (active) accent else labelColor
                        val interaction = remember(screen) { MutableInteractionSource() }
                        val pressed by interaction.collectIsPressedAsState()
                        val scale by animateFloatAsState(
                            targetValue = when {
                                pressed -> 0.92f
                                dragging && active -> 1.09f
                                active -> 1.035f
                                else -> 1f
                            },
                            animationSpec = spring(dampingRatio = 0.48f, stiffness = 560f),
                            label = "glossyM3TabPress$index",
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .graphicsLayer { scaleX = scale; scaleY = scale }
                                .clickable(interactionSource = interaction, indication = null, role = Role.Tab) {
                                    scope.launch {
                                        selection.animateTo(index.toFloat(), spring(dampingRatio = 0.62f, stiffness = 1000f))
                                    }
                                    onItemClick(screen, isSelected(screen))
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            LiquidNavigationTabContent(screen, active, color)
                        }
                    }
                }
            }

            // Detached round Liquid Glass More button
            val moreInteraction = remember { MutableInteractionSource() }
            val morePressed by moreInteraction.collectIsPressedAsState()
            val moreScale by animateFloatAsState(
                targetValue = if (morePressed) 0.93f else 1f,
                animationSpec = spring(dampingRatio = 0.48f, stiffness = 560f),
                label = "glossyM3MorePress",
            )
            val moreIconRotation by animateFloatAsState(
                targetValue = if (menuExpanded) 90f else 0f,
                animationSpec = spring(dampingRatio = 0.65f, stiffness = 600f),
                label = "glossyM3MoreRotation",
            )
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .graphicsLayer { scaleX = moreScale; scaleY = moreScale }
                    .drawInteractiveGlass(
                        isDark = dark,
                        backdrop = backdrop,
                        layer = glassLayer,
                        luminanceAnimation = 0.5f,
                        shape = CircleShape,
                        interaction = rememberGlassInteraction(),
                    )
                    .clickable(interactionSource = moreInteraction, indication = null, role = Role.Button) {
                        menuExpanded = !menuExpanded
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (menuExpanded) Icons.Rounded.Close else Icons.Rounded.MoreVert,
                    contentDescription = "More",
                    modifier = Modifier
                        .size(25.dp)
                        .rotate(moreIconRotation),
                    tint = if (menuExpanded) accent else labelColor
                )
            }
        }
    }
}

@Composable
private fun LiquidNavigationTabContent(
    screen: Screens,
    selected: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Icon(
            painter = painterResource(if (selected) screen.iconIdActive else screen.iconIdInactive),
            contentDescription = stringResource(screen.titleId),
            modifier = Modifier.size(24.dp),
            tint = color,
        )
        Text(
            text = stringResource(screen.titleId),
            style = MaterialTheme.typography.bodySmall,
            color = color,
            maxLines = 1,
        )
    }
}

/** Exterless-inspired directional glare: bright upper lip, muted side and lower rim. */
private fun Modifier.exterlessGlassRim(
    dark: Boolean,
    radius: androidx.compose.ui.unit.Dp,
    strength: Float,
): Modifier = drawWithCache {
    val top = Color.White.copy(alpha = (if (dark) 0.52f else 0.78f) * strength)
    val mid = Color.White.copy(alpha = (if (dark) 0.08f else 0.18f) * strength)
    val bottom = (if (dark) Color.Black else Color(0xFF526070)).copy(alpha = (if (dark) 0.28f else 0.16f) * strength)
    val vertical = Brush.verticalGradient(listOf(top, mid, Color.Transparent, bottom), 0f, size.height)
    val horizontal = Brush.horizontalGradient(
        listOf(Color.White.copy(alpha = 0.20f * strength), Color.Transparent, Color.Black.copy(alpha = 0.09f * strength)),
        0f,
        size.width,
    )
    val corner = CornerRadius(radius.toPx(), radius.toPx())
    onDrawWithContent {
        drawContent()
        drawRoundRect(vertical, cornerRadius = corner, style = Stroke(width = 1.25.dp.toPx()))
        drawRoundRect(horizontal, cornerRadius = corner, style = Stroke(width = 0.7.dp.toPx()))
        drawRoundRect(
            color = Color.White.copy(alpha = (if (dark) 0.09f else 0.20f) * strength),
            topLeft = androidx.compose.ui.geometry.Offset(1.dp.toPx(), 1.dp.toPx()),
            size = androidx.compose.ui.geometry.Size(
                (size.width - 2.dp.toPx()).coerceAtLeast(0f),
                (size.height - 2.dp.toPx()).coerceAtLeast(0f),
            ),
            cornerRadius = CornerRadius((radius - 1.dp).toPx().coerceAtLeast(0f)),
            style = Stroke(width = 0.55.dp.toPx()),
        )
    }
}

private fun Color.luminanceCompat(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

@Composable
fun AdaptiveFloatingNavigationToolbar(
    items: List<Screens>,
    slim: Boolean,
    pureBlack: Boolean,
    modifier: Modifier = Modifier,
    backdrop: Backdrop,
    accentColor: Color,
    style: com.j.m3play.constants.NavigationBarStyle,
    isSelected: (Screens) -> Boolean,
    onItemClick: (Screens, Boolean) -> Unit,
    onIdentifyClick: () -> Unit,
    onMoodClick: () -> Unit,
    onShuffleClick: () -> Unit,
) {
    when (style) {
        com.j.m3play.constants.NavigationBarStyle.CLASSIC -> FloatingNavigationToolbar(
            items = items,
            slim = slim,
            pureBlack = pureBlack,
            modifier = modifier,
            backdrop = backdrop,
            accentColor = accentColor,
            isSelected = isSelected,
            onItemClick = onItemClick,
            onIdentifyClick = onIdentifyClick,
            onMoodClick = onMoodClick,
            onShuffleClick = onShuffleClick,
        )
        com.j.m3play.constants.NavigationBarStyle.LIQUID_GLASS -> LiquidGlassNavigationToolbar(
            items = items,
            pureBlack = pureBlack,
            modifier = modifier,
            backdrop = backdrop,
            isSelected = isSelected,
            onItemClick = onItemClick,
            onIdentifyClick = onIdentifyClick,
            onMoodClick = onMoodClick,
            onShuffleClick = onShuffleClick,
        )
    }
}
