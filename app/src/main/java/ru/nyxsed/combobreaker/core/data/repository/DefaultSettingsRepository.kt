package ru.nyxsed.combobreaker.core.data.repository

import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.data.error.localCall
import ru.nyxsed.combobreaker.core.datastore.SettingsDataSource
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.SettingsRepository
import ru.nyxsed.combobreaker.core.model.AppSettings
import ru.nyxsed.combobreaker.core.model.ThemeMode
import javax.inject.Inject

class DefaultSettingsRepository @Inject constructor(
    private val dataSource: SettingsDataSource,
) : SettingsRepository {

    override val settings: Flow<AppSettings> = dataSource.settings

    override suspend fun setThemeMode(mode: ThemeMode): AppResult<Unit> =
        localCall { dataSource.setThemeMode(mode) }

    override suspend fun setUseDynamicColor(enabled: Boolean): AppResult<Unit> =
        localCall { dataSource.setUseDynamicColor(enabled) }
}
