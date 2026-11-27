package ru.nyxsed.combobreaker.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * The color tokens of a theme, named by what they are for. Screens take colors from here or from
 * the Material color scheme made of these tokens ([toColorScheme]); they never write colors of
 * their own.
 */
@Immutable
data class AppColors(
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    /** Menus, dialogs, bars: what lies above the page. */
    val surfaceElevated: Color,
    val cardBackground: Color,
    /** Accent that is readable as text on the surfaces. */
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color,
    val onSecondary: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    val tertiary: Color,
    val onTertiary: Color,
    val tertiaryContainer: Color,
    val onTertiaryContainer: Color,
    /** The decorative accent: stripes, ticks, indicators. Not meant for text. */
    val accent: Color,
    /** Fill of the main action. */
    val action: Color,
    val onAction: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textDisabled: Color,
    val disabledContainer: Color,
    val border: Color,
    val divider: Color,
    /** Background of a chosen element. */
    val selected: Color,
    val onSelected: Color,
    val success: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
)

/** Visual effects of a theme. Card pictures are never covered or tinted by any of them. */
@Immutable
data class AppEffects(
    /** Background of highlighted cards, from the start to the end. */
    val cardGradient: List<Color>,
    /** Laid over the enlarged art behind a deck's title, from the top to the bottom. */
    val headerOverlay: List<Color>,
    /** How visible that art is. */
    val headerArtAlpha: Float,
    val selectedBorder: Color,
    val focusBorder: Color,
    val shadow: Color,
    /** Glow of main actions, chosen tabs and key figures; `null` for a theme without glow. */
    val glow: Color?,
    /** Behind a picture shown large. */
    val scrim: Color,
)
