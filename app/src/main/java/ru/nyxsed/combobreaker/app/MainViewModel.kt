package ru.nyxsed.combobreaker.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.usecase.ObserveThemeSettingsUseCase
import ru.nyxsed.combobreaker.core.model.AppThemeSettings
import javax.inject.Inject

/** App-wide state: settings that affect the whole UI (theme), and start-up upkeep of local data. */
@HiltViewModel
class MainViewModel @Inject constructor(
    observeThemeSettings: ObserveThemeSettingsUseCase,
    deckRepository: DeckRepository,
) : ViewModel() {

    init {
        // Decks saved before face cards existed get one. A failure only leaves the placeholder;
        // it is tried again on the next start.
        viewModelScope.launch { deckRepository.assignMissingFaceCards() }
    }

    /** `null` until the settings are read for the first time. */
    val settings: StateFlow<AppThemeSettings?> =
        observeThemeSettings().stateIn(viewModelScope, SharingStarted.Eagerly, null)
}
