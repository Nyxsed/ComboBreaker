package ru.nyxsed.combobreaker.feature.settings

import androidx.lifecycle.SavedStateHandle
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
import ru.nyxsed.combobreaker.core.domain.repository.AppThemeRepository
import ru.nyxsed.combobreaker.core.domain.usecase.ObserveThemeSettingsUseCase
import ru.nyxsed.combobreaker.core.model.AppTheme
import ru.nyxsed.combobreaker.core.model.AppThemeSettings
import ru.nyxsed.combobreaker.core.model.ThemeMode
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import javax.inject.Inject

data class AppearanceUiState(
    val settings: UiState<AppThemeSettings> = UiState.Loading,
    /** The theme being looked at; `null` shows the applied one. Looking does not apply it. */
    val previewed: AppTheme? = null,
    /** Error of the last user action, shown once as a snackbar. */
    val actionError: AppError? = null,
) {
    private val applied: AppTheme? get() = (settings as? UiState.Success)?.data?.theme

    val shownTheme: AppTheme get() = previewed ?: applied ?: AppThemeSettings().theme

    val canApply: Boolean get() = applied != null && shownTheme != applied
}

@HiltViewModel
class AppearanceViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    observeThemeSettings: ObserveThemeSettingsUseCase,
    private val repository: AppThemeRepository,
) : ViewModel() {

    private val actionError = MutableStateFlow<AppError?>(null)
    private val previewed = savedStateHandle.getStateFlow<String?>(PREVIEWED, null)
    private val retryTrigger = RetryTrigger()
    private val settings = retryTrigger.restartable { observeThemeSettings().asUiState() }

    val uiState: StateFlow<AppearanceUiState> =
        combine(settings, previewed, actionError) { settings, previewed, error ->
            AppearanceUiState(settings, AppTheme.entries.firstOrNull { it.name == previewed }, error)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppearanceUiState())

    fun onThemePreview(theme: AppTheme) {
        savedStateHandle[PREVIEWED] = theme.name
    }

    /** Applies the theme being looked at to the whole app. */
    fun onApply() {
        val theme = uiState.value.shownTheme
        launchAction { repository.setTheme(theme) }
    }

    fun onThemeModeSelected(mode: ThemeMode) = launchAction { repository.setThemeMode(mode) }

    fun onActionErrorShown() = actionError.update { null }

    fun onRetry() = retryTrigger.retry()

    private fun launchAction(action: suspend () -> AppResult<Unit>) {
        viewModelScope.launch {
            action().onFailure { error -> actionError.update { error } }
        }
    }

    private companion object {
        const val PREVIEWED = "previewed_theme"
    }
}
