/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

package com.my.kizzy.gateway.entities

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Identify(
    @SerialName("token")
    val token: String,
    @SerialName("intents")
    val intents: Int = 0,
    @SerialName("compress")
    val compress: Boolean = false,
    @SerialName("large_threshold")
    val largeThreshold: Int = 100,
    @SerialName("properties")
    val properties: Properties,
) {
    companion object {
        fun String.toIdentifyPayload(appId: String = "1582016652357410889") = Identify(
            token = this.trim().removeSurrounding("\""),
            intents = 0,
            compress = false,
            largeThreshold = 100,
            properties = Properties(
                os = "android",
                browser = "Discord Android",
                device = appId,
            ),
        )
    }
}

@Serializable
data class Properties(
    @SerialName("os")
    val os: String,
    @SerialName("browser")
    val browser: String,
    @SerialName("device")
    val device: String,
)
