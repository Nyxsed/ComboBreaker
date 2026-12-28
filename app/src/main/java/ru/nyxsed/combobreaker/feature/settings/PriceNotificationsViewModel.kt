package ru.nyxsed.combobreaker.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.datastore.SettingsDataSource
import javax.inject.Inject

/** The choice to be told when a wish list card reaches a new lowest price. */
@HiltViewModel
class PriceNotificationsViewModel @Inject constructor(
    private val settings: SettingsDataSource,
) : ViewModel() {

    val enabled: StateFlow<Boolean> = settings.wishlistPriceNotificationsEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun onToggle(enabled: Boolean) {
        viewModelScope.launch { settings.setWishlistPriceNotificationsEnabled(enabled) }
    }
}
