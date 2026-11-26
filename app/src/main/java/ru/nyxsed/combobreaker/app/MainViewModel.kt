package ru.nyxsed.combobreaker.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import ru.nyxsed.combobreaker.core.domain.usecase.ObserveAppSettingsUseCase
import ru.nyxsed.combobreaker.core.model.AppSettings
import javax.inject.Inject

/** App-wide state: settings that affect the whole UI (theme). */
@HiltViewModel
class MainViewModel @Inject constructor(
    observeAppSettings: ObserveAppSettingsUseCase,
) : ViewModel() {

    /** `null` until the settings are read for the first time. */
    val settings: StateFlow<AppSettings?> =
        observeAppSettings().stateIn(viewModelScope, SharingStarted.Eagerly, null)
}
