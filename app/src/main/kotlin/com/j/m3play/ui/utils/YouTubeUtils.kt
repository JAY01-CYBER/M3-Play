/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

/*
 * M3Play Utility Module
 *
 * Internal helper functions
 * Signature: M3PLAY::UTILITY::V1
 */

package com.j.m3play.ui.utils

import kotlin.math.roundToInt

private val GoogleUserContentWhRegex =
    Regex("""^(https://(?:lh3|yt3)\.googleusercontent\.com/.*)=w(\d+)-h(\d+).*""")
private val GoogleUserContentSRegex =
    Regex("""^(https://(?:lh3|yt3)\.googleusercontent\.com/.*)=s(\d+)(.*)$""")
private val GgphtSRegex =
    Regex("""^(https://yt3\.ggpht\.com/.*)=s(\d+)(.*)$""")

fun String.resize(
    width: Int? = null,
    height: Int? = null,
): String {
    if (width == null && height == null) return this

    GoogleUserContentWhRegex.matchEntire(this)?.groupValues?.let { group ->
        val prefix = group[1]
        val origW = group[2].toIntOrNull() ?: return@let
        val origH = group[3].toIntOrNull() ?: return@let
        if (origW <= 0 || origH <= 0) return@let
        val targetW = width ?: ((height!!.toFloat() * origW) / origH).roundToInt().coerceAtLeast(1)
        val targetH = height ?: ((width!!.toFloat() * origH) / origW).roundToInt().coerceAtLeast(1)
        return "$prefix=w$targetW-h$targetH-p-l90-rj"
    }

    GoogleUserContentSRegex.matchEntire(this)?.groupValues?.let { group ->
        val size = width ?: height ?: return this
        return "${group[1]}=s$size${group[3]}"
    }

    GgphtSRegex.matchEntire(this)?.groupValues?.let { group ->
        val size = width ?: height ?: return this
        return "${group[1]}=s$size${group[3]}"
    }

    return this
}
