package ru.nyxsed.combobreaker.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import ru.nyxsed.combobreaker.core.model.AppTheme

/**
 * Applies a theme of the app. The wallpaper colors of Android are deliberately not used: the
 * chosen theme defines every color. Changing [theme] only changes the values given to the
 * content, which stays composed, so navigation and screen state are kept.
 */
@Composable
fun ComboBreakerTheme(
    theme: AppTheme = AppTheme.MOXFIELD,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val tokens = remember(theme, darkTheme) { appThemeTokens(theme, darkTheme) }
    val colorScheme = remember(tokens) { tokens.colors.toColorScheme(tokens.isDark, tokens.effects.scrim) }
    CompositionLocalProvider(LocalAppThemeTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = tokens.typography.material,
            shapes = tokens.shapes.material,
            content = content,
        )
    }
}
