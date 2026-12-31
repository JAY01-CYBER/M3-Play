/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

/*
 * M3Play Data Layer
 *
 * Handles data, network & storage
 * Signature: M3PLAY::DATA::CORE::V1
 */

package com.j.m3play.innertube.models

import kotlinx.serialization.Serializable

@Serializable
data class MusicMultiRowListItemRenderer(
    val title: Runs? = null,
    val secondTitle: Runs? = null,
    val subtitle: Runs? = null,
    val secondSubtitle: Runs? = null,
    val secondarySubtitle: Runs? = null,
    val description: Runs? = null,
    val thumbnail: ThumbnailRenderer? = null,
    val onTap: NavigationEndpoint? = null,
    val navigationEndpoint: NavigationEndpoint? = null,
    val playNavigationEndpoint: NavigationEndpoint? = null,
    val overlay: MusicResponsiveListItemRenderer.Overlay? = null,
    val menu: Menu? = null,
    val subtitleBadges: List<Badges>? = null,
)
