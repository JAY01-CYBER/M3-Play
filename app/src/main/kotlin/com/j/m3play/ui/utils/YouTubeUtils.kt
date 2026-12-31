/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.ui.utils

import kotlin.math.roundToInt

private val GoogleCdnWhRegex =
    Regex("""^(https://(?:lh\d+|yt\d+)\.(?:googleusercontent|ggpht)\.com/.*)=w(\d+)-h(\d+).*""")
private val GoogleCdnSRegex =
    Regex("""^(https://(?:lh\d+|yt\d+)\.(?:googleusercontent|ggpht)\.com/.*)=s(\d+)(.*)$""")
private val YtImgLowResRegex =
    Regex("""^(https://i\.ytimg\.com/vi/[^/]+/)(?:default|mqdefault)(\.jpg.*)$""")

fun String.resize(
    width: Int? = null,
    height: Int? = null,
): String {
    if (width == null && height == null) return this

    GoogleCdnWhRegex.matchEntire(this)?.groupValues?.let { group ->
        val prefix = group[1]
        val origW = group[2].toIntOrNull() ?: return@let
        val origH = group[3].toIntOrNull() ?: return@let
        if (origW <= 0 || origH <= 0) return@let
        val targetW = width ?: ((height!!.toFloat() * origW) / origH).roundToInt().coerceAtLeast(1)
        val targetH = height ?: ((width!!.toFloat() * origH) / origW).roundToInt().coerceAtLeast(1)
        return "$prefix=w$targetW-h$targetH-p-l85-rj"
    }

    GoogleCdnSRegex.matchEntire(this)?.groupValues?.let { group ->
        val size = width ?: height ?: return this
        val suffix = group[3]
        return if (suffix.isEmpty()) {
            "${group[1]}=s$size-l85-rj"
        } else {
            "${group[1]}=s$size$suffix"
        }
    }

    if ((width ?: height ?: 0) >= 300) {
        YtImgLowResRegex.matchEntire(this)?.groupValues?.let { group ->
            return "${group[1]}hqdefault${group[2]}"
        }
    }

    return this
}
