package ru.nyxsed.combobreaker.core.data.repository

import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.data.error.localCall
import ru.nyxsed.combobreaker.core.datastore.SettingsDataSource
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.AppThemeRepository
import ru.nyxsed.combobreaker.core.model.AppTheme
import ru.nyxsed.combobreaker.core.model.AppThemeSettings
import ru.nyxsed.combobreaker.core.model.ThemeMode
import javax.inject.Inject

class DefaultAppThemeRepository @Inject constructor(
    private val dataSource: SettingsDataSource,
) : AppThemeRepository {

    override val settings: Flow<AppThemeSettings> = dataSource.settings

    override suspend fun setTheme(theme: AppTheme): AppResult<Unit> =
        localCall { dataSource.setTheme(theme) }

    override suspend fun setThemeMode(mode: ThemeMode): AppResult<Unit> =
        localCall { dataSource.setThemeMode(mode) }
}
