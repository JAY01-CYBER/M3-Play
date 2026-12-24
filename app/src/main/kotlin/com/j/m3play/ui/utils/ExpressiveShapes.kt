/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.j.m3play.ui.utils

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.carousel.CarouselItemDrawInfo
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.rectangle
import com.j.m3play.innertube.models.ArtistItem
import com.j.m3play.innertube.models.YTItem
import kotlin.math.ceil
import kotlin.math.floor

val CarouselItemCornerRadius: Dp = 12.dp
val CarouselItemSpacing: Dp = 5.dp
val CarouselPreferredItemWidth: Dp = 115.dp

private val CarouselArtworkRoundedShape = RoundedCornerShape(CarouselItemCornerRadius)

fun CornerBasedShape.topOnly(): CornerBasedShape =
    copy(bottomStart = CornerSize(0.dp), bottomEnd = CornerSize(0.dp))

@Composable
fun segmentedGroupShape(
    isFirst: Boolean,
    isLast: Boolean,
    pressed: Boolean,
    outer: Dp = 20.dp,
    inner: Dp = 5.dp,
): Shape {
    val spec = MaterialTheme.motionScheme.fastSpatialSpec<Dp>()
    val top by animateDpAsState(if (isFirst || pressed) outer else inner, spec, label = "segmentTop")
    val bottom by animateDpAsState(if (isLast || pressed) outer else inner, spec, label = "segmentBottom")
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

private val artistArtworkPolygons =
    listOf(
        MaterialShapes.Sunny,
        MaterialShapes.Cookie4Sided,
        MaterialShapes.Cookie6Sided,
        MaterialShapes.Cookie7Sided,
        MaterialShapes.Cookie9Sided,
        MaterialShapes.Cookie12Sided,
        MaterialShapes.Clover8Leaf,
        MaterialShapes.Puffy,
        MaterialShapes.Bun,
    )

private val artistArtworkShapeCache = arrayOfNulls<Shape>(artistArtworkPolygons.size * 8)

@Composable
fun artistArtworkShape(seed: String): Shape {
    val hash = seed.hashCode() and Int.MAX_VALUE
    val polygonIndex = hash % artistArtworkPolygons.size
    val rotationStep = (hash / artistArtworkPolygons.size) % 8
    val cacheIndex = polygonIndex * 8 + rotationStep
    return artistArtworkShapeCache[cacheIndex] ?: run {
        val polygon = artistArtworkPolygons[polygonIndex]
        val sourcePath = polygon.toPath(startAngle = rotationStep * 45)
        FittedPolygonShape(Path().apply { addPath(sourcePath) }.settled()).also {
            artistArtworkShapeCache[cacheIndex] = it
        }
    }
}

private val polygonShapeLock = Any()
private val polygonShapeCache = mutableMapOf<Pair<RoundedPolygon, Int>, Shape>()

@Composable
fun RoundedPolygon.toPolygonShape(startAngle: Int = 0): Shape {
    val key = this to startAngle
    synchronized(polygonShapeLock) { polygonShapeCache[key] }?.let { return it }
    val sourcePath = toPath(startAngle = startAngle)
    val shape = FittedPolygonShape(Path().apply { addPath(sourcePath) }.settled())
    synchronized(polygonShapeLock) {
        if (polygonShapeCache.size < 64) polygonShapeCache[key] = shape
    }
    return shape
}

internal fun Path.settled(): Path = apply { getBounds() }

internal class FittedPolygonShape(
    private val sourcePath: Path,
) : Shape {
    private val sourceBounds = sourcePath.getBounds()

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = Path().apply { addPath(sourcePath) }
        if (sourceBounds.width > 0f && sourceBounds.height > 0f && size.width > 0f && size.height > 0f) {
            val scale = minOf(size.width / sourceBounds.width, size.height / sourceBounds.height)
            path.translate(-sourceBounds.center)
            path.transform(Matrix().apply { scale(scale, scale) })
            path.translate(Offset(size.width / 2f, size.height / 2f))
        }
        return Outline.Generic(path.settled())
    }
}

@Composable
fun currentSongArtworkShape(): Shape = MaterialShapes.Cookie9Sided.toPolygonShape()

@Composable
fun animatedCurrentSongArtworkShape(
    isCurrent: Boolean,
    inactiveShape: Shape,
): Shape {
    val initialCurrent = remember { isCurrent }
    var hasBeenCurrent by remember { mutableStateOf(initialCurrent) }
    if (isCurrent) hasBeenCurrent = true
    if (!hasBeenCurrent) return inactiveShape

    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val progressState = remember { Animatable(if (initialCurrent) 1f else 0f) }
    LaunchedEffect(isCurrent, spec) {
        val target = if (isCurrent) 1f else 0f
        if (progressState.value != target) {
            progressState.animateTo(target, spec)
        }
    }

    val progress = progressState.value
    if (progress <= 0f) return inactiveShape
    val currentShape = currentSongArtworkShape()
    if (progress >= 1f) return currentShape

    return remember(progress, inactiveShape, currentShape) {
        object : Shape {
            override fun createOutline(
                size: Size,
                layoutDirection: LayoutDirection,
                density: Density,
            ): Outline {
                if (progress <= 0f || size.minDimension <= 0f) {
                    return inactiveShape.createOutline(size, layoutDirection, density)
                }
                if (progress >= 1f) return currentShape.createOutline(size, layoutDirection, density)
                val inactiveOutline = inactiveShape.createOutline(size, layoutDirection, density)
                val radius = (inactiveOutline as? Outline.Rounded)?.roundRect?.topLeftCornerRadius?.x ?: 0f
                val morph = Morph(
                    RoundedPolygon
                        .rectangle(
                            rounding = CornerRounding((radius * 2f / size.minDimension).coerceIn(0f, 1f)),
                        )
                        .normalized(),
                    MaterialShapes.Cookie9Sided,
                )
                return Outline.Generic(
                    morph.toPath(progress)
                        .apply { transform(Matrix().apply { scale(size.width, size.height) }) }
                        .settled(),
                )
            }
        }
    }
}

@Composable
fun carouselArtworkShape(item: YTItem): Shape =
    if (item is ArtistItem) artistArtworkShape(item.id) else CarouselArtworkRoundedShape

fun Modifier.carouselCaption(info: CarouselItemDrawInfo?): Modifier =
    if (info == null) {
        this
    } else {
        layout { measurable, constraints ->
            val caption = computeCarouselCaptionLayout(info.maskRect, constraints.maxWidth)
            val placeable = measurable.measure(
                constraints.copy(minWidth = caption.width, maxWidth = caption.width),
            )
            layout(constraints.maxWidth, placeable.height) {
                placeable.placeWithLayer(caption.left, 0) { alpha = caption.alpha }
            }
        }
    }

private data class CarouselCaptionLayout(
    val left: Int,
    val width: Int,
    val alpha: Float,
)

private fun computeCarouselCaptionLayout(
    mask: Rect,
    itemWidth: Int,
): CarouselCaptionLayout {
    val left = ceil(mask.left).toInt().coerceIn(0, itemWidth)
    val right = floor(mask.right).toInt().coerceIn(left, itemWidth)
    val visibleWidth = right - left
    val minimumWidth = itemWidth / 2
    val alpha = if (itemWidth > 0) ((visibleWidth.toFloat() / itemWidth - 0.5f) * 2f).coerceIn(0f, 1f) else 0f
    return CarouselCaptionLayout(left, maxOf(visibleWidth, minimumWidth), alpha)
}

@Composable
fun scrollMorphCarouselShape(
    info: CarouselItemDrawInfo,
    isArtist: Boolean,
    isActive: Boolean,
): Shape {
    val startPolygon = remember(isArtist) {
        if (isArtist) MaterialShapes.Cookie9Sided else MaterialShapes.Clover8Leaf
    }
    val endPolygon = remember(isArtist, isActive) {
        when {
            isActive -> MaterialShapes.Cookie9Sided
            isArtist -> RoundedPolygon.rectangle(rounding = CornerRounding(1f)).normalized()
            else -> RoundedPolygon.rectangle(rounding = CornerRounding(0.24f)).normalized()
        }
    }
    val morph = remember(startPolygon, endPolygon) {
        Morph(startPolygon, endPolygon)
    }
    return remember(info, morph) {
        object : Shape {
            override fun createOutline(
                size: Size,
                layoutDirection: LayoutDirection,
                density: Density,
            ): Outline {
                if (size.width <= 0f || size.height <= 0f) {
                    return Outline.Rectangle(Rect(Offset.Zero, size))
                }
                val range = (info.maxSize - info.minSize).coerceAtLeast(1f)
                val expand = ((info.size - info.minSize) / range).coerceIn(0f, 1f)
                val smoothProgress = expand * expand * (3f - 2f * expand)
                val path = morph.toPath(smoothProgress)
                    .apply { transform(Matrix().apply { scale(size.width, size.height) }) }
                    .settled()
                return Outline.Generic(path)
            }
        }
    }
}

