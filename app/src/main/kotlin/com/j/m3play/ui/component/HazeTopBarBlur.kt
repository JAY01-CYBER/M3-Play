/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

package com.j.m3play.ui.component

import androidx.compose.foundation.background
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.j.m3play.ui.theme.LocalBlurEnabled
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeSourceSelection
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.blur.materials.HazeMaterials
import dev.chrisbanes.haze.hazeSource

@Composable
fun Modifier.hazeTopBarSource(
    hazeState: HazeState?,
    zIndex: Float = 0f,
): Modifier {
    return if (LocalBlurEnabled.current && hazeState != null) {
        this.hazeSource(state = hazeState, zIndex = zIndex)
    } else {
        this
    }
}

@Composable
fun Modifier.hazeTopBarGlass(
    hazeState: HazeState?,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    blurRadius: Dp = 30.dp,
    enabled: Boolean = true,
): Modifier {
    if (!enabled) return this

    val blurActive = LocalBlurEnabled.current && hazeState != null
    return if (blurActive && hazeState != null) {
        val baseStyle = HazeMaterials.thin(containerColor = containerColor)
        val effectiveRadius = blurRadius.coerceAtMost(24.dp)
        val hazeStyle = remember(containerColor, effectiveRadius) {
            baseStyle.then {
                blurRadius(effectiveRadius)
                noiseFactor(0f)
            }
        }
        this.hazeBlur(
            input = HazeInput.Sources(
                state = hazeState,
                selection = HazeSourceSelection.Behind,
            ),
            style = hazeStyle,
            performanceMode = HazePerformanceMode.Performance,
        )
    } else {
        this.background(containerColor.copy(alpha = 0.94f))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun hazeGlassTopBarColors(
    navigationIconContentColor: Color = MaterialTheme.colorScheme.onSurface,
    titleContentColor: Color = MaterialTheme.colorScheme.onSurface,
    actionIconContentColor: Color = MaterialTheme.colorScheme.onSurface,
): TopAppBarColors = TopAppBarDefaults.topAppBarColors(
    containerColor = Color.Transparent,
    scrolledContainerColor = Color.Transparent,
    navigationIconContentColor = navigationIconContentColor,
    titleContentColor = titleContentColor,
    actionIconContentColor = actionIconContentColor,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun hazeGlassCenterTopBarColors(
    navigationIconContentColor: Color = MaterialTheme.colorScheme.onSurface,
    titleContentColor: Color = MaterialTheme.colorScheme.onSurface,
    actionIconContentColor: Color = MaterialTheme.colorScheme.onSurface,
): TopAppBarColors = TopAppBarDefaults.centerAlignedTopAppBarColors(
    containerColor = Color.Transparent,
    scrolledContainerColor = Color.Transparent,
    navigationIconContentColor = navigationIconContentColor,
    titleContentColor = titleContentColor,
    actionIconContentColor = actionIconContentColor,
)
