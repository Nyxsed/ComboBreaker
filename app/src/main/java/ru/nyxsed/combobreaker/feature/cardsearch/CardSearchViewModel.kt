package ru.nyxsed.combobreaker.feature.cardsearch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.CardDataSource
import ru.nyxsed.combobreaker.core.domain.integration.ScryfallCard
import javax.inject.Inject

sealed interface CardSearchState {
    data object Idle : CardSearchState
    data object Loading : CardSearchState
    data object NothingFound : CardSearchState
    data class Failed(val error: AppError) : CardSearchState
    data class Results(
        val cards: List<ScryfallCard>,
        val total: Int,
        val hasMore: Boolean,
        val isLoadingMore: Boolean = false,
    ) : CardSearchState
}

data class CardSearchUiState(
    val query: String = "",
    val search: CardSearchState = CardSearchState.Idle,
)

/** A search of all cards in Scryfall's syntax, for reading: nothing is added anywhere. */
@HiltViewModel
class CardSearchViewModel @Inject constructor(
    private val cardDataSource: CardDataSource,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CardSearchUiState())
    val uiState: StateFlow<CardSearchUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var page = 1

    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query) }
        searchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update { it.copy(search = CardSearchState.Idle) }
        } else {
            // Waits for the user to stop typing, so that each letter is not a request.
            start(SEARCH_DELAY_MILLIS)
        }
    }

    /** The keyboard's search key: no waiting. */
    fun onSearchNow() {
        if (_uiState.value.query.isBlank()) return
        searchJob?.cancel()
        start(0)
    }

    private fun start(delayMillis: Long) {
        _uiState.update { it.copy(search = CardSearchState.Loading) }
        page = 1
        searchJob = viewModelScope.launch {
            delay(delayMillis)
            val result = cardDataSource.search(_uiState.value.query.trim(), page = 1)
            _uiState.update {
                it.copy(
                    search = when (result) {
                        is AppResult.Failure -> CardSearchState.Failed(result.error)
                        is AppResult.Success ->
                            if (result.data.cards.isEmpty()) {
                                CardSearchState.NothingFound
                            } else {
                                CardSearchState.Results(result.data.cards, result.data.totalCards, result.data.hasMore)
                            }
                    },
                )
            }
        }
    }

    fun onLoadMore() {
        val current = _uiState.value.search as? CardSearchState.Results ?: return
        if (!current.hasMore || current.isLoadingMore) return
        _uiState.update { it.copy(search = current.copy(isLoadingMore = true)) }
        searchJob = viewModelScope.launch {
            when (val result = cardDataSource.search(_uiState.value.query.trim(), page = page + 1)) {
                is AppResult.Failure -> _uiState.update { it.copy(search = current.copy(isLoadingMore = false)) }
                is AppResult.Success -> {
                    page++
                    _uiState.update {
                        it.copy(
                            search = CardSearchState.Results(
                                current.cards + result.data.cards,
                                result.data.totalCards,
                                result.data.hasMore,
                            ),
                        )
                    }
                }
            }
        }
    }

    private companion object {
        const val SEARCH_DELAY_MILLIS = 500L
    }
}
