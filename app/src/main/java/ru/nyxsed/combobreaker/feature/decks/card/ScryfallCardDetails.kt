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
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.CardDataSource
import ru.nyxsed.combobreaker.core.domain.usecase.FindCardPricesUseCase
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import ru.nyxsed.combobreaker.feature.decks.navigation.ScryfallCardRoute
import javax.inject.Inject

/** A card read from Scryfall, outside any deck: the same page as a deck card, for reading only. */
@HiltViewModel
class ScryfallCardDetailsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val cardDataSource: CardDataSource,
    findCardPrices: FindCardPricesUseCase,
) : ViewModel() {

    private val scryfallId = savedStateHandle.toRoute<ScryfallCardRoute>().scryfallId
    private val retryTrigger = RetryTrigger()

    val uiState: StateFlow<UiState<CardDetails>> =
        retryTrigger.restartable { flow { emit(load()) }.asUiState() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    fun onRetry() = retryTrigger.retry()

    private val priceSearch = CardPriceSearch(viewModelScope, findCardPrices)
    val prices: StateFlow<CardPricesState> = priceSearch.state

    fun onFindPrices() {
        val name = (uiState.value as? UiState.Success)?.data?.card?.name ?: return
        priceSearch.find(name)
    }

    private suspend fun load(): CardDetails {
        val found = when (val result = cardDataSource.card(scryfallId)) {
            is AppResult.Failure -> throw AppException(result.error)
            is AppResult.Success -> result.data
        }
        // Without rulings the card is still worth reading.
        val rulings = (cardDataSource.rulings(scryfallId) as? AppResult.Success)?.data.orEmpty()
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
}

@Composable
fun ScryfallCardDetailsScreen(
    onNavigateBack: () -> Unit,
    viewModel: ScryfallCardDetailsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val prices by viewModel.prices.collectAsStateWithLifecycle()
    CardDetailsContent(
        state = state,
        onNavigateBack = onNavigateBack,
        onRetry = viewModel::onRetry,
        prices = prices,
        onFindPrices = viewModel::onFindPrices,
    )
}
