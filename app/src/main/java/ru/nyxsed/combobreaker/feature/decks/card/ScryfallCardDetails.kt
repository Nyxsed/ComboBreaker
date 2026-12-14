package ru.nyxsed.combobreaker.feature.decks.card

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.CardDataSource
import ru.nyxsed.combobreaker.core.domain.integration.ScryfallCard
import ru.nyxsed.combobreaker.core.domain.price.CardPriceRanges
import ru.nyxsed.combobreaker.core.domain.repository.CardPriceCacheRepository
import ru.nyxsed.combobreaker.core.domain.usecase.FindCardPricesUseCase
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import ru.nyxsed.combobreaker.feature.decks.navigation.ScryfallCardRoute
import ru.nyxsed.combobreaker.feature.wishlist.WishlistAddedToast
import ru.nyxsed.combobreaker.feature.wishlist.WishlistManualPromptHost
import ru.nyxsed.combobreaker.feature.wishlist.WishlistViewModel
import javax.inject.Inject

/** A card read from Scryfall, outside any deck: the same page as a deck card, for reading only. */
@HiltViewModel
class ScryfallCardDetailsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val cardDataSource: CardDataSource,
    findCardPrices: FindCardPricesUseCase,
    cardPrices: CardPriceCacheRepository,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<ScryfallCardRoute>()
    private val scryfallId = route.scryfallId
    private val cardName = route.cardName
    private val retryTrigger = RetryTrigger()

    val uiState: StateFlow<UiState<CardDetails>> =
        retryTrigger.restartable { flow { emit(load()) }.asUiState() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    fun onRetry() = retryTrigger.retry()

    private val priceSearch = CardPriceSearch(viewModelScope, findCardPrices, cardPrices)
    val prices: StateFlow<CardPricesState> = priceSearch.state
    val cachedRanges: StateFlow<CardPriceRanges?> = priceSearch.cachedRanges

    init {
        viewModelScope.launch {
            uiState.filterIsInstance<UiState.Success<CardDetails>>()
                .map { it.data.card.name }
                .distinctUntilChanged()
                .collect { priceSearch.observeCached(it) }
        }
    }

    fun onFindPrices() {
        val name = (uiState.value as? UiState.Success)?.data?.card?.name ?: return
        priceSearch.find(name)
    }

    private suspend fun load(): CardDetails {
        val found = if (cardName != null) cardByName(cardName) else cardById(scryfallId)
        // Without rulings the card is still worth reading.
        val rulings = (cardDataSource.rulings(found.id) as? AppResult.Success)?.data.orEmpty()
        val data = found.data
        return CardDetails(
            card = Card(
                id = 0,
                name = found.name,
                oracleId = data.oracleId,
                manaCost = data.manaCost,
                manaValue = data.manaValue,
                typeLine = data.typeLine,
                oracleText = data.oracleText,
                colors = data.colors,
                colorIdentity = data.colorIdentity,
                layout = data.layout,
                power = data.power,
                toughness = data.toughness,
                legalities = data.legalities,
            ),
            entries = emptyList(),
            comboImageUrl = found.imageUrl,
            rulings = rulings,
            printing = found.printing,
            isPreview = true,
        )
    }

    private suspend fun cardById(id: String): ScryfallCard =
        when (val result = cardDataSource.card(id)) {
            is AppResult.Failure -> throw AppException(result.error)
            is AppResult.Success -> result.data
        }

    /** The card by its exact name, as the wish list keeps it. */
    private suspend fun cardByName(name: String): ScryfallCard {
        val batch = when (val result = cardDataSource.findByNames(listOf(name))) {
            is AppResult.Failure -> throw AppException(result.error)
            is AppResult.Success -> result.data
        }
        return batch.found.firstOrNull() ?: throw AppException(AppError.NotFound)
    }
}

@Composable
fun ScryfallCardDetailsScreen(
    onNavigateBack: () -> Unit,
    viewModel: ScryfallCardDetailsViewModel = hiltViewModel(),
    wishlistViewModel: WishlistViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val prices by viewModel.prices.collectAsStateWithLifecycle()
    val cachedRanges by viewModel.cachedRanges.collectAsStateWithLifecycle()
    val wishlistItems by wishlistViewModel.items.collectAsStateWithLifecycle()
    WishlistAddedToast(wishlistViewModel)
    WishlistManualPromptHost(wishlistViewModel)
    CardDetailsContent(
        state = state,
        onNavigateBack = onNavigateBack,
        onRetry = viewModel::onRetry,
        prices = prices,
        cachedRanges = cachedRanges,
        wishlistItems = wishlistItems,
        onFindPrices = viewModel::onFindPrices,
        onAddToWishlist = wishlistViewModel::onAdd,
        onLessWishlist = wishlistViewModel::onLess,
        onMoreWishlist = wishlistViewModel::onMore,
    )
}
