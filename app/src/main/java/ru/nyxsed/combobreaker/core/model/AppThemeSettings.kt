package ru.nyxsed.combobreaker.core.model

/** The user's appearance preferences, stored on the device. */
data class AppThemeSettings(
    val theme: AppTheme = AppTheme.MOXFIELD,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
)

/**
 * A visual theme of the app. Stored by [name]: do not rename existing entries.
 */
enum class AppTheme {
    MOXFIELD,
    STARDUST,
    CYBERPUNK,
}

/** Light or dark variant of the chosen theme. */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}
