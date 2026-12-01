package ru.nyxsed.combobreaker.feature.matchups.bulk

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.repository.MatchupRepository
import ru.nyxsed.combobreaker.core.domain.repository.MetagameRepository
import ru.nyxsed.combobreaker.core.model.textOf
import ru.nyxsed.combobreaker.feature.matchups.navigation.BulkPlansRoute
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.Prompt
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.PromptBuilder
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.SideboardAiRunner
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestParameters
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ApiTarget
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.DeckSnapshotFactory
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.LoadMatchupRevisionUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveApiTargetUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveDeckSnapshotUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObservePreparedOpponentsUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.RequestText
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.SendRequest
import java.time.Clock
import java.util.Locale
import javax.inject.Inject

data class BulkPlansUiState(
    val isLoading: Boolean = true,
    val error: AppError? = null,
    /** The opponents of the chosen matchups. */
    val opponents: List<String> = emptyList(),
    /** The rules every one of the requests is made with. */
    val instructions: String = "",
    val knowledgeMode: KnowledgeMode = KnowledgeMode.MODEL_KNOWLEDGE,
    val apiTarget: ApiTarget = ApiTarget(),
    /** The requests wait for the user's "send". */
    val sendRequest: SendRequest? = null,
    val isPreparing: Boolean = false,
    /** The requests are started; the screen should close. */
    val isStarted: Boolean = false,
)

/**
 * New plans of several saved matchups of a deck, asked from the API with the same rules. Each
 * request is the ordinary revision of its matchup (its current plan and comments); the requests go
 * on when the screen is left and save their results themselves, like those of the assistant.
 */
@HiltViewModel
class BulkPlansViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val matchupRepository: MatchupRepository,
    private val observeDeckSnapshot: ObserveDeckSnapshotUseCase,
    private val observePreparedOpponents: ObservePreparedOpponentsUseCase,
    private val metagameRepository: MetagameRepository,
    private val loadRevision: LoadMatchupRevisionUseCase,
    private val promptBuilder: PromptBuilder,
    private val runner: SideboardAiRunner,
    observeApiTarget: ObserveApiTargetUseCase,
    private val clock: Clock,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<BulkPlansRoute>()
    private val deckId = route.deckId

    private val screen = MutableStateFlow(BulkPlansUiState())
    private val apiTarget = observeApiTarget().catch { emit(ApiTarget()) }

    /** The built requests that wait for the confirmation. */
    private var prepared: List<Pair<RequestParameters, Prompt>> = emptyList()

    val uiState: StateFlow<BulkPlansUiState> = combine(screen, apiTarget) { screen, target ->
        screen.copy(apiTarget = target)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BulkPlansUiState())

    init {
        load()
    }

    fun onRetry() = load()

    private fun load() {
        screen.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val chosen = matchupRepository.observeDeckMatchups(deckId).first()
                    .filter { it.matchup.id in route.matchupIds }
                    .sortedBy { route.matchupIds.indexOf(it.matchup.id) }
                if (chosen.isEmpty()) throw AppException(AppError.NotFound)
                screen.update { it.copy(isLoading = false, opponents = chosen.map { plan -> plan.matchup.opponentName }) }
            } catch (e: AppException) {
                screen.update { it.copy(isLoading = false, error = e.error) }
            }
        }
    }

    fun onInstructionsChange(value: String) = screen.update { it.copy(instructions = value) }

    fun onKnowledgeChange(value: KnowledgeMode) = screen.update { it.copy(knowledgeMode = value) }

    /** Builds every request and shows where they go and what they may cost. */
    fun onSendRequest() {
        val state = screen.value
        if (state.isPreparing || state.opponents.isEmpty()) return
        screen.update { it.copy(isPreparing = true, error = null) }
        viewModelScope.launch {
            try {
                val snapshot = observeDeckSnapshot(deckId).first()
                val meta = runCatching { metagameRepository.observeMetagames().first().textOf(snapshot.format) }.getOrNull()
                val opponents = runCatching { observePreparedOpponents(deckId).first() }.getOrDefault(emptyList())
                prepared = route.matchupIds.map { matchupId ->
                    val parameters = loadRevision(deckId, matchupId).copy(
                        additionalInstructions = state.instructions,
                        knowledgeMode = state.knowledgeMode,
                        answerLanguage = answerLanguage(),
                    )
                    parameters to promptBuilder.build(DeckSnapshotFactory.request(snapshot, parameters), meta, opponents)
                }
                val estimate = uiState.value.apiTarget.estimate(
                    prepared.map { (_, prompt) -> RequestText(prompt.instructions, prompt.content, prompt.schema) },
                    clock.instant(),
                )
                screen.update {
                    it.copy(
                        isPreparing = false,
                        sendRequest = SendRequest(
                            ids = prepared.indices.toList(),
                            webSearch = state.knowledgeMode == KnowledgeMode.WEB_RESEARCH,
                            estimate = estimate,
                        ),
                    )
                }
            } catch (e: AppException) {
                screen.update { it.copy(isPreparing = false, error = e.error) }
            }
        }
    }

    fun onSendDismiss() = screen.update { it.copy(sendRequest = null) }

    /** The only place that starts the requests: after the user saw where they go. */
    fun onSendConfirm() {
        screen.update { it.copy(sendRequest = null) }
        prepared.forEach { (parameters, prompt) -> runner.plan(deckId, parameters, false, prompt) }
        prepared = emptyList()
        screen.update { it.copy(isStarted = true) }
    }

    /** The language the model is asked to write in: that of the device. */
    private fun answerLanguage(): String = Locale.getDefault().getDisplayLanguage(Locale.ENGLISH).ifEmpty { "English" }
}
