package ru.nyxsed.combobreaker.feature.wishlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.WishlistRepository
import ru.nyxsed.combobreaker.core.domain.usecase.RefreshWishlistPricesUseCase
import ru.nyxsed.combobreaker.core.model.WishlistItem
import javax.inject.Inject

/** The wish list: the cards the user means to buy, and the number of copies of each. */
@HiltViewModel
class WishlistViewModel @Inject constructor(
    private val wishlist: WishlistRepository,
    private val refreshPrices: RefreshWishlistPricesUseCase,
) : ViewModel() {

    val items: StateFlow<List<WishlistItem>> = wishlist.items
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _updatingPrices = MutableStateFlow(false)
    /** A price update of the whole list is running: the button waits for it. */
    val updatingPrices: StateFlow<Boolean> = _updatingPrices.asStateFlow()

    private val _error = MutableStateFlow<AppError?>(null)
    val error: StateFlow<AppError?> = _error.asStateFlow()

    private val _added = Channel<String>(Channel.BUFFERED)
    /** One event with the card's name for every copy that reached the list; the card page toasts it. */
    val added: Flow<String> = _added.receiveAsFlow()

    /** Adds one copy of the card; a card that is already listed gets one more copy. */
    fun onAdd(cardName: String) {
        viewModelScope.launch {
            when (val result = wishlist.add(cardName)) {
                is AppResult.Success -> _added.send(cardName)
                is AppResult.Failure -> _error.value = result.error
            }
        }
    }

    fun onMore(item: WishlistItem) = change { wishlist.setQuantity(item.name, item.quantity + 1) }

    /** The last copy taken away removes the card from the list. */
    fun onLess(item: WishlistItem) = change { wishlist.setQuantity(item.name, item.quantity - 1) }

    /** Replaces the list with the cards of a text list that was read without unknown lines. */
    fun onReplace(items: List<WishlistItem>) = change { wishlist.replaceAll(items) }

    /** Asks the shop for the prices of every card of the list, one by one. */
    fun onUpdatePrices() {
        if (_updatingPrices.value) return
        val cardNames = items.value.map { it.name }
        if (cardNames.isEmpty()) return
        viewModelScope.launch {
            _updatingPrices.value = true
            try {
                val update = refreshPrices(cardNames)
                // A partly failed update still saves the prices it could get.
                if (update.failed > 0) _error.value = update.firstError ?: AppError.Storage
            } finally {
                _updatingPrices.value = false
            }
        }
    }

    fun onErrorShown() {
        _error.value = null
    }

    private fun change(action: suspend () -> AppResult<Unit>) {
        viewModelScope.launch {
            val result = action()
            if (result is AppResult.Failure) _error.value = result.error
        }
    }
}
