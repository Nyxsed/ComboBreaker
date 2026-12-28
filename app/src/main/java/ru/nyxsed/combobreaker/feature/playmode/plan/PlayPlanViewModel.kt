package ru.nyxsed.combobreaker.feature.playmode.plan

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.matchup.parseSeenCards
import ru.nyxsed.combobreaker.core.domain.play.PlayPlan
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.repository.MatchGameRepository
import ru.nyxsed.combobreaker.core.domain.repository.MatchupCommentRepository
import ru.nyxsed.combobreaker.core.domain.usecase.ObservePlayPlanUseCase
import ru.nyxsed.combobreaker.core.model.GameResult
import ru.nyxsed.combobreaker.core.model.MatchGame
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import ru.nyxsed.combobreaker.feature.playmode.navigation.PlayPlanRoute
import javax.inject.Inject

data class PlayPlanContent(
    val deckName: String,
    val plan: PlayPlan,
    /** Which of the two plans is shown. */
    val order: PlayOrder,
)

/** Adding a comment about the match. The typed text is kept separately, so it survives restarts. */
data class CommentFormState(
    val isSaving: Boolean = false,
    /** A comment was just added; the screen says so once. */
    val isAdded: Boolean = false,
    val error: AppError? = null,
)

/** Adding or deleting a game log record; the screen reports a finished action once. */
data class GameFormState(
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    val isUpdated: Boolean = false,
    val isDeleted: Boolean = false,
    val error: AppError? = null,
)

/**
 * The deck and the plan are read-only here. The only things play mode writes are comments about
 * the match and game log records; comments are read and edited on the matchup in the deck.
 */
@HiltViewModel
class PlayPlanViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    deckRepository: DeckRepository,
    observePlayPlan: ObservePlayPlanUseCase,
    private val comments: MatchupCommentRepository,
    private val gameRepository: MatchGameRepository,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<PlayPlanRoute>()
    private val retryTrigger = RetryTrigger()
    private val order = savedStateHandle.getStateFlow(KEY_ORDER, PlayOrder.ON_THE_PLAY)

    /** The comment being typed; it is stored only when the user adds it. */
    val commentDraft: StateFlow<String> = savedStateHandle.getStateFlow(KEY_COMMENT, "")

    private val form = MutableStateFlow(CommentFormState())
    val commentForm: StateFlow<CommentFormState> = form

    private val gameFormState = MutableStateFlow(GameFormState())
    val gameForm: StateFlow<GameFormState> = gameFormState

    /** The recorded games of this matchup, newest first. */
    val games: StateFlow<List<MatchGame>> = gameRepository.observeGames(route.matchupId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val uiState: StateFlow<UiState<PlayPlanContent>> =
        retryTrigger.restartable {
            combine(
                deckRepository.observeDeck(route.deckId),
                observePlayPlan(route.deckId, route.matchupId),
                order,
            ) { deck, plan, order ->
                if (deck == null || plan == null) throw AppException(AppError.NotFound)
                PlayPlanContent(deckName = deck.name, plan = plan, order = order)
            }.asUiState()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    fun onRetry() = retryTrigger.retry()

    fun onOrderSelected(order: PlayOrder) {
        savedStateHandle[KEY_ORDER] = order
    }

    fun onCommentChange(text: String) {
        savedStateHandle[KEY_COMMENT] = text
    }

    fun onCommentAdd() {
        val text = commentDraft.value
        if (text.isBlank() || form.value.isSaving) return
        form.value = CommentFormState(isSaving = true)
        viewModelScope.launch {
            form.value = when (val result = comments.addComment(route.matchupId, text)) {
                is AppResult.Success -> {
                    savedStateHandle[KEY_COMMENT] = ""
                    CommentFormState(isAdded = true)
                }
                // The text stays in the field, so that nothing has to be typed again.
                is AppResult.Failure -> CommentFormState(error = result.error)
            }
        }
    }

    fun onCommentMessageShown() = form.update { it.copy(isAdded = false, error = null) }

    fun onAddGame(result: GameResult, playOrder: PlayOrder, seenCardsText: String) {
        if (gameFormState.value.isSaving) return
        val seenCards = parseSeenCards(seenCardsText)
        gameFormState.value = GameFormState(isSaving = true)
        viewModelScope.launch {
            gameFormState.value = when (
                val added = gameRepository.addGame(
                    deckId = route.deckId,
                    matchupId = route.matchupId,
                    gameNumber = 1,
                    result = result,
                    playOrder = playOrder,
                    seenCards = seenCards,
                )
            ) {
                is AppResult.Success -> GameFormState(isSaved = true)
                is AppResult.Failure -> GameFormState(error = added.error)
            }
        }
    }

    fun onUpdateGame(
        gameId: Long,
        result: GameResult,
        playOrder: PlayOrder,
        seenCardsText: String,
    ) {
        if (gameFormState.value.isSaving) return
        val seenCards = parseSeenCards(seenCardsText)
        gameFormState.value = GameFormState(isSaving = true)
        viewModelScope.launch {
            gameFormState.value = when (
                val updated = gameRepository.updateGame(
                    deckId = route.deckId,
                    matchupId = route.matchupId,
                    gameId = gameId,
                    result = result,
                    playOrder = playOrder,
                    seenCards = seenCards,
                )
            ) {
                is AppResult.Success -> GameFormState(isUpdated = true)
                is AppResult.Failure -> GameFormState(error = updated.error)
            }
        }
    }

    fun onDeleteGame(gameId: Long) {
        if (gameFormState.value.isSaving) return
        gameFormState.value = GameFormState(isSaving = true)
        viewModelScope.launch {
            gameFormState.value = when (val deleted = gameRepository.deleteGame(gameId)) {
                is AppResult.Success -> GameFormState(isDeleted = true)
                is AppResult.Failure -> GameFormState(error = deleted.error)
            }
        }
    }

    fun onGameMessageShown() = gameFormState.update {
        it.copy(isSaved = false, isUpdated = false, isDeleted = false, error = null)
    }

    private companion object {
        const val KEY_COMMENT = "match_comment"
        const val KEY_ORDER = "play_order"
    }
}
