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

import androidx.compose.ui.graphics.lerp

import com.materialkolor.score.Score

import androidx.compose.ui.platform.LocalContext

import androidx.compose.ui.platform.LocalConfiguration

import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.hct.Hct
import com.materialkolor.material3.dynamicColorScheme

import androidx.compose.ui.res.colorResource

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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.palette.graphics.Palette
import com.j.m3play.constants.ThemePaletteStyle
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
    val configuration = LocalConfiguration.current
    val contrast = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        rememberSystemContrast(context).toDouble().coerceIn(0.0, 1.0)
    } else {
        0.0
    }
    val isWallpaperDynamic =
        seedPalette == null && themeColor == DefaultThemeColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val effectiveSeedColor = if (isWallpaperDynamic) {
        colorResource(android.R.color.system_accent1_500)
    } else {
        themeColor
    }
    val seedFromArtwork = seedPalette == null && !isWallpaperDynamic

    val fontFamily = rememberAppFontFamily(useSystemFont)
    val typography = remember(fontFamily) { buildTypography(fontFamily) }

    val baseColorScheme =
        remember(context, configuration, seedPalette, effectiveSeedColor, darkTheme, paletteStyle, contrast, isWallpaperDynamic) {
            if (seedPalette != null) {
                exactPaletteColorScheme(
                    palette = seedPalette,
                    isDark = darkTheme,
                    paletteStyle = paletteStyle,
                    contrastLevel = contrast,
                )
            } else if (isWallpaperDynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                spec2025ColorScheme(
                    seedColor = effectiveSeedColor,
                    isDark = darkTheme,
                    paletteStyle = paletteStyle,
                    contrastLevel = contrast,
                    seedFromArtwork = false,
                )
            } else {
                spec2025ColorScheme(
                    seedColor = effectiveSeedColor,
                    isDark = darkTheme,
                    paletteStyle = paletteStyle,
                    contrastLevel = contrast,
                    seedFromArtwork = seedFromArtwork,
                )
            }
        }

    val colorScheme = remember(baseColorScheme, pureBlack, darkTheme) {
        if (darkTheme && pureBlack) baseColorScheme.pureBlack(true) else baseColorScheme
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

private val ArtworkFallbackSeedColor = Color(0xFF4285F4)

private fun exactPaletteColorScheme(
    palette: ThemeSeedPalette,
    isDark: Boolean,
    paletteStyle: ThemePaletteStyle = ThemePaletteStyle.TONAL_SPOT,
    contrastLevel: Double = 0.0,
): ColorScheme {
    val primaryScheme = spec2025ColorScheme(palette.primary, isDark, paletteStyle, contrastLevel)
    if (
        palette.secondary == palette.primary &&
        palette.tertiary == palette.primary &&
        palette.neutral == palette.primary
    ) {
        return primaryScheme
    }

    val secondaryScheme = spec2025ColorScheme(palette.secondary, isDark, paletteStyle, contrastLevel)
    val tertiaryScheme = spec2025ColorScheme(palette.tertiary, isDark, paletteStyle, contrastLevel)
    val neutralScheme = spec2025ColorScheme(palette.neutral, isDark, paletteStyle, contrastLevel)

    return primaryScheme.copy(
        secondary = secondaryScheme.primary,
        onSecondary = secondaryScheme.onPrimary,
        secondaryContainer = secondaryScheme.primaryContainer,
        onSecondaryContainer = secondaryScheme.onPrimaryContainer,
        secondaryFixed = secondaryScheme.primaryFixed,
        secondaryFixedDim = secondaryScheme.primaryFixedDim,
        onSecondaryFixed = secondaryScheme.onPrimaryFixed,
        onSecondaryFixedVariant = secondaryScheme.onPrimaryFixedVariant,
        tertiary = tertiaryScheme.primary,
        onTertiary = tertiaryScheme.onPrimary,
        tertiaryContainer = tertiaryScheme.primaryContainer,
        onTertiaryContainer = tertiaryScheme.onPrimaryContainer,
        tertiaryFixed = tertiaryScheme.primaryFixed,
        tertiaryFixedDim = tertiaryScheme.primaryFixedDim,
        onTertiaryFixed = tertiaryScheme.onPrimaryFixed,
        onTertiaryFixedVariant = tertiaryScheme.onPrimaryFixedVariant,
        background = neutralScheme.background,
        onBackground = neutralScheme.onBackground,
        surface = neutralScheme.surface,
        onSurface = neutralScheme.onSurface,
        surfaceVariant = neutralScheme.surfaceVariant,
        onSurfaceVariant = neutralScheme.onSurfaceVariant,
        inverseSurface = neutralScheme.inverseSurface,
        inverseOnSurface = neutralScheme.inverseOnSurface,
        surfaceBright = neutralScheme.surfaceBright,
        surfaceDim = neutralScheme.surfaceDim,
        surfaceContainer = neutralScheme.surfaceContainer,
        surfaceContainerLow = neutralScheme.surfaceContainerLow,
        surfaceContainerLowest = neutralScheme.surfaceContainerLowest,
        surfaceContainerHigh = neutralScheme.surfaceContainerHigh,
        surfaceContainerHighest = neutralScheme.surfaceContainerHighest,
        outline = neutralScheme.outline,
        outlineVariant = neutralScheme.outlineVariant,
        scrim = neutralScheme.scrim,
    )
}

private fun spec2025ColorScheme(
    seedColor: Color,
    isDark: Boolean,
    paletteStyle: ThemePaletteStyle = ThemePaletteStyle.TONAL_SPOT,
    contrastLevel: Double = 0.0,
    seedFromArtwork: Boolean = false,
): ColorScheme {
    val style = resolvePaletteStyle(paletteStyle, seedColor, seedFromArtwork)
    val scheme =
        dynamicColorScheme(
            seedColor = seedColor,
            isDark = isDark,
            style = style,
            contrastLevel = contrastLevel,
            specVersion = ColorSpec.SpecVersion.SPEC_2025,
        )
    return scheme.orIfIllegible {
        dynamicColorScheme(
            seedColor = DefaultThemeColor,
            isDark = isDark,
            style = style,
            contrastLevel = contrastLevel,
            specVersion = ColorSpec.SpecVersion.SPEC_2025,
        )
    }
}

private fun resolvePaletteStyle(
    paletteStyle: ThemePaletteStyle,
    seedColor: Color,
    seedFromArtwork: Boolean,
): PaletteStyle =
    when (paletteStyle) {
        ThemePaletteStyle.EXPRESSIVE -> PaletteStyle.Expressive
        ThemePaletteStyle.VIBRANT -> PaletteStyle.Vibrant
        ThemePaletteStyle.NEUTRAL -> PaletteStyle.Neutral
        ThemePaletteStyle.MONOCHROME -> PaletteStyle.Monochrome
        ThemePaletteStyle.FIDELITY -> PaletteStyle.Fidelity
        ThemePaletteStyle.CONTENT -> PaletteStyle.Content
        ThemePaletteStyle.RAINBOW -> PaletteStyle.Rainbow
        ThemePaletteStyle.FRUIT_SALAD -> PaletteStyle.FruitSalad
        ThemePaletteStyle.TONAL_SPOT -> {
            if (seedFromArtwork) {
                if (seedColor == ArtworkFallbackSeedColor) {
                    PaletteStyle.Monochrome
                } else {
                    val chroma = Hct.fromInt(seedColor.toArgb()).chroma
                    when {
                        chroma < 24.0 -> PaletteStyle.Neutral
                        chroma < 48.0 -> PaletteStyle.TonalSpot
                        else -> PaletteStyle.Vibrant
                    }
                }
            } else {
                PaletteStyle.TonalSpot
            }
        }
    }

fun paletteStylePreviewColors(
    seedColor: Color,
    isDark: Boolean,
    paletteStyle: ThemePaletteStyle,
): List<Color> {
    val scheme = spec2025ColorScheme(seedColor, isDark, paletteStyle, 0.0)
    return listOf(
        scheme.primary,
        scheme.secondary,
        scheme.tertiary,
    )
}

private fun Int.toComposeColor(): Color = Color(this.toLong() and 0xFFFFFFFFL)

fun Bitmap.extractThemeColor(): Color {
    val softwareBitmap =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && config == Bitmap.Config.HARDWARE) {
            copy(Bitmap.Config.ARGB_8888, false) ?: return DefaultThemeColor
        } else {
            this
        }
    val w = softwareBitmap.width
    val h = softwareBitmap.height
    if (w <= 0 || h <= 0) return DefaultThemeColor

    val sampleWidth = min(w, 128)
    val sampleHeight = min(h, 128)
    val sampleCount = sampleWidth * sampleHeight
    val keys = IntArray(sampleCount)
    val counts = IntArray(sampleCount)
    val mask = ((sampleCount * 2 - 1).takeHighestOneBit() shl 1) - 1
    val slots = IntArray(mask + 1) { -1 }
    var unique = 0

    for (index in 0 until sampleCount) {
        val x = (index % sampleWidth) * w / sampleWidth
        val y = (index / sampleWidth) * h / sampleHeight
        val pixel = softwareBitmap.getPixel(x, y)
        if (pixel ushr 24 < 128) continue
        val color = pixel or 0xFF000000.toInt()
        var slot = (color * -0x61c88647) ushr 8 and mask
        while (slots[slot] >= 0 && keys[slots[slot]] != color) slot = (slot + 1) and mask
        if (slots[slot] < 0) {
            slots[slot] = unique
            keys[unique++] = color
        }
        counts[slots[slot]]++
    }
    if (unique == 0) return ArtworkFallbackSeedColor
    val colors = LinkedHashMap<Int, Int>(unique * 2)
    for (i in 0 until unique) colors[keys[i]] = counts[i]
    return Color(Score.score(colors, fallbackColorArgb = ArtworkFallbackSeedColor.toArgb()).first())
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

fun ColorScheme.pureBlack(apply: Boolean) =
    if (apply) copy(
        surface = Color.Black,
        background = Color.Black,
        surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = lerp(Color.Black, surfaceContainerLow, 0.45f),
        surfaceContainer = lerp(Color.Black, surfaceContainer, 0.58f),
        surfaceContainerHigh = lerp(Color.Black, surfaceContainerHigh, 0.72f),
        surfaceContainerHighest = lerp(Color.Black, surfaceContainerHighest, 0.84f),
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
