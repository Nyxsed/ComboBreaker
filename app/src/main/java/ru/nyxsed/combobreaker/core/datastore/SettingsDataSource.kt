package ru.nyxsed.combobreaker.core.datastore

import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.model.AppTheme
import ru.nyxsed.combobreaker.core.model.AppThemeSettings
import ru.nyxsed.combobreaker.core.model.ThemeMode

/** Local storage of [AppThemeSettings]. */
interface SettingsDataSource {
    val settings: Flow<AppThemeSettings>

    suspend fun setTheme(theme: AppTheme)

    suspend fun setThemeMode(mode: ThemeMode)
}
