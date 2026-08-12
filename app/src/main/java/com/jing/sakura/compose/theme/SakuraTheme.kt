package com.jing.sakura.compose.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.colorResource
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import com.jing.sakura.R


@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun SakuraTheme(content: @Composable () -> Unit) {
    val pink400 = colorResource(id = R.color.pink400)
    val bgDark = colorResource(id = R.color.bg_dark)
    val bgDarkVariant = colorResource(id = R.color.bg_dark_variant)
    val surfaceElevated = colorResource(id = R.color.surface_elevated)
    val tvDarkColors = darkColorScheme(
        border = pink400,
        primary = pink400,
        onPrimary = colorResource(id = R.color.gray50),
        background = bgDark,
        onBackground = colorResource(id = R.color.gray100),
        surface = bgDarkVariant,
        onSurface = colorResource(id = R.color.gray100),
        surfaceVariant = surfaceElevated,
        onSurfaceVariant = colorResource(id = R.color.gray200)
    )

    val material3ThemeColors = androidx.compose.material3.darkColorScheme(
        primary = tvDarkColors.primary,
        onPrimary = tvDarkColors.onPrimary,
        primaryContainer = tvDarkColors.primaryContainer,
        onPrimaryContainer = tvDarkColors.onPrimaryContainer,
        inversePrimary = tvDarkColors.inversePrimary,
        secondary = tvDarkColors.secondary,
        onSecondary = tvDarkColors.onSecondary,
        secondaryContainer = tvDarkColors.secondaryContainer,
        onSecondaryContainer = tvDarkColors.onSecondaryContainer,
        tertiary = tvDarkColors.tertiary,
        onTertiary = tvDarkColors.onTertiary,
        tertiaryContainer = tvDarkColors.tertiaryContainer,
        onTertiaryContainer = tvDarkColors.onTertiaryContainer,
        background = tvDarkColors.background,
        onBackground = tvDarkColors.onBackground,
        surface = tvDarkColors.surface,
        onSurface = tvDarkColors.onSurface,
        surfaceVariant = tvDarkColors.surfaceVariant,
        onSurfaceVariant = tvDarkColors.onSurfaceVariant,
        surfaceTint = tvDarkColors.surfaceTint,
        inverseSurface = tvDarkColors.inverseSurface,
        inverseOnSurface = tvDarkColors.inverseOnSurface,
        error = tvDarkColors.error,
        onError = tvDarkColors.onError,
        errorContainer = tvDarkColors.errorContainer,
        onErrorContainer = tvDarkColors.onErrorContainer,
        outline = tvDarkColors.border,
        outlineVariant = tvDarkColors.borderVariant,
        scrim = tvDarkColors.scrim
    )
    MaterialTheme(colorScheme = tvDarkColors) {
        androidx.compose.material3.MaterialTheme(
            colorScheme = material3ThemeColors,
            content = content
        )
    }
}