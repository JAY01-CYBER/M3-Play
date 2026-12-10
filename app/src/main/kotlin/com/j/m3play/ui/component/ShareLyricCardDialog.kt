/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

/*
 * M3Play Component Module
 * Shareable Lyric Card Preview & Exporter
 * Signature: M3PLAY::COMPONENT::V1
 */

package com.j.m3play.ui.component

import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.j.m3play.R
import com.j.m3play.models.MediaMetadata
import com.j.m3play.utils.ComposeToImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareLyricCardDialog(
    allLines: List<String>,
    initialIndex: Int,
    mediaMetadata: MediaMetadata,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val validLines = remember(allLines) {
        allLines.map { it.trim() }.filter { it.isNotBlank() }
    }
    if (validLines.isEmpty()) {
        onDismiss()
        return
    }

    val safeInitialIndex = initialIndex.coerceIn(0, validLines.lastIndex)
    val selectedIndices = remember(validLines, safeInitialIndex) {
        mutableStateListOf(safeInitialIndex)
    }

    val windowStart = (safeInitialIndex - 2).coerceAtLeast(0)
    val windowEnd = (safeInitialIndex + 3).coerceAtMost(validLines.lastIndex)
    val candidateIndices = remember(windowStart, windowEnd) {
        (windowStart..windowEnd).toList()
    }

    val selectedLyricsText = remember(selectedIndices.size, selectedIndices.toList(), validLines) {
        selectedIndices
            .distinct()
            .sorted()
            .mapNotNull { validLines.getOrNull(it) }
            .joinToString("
")
            .ifBlank { validLines[safeInitialIndex] }
    }

    var paletteGlassStyle by remember { mutableStateOf<LyricsGlassStyle?>(null) }
    var selectedGlassStyle by remember { mutableStateOf(LyricsGlassStyle.FrostedDark) }
    var bgMode by remember { mutableIntStateOf(0) } // 0 = Blurred Glass, 1 = Gradient
    var fontStyle by remember { mutableIntStateOf(0) } // 0 = Modern, 1 = Serif, 2 = Mono, 3 = Cursive
    var textGlow by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }

    val coverUrl = mediaMetadata.thumbnailUrl
    LaunchedEffect(coverUrl) {
        if (!coverUrl.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val req = ImageRequest.Builder(context)
                        .data(coverUrl)
                        .size(256, 256)
                        .allowHardware(false)
                        .build()
                    val result = context.imageLoader.execute(req)
                    val bmp = result.image?.toBitmap()
                    if (bmp != null) {
                        val palette = Palette.from(bmp).generate()
                        val extracted = LyricsGlassStyle.fromPalette(palette)
                        withContext(Dispatchers.Main) {
                            paletteGlassStyle = extracted
                            selectedGlassStyle = extracted
                        }
                    }
                }
            }
        }
    }

    val availableStyles = remember(paletteGlassStyle) {
        val base = LyricsGlassStyle.allPresets.toMutableList()
        paletteGlassStyle?.let { base.add(0, it) }
        base
    }

    val artistNames = remember(mediaMetadata) {
        mediaMetadata.artists.joinToString(", ") { it.name }.ifBlank { "Unknown Artist" }
    }

    BasicAlertDialog(onDismissRequest = { if (!isExporting) onDismiss() }) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 20.dp),
            ) {
                Text(
                    text = stringResource(id = R.string.share_lyrics),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.02).em,
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Live Lyric Card Preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                        .clip(RoundedCornerShape(20.dp)),
                ) {
                    LyricsImageCard(
                        lyricText = selectedLyricsText,
                        mediaMetadata = mediaMetadata,
                        glassStyle = selectedGlassStyle,
                        fontStyle = fontStyle,
                        bgMode = bgMode,
                        textGlow = textGlow,
                        showBarcode = true,
                        showWatermark = true,
                        showTrackInfo = true,
                    )
                }

                // Multi-line verse picker (up to 4 lines)
                if (candidateIndices.size > 1) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                    ) {
                        candidateIndices.forEach { idx ->
                            val isSelected = selectedIndices.contains(idx)
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    if (isSelected) {
                                        if (selectedIndices.size > 1) {
                                            selectedIndices.remove(idx)
                                        }
                                    } else if (selectedIndices.size < 4) {
                                        selectedIndices.add(idx)
                                    } else {
                                        Toast.makeText(context, "Max 4 lines per card", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                label = {
                                    Text(
                                        text = validLines[idx],
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.width(120.dp),
                                    )
                                },
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Style & Effect Chips
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    FilterChip(
                        selected = bgMode == 0,
                        onClick = { bgMode = if (bgMode == 0) 1 else 0 },
                        label = { Text(if (bgMode == 0) "Blur Art" else "Gradient") },
                    )
                    FilterChip(
                        selected = fontStyle != 0,
                        onClick = { fontStyle = (fontStyle + 1) % 4 },
                        label = {
                            Text(
                                when (fontStyle) {
                                    1 -> "Serif"
                                    2 -> "Mono"
                                    3 -> "Cursive"
                                    else -> "Modern"
                                }
                            )
                        },
                    )
                    FilterChip(
                        selected = textGlow,
                        onClick = { textGlow = !textGlow },
                        label = { Text("Glow") },
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Glass Color Swatches
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    availableStyles.forEach { style ->
                        val isSelected = selectedGlassStyle == style
                        Box(
                            modifier = Modifier
                                .size(width = 64.dp, height = 64.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                )
                                .clickable { selectedGlassStyle = style },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                style.surfaceTint.copy(alpha = 0.65f),
                                                style.overlayColor.copy(alpha = 0.45f),
                                            ),
                                        ),
                                        shape = RoundedCornerShape(16.dp),
                                    ),
                            )
                            Box(
                                modifier = Modifier
                                    .padding(6.dp)
                                    .fillMaxSize()
                                    .background(
                                        style.surfaceTint.copy(alpha = style.surfaceAlpha),
                                        RoundedCornerShape(10.dp),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "Aa",
                                    color = style.textColor,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Action Buttons: Share Text + Share 1080x1080 Image Card
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedButton(
                        enabled = !isExporting,
                        onClick = {
                            val songLink = "https://music.youtube.com/watch?v=${mediaMetadata.id}"
                            val shareText = ""$selectedLyricsText"

${mediaMetadata.title} - $artistNames
$songLink"
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.share_lyrics)))
                            onDismiss()
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                    ) {
                        Text(
                            text = "Text",
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    Button(
                        enabled = !isExporting,
                        onClick = {
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return@Button
                            isExporting = true
                            scope.launch {
                                try {
                                    val exportSize = 1080
                                    val bitmap = ComposeToImage.createLyricsImage(
                                        context = context,
                                        coverArtUrl = coverUrl,
                                        songTitle = mediaMetadata.title,
                                        artistName = artistNames,
                                        lyrics = selectedLyricsText,
                                        width = exportSize,
                                        height = exportSize,
                                        glassStyle = selectedGlassStyle,
                                        fontStyle = fontStyle,
                                        bgMode = bgMode,
                                        textGlow = textGlow,
                                        showBarcode = true,
                                        showWatermark = true,
                                        showTrackInfo = true,
                                    )
                                    val filename = "m3play_lyrics_${System.currentTimeMillis()}"
                                    val uri = ComposeToImage.saveBitmapAsFile(context, bitmap, filename)
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "image/png"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.share_lyrics)))
                                    onDismiss()
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Failed to create card: ${e.message}", Toast.LENGTH_SHORT).show()
                                } finally {
                                    isExporting = false
                                }
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1.6f)
                            .height(50.dp),
                    ) {
                        if (isExporting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Icon(
                                painter = painterResource(id = R.drawable.share),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(id = R.string.share),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}
