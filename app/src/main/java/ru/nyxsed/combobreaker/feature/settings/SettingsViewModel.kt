package ru.nyxsed.combobreaker.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.error.onFailure
import ru.nyxsed.combobreaker.core.domain.repository.SettingsRepository
import ru.nyxsed.combobreaker.core.domain.usecase.ObserveAppSettingsUseCase
import ru.nyxsed.combobreaker.core.model.AppSettings
import ru.nyxsed.combobreaker.core.model.ThemeMode
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import javax.inject.Inject

data class SettingsScreenState(
    val settings: UiState<AppSettings> = UiState.Loading,
    /** Error of the last user action, shown once as a snackbar. */
    val actionError: AppError? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    observeAppSettings: ObserveAppSettingsUseCase,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val actionError = MutableStateFlow<AppError?>(null)

    val uiState: StateFlow<SettingsScreenState> =
        combine(observeAppSettings().asUiState(), actionError, ::SettingsScreenState)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsScreenState())

    fun onThemeModeSelected(mode: ThemeMode) = launchAction { settingsRepository.setThemeMode(mode) }

    fun onDynamicColorChanged(enabled: Boolean) = launchAction { settingsRepository.setUseDynamicColor(enabled) }

    fun onActionErrorShown() = actionError.update { null }

    private fun launchAction(action: suspend () -> AppResult<Unit>) {
        viewModelScope.launch {
            action().onFailure { error -> actionError.update { error } }
        }
    }
}
