/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.backup

enum class AutoBackupFrequency(
    val intervalMillis: Long,
    val label: String,
) {
    DAILY(24L * 60 * 60 * 1000, "Daily"),
    WEEKLY(7L * 24 * 60 * 60 * 1000, "Weekly"),
    MONTHLY(30L * 24 * 60 * 60 * 1000, "Monthly"),
    ;

    companion object {
        fun fromSetting(value: String?): AutoBackupFrequency =
            entries.firstOrNull { it.name == value } ?: WEEKLY
    }
}
