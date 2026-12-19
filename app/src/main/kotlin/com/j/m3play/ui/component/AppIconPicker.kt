/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.j.m3play.ui.component

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.j.m3play.R

enum class AppIconCategory(val title: String) {
    CORE("Core"),
    SEASONS("Seasons"),
    VIBES("Vibes"),
    SPECIAL("Special"),
}

enum class AppIconOption(
    val aliasClassName: String,
    val label: String,
    val subtitle: String,
    val category: AppIconCategory,
    @DrawableRes val backgroundRes: Int,
    @DrawableRes val foregroundRes: Int,
    val foregroundScale: Float = 1.0f,
) {
    DEFAULT(
        aliasClassName = "com.j.m3play.MainActivityDefault",
        label = "Classic",
        subtitle = "Clean light",
        category = AppIconCategory.CORE,
        backgroundRes = R.drawable.ic_launcher_background,
        foregroundRes = R.drawable.ic_app_logo,
        foregroundScale = 1.0f,
    ),
    DARK(
        aliasClassName = "com.j.m3play.MainActivityDark",
        label = "AMOLED Dark",
        subtitle = "Pitch black",
        category = AppIconCategory.CORE,
        backgroundRes = R.drawable.ic_launcher_dark_bg,
        foregroundRes = R.drawable.ic_app_logo_white,
        foregroundScale = 1.0f,
    ),
    SPRING(
        aliasClassName = "com.j.m3play.MainActivitySpring",
        label = "Spring",
        subtitle = "Sakura bloom",
        category = AppIconCategory.SEASONS,
        backgroundRes = R.drawable.ic_launcher_spring_bg,
        foregroundRes = R.drawable.ic_launcher_spring_fg,
        foregroundScale = 1.24f,
    ),
    SUMMER(
        aliasClassName = "com.j.m3play.MainActivitySummer",
        label = "Summer",
        subtitle = "Golden sunset",
        category = AppIconCategory.SEASONS,
        backgroundRes = R.drawable.ic_launcher_summer_bg,
        foregroundRes = R.drawable.ic_launcher_summer_fg,
        foregroundScale = 1.24f,
    ),
    MONSOON(
        aliasClassName = "com.j.m3play.MainActivityMonsoon",
        label = "Monsoon",
        subtitle = "Rainy glow",
        category = AppIconCategory.SEASONS,
        backgroundRes = R.drawable.ic_launcher_monsoon_bg,
        foregroundRes = R.drawable.ic_launcher_monsoon_fg,
        foregroundScale = 1.24f,
    ),
    WINTER(
        aliasClassName = "com.j.m3play.MainActivityWinter",
        label = "Winter",
        subtitle = "Arctic frost",
        category = AppIconCategory.SEASONS,
        backgroundRes = R.drawable.ic_launcher_winter_bg,
        foregroundRes = R.drawable.ic_launcher_winter_fg,
        foregroundScale = 1.24f,
    ),
    DIWALI(
        aliasClassName = "com.j.m3play.MainActivityDiwali",
        label = "Diwali Glow",
        subtitle = "Festive sparks",
        category = AppIconCategory.VIBES,
        backgroundRes = R.drawable.ic_launcher_diwali_bg,
        foregroundRes = R.drawable.ic_launcher_diwali_fg,
        foregroundScale = 1.24f,
    ),
    AURORA(
        aliasClassName = "com.j.m3play.MainActivityAurora",
        label = "Aurora",
        subtitle = "Northern lights",
        category = AppIconCategory.VIBES,
        backgroundRes = R.drawable.ic_launcher_aurora_bg,
        foregroundRes = R.drawable.ic_launcher_aurora_fg,
        foregroundScale = 1.24f,
    ),
    MATRIX(
        aliasClassName = "com.j.m3play.MainActivityMatrix",
        label = "Cyber Matrix",
        subtitle = "Terminal neon",
        category = AppIconCategory.VIBES,
        backgroundRes = R.drawable.ic_launcher_matrix_bg,
        foregroundRes = R.drawable.ic_launcher_matrix_fg,
        foregroundScale = 1.24f,
    ),
    MATCHA(
        aliasClassName = "com.j.m3play.MainActivityMatcha",
        label = "Matcha Zen",
        subtitle = "Botanical calm",
        category = AppIconCategory.VIBES,
        backgroundRes = R.drawable.ic_launcher_matcha_bg,
        foregroundRes = R.drawable.ic_launcher_matcha_fg,
        foregroundScale = 1.24f,
    ),
    GALAXY(
        aliasClassName = "com.j.m3play.MainActivityGalaxy",
        label = "Cosmic Galaxy",
        subtitle = "Nebula orbit",
        category = AppIconCategory.VIBES,
        backgroundRes = R.drawable.ic_launcher_galaxy_bg,
        foregroundRes = R.drawable.ic_launcher_galaxy_fg,
        foregroundScale = 1.24f,
    ),
    LOFI(
        aliasClassName = "com.j.m3play.MainActivityLofi",
        label = "Sunset Lo-Fi",
        subtitle = "Chill twilight",
        category = AppIconCategory.VIBES,
        backgroundRes = R.drawable.ic_launcher_lofi_bg,
        foregroundRes = R.drawable.ic_launcher_lofi_fg,
        foregroundScale = 1.24f,
    ),
    CRIMSON_NEON(
        aliasClassName = "com.j.m3play.MainActivityNeon",
        label = "Crimson Neon",
        subtitle = "Electric flame",
        category = AppIconCategory.SPECIAL,
        backgroundRes = R.drawable.ic_launcher_neon_bg,
        foregroundRes = R.drawable.ic_launcher_neon_fg,
        foregroundScale = 1.24f,
    ),
    FESTIVE(
        aliasClassName = "com.j.m3play.MainActivityFestive",
        label = "Festive",
        subtitle = "Holiday edition",
        category = AppIconCategory.SPECIAL,
        backgroundRes = R.drawable.ic_launcher_festive_bg,
        foregroundRes = R.drawable.ic_launcher_festive_fg,
        foregroundScale = 1.24f,
    ),
    VINYL(
        aliasClassName = "com.j.m3play.MainActivityVinyl",
        label = "Retro Vinyl",
        subtitle = "Studio record",
        category = AppIconCategory.SPECIAL,
        backgroundRes = R.drawable.ic_launcher_vinyl_bg,
        foregroundRes = R.drawable.ic_launcher_vinyl_fg,
        foregroundScale = 1.24f,
    ),
    SYNTHWAVE(
        aliasClassName = "com.j.m3play.MainActivitySynthwave",
        label = "Synthwave",
        subtitle = "Neon horizon",
        category = AppIconCategory.SPECIAL,
        backgroundRes = R.drawable.ic_launcher_synthwave_bg,
        foregroundRes = R.drawable.ic_launcher_synthwave_fg,
        foregroundScale = 1.24f,
    ),
    ROYAL_GOLD(
        aliasClassName = "com.j.m3play.MainActivityGold",
        label = "Royal Gold",
        subtitle = "Obsidian gold",
        category = AppIconCategory.SPECIAL,
        backgroundRes = R.drawable.ic_launcher_gold_bg,
        foregroundRes = R.drawable.ic_launcher_gold_fg,
        foregroundScale = 1.24f,
    ),
    OCEAN_GLASS(
        aliasClassName = "com.j.m3play.MainActivityOcean",
        label = "Ocean Glass",
        subtitle = "Liquid aqua",
        category = AppIconCategory.SPECIAL,
        backgroundRes = R.drawable.ic_launcher_ocean_bg,
        foregroundRes = R.drawable.ic_launcher_ocean_fg,
        foregroundScale = 1.24f,
    ),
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

        Toast.makeText(
            context,
            "App icon changed to ${target.label}. Launcher may take a moment to update.",
            Toast.LENGTH_SHORT,
        ).show()
    }
}

@Composable
fun AppIconPreview(
    icon: AppIconOption,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(percent = 26)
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
                modifier = Modifier.fillMaxSize(),
            )
            Image(
                painter = painterResource(id = icon.foregroundRes),
                contentDescription = icon.label,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .scale(icon.foregroundScale),
            )
        }
    }
}

@Composable
fun AppIconPickerSheet(
    currentIcon: AppIconOption,
    onSelect: (AppIconOption) -> Unit,
    onDismiss: () -> Unit,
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
                text = "Choose from ${AppIconOption.entries.size} handcrafted icons for your home screen",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(18.dp))

            CustomAppIconSection()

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
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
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
                text = "Your launcher may take a few seconds to refresh the icon.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
