/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.ui.component

import com.j.m3play.constants.ThemePaletteStyle
import com.j.m3play.ui.theme.ThemeSeedPalette

import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.graphics.Color

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.j.m3play.R
import kotlinx.coroutines.delay

enum class AppIconCategory(val title: String) {
    CORE("Core"),
    SEASONS("Seasons"),
    VIBES("Vibes"),
    SPECIAL("Special"),
}

enum class AppIconAnimationStyle {
    BREATHE,
    SPIN,
    PULSE_GLOW,
    FLOAT,
    SWAY,
}

enum class AppIconOption(
    val aliasClassName: String,
    val label: String,
    val subtitle: String,
    val category: AppIconCategory,
    val animationStyle: AppIconAnimationStyle,
    @DrawableRes val backgroundRes: Int,
    @DrawableRes val foregroundRes: Int,
    val themePalette: ThemeSeedPalette,
    val themePaletteStyle: ThemePaletteStyle = ThemePaletteStyle.FIDELITY,
    val splashThemeRes: Int? = null,
    val foregroundScale: Float = 1.0f,
) {
    DEFAULT(
        aliasClassName = "com.j.m3play.MainActivityDefault",
        label = "Classic",
        subtitle = "Clean light",
        category = AppIconCategory.CORE,
        animationStyle = AppIconAnimationStyle.BREATHE,
        backgroundRes = R.drawable.ic_launcher_background,
        foregroundRes = R.drawable.ic_app_logo,
        themePalette = ThemeSeedPalette(
            primary = Color(0xFFFF4D6D),
            secondary = Color(0xFFED5564),
            tertiary = Color(0xFFFF8FA3),
            neutral = Color(0xFF6B5358),
        ),
        themePaletteStyle = ThemePaletteStyle.FIDELITY,
        splashThemeRes = null,
        foregroundScale = 1.0f,
    ),
    DARK(
        aliasClassName = "com.j.m3play.MainActivityDark",
        label = "AMOLED Dark",
        subtitle = "Pitch black",
        category = AppIconCategory.CORE,
        animationStyle = AppIconAnimationStyle.BREATHE,
        backgroundRes = R.drawable.ic_launcher_dark_bg,
        foregroundRes = R.drawable.ic_app_logo_white,
        themePalette = ThemeSeedPalette(
            primary = Color(0xFFE2E2E8),
            secondary = Color(0xFF9A9CA6),
            tertiary = Color(0xFF6E707A),
            neutral = Color(0xFF1A1B22),
        ),
        themePaletteStyle = ThemePaletteStyle.MONOCHROME,
        splashThemeRes = R.style.Theme_M3Play_Splash_Dark,
        foregroundScale = 1.0f,
    ),
    SPRING(
        aliasClassName = "com.j.m3play.MainActivitySpring",
        label = "Spring",
        subtitle = "Sakura bloom",
        category = AppIconCategory.SEASONS,
        animationStyle = AppIconAnimationStyle.SWAY,
        backgroundRes = R.drawable.ic_launcher_spring_bg,
        foregroundRes = R.drawable.ic_launcher_spring_fg,
        themePalette = ThemeSeedPalette(
            primary = Color(0xFFD6245B),
            secondary = Color(0xFF43AA6F),
            tertiary = Color(0xFFFF5C8D),
            neutral = Color(0xFFB86B86),
        ),
        themePaletteStyle = ThemePaletteStyle.FIDELITY,
        splashThemeRes = R.style.Theme_M3Play_Splash_Spring,
        foregroundScale = 1.24f,
    ),
    SUMMER(
        aliasClassName = "com.j.m3play.MainActivitySummer",
        label = "Summer",
        subtitle = "Golden sunset",
        category = AppIconCategory.SEASONS,
        animationStyle = AppIconAnimationStyle.PULSE_GLOW,
        backgroundRes = R.drawable.ic_launcher_summer_bg,
        foregroundRes = R.drawable.ic_launcher_summer_fg,
        themePalette = ThemeSeedPalette(
            primary = Color(0xFFFF5E62),
            secondary = Color(0xFFFFB347),
            tertiary = Color(0xFFB71D5C),
            neutral = Color(0xFF8C463B),
        ),
        themePaletteStyle = ThemePaletteStyle.FIDELITY,
        splashThemeRes = R.style.Theme_M3Play_Splash_Summer,
        foregroundScale = 1.24f,
    ),
    MONSOON(
        aliasClassName = "com.j.m3play.MainActivityMonsoon",
        label = "Monsoon",
        subtitle = "Rainy glow",
        category = AppIconCategory.SEASONS,
        animationStyle = AppIconAnimationStyle.FLOAT,
        backgroundRes = R.drawable.ic_launcher_monsoon_bg,
        foregroundRes = R.drawable.ic_launcher_monsoon_fg,
        themePalette = ThemeSeedPalette(
            primary = Color(0xFF0EA5E9),
            secondary = Color(0xFF0F5C6E),
            tertiary = Color(0xFFFDE047),
            neutral = Color(0xFF153B5E),
        ),
        themePaletteStyle = ThemePaletteStyle.FIDELITY,
        splashThemeRes = R.style.Theme_M3Play_Splash_Monsoon,
        foregroundScale = 1.24f,
    ),
    WINTER(
        aliasClassName = "com.j.m3play.MainActivityWinter",
        label = "Winter",
        subtitle = "Arctic frost",
        category = AppIconCategory.SEASONS,
        animationStyle = AppIconAnimationStyle.SWAY,
        backgroundRes = R.drawable.ic_launcher_winter_bg,
        foregroundRes = R.drawable.ic_launcher_winter_fg,
        themePalette = ThemeSeedPalette(
            primary = Color(0xFF56B4E9),
            secondary = Color(0xFF1E4E79),
            tertiary = Color(0xFF93D5FA),
            neutral = Color(0xFF1E4E79),
        ),
        themePaletteStyle = ThemePaletteStyle.FIDELITY,
        splashThemeRes = R.style.Theme_M3Play_Splash_Winter,
        foregroundScale = 1.24f,
    ),
    DIWALI(
        aliasClassName = "com.j.m3play.MainActivityDiwali",
        label = "Diwali Glow",
        subtitle = "Festive sparks",
        category = AppIconCategory.VIBES,
        animationStyle = AppIconAnimationStyle.PULSE_GLOW,
        backgroundRes = R.drawable.ic_launcher_diwali_bg,
        foregroundRes = R.drawable.ic_launcher_diwali_fg,
        themePalette = ThemeSeedPalette(
            primary = Color(0xFFFFB703),
            secondary = Color(0xFFFB5607),
            tertiary = Color(0xFFFFD166),
            neutral = Color(0xFF4A0E2E),
        ),
        themePaletteStyle = ThemePaletteStyle.FIDELITY,
        splashThemeRes = R.style.Theme_M3Play_Splash_Diwali,
        foregroundScale = 1.24f,
    ),
    AURORA(
        aliasClassName = "com.j.m3play.MainActivityAurora",
        label = "Aurora",
        subtitle = "Northern lights",
        category = AppIconCategory.VIBES,
        animationStyle = AppIconAnimationStyle.FLOAT,
        backgroundRes = R.drawable.ic_launcher_aurora_bg,
        foregroundRes = R.drawable.ic_launcher_aurora_fg,
        themePalette = ThemeSeedPalette(
            primary = Color(0xFF10B981),
            secondary = Color(0xFF8B5CF6),
            tertiary = Color(0xFF2DD4BF),
            neutral = Color(0xFF0C223D),
        ),
        themePaletteStyle = ThemePaletteStyle.FIDELITY,
        splashThemeRes = R.style.Theme_M3Play_Splash_Aurora,
        foregroundScale = 1.24f,
    ),
    MATRIX(
        aliasClassName = "com.j.m3play.MainActivityMatrix",
        label = "Cyber Matrix",
        subtitle = "Terminal neon",
        category = AppIconCategory.VIBES,
        animationStyle = AppIconAnimationStyle.PULSE_GLOW,
        backgroundRes = R.drawable.ic_launcher_matrix_bg,
        foregroundRes = R.drawable.ic_launcher_matrix_fg,
        themePalette = ThemeSeedPalette(
            primary = Color(0xFF00E65C),
            secondary = Color(0xFF00B84D),
            tertiary = Color(0xFF69FFA6),
            neutral = Color(0xFF092112),
        ),
        themePaletteStyle = ThemePaletteStyle.FIDELITY,
        splashThemeRes = R.style.Theme_M3Play_Splash_Matrix,
        foregroundScale = 1.24f,
    ),
    MATCHA(
        aliasClassName = "com.j.m3play.MainActivityMatcha",
        label = "Matcha Zen",
        subtitle = "Botanical calm",
        category = AppIconCategory.VIBES,
        animationStyle = AppIconAnimationStyle.BREATHE,
        backgroundRes = R.drawable.ic_launcher_matcha_bg,
        foregroundRes = R.drawable.ic_launcher_matcha_fg,
        themePalette = ThemeSeedPalette(
            primary = Color(0xFF3D6B35),
            secondary = Color(0xFF6FA35D),
            tertiary = Color(0xFF1F4222),
            neutral = Color(0xFF5A7350),
        ),
        themePaletteStyle = ThemePaletteStyle.FIDELITY,
        splashThemeRes = R.style.Theme_M3Play_Splash_Matcha,
        foregroundScale = 1.24f,
    ),
    GALAXY(
        aliasClassName = "com.j.m3play.MainActivityGalaxy",
        label = "Cosmic Galaxy",
        subtitle = "Nebula orbit",
        category = AppIconCategory.VIBES,
        animationStyle = AppIconAnimationStyle.FLOAT,
        backgroundRes = R.drawable.ic_launcher_galaxy_bg,
        foregroundRes = R.drawable.ic_launcher_galaxy_fg,
        themePalette = ThemeSeedPalette(
            primary = Color(0xFFA855F7),
            secondary = Color(0xFFEC4899),
            tertiary = Color(0xFF6366F1),
            neutral = Color(0xFF1B1045),
        ),
        themePaletteStyle = ThemePaletteStyle.FIDELITY,
        splashThemeRes = R.style.Theme_M3Play_Splash_Galaxy,
        foregroundScale = 1.24f,
    ),
    LOFI(
        aliasClassName = "com.j.m3play.MainActivityLofi",
        label = "Sunset Lo-Fi",
        subtitle = "Chill twilight",
        category = AppIconCategory.VIBES,
        animationStyle = AppIconAnimationStyle.FLOAT,
        backgroundRes = R.drawable.ic_launcher_lofi_bg,
        foregroundRes = R.drawable.ic_launcher_lofi_fg,
        themePalette = ThemeSeedPalette(
            primary = Color(0xFFE07A5F),
            secondary = Color(0xFF7B3E6D),
            tertiary = Color(0xFFF4B886),
            neutral = Color(0xFF3C1E4D),
        ),
        themePaletteStyle = ThemePaletteStyle.FIDELITY,
        splashThemeRes = R.style.Theme_M3Play_Splash_Lofi,
        foregroundScale = 1.24f,
    ),
    CRIMSON_NEON(
        aliasClassName = "com.j.m3play.MainActivityNeon",
        label = "Crimson Neon",
        subtitle = "Electric flame",
        category = AppIconCategory.SPECIAL,
        animationStyle = AppIconAnimationStyle.PULSE_GLOW,
        backgroundRes = R.drawable.ic_launcher_neon_bg,
        foregroundRes = R.drawable.ic_launcher_neon_fg,
        themePalette = ThemeSeedPalette(
            primary = Color(0xFFFF2430),
            secondary = Color(0xFFFF5238),
            tertiary = Color(0xFFCC0018),
            neutral = Color(0xFF330A10),
        ),
        themePaletteStyle = ThemePaletteStyle.FIDELITY,
        splashThemeRes = R.style.Theme_M3Play_Splash_Neon,
        foregroundScale = 1.24f,
    ),
    FESTIVE(
        aliasClassName = "com.j.m3play.MainActivityFestive",
        label = "Festive",
        subtitle = "Holiday edition",
        category = AppIconCategory.SPECIAL,
        animationStyle = AppIconAnimationStyle.SWAY,
        backgroundRes = R.drawable.ic_launcher_festive_bg,
        foregroundRes = R.drawable.ic_launcher_festive_fg,
        themePalette = ThemeSeedPalette(
            primary = Color(0xFFC11A24),
            secondary = Color(0xFFC89D46),
            tertiary = Color(0xFF2D7840),
            neutral = Color(0xFF6E5D46),
        ),
        themePaletteStyle = ThemePaletteStyle.FIDELITY,
        splashThemeRes = R.style.Theme_M3Play_Splash_Festive,
        foregroundScale = 1.24f,
    ),
    VINYL(
        aliasClassName = "com.j.m3play.MainActivityVinyl",
        label = "Retro Vinyl",
        subtitle = "Studio record",
        category = AppIconCategory.SPECIAL,
        animationStyle = AppIconAnimationStyle.SPIN,
        backgroundRes = R.drawable.ic_launcher_vinyl_bg,
        foregroundRes = R.drawable.ic_launcher_vinyl_fg,
        themePalette = ThemeSeedPalette(
            primary = Color(0xFFD9263E),
            secondary = Color(0xFFF4C95D),
            tertiary = Color(0xFF8C6D5E),
            neutral = Color(0xFF2A2421),
        ),
        themePaletteStyle = ThemePaletteStyle.FIDELITY,
        splashThemeRes = R.style.Theme_M3Play_Splash_Vinyl,
        foregroundScale = 1.24f,
    ),
    SYNTHWAVE(
        aliasClassName = "com.j.m3play.MainActivitySynthwave",
        label = "Synthwave",
        subtitle = "Neon horizon",
        category = AppIconCategory.SPECIAL,
        animationStyle = AppIconAnimationStyle.PULSE_GLOW,
        backgroundRes = R.drawable.ic_launcher_synthwave_bg,
        foregroundRes = R.drawable.ic_launcher_synthwave_fg,
        themePalette = ThemeSeedPalette(
            primary = Color(0xFFFF2E93),
            secondary = Color(0xFF00F5FF),
            tertiary = Color(0xFFA855F7),
            neutral = Color(0xFF2A0845),
        ),
        themePaletteStyle = ThemePaletteStyle.FIDELITY,
        splashThemeRes = R.style.Theme_M3Play_Splash_Synthwave,
        foregroundScale = 1.24f,
    ),
    ROYAL_GOLD(
        aliasClassName = "com.j.m3play.MainActivityGold",
        label = "Royal Gold",
        subtitle = "Obsidian gold",
        category = AppIconCategory.SPECIAL,
        animationStyle = AppIconAnimationStyle.BREATHE,
        backgroundRes = R.drawable.ic_launcher_gold_bg,
        foregroundRes = R.drawable.ic_launcher_gold_fg,
        themePalette = ThemeSeedPalette(
            primary = Color(0xFFD4A63A),
            secondary = Color(0xFFC89328),
            tertiary = Color(0xFFF0C65A),
            neutral = Color(0xFF241E14),
        ),
        themePaletteStyle = ThemePaletteStyle.FIDELITY,
        splashThemeRes = R.style.Theme_M3Play_Splash_Gold,
        foregroundScale = 1.24f,
    ),
    OCEAN_GLASS(
        aliasClassName = "com.j.m3play.MainActivityOcean",
        label = "Ocean Glass",
        subtitle = "Liquid aqua",
        category = AppIconCategory.SPECIAL,
        animationStyle = AppIconAnimationStyle.FLOAT,
        backgroundRes = R.drawable.ic_launcher_ocean_bg,
        foregroundRes = R.drawable.ic_launcher_ocean_fg,
        themePalette = ThemeSeedPalette(
            primary = Color(0xFF00B4D8),
            secondary = Color(0xFF0077B6),
            tertiary = Color(0xFF00D2D3),
            neutral = Color(0xFF0A1D56),
        ),
        themePaletteStyle = ThemePaletteStyle.FIDELITY,
        splashThemeRes = R.style.Theme_M3Play_Splash_Ocean,
        foregroundScale = 1.24f,
    );

    val themeColor: Color
        get() = themePalette.primary
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

object AppIconManager {
    fun getCurrentIcon(context: Context): AppIconOption {
        val pm = context.packageManager
        val pkg = context.packageName
        AppIconOption.entries.forEach { option ->
            val state = pm.getComponentEnabledSetting(
                ComponentName(pkg, option.aliasClassName)
            )
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                return option
            }
        }
        return AppIconOption.DEFAULT
    }

    fun setAppIcon(context: Context, target: AppIconOption) {
        val pm = context.packageManager
        val pkg = context.packageName

        // Apply matching themed AVD splash screen on Android 13+ (API 33+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                context.findActivity()?.splashScreen?.setSplashScreenTheme(target.splashThemeRes ?: 0)
            }
        }

        // Enable target alias first so launcher always sees at least one active icon
        pm.setComponentEnabledSetting(
            ComponentName(pkg, target.aliasClassName),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )

        AppIconOption.entries
            .filter { it != target }
            .forEach { other ->
                pm.setComponentEnabledSetting(
                    ComponentName(pkg, other.aliasClassName),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }

        val msg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            "App icon & splash animation changed to ${target.label}."
        } else {
            "App icon changed to ${target.label}. Launcher may take a moment to update."
        }
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun AppIconPreview(
    icon: AppIconOption,
    size: Dp,
    modifier: Modifier = Modifier,
    animate: Boolean = false,
) {
    val shape = RoundedCornerShape(percent = 26)
    val density = LocalDensity.current

    var animScale = 1f
    var animRotation = 0f
    var animOffsetY = 0f
    var animBgScale = 1f

    if (animate) {
        val transition = rememberInfiniteTransition(label = "icon_anim_${icon.name}")
        when (icon.animationStyle) {
            AppIconAnimationStyle.SPIN -> {
                val spin by transition.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 6500, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart,
                    ),
                    label = "vinyl_spin",
                )
                animRotation = spin
            }

            AppIconAnimationStyle.PULSE_GLOW -> {
                val pulse by transition.animateFloat(
                    initialValue = 0.96f,
                    targetValue = 1.07f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "neon_pulse",
                )
                val bgPulse by transition.animateFloat(
                    initialValue = 1.0f,
                    targetValue = 1.09f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "neon_bg_pulse",
                )
                animScale = pulse
                animBgScale = bgPulse
            }

            AppIconAnimationStyle.FLOAT -> {
                val floatDp by transition.animateFloat(
                    initialValue = -2.2f,
                    targetValue = 2.2f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "float_y",
                )
                val tilt by transition.animateFloat(
                    initialValue = -3f,
                    targetValue = 3f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "float_tilt",
                )
                animOffsetY = with(density) { floatDp.dp.toPx() }
                animRotation = tilt
            }

            AppIconAnimationStyle.SWAY -> {
                val sway by transition.animateFloat(
                    initialValue = -5f,
                    targetValue = 5f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 2100, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "seasonal_sway",
                )
                val scale by transition.animateFloat(
                    initialValue = 0.98f,
                    targetValue = 1.04f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 2100, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "seasonal_scale",
                )
                animRotation = sway
                animScale = scale
            }

            AppIconAnimationStyle.BREATHE -> {
                val breathe by transition.animateFloat(
                    initialValue = 0.96f,
                    targetValue = 1.05f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 2000, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "breathe_scale",
                )
                animScale = breathe
            }
        }
    }

    Surface(
        modifier = modifier.size(size),
        shape = shape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(id = icon.backgroundRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = animBgScale
                        scaleY = animBgScale
                    },
            )
            Image(
                painter = painterResource(id = icon.foregroundRes),
                contentDescription = icon.label,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val finalScale = icon.foregroundScale * animScale
                        scaleX = finalScale
                        scaleY = finalScale
                        rotationZ = animRotation
                        translationY = animOffsetY
                    },
            )
        }
    }
}

@Composable
fun AnimatedM3PlayLogo(
    iconSize: Dp = 76.dp,
    modifier: Modifier = Modifier,
    iconOverride: AppIconOption? = null,
) {
    val context = LocalContext.current
    val activeIcon = iconOverride ?: remember(context) { AppIconManager.getCurrentIcon(context) }

    var tapCount by remember { mutableIntStateOf(0) }
    var isBouncing by remember { mutableStateOf(false) }

    LaunchedEffect(tapCount) {
        if (tapCount > 0) {
            isBouncing = true
            delay(150)
            isBouncing = false
        }
    }

    val bounceScale by animateFloatAsState(
        targetValue = if (isBouncing) 1.14f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "logo_tap_bounce",
    )

    val rippleTransition = rememberInfiniteTransition(label = "m3play_logo_ripples")
    val ripple1 by rippleTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ripple_1",
    )
    val ripple2 by rippleTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, delayMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ripple_2",
    )

    val containerSize = iconSize * 1.52f
    val ringColor = MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier
            .size(containerSize)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { tapCount++ },
        contentAlignment = Alignment.Center,
    ) {
        listOf(ripple1, ripple2).forEach { progress ->
            Box(
                modifier = Modifier
                    .size(iconSize)
                    .graphicsLayer {
                        val s = 0.92f + progress * 0.56f
                        scaleX = s
                        scaleY = s
                        alpha = (1f - progress) * 0.42f
                    }
                    .border(
                        width = 1.8.dp,
                        color = ringColor,
                        shape = RoundedCornerShape(percent = 30),
                    ),
            )
        }

        AppIconPreview(
            icon = activeIcon,
            size = iconSize,
            animate = true,
            modifier = Modifier.graphicsLayer {
                scaleX = bounceScale
                scaleY = bounceScale
            },
        )
    }
}

@Composable
fun AppIconPickerSheet(
    currentIcon: AppIconOption,
    onSelect: (AppIconOption) -> Unit,
    onDismiss: () -> Unit,
    syncThemeWithIcon: Boolean = false,
    onSyncThemeWithIconChange: ((Boolean) -> Unit)? = null,
) {
    ExpressiveBottomSheet(
        onDismiss = onDismiss,
        modifier = Modifier.verticalScroll(rememberScrollState()),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "App icon",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Choose from ${AppIconOption.entries.size} handcrafted icons with matching launch animations",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(16.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AnimatedM3PlayLogo(
                        iconSize = 60.dp,
                        iconOverride = currentIcon,
                    )

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = "ACTIVE ICON & SPLASH",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = currentIcon.label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )

                        Text(
                            text = "${currentIcon.subtitle} • Tap any card to switch",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (onSyncThemeWithIconChange != null) {
                Spacer(modifier = Modifier.height(12.dp))

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onSyncThemeWithIconChange(!syncThemeWithIcon) },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (syncThemeWithIcon) {
                            currentIcon.themeColor.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        },
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(currentIcon.themeColor.copy(alpha = 0.18f))
                                .border(1.5.dp, currentIcon.themeColor, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(currentIcon.themeColor),
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sync theme with app icon",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (syncThemeWithIcon) {
                                    "Using ${currentIcon.label} accent color"
                                } else {
                                    "Match Material 3 palette to selected icon"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Switch(
                            checked = syncThemeWithIcon,
                            onCheckedChange = onSyncThemeWithIconChange,
                            thumbContent = {
                                Icon(
                                    painter = painterResource(
                                        id = if (syncThemeWithIcon) R.drawable.check else R.drawable.close
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize),
                                )
                            },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            AppIconCategory.entries.forEachIndexed { catIndex, category ->
                val items = AppIconOption.entries.filter { it.category == category }
                if (items.isNotEmpty()) {
                    if (catIndex > 0) {
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, end = 4.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = category.title.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "${items.size} icons",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    val rows = items.chunked(2)
                    rows.forEachIndexed { rowIndex, rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            rowItems.forEach { option ->
                                val selected = option == currentIcon
                                val cardScale by animateFloatAsState(
                                    targetValue = if (selected) 1.02f else 1f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                    label = "card_scale_${option.name}",
                                )

                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .graphicsLayer {
                                            scaleX = cardScale
                                            scaleY = cardScale
                                        }
                                        .clip(RoundedCornerShape(22.dp))
                                        .clickable { onSelect(option) },
                                    shape = RoundedCornerShape(22.dp),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLow
                                    },
                                    border = BorderStroke(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                        },
                                    ),
                                ) {
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        ) {
                                            listOf(
                                                option.themePalette.primary,
                                                option.themePalette.secondary,
                                            ).forEach { swatch ->
                                                Box(
                                                    modifier = Modifier
                                                        .size(9.dp)
                                                        .clip(CircleShape)
                                                        .background(swatch)
                                                        .border(
                                                            width = 0.8.dp,
                                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                                            shape = CircleShape,
                                                        ),
                                                )
                                            }
                                        }
                                        if (selected) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(10.dp)
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    painter = painterResource(id = R.drawable.check),
                                                    contentDescription = "Selected",
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        }

                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 15.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            AppIconPreview(
                                                icon = option,
                                                size = 62.dp,
                                                animate = true,
                                            )

                                            Spacer(modifier = Modifier.height(10.dp))

                                            Text(
                                                text = option.label,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )

                                            Spacer(modifier = Modifier.height(2.dp))

                                            Text(
                                                text = option.subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                            if (rowItems.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                        if (rowIndex < rows.lastIndex) {
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Your launcher may take a few seconds to refresh. Matching splash animations appear on Android 13+.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
