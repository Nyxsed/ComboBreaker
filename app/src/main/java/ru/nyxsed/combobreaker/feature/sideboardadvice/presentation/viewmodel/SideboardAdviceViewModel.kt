package ru.nyxsed.combobreaker.feature.sideboardadvice.presentation.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.matchup.SideboardSummary
import ru.nyxsed.combobreaker.core.domain.matchup.summarizeSideboard
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.repository.MatchupRepository
import ru.nyxsed.combobreaker.core.domain.repository.MetagameRepository
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.FormatMetagame
import ru.nyxsed.combobreaker.core.model.MatchupPlan
import ru.nyxsed.combobreaker.core.model.textOf
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardLookup
import ru.nyxsed.combobreaker.feature.sideboardadvice.data.prompt.SideboardAdvicePromptBuilder
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.SideboardAdviceParameters
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.SideboardAdviceResponse
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.SideboardAdviceValidation
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.StoredAdviceAnswer
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.usecase.EvaluateSideboardAdviceUseCase
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.usecase.SideboardAdviceEvaluation
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.usecase.SideboardAdviceJobResult
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.usecase.SideboardAdviceRunner
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.usecase.VerifySideboardAdviceCardsUseCase
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.usecase.toAnswer
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ParseError
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.Prompt
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJobKind
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJobState
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJobs
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.GenerationFailure
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.CostEstimate
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ApiTarget
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveApiTargetUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveDeckSnapshotUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.RequestText
import java.time.Clock
import java.util.Locale
import javax.inject.Inject

enum class SideboardAdviceStep { FORM, EXCHANGE, PREVIEW }

/** The work of one visit, kept across restarts: in the manual mode the user leaves the app. */
@Serializable
data class SideboardAdviceSession(
    val step: SideboardAdviceStep = SideboardAdviceStep.FORM,
    val parameters: SideboardAdviceParameters = SideboardAdviceParameters(),
    val interaction: AIInteractionMode = AIInteractionMode.MANUAL,
    val response: SideboardAdviceResponse? = null,
    /** The API request that runs or has failed. */
    val jobId: Long? = null,
)

data class SideboardAdviceUiState(
    val deck: UiState<DeckSnapshot> = UiState.Loading,
    val userNotes: String? = null,
    val localMeta: String? = null,
    val sideboardSummary: SideboardSummary = SideboardSummary.Empty,
    val session: SideboardAdviceSession = SideboardAdviceSession(),
    val prompt: Prompt? = null,
    val validation: SideboardAdviceValidation? = null,
    val apiTarget: ApiTarget = ApiTarget(),
    val isGenerating: Boolean = false,
    val failure: GenerationFailure? = null,
    val importError: ParseError? = null,
    val isConfirmingSend: Boolean = false,
    val costEstimate: CostEstimate? = null,
    val isVerifying: Boolean = false,
    val error: AppError? = null,
    /** The screen should close. */
    val isClosed: Boolean = false,
) {
    /** The request carries the saved local metagame if it is allowed and included. */
    val sendsLocalMeta: Boolean
        get() = !localMeta.isNullOrBlank() && session.parameters.includeLocalMeta
}

/**
 * A sideboard review through an API or by hand. The saved matchup plans show which sideboard
 * cards are unused or rarely used; the answer suggests swaps for them, checked against the deck.
 * Nothing is saved and nothing is sent without confirmation.
 */
@HiltViewModel
class SideboardAdviceViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    observeDeckSnapshot: ObserveDeckSnapshotUseCase,
    deckRepository: DeckRepository,
    metagameRepository: MetagameRepository,
    matchupRepository: MatchupRepository,
    private val promptBuilder: SideboardAdvicePromptBuilder,
    private val evaluate: EvaluateSideboardAdviceUseCase,
    private val verifyCards: VerifySideboardAdviceCardsUseCase,
    private val runner: SideboardAdviceRunner,
    private val jobs: AiJobs,
    observeApiTarget: ObserveApiTargetUseCase,
    private val clock: Clock,
) : ViewModel() {

    val deckId: Long = checkNotNull(savedStateHandle[DECK_ID_ARGUMENT])

    private val json = Json { ignoreUnknownKeys = true }
    private val session = MutableStateFlow(restoreSession())
    private val screen = MutableStateFlow(SideboardAdviceUiState())
    private val lookups = MutableStateFlow<Map<String, CardLookup>>(emptyMap())
    private val retryTrigger = RetryTrigger()
    private var verificationJob: Job? = null

    private val deck = retryTrigger.restartable { observeDeckSnapshot(deckId).asUiState() }
    private val notes = retryTrigger.restartable {
        deckRepository.observeDeck(deckId).map { it?.notes }.catch { emit(null) }
    }
    private val deckCards = retryTrigger.restartable {
        deckRepository.observeDeckCards(deckId).catch { emit(emptyList()) }
    }
    private val metagames = retryTrigger.restartable {
        metagameRepository.observeMetagames().catch { emit(emptyList()) }
    }
    private val plans = retryTrigger.restartable {
        matchupRepository.observeDeckMatchups(deckId).catch { emit(emptyList()) }
    }
    // Unreadable settings leave only the manual mode, which needs none of them.
    private val apiTarget = observeApiTarget().catch { emit(ApiTarget()) }

    private data class ContentInputs(
        val deck: UiState<DeckSnapshot>,
        val notes: String?,
        val deckCards: List<DeckCard>,
        val metagames: List<FormatMetagame>,
        val plans: List<MatchupPlan>,
    )

    private val content = combine(deck, notes, deckCards, metagames, plans, ::ContentInputs)
    private val inputs = combine(content, apiTarget, ::Pair)
    private val work = combine(session, jobs.jobs, ::Pair)

    val uiState: StateFlow<SideboardAdviceUiState> =
        combine(inputs, work, screen, lookups) { (content, target), (session, all), screen, lookups ->
            val job = all.firstOrNull { it.id == session.jobId }
            val snapshot = (content.deck as? UiState.Success)?.data
            val meta = snapshot?.let { content.metagames.textOf(it.format) }
            screen.copy(
                deck = content.deck,
                userNotes = content.notes,
                localMeta = meta,
                sideboardSummary = summarizeSideboard(content.deckCards, content.plans),
                session = session,
                apiTarget = target,
                isGenerating = job?.isRunning == true,
                failure = (job?.state as? AiJobState.Failed)?.takeIf { it.payload == null }?.failure,
                prompt = snapshot?.let {
                    promptBuilder.build(it, content.plans, session.parameters, content.notes, meta)
                },
                validation = snapshot?.let { validation(session, it, lookups) },
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SideboardAdviceUiState())

    init {
        adoptRunningJob()
        viewModelScope.launch { jobs.jobs.collect { takeResult() } }
    }

    private fun validation(
        session: SideboardAdviceSession,
        snapshot: DeckSnapshot,
        lookups: Map<String, CardLookup>,
    ): SideboardAdviceValidation? {
        val response = session.response ?: return null
        return (evaluate(response.toAnswer(), snapshot, session.parameters, lookups)
            as? SideboardAdviceEvaluation.Checked)?.validation
    }

    private fun adoptRunningJob() {
        if (jobs[session.value.jobId] != null) return
        val running = jobs.jobs.value.firstOrNull {
            it.deckId == deckId && it.kind == AiJobKind.SIDEBOARD_ADVICE && it.isRunning
        } ?: return
        jobs.adopt(running.id)
        update { it.copy(step = SideboardAdviceStep.EXCHANGE, interaction = AIInteractionMode.API, jobId = running.id) }
    }

    // --- Form -----------------------------------------------------------------------------------

    fun onParametersChange(change: (SideboardAdviceParameters) -> SideboardAdviceParameters) =
        update { it.copy(parameters = change(it.parameters)) }

    fun onInteractionChange(interaction: AIInteractionMode) = update { it.copy(interaction = interaction) }

    fun onFormSubmit() {
        screen.update { it.copy(importError = null) }
        dropFailedJob()
        update {
            it.copy(
                step = SideboardAdviceStep.EXCHANGE,
                parameters = it.parameters.copy(answerLanguage = answerLanguage()),
                response = null,
                jobId = null,
            )
        }
        if (session.value.interaction == AIInteractionMode.API) onGenerateRequest()
    }

    // --- Manual mode ----------------------------------------------------------------------------

    fun onImport(text: String) {
        val snapshot = snapshot() ?: return
        screen.update { it.copy(importError = null) }
        dropFailedJob()
        val parameters = session.value.parameters
        val response = SideboardAdviceResponse(
            text,
            StoredAdviceAnswer(
                interaction = AIInteractionMode.MANUAL,
                receivedAtMillis = clock.millis(),
                usedUserNotes = parameters.includeUserNotes && !uiState.value.userNotes.isNullOrBlank(),
                usedLocalMeta = uiState.value.sendsLocalMeta,
            ),
        )
        when (val result = evaluate(response.toAnswer(), snapshot, parameters, emptyMap())) {
            is SideboardAdviceEvaluation.Unreadable -> screen.update { it.copy(importError = result.error) }
            is SideboardAdviceEvaluation.Checked -> {
                lookups.value = emptyMap()
                update { it.copy(step = SideboardAdviceStep.PREVIEW, response = response, jobId = null) }
                verify(result.validation)
            }
        }
    }

    // --- API mode -------------------------------------------------------------------------------

    fun onGenerateRequest() {
        if (isRunning()) return
        val estimate = estimate()
        screen.update { it.copy(isConfirmingSend = true, costEstimate = estimate) }
    }

    private fun estimate(): CostEstimate? {
        val prompt = uiState.value.prompt ?: return null
        val request = RequestText(prompt.instructions, prompt.content, prompt.schema)
        return uiState.value.apiTarget.estimate(listOf(request), clock.instant())
    }

    fun onSendDismiss() = screen.update { it.copy(isConfirmingSend = false) }

    fun onSendConfirm() {
        screen.update { it.copy(isConfirmingSend = false) }
        val snapshot = snapshot() ?: return
        if (isRunning()) return
        val parameters = session.value.parameters
        val state = uiState.value
        val prompt = state.prompt ?: return
        dropFailedJob()
        val jobId = runner.ask(
            snapshot = snapshot,
            parameters = parameters,
            prompt = prompt,
            usedUserNotes = parameters.includeUserNotes && !state.userNotes.isNullOrBlank(),
            usedLocalMeta = state.sendsLocalMeta,
        )
        update { it.copy(jobId = jobId) }
        takeResult()
    }

    private fun isRunning(): Boolean = jobs[session.value.jobId]?.isRunning == true

    private fun dropFailedJob() {
        val jobId = session.value.jobId ?: return
        if (isRunning()) return
        jobs.remove(jobId)
        update { it.copy(jobId = null) }
    }

    private fun takeResult() {
        val job = jobs[session.value.jobId] ?: return
        val result = when (val state = job.state) {
            is AiJobState.Done -> state.payload as? SideboardAdviceJobResult
            is AiJobState.Failed -> state.payload as? SideboardAdviceJobResult
            AiJobState.Running -> null
        } ?: return
        val failure = (job.state as? AiJobState.Failed)?.failure
        if (failure is GenerationFailure.Storage) screen.update { it.copy(error = failure.error) }
        lookups.value = result.lookups
        update { it.copy(step = SideboardAdviceStep.PREVIEW, response = result.response, jobId = null) }
        jobs.remove(job.id)
    }

    fun onCancelGeneration() {
        session.value.jobId?.let { jobs.cancel(listOf(it)) }
        update { it.copy(jobId = null) }
    }

    // --- Cards outside the deck -----------------------------------------------------------------

    private fun verify(validation: SideboardAdviceValidation) {
        if (verifyCards.pendingNames(validation, lookups.value).isEmpty()) return
        verificationJob?.cancel()
        screen.update { it.copy(isVerifying = true) }
        verificationJob = viewModelScope.launch {
            lookups.value = verifyCards.lookUp(validation, lookups.value)
            screen.update { it.copy(isVerifying = false) }
        }
    }

    /** Looks again for cards that could not be checked, e.g. after being offline. */
    fun onVerifyRetry() {
        val snapshot = snapshot() ?: return
        val response = session.value.response ?: return
        val checked = evaluate(response.toAnswer(), snapshot, session.value.parameters, lookups.value)
        if (checked is SideboardAdviceEvaluation.Checked) verify(checked.validation)
    }

    /** After the process was stopped, the cards of a restored answer are looked up again. */
    fun onPreviewShown() {
        if (verificationJob == null) onVerifyRetry()
    }

    // --- Navigation -----------------------------------------------------------------------------

    fun onAskAgain() {
        verificationJob?.cancel()
        verificationJob = null
        lookups.value = emptyMap()
        screen.update { it.copy(isVerifying = false, importError = null, failure = null) }
        update { it.copy(step = SideboardAdviceStep.FORM, response = null, jobId = null) }
    }

    fun onBack() {
        when (session.value.step) {
            SideboardAdviceStep.FORM -> close()
            SideboardAdviceStep.EXCHANGE -> {
                if (isRunning()) session.value.jobId?.let { jobs.cancel(listOf(it)) }
                screen.update { it.copy(failure = null, importError = null) }
                update { it.copy(step = SideboardAdviceStep.FORM, jobId = null) }
            }
            SideboardAdviceStep.PREVIEW -> {
                verificationJob?.cancel()
                verificationJob = null
                lookups.value = emptyMap()
                screen.update { it.copy(isVerifying = false) }
                update { it.copy(step = SideboardAdviceStep.FORM, response = null) }
            }
        }
    }

    private fun close() = screen.update { it.copy(isClosed = true) }

    override fun onCleared() {
        verificationJob?.cancel()
        verificationJob = null
        session.value.jobId?.let { id ->
            if (jobs[id]?.isRunning == true) jobs.cancel(listOf(id))
        }
    }

    fun onErrorShown() = screen.update { it.copy(error = null) }

    fun onRetry() = retryTrigger.retry()

    private fun snapshot(): DeckSnapshot? = (uiState.value.deck as? UiState.Success)?.data

    private fun update(change: (SideboardAdviceSession) -> SideboardAdviceSession) {
        session.update(change)
        savedStateHandle[SESSION_KEY] = json.encodeToString(SideboardAdviceSession.serializer(), session.value)
    }

    private fun restoreSession(): SideboardAdviceSession = try {
        savedStateHandle.get<String>(SESSION_KEY)
            ?.let { json.decodeFromString(SideboardAdviceSession.serializer(), it) }
            ?: SideboardAdviceSession()
    } catch (_: SerializationException) {
        SideboardAdviceSession()
    } catch (_: IllegalArgumentException) {
        SideboardAdviceSession()
    }

    /** The language the model is asked to write in: that of the device. */
    private fun answerLanguage(): String = Locale.getDefault().getDisplayLanguage(Locale.ENGLISH).ifEmpty { "English" }

    private companion object {
        /** Argument name of `SideboardAdviceRoute`. */
        const val DECK_ID_ARGUMENT = "deckId"
        const val SESSION_KEY = "sideboard_advice_session"
    }
}
