package ru.nyxsed.combobreaker.feature.decks.card

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.price.CardPriceOffer
import ru.nyxsed.combobreaker.core.domain.price.CardPriceRanges
import ru.nyxsed.combobreaker.core.domain.price.CardPrices
import ru.nyxsed.combobreaker.core.domain.price.priceRanges
import ru.nyxsed.combobreaker.core.domain.repository.CardPriceCacheRepository
import ru.nyxsed.combobreaker.core.domain.usecase.FindCardPricesUseCase

/** The price search of a card page; every page of a card has its own. */
internal class CardPriceSearch(
    private val scope: CoroutineScope,
    private val findCardPrices: FindCardPricesUseCase,
    private val cache: CardPriceCacheRepository,
) {
    private val _state = MutableStateFlow<CardPricesState>(CardPricesState.Idle)
    val state: StateFlow<CardPricesState> = _state.asStateFlow()

    private val _cachedRanges = MutableStateFlow<CardPriceRanges?>(null)
    /** What the last saved answer says, shown before a new search. */
    val cachedRanges: StateFlow<CardPriceRanges?> = _cachedRanges.asStateFlow()

    private var search: Job? = null
    private var cachedCardName: String? = null
    private var cached: Job? = null

    /** Looks the card up in the shop. A search that is still running is not started twice. */
    fun find(cardName: String) {
        if (search?.isActive == true) return
        _state.value = CardPricesState.Loading
        search = scope.launch {
            findCardPrices(cardName).collect { prices ->
                _state.value = CardPricesState.Loaded(prices)
                remember(cardName, prices)
            }
        }
    }

    /** Shows the prices saved earlier while no search has answered yet. */
    fun observeCached(cardName: String) {
        if (cachedCardName == cardName) return
        cachedCardName = cardName
        _cachedRanges.value = null
        cached?.cancel()
        cached = scope.launch {
            cache.observeRanges(cardName)
                .catch { _cachedRanges.value = null }
                .collect { _cachedRanges.value = it }
        }
    }

    /**
     * Saves the ranges of every answer, including the regrouping the sets of the card bring: a
     * failed request has nothing to save and leaves the previous prices as they were.
     */
    private suspend fun remember(cardName: String, prices: CardPrices) {
        val offers = prices.offers as? AppResult.Success ?: return
        val bestOffer = offers.data.groups.minByOrNull { it.min }?.let {
            CardPriceOffer(price = it.min, seller = null, url = it.cheapestUrl)
        }
        cache.saveRanges(cardName, offers.data.priceRanges()?.copy(bestOffer = bestOffer), prices.shopName)
    }
}
