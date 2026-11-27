package ru.nyxsed.combobreaker.core.designsystem.theme

import androidx.compose.ui.graphics.Color

/*
 * Night City Cyberpunk. Signal yellow leads: headings, the chosen and the main action. Cyan is
 * the counter-accent and marks focus, and a saturated crimson red, with no orange in it, warns.
 * In daylight the same signals sit on yellowish paper with darker tones for text, and nothing
 * glows.
 */

internal val NightCityDarkColors = AppColors(
    background = Color(0xFF0A0A0C),
    surface = Color(0xFF101013),
    surfaceVariant = Color(0xFF201E10),
    surfaceElevated = Color(0xFF17160E),
    cardBackground = Color(0xFF131310),
    primary = Color(0xFFFCEE0A),
    onPrimary = Color(0xFF141200),
    primaryContainer = Color(0xFF423C00),
    onPrimaryContainer = Color(0xFFFFF68C),
    secondary = Color(0xFF00F0FF),
    onSecondary = Color(0xFF00282C),
    secondaryContainer = Color(0xFF00393E),
    onSecondaryContainer = Color(0xFFB6FBFF),
    tertiary = Color(0xFFFF1F4F),
    onTertiary = Color(0xFF120003),
    tertiaryContainer = Color(0xFF8E0026),
    onTertiaryContainer = Color(0xFFFFE2E8),
    accent = Color(0xFFFCEE0A),
    action = Color(0xFFFCEE0A),
    onAction = Color(0xFF0B0B00),
    textPrimary = Color(0xFFF5F4E6),
    textSecondary = Color(0xFFC0BD9A),
    textDisabled = Color(0xFF6D6A52),
    disabledContainer = Color(0xFF222116),
    border = Color(0xFF675F12),
    divider = Color(0xFF2C2A0E),
    selected = Color(0xFF423C00),
    onSelected = Color(0xFFFFF9A8),
    success = Color(0xFF4DF0A0),
    warning = Color(0xFFFFA81C),
    warningContainer = Color(0xFF4A2F00),
    onWarningContainer = Color(0xFFFFDEA8),
    error = Color(0xFFFF1F4F),
    onError = Color(0xFF120003),
    errorContainer = Color(0xFF8E0026),
    onErrorContainer = Color(0xFFFFE2E8),
)

internal val NightCityDarkEffects = AppEffects(
    cardGradient = listOf(Color(0xFF2F2B00), Color(0xFF131310)),
    headerOverlay = listOf(Color(0xCC3D3800), Color(0xD9121106), Color(0xFF0A0A0C)),
    headerArtAlpha = 0.4f,
    selectedBorder = Color(0xFFFCEE0A),
    focusBorder = Color(0xFF00F0FF),
    shadow = Color(0xFF000000),
    glow = Color(0xFFFCEE0A),
    scrim = Color(0xF0060607),
)

internal val NightCityLightColors = AppColors(
    background = Color(0xFFFBF7DA),
    surface = Color(0xFFFFFDEF),
    surfaceVariant = Color(0xFFF3EBB2),
    surfaceElevated = Color(0xFFFFFEF5),
    cardBackground = Color(0xFFFFFDEF),
    primary = Color(0xFF584E00),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFCEE0A),
    onPrimaryContainer = Color(0xFF1C1900),
    secondary = Color(0xFF005F69),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFB5F4F8),
    onSecondaryContainer = Color(0xFF001F23),
    tertiary = Color(0xFFBD002E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFD9DE),
    onTertiaryContainer = Color(0xFF40000E),
    accent = Color(0xFFC2A800),
    action = Color(0xFFFCEE0A),
    onAction = Color(0xFF111000),
    textPrimary = Color(0xFF12110A),
    textSecondary = Color(0xFF47431F),
    textDisabled = Color(0xFF8B8762),
    disabledContainer = Color(0xFFE9E2AC),
    border = Color(0xFFA9991A),
    divider = Color(0xFFE5DC98),
    selected = Color(0xFFFBE93F),
    onSelected = Color(0xFF1C1900),
    success = Color(0xFF0F6233),
    warning = Color(0xFF7A4000),
    warningContainer = Color(0xFFFFDDB5),
    onWarningContainer = Color(0xFF331B00),
    error = Color(0xFFBD002E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFD9DE),
    onErrorContainer = Color(0xFF40000E),
)

internal val NightCityLightEffects = AppEffects(
    cardGradient = listOf(Color(0xFFFFF48F), Color(0xFFFFFDEF)),
    headerOverlay = listOf(Color(0xCCFFF277), Color(0xE6FBF3B5), Color(0xFFFBF7DA)),
    headerArtAlpha = 0.35f,
    selectedBorder = Color(0xFF6B5F00),
    focusBorder = Color(0xFF005F69),
    shadow = Color(0xFF3A3300),
    glow = null,
    scrim = Color(0xF0060607),
)
