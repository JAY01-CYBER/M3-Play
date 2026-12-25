/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

/*
 * M3Play Theme Engine
 *
 * Dynamic color & visual system
 * Signature: M3PLAY::THEME::DYNAMIC::V1
 */

package com.j.m3play.ui.theme

import androidx.compose.ui.res.colorResource

import androidx.compose.ui.graphics.lerp

import android.graphics.Bitmap
import android.os.Build
import android.util.Base64
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import com.kyant.m3color.hct.Hct
import com.j.m3play.constants.ThemePaletteStyle
import com.kyant.m3color.scheme.SchemeContent
import com.kyant.m3color.scheme.SchemeExpressive
import com.kyant.m3color.scheme.SchemeFidelity
import com.kyant.m3color.scheme.SchemeFruitSalad
import com.kyant.m3color.scheme.SchemeMonochrome
import com.kyant.m3color.scheme.SchemeNeutral
import com.kyant.m3color.scheme.SchemeRainbow
import com.kyant.m3color.scheme.SchemeTonalSpot
import com.kyant.m3color.scheme.SchemeVibrant
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.abs
import kotlin.math.min

val DefaultThemeColor = Color(0xFFED5564)

data class ThemeSeedPalette(
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val neutral: Color,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun M3PlayTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    pureBlack: Boolean = false,
    themeColor: Color = DefaultThemeColor,
    seedPalette: ThemeSeedPalette? = null,
    paletteStyle: ThemePaletteStyle = ThemePaletteStyle.TONAL_SPOT,
    useSystemFont: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val isWallpaperDynamic =
        seedPalette == null && themeColor == DefaultThemeColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val useSystemDynamicColor =
        isWallpaperDynamic && paletteStyle == ThemePaletteStyle.TONAL_SPOT
    val wallpaperSeed = if (isWallpaperDynamic) {
        colorResource(android.R.color.system_accent1_500)
    } else {
        themeColor
    }
    val effectiveSeedColor = if (isWallpaperDynamic) wallpaperSeed else themeColor

    val fontFamily = rememberAppFontFamily(useSystemFont)
    val typography = remember(fontFamily) { buildTypography(fontFamily) }

    val appColorScheme =
        remember(seedPalette, effectiveSeedColor, darkTheme, paletteStyle) {
            if (seedPalette != null) {
                exactPaletteColorScheme(
                    palette = seedPalette,
                    isDark = darkTheme,
                    paletteStyle = paletteStyle,
                )
            } else {
                m3DynamicColorScheme(
                    seedPalette = null,
                    keyColor = effectiveSeedColor,
                    isDark = darkTheme,
                    paletteStyle = paletteStyle,
                )
            }
        }

    val baseColorScheme =
        if (useSystemDynamicColor) {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            appColorScheme
        }

    val colorScheme = remember(baseColorScheme, pureBlack, darkTheme, paletteStyle) {
        val tinted = baseColorScheme.withExpressiveSurfaceTint(darkTheme, paletteStyle)
        if (darkTheme && pureBlack) tinted.pureBlack(true) else tinted
    }

    val animatedColorScheme = animateColorScheme(colorScheme)

    val blurEnabled = rememberBlurEnabled()
    CompositionLocalProvider(
        LocalBlurEnabled provides blurEnabled,
        LocalBackdropState provides dev.chrisbanes.haze.rememberHazeState(),
    ) {
        MaterialExpressiveTheme(
            colorScheme = animatedColorScheme,
            typography = typography,
            content = content,
        )
    }
}

@Composable
private fun animateColorScheme(targetColorScheme: ColorScheme): ColorScheme {
    val animationSpec = spring<Color>(stiffness = Spring.StiffnessLow)
    return ColorScheme(
        primary = animateColorAsState(targetColorScheme.primary, animationSpec, label = "primary").value,
        onPrimary = animateColorAsState(targetColorScheme.onPrimary, animationSpec, label = "onPrimary").value,
        primaryContainer = animateColorAsState(targetColorScheme.primaryContainer, animationSpec, label = "primaryContainer").value,
        onPrimaryContainer = animateColorAsState(targetColorScheme.onPrimaryContainer, animationSpec, label = "onPrimaryContainer").value,
        inversePrimary = animateColorAsState(targetColorScheme.inversePrimary, animationSpec, label = "inversePrimary").value,
        secondary = animateColorAsState(targetColorScheme.secondary, animationSpec, label = "secondary").value,
        onSecondary = animateColorAsState(targetColorScheme.onSecondary, animationSpec, label = "onSecondary").value,
        secondaryContainer = animateColorAsState(targetColorScheme.secondaryContainer, animationSpec, label = "secondaryContainer").value,
        onSecondaryContainer = animateColorAsState(targetColorScheme.onSecondaryContainer, animationSpec, label = "onSecondaryContainer").value,
        tertiary = animateColorAsState(targetColorScheme.tertiary, animationSpec, label = "tertiary").value,
        onTertiary = animateColorAsState(targetColorScheme.onTertiary, animationSpec, label = "onTertiary").value,
        tertiaryContainer = animateColorAsState(targetColorScheme.tertiaryContainer, animationSpec, label = "tertiaryContainer").value,
        onTertiaryContainer = animateColorAsState(targetColorScheme.onTertiaryContainer, animationSpec, label = "onTertiaryContainer").value,
        background = animateColorAsState(targetColorScheme.background, animationSpec, label = "background").value,
        onBackground = animateColorAsState(targetColorScheme.onBackground, animationSpec, label = "onBackground").value,
        surface = animateColorAsState(targetColorScheme.surface, animationSpec, label = "surface").value,
        onSurface = animateColorAsState(targetColorScheme.onSurface, animationSpec, label = "onSurface").value,
        surfaceVariant = animateColorAsState(targetColorScheme.surfaceVariant, animationSpec, label = "surfaceVariant").value,
        onSurfaceVariant = animateColorAsState(targetColorScheme.onSurfaceVariant, animationSpec, label = "onSurfaceVariant").value,
        surfaceTint = animateColorAsState(targetColorScheme.surfaceTint, animationSpec, label = "surfaceTint").value,
        inverseSurface = animateColorAsState(targetColorScheme.inverseSurface, animationSpec, label = "inverseSurface").value,
        inverseOnSurface = animateColorAsState(targetColorScheme.inverseOnSurface, animationSpec, label = "inverseOnSurface").value,
        error = animateColorAsState(targetColorScheme.error, animationSpec, label = "error").value,
        onError = animateColorAsState(targetColorScheme.onError, animationSpec, label = "onError").value,
        errorContainer = animateColorAsState(targetColorScheme.errorContainer, animationSpec, label = "errorContainer").value,
        onErrorContainer = animateColorAsState(targetColorScheme.onErrorContainer, animationSpec, label = "onErrorContainer").value,
        outline = animateColorAsState(targetColorScheme.outline, animationSpec, label = "outline").value,
        outlineVariant = animateColorAsState(targetColorScheme.outlineVariant, animationSpec, label = "outlineVariant").value,
        scrim = animateColorAsState(targetColorScheme.scrim, animationSpec, label = "scrim").value,
        surfaceBright = animateColorAsState(targetColorScheme.surfaceBright, animationSpec, label = "surfaceBright").value,
        surfaceDim = animateColorAsState(targetColorScheme.surfaceDim, animationSpec, label = "surfaceDim").value,
        surfaceContainer = animateColorAsState(targetColorScheme.surfaceContainer, animationSpec, label = "surfaceContainer").value,
        surfaceContainerLow = animateColorAsState(targetColorScheme.surfaceContainerLow, animationSpec, label = "surfaceContainerLow").value,
        surfaceContainerLowest = animateColorAsState(targetColorScheme.surfaceContainerLowest, animationSpec, label = "surfaceContainerLowest").value,
        surfaceContainerHigh = animateColorAsState(targetColorScheme.surfaceContainerHigh, animationSpec, label = "surfaceContainerHigh").value,
        surfaceContainerHighest = animateColorAsState(targetColorScheme.surfaceContainerHighest, animationSpec, label = "surfaceContainerHighest").value,
        primaryFixed = animateColorAsState(targetColorScheme.primaryFixed, animationSpec, label = "primaryFixed").value,
        primaryFixedDim = animateColorAsState(targetColorScheme.primaryFixedDim, animationSpec, label = "primaryFixedDim").value,
        onPrimaryFixed = animateColorAsState(targetColorScheme.onPrimaryFixed, animationSpec, label = "onPrimaryFixed").value,
        onPrimaryFixedVariant = animateColorAsState(targetColorScheme.onPrimaryFixedVariant, animationSpec, label = "onPrimaryFixedVariant").value,
        secondaryFixed = animateColorAsState(targetColorScheme.secondaryFixed, animationSpec, label = "secondaryFixed").value,
        secondaryFixedDim = animateColorAsState(targetColorScheme.secondaryFixedDim, animationSpec, label = "secondaryFixedDim").value,
        onSecondaryFixed = animateColorAsState(targetColorScheme.onSecondaryFixed, animationSpec, label = "onSecondaryFixed").value,
        onSecondaryFixedVariant = animateColorAsState(targetColorScheme.onSecondaryFixedVariant, animationSpec, label = "onSecondaryFixedVariant").value,
        tertiaryFixed = animateColorAsState(targetColorScheme.tertiaryFixed, animationSpec, label = "tertiaryFixed").value,
        tertiaryFixedDim = animateColorAsState(targetColorScheme.tertiaryFixedDim, animationSpec, label = "tertiaryFixedDim").value,
        onTertiaryFixed = animateColorAsState(targetColorScheme.onTertiaryFixed, animationSpec, label = "onTertiaryFixed").value,
        onTertiaryFixedVariant = animateColorAsState(targetColorScheme.onTertiaryFixedVariant, animationSpec, label = "onTertiaryFixedVariant").value,
    )
}

private fun exactPaletteColorScheme(
    palette: ThemeSeedPalette,
    isDark: Boolean,
    paletteStyle: ThemePaletteStyle = ThemePaletteStyle.TONAL_SPOT,
): ColorScheme {
    val primaryScheme = m3Scheme(palette.primary, isDark, 0.0, paletteStyle)
    val secondaryScheme = m3Scheme(palette.secondary, isDark, 0.0, paletteStyle)
    val tertiaryScheme = m3Scheme(palette.tertiary, isDark, 0.0, paletteStyle)
    val neutralScheme = m3Scheme(palette.neutral, isDark, 0.0, paletteStyle)

    return ColorScheme(
        primary = primaryScheme.primary.toComposeColor(),
        onPrimary = primaryScheme.onPrimary.toComposeColor(),
        primaryContainer = primaryScheme.primaryContainer.toComposeColor(),
        onPrimaryContainer = primaryScheme.onPrimaryContainer.toComposeColor(),
        inversePrimary = primaryScheme.inversePrimary.toComposeColor(),

        secondary = secondaryScheme.primary.toComposeColor(),
        onSecondary = secondaryScheme.onPrimary.toComposeColor(),
        secondaryContainer = secondaryScheme.primaryContainer.toComposeColor(),
        onSecondaryContainer = secondaryScheme.onPrimaryContainer.toComposeColor(),

        tertiary = tertiaryScheme.primary.toComposeColor(),
        onTertiary = tertiaryScheme.onPrimary.toComposeColor(),
        tertiaryContainer = tertiaryScheme.primaryContainer.toComposeColor(),
        onTertiaryContainer = tertiaryScheme.onPrimaryContainer.toComposeColor(),

        background = neutralScheme.background.toComposeColor(),
        onBackground = neutralScheme.onBackground.toComposeColor(),
        surface = neutralScheme.surface.toComposeColor(),
        onSurface = neutralScheme.onSurface.toComposeColor(),
        surfaceVariant = neutralScheme.surfaceVariant.toComposeColor(),
        onSurfaceVariant = neutralScheme.onSurfaceVariant.toComposeColor(),
        inverseSurface = neutralScheme.inverseSurface.toComposeColor(),
        inverseOnSurface = neutralScheme.inverseOnSurface.toComposeColor(),

        surfaceBright = neutralScheme.surfaceBright.toComposeColor(),
        surfaceDim = neutralScheme.surfaceDim.toComposeColor(),
        surfaceContainer = neutralScheme.surfaceContainer.toComposeColor(),
        surfaceContainerLow = neutralScheme.surfaceContainerLow.toComposeColor(),
        surfaceContainerLowest = neutralScheme.surfaceContainerLowest.toComposeColor(),
        surfaceContainerHigh = neutralScheme.surfaceContainerHigh.toComposeColor(),
        surfaceContainerHighest = neutralScheme.surfaceContainerHighest.toComposeColor(),

        outline = neutralScheme.outline.toComposeColor(),
        outlineVariant = neutralScheme.outlineVariant.toComposeColor(),

        error = primaryScheme.error.toComposeColor(),
        onError = primaryScheme.onError.toComposeColor(),
        errorContainer = primaryScheme.errorContainer.toComposeColor(),
        onErrorContainer = primaryScheme.onErrorContainer.toComposeColor(),

        scrim = neutralScheme.scrim.toComposeColor(),
        surfaceTint = primaryScheme.surfaceTint.toComposeColor(),
        primaryFixed = primaryScheme.primaryFixed.toComposeColor(),
        primaryFixedDim = primaryScheme.primaryFixedDim.toComposeColor(),
        onPrimaryFixed = primaryScheme.onPrimaryFixed.toComposeColor(),
        onPrimaryFixedVariant = primaryScheme.onPrimaryFixedVariant.toComposeColor(),
        secondaryFixed = secondaryScheme.primaryFixed.toComposeColor(),
        secondaryFixedDim = secondaryScheme.primaryFixedDim.toComposeColor(),
        onSecondaryFixed = secondaryScheme.onPrimaryFixed.toComposeColor(),
        onSecondaryFixedVariant = secondaryScheme.onPrimaryFixedVariant.toComposeColor(),
        tertiaryFixed = tertiaryScheme.primaryFixed.toComposeColor(),
        tertiaryFixedDim = tertiaryScheme.primaryFixedDim.toComposeColor(),
        onTertiaryFixed = tertiaryScheme.onPrimaryFixed.toComposeColor(),
        onTertiaryFixedVariant = tertiaryScheme.onPrimaryFixedVariant.toComposeColor(),
    )
}


private fun m3DynamicColorScheme(
    seedPalette: ThemeSeedPalette?,
    keyColor: Color,
    isDark: Boolean,
    contrastLevel: Double = 0.0,
    paletteStyle: ThemePaletteStyle = ThemePaletteStyle.TONAL_SPOT,
): ColorScheme {
    if (seedPalette != null) {
        return exactPaletteColorScheme(
            palette = seedPalette,
            isDark = isDark,
            paletteStyle = paletteStyle,
        )
    }

    val scheme = m3Scheme(keyColor, isDark, contrastLevel, paletteStyle)

    return ColorScheme(
        primary = scheme.primary.toComposeColor(),
        onPrimary = scheme.onPrimary.toComposeColor(),
        primaryContainer = scheme.primaryContainer.toComposeColor(),
        onPrimaryContainer = scheme.onPrimaryContainer.toComposeColor(),
        inversePrimary = scheme.inversePrimary.toComposeColor(),

        secondary = scheme.secondary.toComposeColor(),
        onSecondary = scheme.onSecondary.toComposeColor(),
        secondaryContainer = scheme.secondaryContainer.toComposeColor(),
        onSecondaryContainer = scheme.onSecondaryContainer.toComposeColor(),

        tertiary = scheme.tertiary.toComposeColor(),
        onTertiary = scheme.onTertiary.toComposeColor(),
        tertiaryContainer = scheme.tertiaryContainer.toComposeColor(),
        onTertiaryContainer = scheme.onTertiaryContainer.toComposeColor(),

        background = scheme.background.toComposeColor(),
        onBackground = scheme.onBackground.toComposeColor(),
        surface = scheme.surface.toComposeColor(),
        onSurface = scheme.onSurface.toComposeColor(),
        surfaceVariant = scheme.surfaceVariant.toComposeColor(),
        onSurfaceVariant = scheme.onSurfaceVariant.toComposeColor(),
        inverseSurface = scheme.inverseSurface.toComposeColor(),
        inverseOnSurface = scheme.inverseOnSurface.toComposeColor(),

        surfaceBright = scheme.surfaceBright.toComposeColor(),
        surfaceDim = scheme.surfaceDim.toComposeColor(),
        surfaceContainer = scheme.surfaceContainer.toComposeColor(),
        surfaceContainerLow = scheme.surfaceContainerLow.toComposeColor(),
        surfaceContainerLowest = scheme.surfaceContainerLowest.toComposeColor(),
        surfaceContainerHigh = scheme.surfaceContainerHigh.toComposeColor(),
        surfaceContainerHighest = scheme.surfaceContainerHighest.toComposeColor(),

        outline = scheme.outline.toComposeColor(),
        outlineVariant = scheme.outlineVariant.toComposeColor(),

        error = scheme.error.toComposeColor(),
        onError = scheme.onError.toComposeColor(),
        errorContainer = scheme.errorContainer.toComposeColor(),
        onErrorContainer = scheme.onErrorContainer.toComposeColor(),

        scrim = scheme.scrim.toComposeColor(),
        surfaceTint = scheme.surfaceTint.toComposeColor(),
        primaryFixed = scheme.primaryFixed.toComposeColor(),
        primaryFixedDim = scheme.primaryFixedDim.toComposeColor(),
        onPrimaryFixed = scheme.onPrimaryFixed.toComposeColor(),
        onPrimaryFixedVariant = scheme.onPrimaryFixedVariant.toComposeColor(),
        secondaryFixed = scheme.secondaryFixed.toComposeColor(),
        secondaryFixedDim = scheme.secondaryFixedDim.toComposeColor(),
        onSecondaryFixed = scheme.onSecondaryFixed.toComposeColor(),
        onSecondaryFixedVariant = scheme.onSecondaryFixedVariant.toComposeColor(),
        tertiaryFixed = scheme.tertiaryFixed.toComposeColor(),
        tertiaryFixedDim = scheme.tertiaryFixedDim.toComposeColor(),
        onTertiaryFixed = scheme.onTertiaryFixed.toComposeColor(),
        onTertiaryFixedVariant = scheme.onTertiaryFixedVariant.toComposeColor(),
    )
}

private fun m3Scheme(
    seedColor: Color,
    isDark: Boolean,
    contrastLevel: Double,
    paletteStyle: ThemePaletteStyle = ThemePaletteStyle.TONAL_SPOT,
) = Hct.fromInt(seedColor.toArgb()).let { hct ->
    when (paletteStyle) {
        ThemePaletteStyle.EXPRESSIVE -> SchemeExpressive(hct, isDark, contrastLevel)
        ThemePaletteStyle.VIBRANT -> SchemeVibrant(hct, isDark, contrastLevel)
        ThemePaletteStyle.NEUTRAL -> SchemeNeutral(hct, isDark, contrastLevel)
        ThemePaletteStyle.MONOCHROME -> SchemeMonochrome(hct, isDark, contrastLevel)
        ThemePaletteStyle.FIDELITY -> SchemeFidelity(hct, isDark, contrastLevel)
        ThemePaletteStyle.CONTENT -> SchemeContent(hct, isDark, contrastLevel)
        ThemePaletteStyle.RAINBOW -> SchemeRainbow(hct, isDark, contrastLevel)
        ThemePaletteStyle.FRUIT_SALAD -> SchemeFruitSalad(hct, isDark, contrastLevel)
        ThemePaletteStyle.TONAL_SPOT -> when {
            hct.chroma < 4.0 -> SchemeMonochrome(hct, isDark, contrastLevel)
            hct.chroma < 12.0 -> SchemeNeutral(hct, isDark, contrastLevel)
            else -> SchemeTonalSpot(hct, isDark, contrastLevel)
        }
    }
}

fun paletteStylePreviewColors(
    seedColor: Color,
    isDark: Boolean,
    paletteStyle: ThemePaletteStyle,
): List<Color> {
    val scheme = m3Scheme(seedColor, isDark, 0.0, paletteStyle)
    return listOf(
        scheme.primary.toComposeColor(),
        scheme.secondary.toComposeColor(),
        scheme.tertiary.toComposeColor(),
    )
}

private fun Int.toComposeColor(): Color = Color(this.toLong() and 0xFFFFFFFFL)

fun Bitmap.extractThemeColor(): Color {
    val palette = Palette.from(this)
        .maximumColorCount(16)
        .generate()

    val swatch =
        palette.vibrantSwatch
            ?: palette.dominantSwatch
            ?: palette.mutedSwatch
            ?: palette.lightVibrantSwatch
            ?: palette.darkVibrantSwatch
            ?: palette.lightMutedSwatch
            ?: palette.darkMutedSwatch

    return swatch?.rgb?.toComposeColor() ?: DefaultThemeColor
}

fun Bitmap.extractGradientColors(): List<Color> {
    val palette = Palette.from(this)
        .maximumColorCount(48)
        .generate()

    val swatches = palette.swatches
        .filter { it.population > 0 }
        .sortedByDescending { it.population }

    if (swatches.isEmpty()) {
        return listOf(Color(0xFF595959), Color(0xFF0D0D0D))
    }

    val first = swatches.first()
    val firstHsv = FloatArray(3)
    android.graphics.Color.colorToHSV(first.rgb, firstHsv)

    val second =
        swatches
            .drop(1)
            .maxByOrNull { candidate ->
                val hsv = FloatArray(3)
                android.graphics.Color.colorToHSV(candidate.rgb, hsv)

                val hueDiffRaw = abs(hsv[0] - firstHsv[0])
                val hueDiff = min(hueDiffRaw, 360f - hueDiffRaw) / 180f
                val satDiff = abs(hsv[1] - firstHsv[1])
                val valueDiff = abs(hsv[2] - firstHsv[2])

                hueDiff * 0.65f + satDiff * 0.2f + valueDiff * 0.15f
            }
            ?: first

    return listOf(first.rgb.toComposeColor(), second.rgb.toComposeColor())
        .sortedByDescending { it.luminance() }
}

private fun ColorScheme.withExpressiveSurfaceTint(
    darkTheme: Boolean,
    paletteStyle: ThemePaletteStyle,
): ColorScheme {
    if (paletteStyle == ThemePaletteStyle.MONOCHROME || paletteStyle == ThemePaletteStyle.NEUTRAL) {
        return this
    }

    val primaryHct = Hct.fromInt(primary.toArgb())
    val containerHct = Hct.fromInt(primaryContainer.toArgb())
    val seedChroma = maxOf(primaryHct.chroma * 1.45, containerHct.chroma)
    if (seedChroma < 12.0) return this

    val hue = primaryHct.hue
    val styleBoost = when (paletteStyle) {
        ThemePaletteStyle.VIBRANT,
        ThemePaletteStyle.EXPRESSIVE,
        ThemePaletteStyle.FIDELITY,
        ThemePaletteStyle.CONTENT -> 1.15
        ThemePaletteStyle.RAINBOW,
        ThemePaletteStyle.FRUIT_SALAD -> 1.08
        else -> 1.0
    }
    val chromaScale = ((seedChroma / 38.0).coerceIn(0.90, 1.25)) * styleBoost
    val keepMultiHueAccents =
        paletteStyle == ThemePaletteStyle.RAINBOW || paletteStyle == ThemePaletteStyle.FRUIT_SALAD

    fun hctColor(chroma: Double, tone: Double, customHue: Double = hue): Color =
        Hct.from(customHue, (chroma * chromaScale).coerceAtLeast(0.0), tone).toInt().toComposeColor()

    return if (darkTheme) {
        val bg = hctColor(chroma = 38.0, tone = 6.5)
        val vividPrimary = hctColor(chroma = 54.0, tone = 80.0)
        val vividOnPrimary = hctColor(chroma = 40.0, tone = 14.0)
        val pContainer = hctColor(chroma = 68.0, tone = 35.0)
        val onPContainer = hctColor(chroma = 12.0, tone = 96.0)
        val sContainer = if (keepMultiHueAccents) secondaryContainer else hctColor(chroma = 54.0, tone = 28.0)
        val onSContainer = if (keepMultiHueAccents) onSecondaryContainer else hctColor(chroma = 14.0, tone = 94.0)
        val tContainer = if (keepMultiHueAccents) tertiaryContainer else hctColor(chroma = 48.0, tone = 24.0)
        val onTContainer = if (keepMultiHueAccents) onTertiaryContainer else hctColor(chroma = 14.0, tone = 93.0)

        copy(
            primary = vividPrimary,
            onPrimary = vividOnPrimary,
            background = bg,
            surface = bg,
            surfaceDim = hctColor(chroma = 34.0, tone = 4.5),
            surfaceBright = hctColor(chroma = 52.0, tone = 28.0),
            surfaceContainerLowest = hctColor(chroma = 34.0, tone = 4.5),
            surfaceContainerLow = hctColor(chroma = 40.0, tone = 11.5),
            surfaceContainer = hctColor(chroma = 44.0, tone = 15.5),
            surfaceContainerHigh = hctColor(chroma = 48.0, tone = 20.0),
            surfaceContainerHighest = hctColor(chroma = 52.0, tone = 25.0),
            surfaceVariant = hctColor(chroma = 44.0, tone = 19.0),
            onBackground = hctColor(chroma = 10.0, tone = 96.0),
            onSurface = hctColor(chroma = 10.0, tone = 96.0),
            onSurfaceVariant = hctColor(chroma = 22.0, tone = 82.0),
            outline = hctColor(chroma = 34.0, tone = 50.0),
            outlineVariant = hctColor(chroma = 36.0, tone = 26.0),
            primaryContainer = pContainer,
            onPrimaryContainer = onPContainer,
            secondaryContainer = sContainer,
            onSecondaryContainer = onSContainer,
            tertiaryContainer = tContainer,
            onTertiaryContainer = onTContainer,
        )
    } else {
        val bg = hctColor(chroma = 14.0, tone = 96.5)
        val pContainer = hctColor(chroma = 52.0, tone = 84.0)
        val onPContainer = hctColor(chroma = 36.0, tone = 14.0)
        val sContainer = if (keepMultiHueAccents) secondaryContainer else hctColor(chroma = 38.0, tone = 87.0)
        val onSContainer = if (keepMultiHueAccents) onSecondaryContainer else hctColor(chroma = 26.0, tone = 16.0)
        val tContainer = if (keepMultiHueAccents) tertiaryContainer else hctColor(chroma = 32.0, tone = 89.0)
        val onTContainer = if (keepMultiHueAccents) onTertiaryContainer else hctColor(chroma = 24.0, tone = 18.0)

        copy(
            background = bg,
            surface = bg,
            surfaceDim = hctColor(chroma = 22.0, tone = 86.0),
            surfaceBright = hctColor(chroma = 10.0, tone = 98.5),
            surfaceContainerLowest = hctColor(chroma = 8.0, tone = 99.0),
            surfaceContainerLow = hctColor(chroma = 18.0, tone = 93.5),
            surfaceContainer = hctColor(chroma = 24.0, tone = 90.0),
            surfaceContainerHigh = hctColor(chroma = 28.0, tone = 86.5),
            surfaceContainerHighest = hctColor(chroma = 32.0, tone = 83.0),
            surfaceVariant = hctColor(chroma = 26.0, tone = 88.0),
            onBackground = hctColor(chroma = 18.0, tone = 12.0),
            onSurface = hctColor(chroma = 18.0, tone = 12.0),
            onSurfaceVariant = hctColor(chroma = 24.0, tone = 30.0),
            outline = hctColor(chroma = 24.0, tone = 46.0),
            outlineVariant = hctColor(chroma = 24.0, tone = 74.0),
            primaryContainer = pContainer,
            onPrimaryContainer = onPContainer,
            secondaryContainer = sContainer,
            onSecondaryContainer = onSContainer,
            tertiaryContainer = tContainer,
            onTertiaryContainer = onTContainer,
        )
    }
}

fun ColorScheme.pureBlack(apply: Boolean) =
    if (apply) copy(
        surface = Color.Black,
        background = Color.Black
    ) else this

val ColorSaver = object : Saver<Color, Int> {
    override fun restore(value: Int): Color = value.toComposeColor()
    override fun SaverScope.save(value: Color): Int = value.toArgb()
}

@Serializable
data class ThemeExportV1(
    val version: Int = 1,
    val name: String? = null,
    val primary: String,
    val secondary: String,
    val tertiary: String,
    val neutral: String,
)

object ThemeSeedPaletteCodec {
    private const val PreferencePrefix = "seedPalette:"
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    fun encodeForPreference(palette: ThemeSeedPalette, name: String? = null): String {
        val payload = json.encodeToString(
            ThemeExportV1(
                name = name,
                primary = palette.primary.toHexArgbString(),
                secondary = palette.secondary.toHexArgbString(),
                tertiary = palette.tertiary.toHexArgbString(),
                neutral = palette.neutral.toHexArgbString(),
            )
        )
        val b64 = Base64.encodeToString(payload.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP)
        return PreferencePrefix + b64
    }

    fun decodeFromPreference(value: String): ThemeSeedPalette? {
        if (!value.startsWith(PreferencePrefix)) return null
        val b64 = value.removePrefix(PreferencePrefix)
        val decoded =
            runCatching {
                val bytes = Base64.decode(b64, Base64.URL_SAFE or Base64.NO_WRAP)
                bytes.toString(Charsets.UTF_8)
            }.getOrNull()
                ?: return null
        return decodeFromJson(decoded)
    }

    fun encodeAsJson(palette: ThemeSeedPalette, name: String? = null): String =
        json.encodeToString(
            ThemeExportV1(
                name = name,
                primary = palette.primary.toHexArgbString(),
                secondary = palette.secondary.toHexArgbString(),
                tertiary = palette.tertiary.toHexArgbString(),
                neutral = palette.neutral.toHexArgbString(),
            )
        )

    fun decodeFromJson(text: String): ThemeSeedPalette? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        return runCatching {
            val element = json.parseToJsonElement(trimmed)
            val obj = element.jsonObject

            val version = obj["version"]?.jsonPrimitive?.content?.toIntOrNull() ?: 1
            if (version != 1) return@runCatching null

            fun getColor(key: String): Color? =
                obj[key]
                    ?.jsonPrimitive
                    ?.content
                    ?.toColorOrNull()

            val primary = getColor("primary") ?: return@runCatching null
            val secondary = getColor("secondary") ?: primary
            val tertiary = getColor("tertiary") ?: primary
            val neutral = getColor("neutral") ?: primary

            ThemeSeedPalette(
                primary = primary,
                secondary = secondary,
                tertiary = tertiary,
                neutral = neutral,
            )
        }.getOrNull()
            ?: decodeFromLegacyObject(trimmed)
    }

    fun extractNameFromJsonOrNull(text: String): String? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        return runCatching {
            val element: JsonElement = json.parseToJsonElement(trimmed)
            element.jsonObject["name"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun extractNameFromPreference(value: String): String? {
        if (!value.startsWith(PreferencePrefix)) return null
        val b64 = value.removePrefix(PreferencePrefix)
        val decoded =
            runCatching {
                val bytes = Base64.decode(b64, Base64.URL_SAFE or Base64.NO_WRAP)
                bytes.toString(Charsets.UTF_8)
            }.getOrNull()
                ?: return null
        return extractNameFromJsonOrNull(decoded)
    }

    private fun decodeFromLegacyObject(text: String): ThemeSeedPalette? {
        val trimmed = text.trim()
        if (!trimmed.startsWith("{")) return null
        return runCatching {
            val element = json.parseToJsonElement(trimmed)
            val obj = element.jsonObject

            fun getHex(key: String): String? =
                obj[key]
                    ?.jsonPrimitive
                    ?.content
                    ?.takeIf { it.isNotBlank() }

            val primary = getHex("primary")?.toColorOrNull() ?: return@runCatching null
            val secondary = getHex("secondary")?.toColorOrNull() ?: primary
            val tertiary = getHex("tertiary")?.toColorOrNull() ?: primary
            val neutral = getHex("neutral")?.toColorOrNull() ?: primary

            ThemeSeedPalette(primary, secondary, tertiary, neutral)
        }.getOrNull()
    }

    private fun Color.toHexArgbString(): String = String.format("#%08X", this.toArgb())

    private fun String.toColorOrNull(): Color? {
        val normalized = trim()
        if (normalized.isEmpty()) return null
        return runCatching {
            val withHash = if (normalized.startsWith("#")) normalized else "#$normalized"
            Color(android.graphics.Color.parseColor(withHash))
        }.getOrNull()
    }
}
