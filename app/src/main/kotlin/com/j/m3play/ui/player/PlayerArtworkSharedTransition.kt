/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 */

package com.j.m3play.ui.player

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.compositionLocalOf

internal const val PLAYER_ALBUM_ART_SHARED_KEY = "player_album_art_shared"

@OptIn(ExperimentalSharedTransitionApi::class)
internal val LocalPlayerArtworkSharedScope = compositionLocalOf<SharedTransitionScope?> { null }

internal val LocalPlayerArtworkAnimatedScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

@OptIn(ExperimentalSharedTransitionApi::class)
internal val PlayerAlbumArtBoundsTransform = BoundsTransform { _, _ ->
    spring(
        stiffness = Spring.StiffnessMediumLow,
        dampingRatio = Spring.DampingRatioNoBouncy,
    )
}

private val HIGH_RES_EQ_WH_REGEX = Regex("=[wh]\\d+-[wh]\\d+.*")
private val HIGH_RES_DASH_WH_REGEX = Regex("-[wh]\\d+-[wh]\\d+.*")
private val HIGH_RES_EQ_S_REGEX = Regex("=s\\d+.*")

internal fun highResArtworkUrl(url: String?): String? =
    url?.replace(HIGH_RES_EQ_WH_REGEX, "=w1080-h1080-l90-rj")
        ?.replace(HIGH_RES_DASH_WH_REGEX, "-w1080-h1080-l90-rj")
        ?.replace(HIGH_RES_EQ_S_REGEX, "=s1080-l90-rj")
