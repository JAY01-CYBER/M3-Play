package com.j.m3play.ui.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/** Stub CastButton for non-GMS builds. */
@Composable
fun CastButton(
    modifier: Modifier = Modifier,
    tintColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    // No-op: Cast not available without GMS
}

fun openCastPicker(
    menuState: MenuState,
    castHandler: com.j.m3play.playback.CastConnectionHandler?,
) {
    // No-op: Cast not available in non-GMS builds
}
