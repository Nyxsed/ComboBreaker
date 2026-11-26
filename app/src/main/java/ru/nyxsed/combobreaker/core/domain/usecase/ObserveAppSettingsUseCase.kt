package ru.nyxsed.combobreaker.core.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import ru.nyxsed.combobreaker.core.domain.repository.SettingsRepository
import ru.nyxsed.combobreaker.core.model.AppSettings
import javax.inject.Inject

/** Shared by the app root (theme) and the Settings screen. */
class ObserveAppSettingsUseCase @Inject constructor(
    private val settingsRepository: SettingsRepository,
) {
    operator fun invoke(): Flow<AppSettings> = settingsRepository.settings.distinctUntilChanged()
}
