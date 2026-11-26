package ru.nyxsed.combobreaker.core.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.model.AppSettings
import ru.nyxsed.combobreaker.core.model.ThemeMode

interface SettingsRepository {
    /** Current settings; falls back to defaults if the settings file is missing or unreadable. */
    val settings: Flow<AppSettings>

    suspend fun setThemeMode(mode: ThemeMode): AppResult<Unit>

    suspend fun setUseDynamicColor(enabled: Boolean): AppResult<Unit>
}
