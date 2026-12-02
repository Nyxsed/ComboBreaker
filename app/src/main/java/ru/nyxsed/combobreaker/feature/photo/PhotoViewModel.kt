package ru.nyxsed.combobreaker.feature.photo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface PhotoState {
    data object Idle : PhotoState
    data object Working : PhotoState

    /** The card of a search by photo; the screen opens it once. */
    data class CardFound(val scryfallId: String) : PhotoState

    /** The cards of a deck photo; the screen takes them once. */
    data class DeckRead(val deck: RecognizedDeck) : PhotoState

    /** The cards are in the list of the form; what is left is to say what to check. */
    data class DeckAdded(val notFound: List<String>?) : PhotoState

    data class Failed(val error: PhotoError) : PhotoState
}

/** Recognition of one photo at a time, for the card search and for a new deck. */
@HiltViewModel
class PhotoViewModel @Inject constructor(
    private val recognizeCards: RecognizeCardsUseCase,
) : ViewModel() {

    private val _state = MutableStateFlow<PhotoState>(PhotoState.Idle)
    val state: StateFlow<PhotoState> = _state.asStateFlow()

    fun onCardPhoto(uri: String) = recognize {
        when (val result = recognizeCards.centralCard(uri)) {
            is PhotoResult.Success -> PhotoState.CardFound(result.value)
            is PhotoResult.Failure -> PhotoState.Failed(result.error)
        }
    }

    fun onDeckPhoto(uri: String) = recognize {
        when (val result = recognizeCards.deck(uri)) {
            is PhotoResult.Success -> PhotoState.DeckRead(result.value)
            is PhotoResult.Failure -> PhotoState.Failed(result.error)
        }
    }

    fun onCardOpened() {
        _state.value = PhotoState.Idle
    }

    fun onDeckTaken() {
        val read = _state.value as? PhotoState.DeckRead ?: return
        _state.value = PhotoState.DeckAdded(read.deck.notFound)
    }

    private fun recognize(request: suspend () -> PhotoState) {
        if (_state.value == PhotoState.Working) return
        _state.value = PhotoState.Working
        viewModelScope.launch { _state.value = request() }
    }
}
