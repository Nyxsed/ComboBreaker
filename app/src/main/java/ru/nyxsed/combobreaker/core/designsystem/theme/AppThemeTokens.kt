package ru.nyxsed.combobreaker.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import ru.nyxsed.combobreaker.core.model.AppTheme

/** How a theme ornaments headers and bars. */
enum class Ornament {
    NONE,

    /** Rounded accent bars before a header and a thick rounded line under the top bar. */
    CAPSULE,

    /** A square tick and a hairline, as on a head-up display. */
    HUD,
}

/**
 * Everything that makes a theme: components read it and never ask which theme is chosen, so one
 * set of components and screens serves all of them.
 */
@Immutable
data class AppThemeTokens(
    val theme: AppTheme,
    val isDark: Boolean,
    val colors: AppColors,
    val effects: AppEffects,
    val shapes: AppShapes,
    val typography: AppTypography,
    val ornament: Ornament,
)

fun appThemeTokens(theme: AppTheme, isDark: Boolean): AppThemeTokens = when (theme) {
    AppTheme.MOXFIELD -> AppThemeTokens(
        theme = theme,
        isDark = isDark,
        colors = if (isDark) MoxfieldDarkColors else MoxfieldLightColors,
        effects = if (isDark) MoxfieldDarkEffects else MoxfieldLightEffects,
        shapes = MoxfieldShapes,
        typography = MoxfieldTypography,
        ornament = Ornament.NONE,
    )
    AppTheme.STARDUST -> AppThemeTokens(
        theme = theme,
        isDark = isDark,
        colors = if (isDark) StardustDarkColors else StardustLightColors,
        effects = if (isDark) StardustDarkEffects else StardustLightEffects,
        shapes = StardustShapes,
        typography = StardustTypography,
        ornament = Ornament.CAPSULE,
    )
    AppTheme.CYBERPUNK -> AppThemeTokens(
        theme = theme,
        isDark = isDark,
        colors = if (isDark) NightCityDarkColors else NightCityLightColors,
        effects = if (isDark) NightCityDarkEffects else NightCityLightEffects,
        shapes = NightCityShapes,
        typography = NightCityTypography,
        ornament = Ornament.HUD,
    )
}

internal val LocalAppThemeTokens = staticCompositionLocalOf { appThemeTokens(AppTheme.MOXFIELD, isDark = true) }

/** The tokens of the current theme, next to `MaterialTheme.colorScheme` and the others. */
val MaterialTheme.tokens: AppThemeTokens
    @Composable
    @ReadOnlyComposable
    get() = LocalAppThemeTokens.current
