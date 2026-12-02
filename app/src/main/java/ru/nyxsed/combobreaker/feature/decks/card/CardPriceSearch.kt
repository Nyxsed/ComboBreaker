package ru.nyxsed.combobreaker.feature.decks.card

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.usecase.FindCardPricesUseCase

/** The price search of a card page; every page of a card has its own. */
internal class CardPriceSearch(
    private val scope: CoroutineScope,
    private val findCardPrices: FindCardPricesUseCase,
) {
    private val _state = MutableStateFlow<CardPricesState>(CardPricesState.Idle)
    val state: StateFlow<CardPricesState> = _state.asStateFlow()
    private var search: Job? = null

    /** Looks the card up in the shop. A search that is still running is not started twice. */
    fun find(cardName: String) {
        if (search?.isActive == true) return
        _state.value = CardPricesState.Loading
        search = scope.launch {
            _state.value = when (val result = findCardPrices(cardName)) {
                is AppResult.Success -> CardPricesState.Loaded(result.data)
                is AppResult.Failure -> CardPricesState.Failed(result.error)
            }
        }
    }
}
