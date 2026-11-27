package ru.nyxsed.combobreaker.core.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import ru.nyxsed.combobreaker.core.domain.repository.AppThemeRepository
import ru.nyxsed.combobreaker.core.model.AppThemeSettings
import javax.inject.Inject

/** Shared by the app root and the appearance settings. */
class ObserveThemeSettingsUseCase @Inject constructor(
    private val repository: AppThemeRepository,
) {
    operator fun invoke(): Flow<AppThemeSettings> = repository.settings.distinctUntilChanged()
}
