package ru.nyxsed.combobreaker.core.datastore

import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.model.AppSettings
import ru.nyxsed.combobreaker.core.model.ThemeMode

/** Local storage of [AppSettings]. */
interface SettingsDataSource {
    val settings: Flow<AppSettings>

    suspend fun setThemeMode(mode: ThemeMode)

    suspend fun setUseDynamicColor(enabled: Boolean)
}
