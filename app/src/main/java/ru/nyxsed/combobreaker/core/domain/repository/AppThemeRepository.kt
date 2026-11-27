package ru.nyxsed.combobreaker.core.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.model.AppTheme
import ru.nyxsed.combobreaker.core.model.AppThemeSettings
import ru.nyxsed.combobreaker.core.model.ThemeMode

interface AppThemeRepository {
    /** Current settings; falls back to defaults if the settings file is missing or unreadable. */
    val settings: Flow<AppThemeSettings>

    suspend fun setTheme(theme: AppTheme): AppResult<Unit>

    suspend fun setThemeMode(mode: ThemeMode): AppResult<Unit>
}
