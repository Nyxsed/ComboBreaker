package ru.nyxsed.combobreaker.core.designsystem.theme

import androidx.compose.ui.graphics.Color

/*
 * Night City Cyberpunk: a blue-black interface where signal yellow marks the main action, cyan
 * marks what is active and red-pink warns. In daylight the same signals sit on a cool grey, with
 * darker cyan for text, and nothing glows.
 */

internal val NightCityDarkColors = AppColors(
    background = Color(0xFF07090E),
    surface = Color(0xFF0C1018),
    surfaceVariant = Color(0xFF172030),
    surfaceElevated = Color(0xFF121927),
    cardBackground = Color(0xFF0F151F),
    primary = Color(0xFF45E6EE),
    onPrimary = Color(0xFF00282B),
    primaryContainer = Color(0xFF083D43),
    onPrimaryContainer = Color(0xFFBBFAFF),
    secondary = Color(0xFFF7EA3A),
    onSecondary = Color(0xFF1F1D00),
    secondaryContainer = Color(0xFF3D3900),
    onSecondaryContainer = Color(0xFFFFF9A6),
    tertiary = Color(0xFFFF6B86),
    onTertiary = Color(0xFF3F0011),
    tertiaryContainer = Color(0xFF571022),
    onTertiaryContainer = Color(0xFFFFD9DF),
    accent = Color(0xFFFCEE0A),
    action = Color(0xFFFCEE0A),
    onAction = Color(0xFF0B0B00),
    textPrimary = Color(0xFFE8F2F4),
    textSecondary = Color(0xFFA3B7C1),
    textDisabled = Color(0xFF5F6D77),
    disabledContainer = Color(0xFF1A222C),
    border = Color(0xFF255260),
    divider = Color(0xFF182934),
    selected = Color(0xFF0F3A42),
    onSelected = Color(0xFFD8FDFF),
    success = Color(0xFF55F0A2),
    warning = Color(0xFFFFB22E),
    warningContainer = Color(0xFF432C00),
    onWarningContainer = Color(0xFFFFE0AA),
    error = Color(0xFFFF6676),
    onError = Color(0xFF3A0008),
    errorContainer = Color(0xFF50101A),
    onErrorContainer = Color(0xFFFFD9DD),
)

internal val NightCityDarkEffects = AppEffects(
    cardGradient = listOf(Color(0xFF0B2A33), Color(0xFF0F151F)),
    headerOverlay = listOf(Color(0xCC0A404C), Color(0xD90B1220), Color(0xFF07090E)),
    headerArtAlpha = 0.45f,
    selectedBorder = Color(0xFF45E6EE),
    focusBorder = Color(0xFFFCEE0A),
    shadow = Color(0xFF000000),
    glow = Color(0xFF2EE6F2),
    scrim = Color(0xF005070B),
)

internal val NightCityLightColors = AppColors(
    background = Color(0xFFEEF1EC),
    surface = Color(0xFFFAFBF7),
    surfaceVariant = Color(0xFFE1E7E1),
    surfaceElevated = Color(0xFFFFFFFF),
    cardBackground = Color(0xFFFCFDF9),
    primary = Color(0xFF005F6A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB8F0F5),
    onPrimaryContainer = Color(0xFF001F23),
    secondary = Color(0xFF5B5200),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF6EA52),
    onSecondaryContainer = Color(0xFF1E1B00),
    tertiary = Color(0xFFAD1038),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFD9DD),
    onTertiaryContainer = Color(0xFF400010),
    accent = Color(0xFF007C89),
    action = Color(0xFFF5E200),
    onAction = Color(0xFF111000),
    textPrimary = Color(0xFF0D141A),
    textSecondary = Color(0xFF3D4B54),
    textDisabled = Color(0xFF879298),
    disabledContainer = Color(0xFFDBE1DC),
    border = Color(0xFF86A0A6),
    divider = Color(0xFFD1D9D4),
    selected = Color(0xFFCBEEF1),
    onSelected = Color(0xFF00252A),
    success = Color(0xFF106635),
    warning = Color(0xFF754600),
    warningContainer = Color(0xFFFFE0A8),
    onWarningContainer = Color(0xFF331F00),
    error = Color(0xFFA8001E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDADB),
    onErrorContainer = Color(0xFF40000A),
)

internal val NightCityLightEffects = AppEffects(
    cardGradient = listOf(Color(0xFFDDF4F5), Color(0xFFFCFDF9)),
    headerOverlay = listOf(Color(0xA6B8F0F5), Color(0xE6E4F1F0), Color(0xFFEEF1EC)),
    headerArtAlpha = 0.35f,
    selectedBorder = Color(0xFF007C89),
    focusBorder = Color(0xFF0D141A),
    shadow = Color(0xFF20343C),
    glow = null,
    scrim = Color(0xF005070B),
)
