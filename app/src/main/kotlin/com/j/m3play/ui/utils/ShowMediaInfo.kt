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

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.j.m3play.LocalDatabase
import com.j.m3play.LocalPlayerConnection
import com.j.m3play.R
import com.j.m3play.db.entities.FormatEntity
import com.j.m3play.db.entities.Song
import com.j.m3play.innertube.YouTube
import com.j.m3play.innertube.models.MediaInfo
import com.j.m3play.ui.component.shimmer.ShimmerHost
import com.j.m3play.ui.component.shimmer.TextPlaceholder
import com.j.m3play.utils.YTPlayerUtils
import com.j.m3play.utils.ZemerPoTokenProvider
import com.zemer.cipher.CipherDeobfuscator
import com.zemer.cipher.PlayerConfigStore
import java.util.Locale

@Composable
fun ShowMediaInfo(videoId: String) {
    if (videoId.isBlank()) return

    var info by remember { mutableStateOf<MediaInfo?>(null) }
    val database = LocalDatabase.current
    var song by remember { mutableStateOf<Song?>(null) }
    var currentFormat by remember { mutableStateOf<FormatEntity?>(null) }
    var liveZemerSts by remember { mutableStateOf<Int?>(null) }

    val playerConnection = LocalPlayerConnection.current
    val context = LocalContext.current
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    LaunchedEffect(videoId) {
        info = YouTube.getMediaInfo(videoId).getOrNull()
    }
    LaunchedEffect(videoId) {
        liveZemerSts = ZemerPoTokenProvider.signatureTimestamp()
    }
    LaunchedEffect(videoId) {
        database.song(videoId).collect { song = it }
    }
    LaunchedEffect(videoId) {
        database.format(videoId).collect { currentFormat = it }
    }

    val streamDiag = remember(videoId, currentFormat) {
        YTPlayerUtils.getStreamDiagnostics(videoId)
    }

    val copyToClipboard: (String) -> Unit = remember(context) {
        { value ->
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("media_info", value))
            Toast.makeText(context, R.string.copied, Toast.LENGTH_SHORT).show()
        }
    }

    LazyColumn(
        state = rememberLazyListState(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Transparent)
    ) {
        // Header
        item(contentType = "Header") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 2.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                ) {
                    Icon(
                        painter = painterResource(R.drawable.info),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = stringResource(R.string.details),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.tap_any_detail_to_copy),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Technical & Track Details Card with Dividers
        if (song != null) {
            item(contentType = "MediaDetails") {
                val loudnessValue = currentFormat?.loudnessDb ?: currentFormat?.perceptualLoudnessDb
                val detailItems = buildList {
                    add(stringResource(R.string.song_title) to song?.title)
                    add(stringResource(R.string.song_artists) to song?.artists?.joinToString { it.name })
                    add(stringResource(R.string.media_id) to song?.id)
                    if (currentFormat != null) {
                        add("Itag" to currentFormat?.itag?.toString())
                        add(stringResource(R.string.mime_type) to currentFormat?.mimeType)
                        add(stringResource(R.string.codecs) to currentFormat?.codecs)
                        add(stringResource(R.string.bitrate) to currentFormat?.bitrate?.let { "${it / 1000} Kbps" })
                        add(stringResource(R.string.sample_rate) to currentFormat?.sampleRate?.let { "$it Hz" })
                        add(
                            stringResource(R.string.loudness) to loudnessValue?.let {
                                String.format(Locale.US, "%.2f dB", it)
                            }
                        )
                        add(
                            stringResource(R.string.volume) to playerConnection?.let {
                                "${(it.player.volume * 100).toInt()}%"
                            }
                        )
                        add(
                            stringResource(R.string.file_size) to currentFormat?.contentLength?.let {
                                Formatter.formatShortFileSize(context, it)
                            }
                        )
                    }
                }

                InfoGlassCard(isDark = isDark) {
                    detailItems.forEachIndexed { index, (label, rawValue) ->
                        val displayValue = rawValue?.takeIf { it.isNotBlank() } ?: stringResource(R.string.unknown)
                        DetailSpecRow(
                            label = label,
                            value = displayValue,
                            onClick = { copyToClipboard(displayValue) }
                        )
                        if (index < detailItems.lastIndex) {
                            HorizontalDivider(
                                thickness = 0.7.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                }
            }
        }

        // Zemer Cipher Section Header
        item(contentType = "TitleZemerCipher") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, start = 4.dp, end = 4.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.graphic_eq),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Zemer Cipher",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Zemer Cipher Diagnostics Card with Dividers
        item(contentType = "ZemerCipherDetails") {
            val engineStatus = if (ZemerPoTokenProvider.isInitialized) "Active (Ready)" else "Not Initialized"
            val effectiveHash = streamDiag?.playerHash ?: CipherDeobfuscator.lastUsedPlayerHash
            val effectiveSts = streamDiag?.signatureTimestamp ?: liveZemerSts
            val effectiveEpoch = streamDiag?.configEpoch ?: PlayerConfigStore.configEpoch

            val cipherItems = buildList {
                add("Engine Status" to engineStatus)
                if (streamDiag != null) {
                    add("Stream Client" to streamDiag.clientName)
                    add("Decipher Method" to streamDiag.decipherMethod)
                    add("PoToken" to streamDiag.poTokenStatus)
                }
                add("Player JS Hash" to (effectiveHash ?: "Not used yet (Direct stream)"))
                add("Signature Timestamp (STS)" to (effectiveSts?.toString() ?: "Unavailable"))
                add("Config Epoch" to "v$effectiveEpoch")
            }

            InfoGlassCard(isDark = isDark) {
                cipherItems.forEachIndexed { index, (label, value) ->
                    DetailSpecRow(
                        label = label,
                        value = value,
                        onClick = { copyToClipboard(value) }
                    )
                    if (index < cipherItems.lastIndex) {
                        HorizontalDivider(
                            thickness = 0.7.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }
        }

        // YouTube Information Section Header
        item(contentType = "TitleMediaInfo") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, start = 4.dp, end = 4.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.music_note),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.information),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        if (info != null) {
            // Stats Card with Vertical Dividers
            item(contentType = "MediaNumbers") {
                val stats = listOf(
                    stringResource(R.string.subscribers) to (info?.subscribers?.takeIf { it.isNotBlank() } ?: "—"),
                    stringResource(R.string.views) to (info?.viewCount?.toInt()?.let { numberFormatter(it) } ?: "—"),
                    stringResource(R.string.likes) to (info?.like?.toInt()?.let { numberFormatter(it) } ?: "—"),
                    stringResource(R.string.dislikes) to (info?.dislike?.toInt()?.let { numberFormatter(it) } ?: "—"),
                )

                InfoGlassCard(isDark = isDark) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .padding(vertical = 14.dp, horizontal = 8.dp)
                    ) {
                        stats.forEachIndexed { idx, (statLabel, statValue) ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 4.dp)
                            ) {
                                Text(
                                    text = statValue,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = statLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                            if (idx < stats.lastIndex) {
                                VerticalDivider(
                                    thickness = 0.7.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .padding(vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Channel & Description Card with Divider
            item(contentType = "MediaAuthorAndDescription") {
                InfoGlassCard(isDark = isDark) {
                    if (song == null && !info?.title.isNullOrBlank()) {
                        val titleVal = info?.title.orEmpty()
                        DetailSpecRow(
                            label = stringResource(R.string.song_title),
                            value = titleVal,
                            onClick = { copyToClipboard(titleVal) }
                        )
                        HorizontalDivider(
                            thickness = 0.7.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }

                    val authorVal = info?.author?.takeIf { it.isNotBlank() } ?: stringResource(R.string.unknown)
                    DetailSpecRow(
                        label = stringResource(R.string.artists),
                        value = authorVal,
                        onClick = { copyToClipboard(authorVal) }
                    )

                    val descVal = info?.description?.trim().orEmpty()
                    if (descVal.isNotEmpty()) {
                        HorizontalDivider(
                            thickness = 0.7.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { copyToClipboard(descVal) }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = stringResource(R.string.description),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Icon(
                                    painter = painterResource(R.drawable.copy),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = descVal,
                                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
            }
        } else {
            item(contentType = "MediaInfoLoader") {
                InfoGlassCard(isDark = isDark) {
                    ShimmerHost {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            TextPlaceholder()
                            TextPlaceholder()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoGlassCard(
    isDark: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val containerColor = if (isDark) {
        Color.White.copy(alpha = 0.08f)
    } else {
        Color.White.copy(alpha = 0.56f)
    }
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        border = BorderStroke(
            width = 0.8.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            content = content
        )
    }
}

@Composable
private fun DetailSpecRow(
    label: String,
    value: String,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Icon(
            painter = painterResource(R.drawable.copy),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(16.dp)
        )
    }
}
