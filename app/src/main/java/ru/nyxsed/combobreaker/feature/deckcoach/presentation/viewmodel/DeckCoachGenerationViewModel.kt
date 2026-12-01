package ru.nyxsed.combobreaker.feature.deckcoach.presentation.viewmodel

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
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.repository.MetagameRepository
import ru.nyxsed.combobreaker.core.model.textOf
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachResponse
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.StoredAnswerInfo
import ru.nyxsed.combobreaker.feature.deckcoach.domain.usecase.CoachAiRunner
import ru.nyxsed.combobreaker.feature.deckcoach.domain.usecase.CoachJobResult
import ru.nyxsed.combobreaker.feature.deckcoach.domain.usecase.toAnswer
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJobKind
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJobState
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJobs
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.GenerationFailure
import ru.nyxsed.combobreaker.feature.deckcoach.data.prompt.DeckCoachPromptBuilder
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachValidation
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.DeckAnalysisParameters
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.RequestedSideboards
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardLookup
import ru.nyxsed.combobreaker.feature.deckcoach.domain.usecase.DeckAnalysisEvaluation
import ru.nyxsed.combobreaker.feature.deckcoach.domain.usecase.EvaluateDeckAnalysisUseCase
import ru.nyxsed.combobreaker.feature.deckcoach.domain.usecase.ExternalCardRules
import ru.nyxsed.combobreaker.feature.deckcoach.domain.usecase.SaveAnalysisResult
import ru.nyxsed.combobreaker.feature.deckcoach.domain.usecase.SaveDeckAnalysisUseCase
import ru.nyxsed.combobreaker.feature.deckcoach.domain.usecase.VerifyExternalCardsUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ParseError
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.Prompt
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

enum class CoachStep { FORM, EXCHANGE, PREVIEW }

/** The work of one visit, kept across restarts: in the manual mode the user leaves the app. */
@Serializable
data class CoachSession(
    val step: CoachStep = CoachStep.FORM,
    val parameters: DeckAnalysisParameters = DeckAnalysisParameters(),
    val interaction: AIInteractionMode = AIInteractionMode.MANUAL,
    val response: CoachResponse? = null,
    /** The API request that runs or has failed. */
    val jobId: Long? = null,
    /** The shown answer is saved as this analysis; there is nothing left to confirm. */
    val savedReportId: Long? = null,
)

enum class CoachQuestion {
    /** Leaving drops an analysis that is not saved. */
    EXIT,
    DISCARD,
}

data class CoachGenerationUiState(
    val deck: UiState<DeckSnapshot> = UiState.Loading,
    val userNotes: String? = null,
    /** The saved local metagame of the deck's format, if the player has written one. */
    val localMeta: String? = null,
    val session: CoachSession = CoachSession(),
    val prompt: Prompt? = null,
    /** The checked answer of the preview step. */
    val validation: CoachValidation? = null,
    val apiTarget: ApiTarget = ApiTarget(),
    val isGenerating: Boolean = false,
    val failure: GenerationFailure? = null,
    val importError: ParseError? = null,
    /** The user is asked to confirm sending a request. */
    val isConfirmingSend: Boolean = false,
    /** What the request to be confirmed may cost; `null` when the price is unknown. */
    val costEstimate: CostEstimate? = null,
    /** Cards from outside the deck are being looked up. */
    val isVerifying: Boolean = false,
    val question: CoachQuestion? = null,
    val isSaving: Boolean = false,
    val error: AppError? = null,
    /** Saved or left: the screen should close. */
    val isClosed: Boolean = false,
) {
    /** A request would carry the local metagame, to get a sideboard against it. */
    val sendsLocalMeta: Boolean
        get() {
            val snapshot = (deck as? UiState.Success)?.data ?: return false
            return RequestedSideboards.of(snapshot.format, !localMeta.isNullOrBlank()).local
        }

    /** An API answer is saved on its own; this is for a pasted one, or after a failed save. */
    val canSave: Boolean
        get() = validation?.isValid == true && !isVerifying && !isSaving && !isSaved

    val isSaved: Boolean get() = session.savedReportId != null

    val hasUnsavedResult: Boolean get() = !isClosed && !isSaved && session.response != null
}

/**
 * Asking an AI about a deck, through an API or by hand, previewing the checked answer and saving
 * it. Nothing is sent without a confirmation and nothing is saved without one.
 */
@HiltViewModel
class DeckCoachGenerationViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    observeDeckSnapshot: ObserveDeckSnapshotUseCase,
    deckRepository: DeckRepository,
    private val promptBuilder: DeckCoachPromptBuilder,
    private val evaluate: EvaluateDeckAnalysisUseCase,
    private val verifyCards: VerifyExternalCardsUseCase,
    private val saveAnalysis: SaveDeckAnalysisUseCase,
    private val jobs: AiJobs,
    private val runner: CoachAiRunner,
    observeApiTarget: ObserveApiTargetUseCase,
    private val clock: Clock,
    metagameRepository: MetagameRepository,
) : ViewModel() {

    val deckId: Long = checkNotNull(savedStateHandle[DECK_ID_ARGUMENT])

    private val json = Json { ignoreUnknownKeys = true }
    private val session = MutableStateFlow(restoreSession())
    private val screen = MutableStateFlow(CoachGenerationUiState())
    private val lookups = MutableStateFlow<Map<String, CardLookup>>(emptyMap())
    private val retryTrigger = RetryTrigger()
    private var verificationJob: Job? = null
    private var isLeft = false

    private val deck = retryTrigger.restartable { observeDeckSnapshot(deckId).asUiState() }

    // Without the notes the analysis is still possible.
    private val notes = retryTrigger.restartable {
        deckRepository.observeDeck(deckId).map { it?.notes }.catch { emit(null) }
    }

    // Unreadable settings leave only the manual mode, which needs none of them.
    private val apiTarget = observeApiTarget().catch { emit(ApiTarget()) }

    // Without the metagame the analysis is still possible.
    private val metagames = retryTrigger.restartable {
        metagameRepository.observeMetagames().catch { emit(emptyList()) }
    }

    /** What the player has written and may send along. */
    private val playerTexts = combine(notes, metagames, ::Pair)

    private val inputs = combine(deck, playerTexts, apiTarget, ::Triple)

    private val work = combine(session, jobs.jobs, ::Pair)

    val uiState: StateFlow<CoachGenerationUiState> =
        combine(inputs, work, screen, lookups) { (deck, texts, target), (session, all), screen, lookups ->
            val job = all.firstOrNull { it.id == session.jobId }
            val snapshot = (deck as? UiState.Success)?.data
            val (notes, metagames) = texts
            val meta = snapshot?.let { metagames.textOf(it.format) }
            screen.copy(
                deck = deck,
                userNotes = notes,
                localMeta = meta,
                session = session,
                apiTarget = target,
                isGenerating = job?.isRunning == true,
                failure = (job?.state as? AiJobState.Failed)?.takeIf { it.payload == null }?.failure,
                prompt = if (snapshot != null && session.step == CoachStep.EXCHANGE) {
                    promptBuilder.analyzeDeck(snapshot, session.parameters, notes, meta)
                } else {
                    null
                },
                validation = if (snapshot != null) validation(session, snapshot, lookups) else null,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CoachGenerationUiState())

    private fun validation(
        session: CoachSession,
        snapshot: DeckSnapshot,
        lookups: Map<String, CardLookup>,
    ): CoachValidation? {
        val response = session.response ?: return null
        val checked = evaluate(response.toAnswer(), snapshot, session.parameters)
            as? DeckAnalysisEvaluation.Checked ?: return null
        return ExternalCardRules.apply(checked.validation, snapshot, lookups)
    }

    init {
        adoptRunningJob()
        // The result of a request that ended, also while the screen was not shown.
        viewModelScope.launch { jobs.jobs.collect { takeResult() } }
    }

    /** A new visit while the analysis of this deck is being asked about shows that request. */
    private fun adoptRunningJob() {
        if (jobs[session.value.jobId] != null) return
        val running = jobs.jobs.value.firstOrNull {
            it.deckId == deckId && it.kind == AiJobKind.COACH && it.isRunning
        } ?: return
        jobs.adopt(running.id)
        update {
            it.copy(
                step = CoachStep.EXCHANGE,
                interaction = AIInteractionMode.API,
                jobId = running.id,
                response = null,
                savedReportId = null,
            )
        }
    }

    // --- Form -----------------------------------------------------------------------------------

    fun onParametersChange(change: (DeckAnalysisParameters) -> DeckAnalysisParameters) =
        update { it.copy(parameters = change(it.parameters)) }

    fun onInteractionChange(interaction: AIInteractionMode) = update { it.copy(interaction = interaction) }

    fun onFormSubmit() {
        screen.update { it.copy(importError = null) }
        dropFailedJob()
        update {
            it.copy(
                step = CoachStep.EXCHANGE,
                parameters = it.parameters.copy(answerLanguage = answerLanguage()),
                response = null,
                savedReportId = null,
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
        val response = CoachResponse(
            text,
            StoredAnswerInfo(
                interaction = AIInteractionMode.MANUAL,
                receivedAtMillis = clock.millis(),
                // The copied prompt carries the notes if the form says so.
                usedUserNotes = parameters.includeUserNotes && !uiState.value.userNotes.isNullOrBlank(),
                usedLocalMeta = uiState.value.sendsLocalMeta,
            ),
        )
        when (val result = evaluate(response.toAnswer(), snapshot, parameters)) {
            is DeckAnalysisEvaluation.Unreadable -> screen.update { it.copy(importError = result.error) }
            is DeckAnalysisEvaluation.Checked -> show(response, result.validation)
        }
    }

    // --- API mode -------------------------------------------------------------------------------

    /** Asks the user to confirm; where the request goes and what it may cost is shown first. */
    fun onGenerateRequest() {
        if (isRunning()) return
        val estimate = estimate()
        screen.update { it.copy(isConfirmingSend = true, costEstimate = estimate) }
    }

    private fun estimate(): CostEstimate? {
        val snapshot = snapshot() ?: return null
        val state = uiState.value
        val prompt = promptBuilder.analyzeDeck(snapshot, session.value.parameters, state.userNotes, state.localMeta)
        val request = RequestText(prompt.instructions, prompt.content, prompt.schema)
        return state.apiTarget.estimate(listOf(request), clock.instant())
    }

    fun onSendDismiss() = screen.update { it.copy(isConfirmingSend = false) }

    /** The only place that sends a request. It is never repeated on its own. */
    fun onSendConfirm() {
        screen.update { it.copy(isConfirmingSend = false) }
        val snapshot = snapshot() ?: return
        if (isRunning()) return
        val parameters = session.value.parameters
        val state = uiState.value
        val prompt = promptBuilder.analyzeDeck(snapshot, parameters, state.userNotes, state.localMeta)
        dropFailedJob()
        val jobId = runner.analyze(
            snapshot = snapshot,
            parameters = parameters,
            prompt = prompt,
            usedUserNotes = parameters.includeUserNotes && !state.userNotes.isNullOrBlank(),
            usedLocalMeta = state.sendsLocalMeta,
        )
        update { it.copy(jobId = jobId) }
        // It may have ended at once.
        takeResult()
    }

    private fun isRunning(): Boolean = jobs[session.value.jobId]?.isRunning == true

    private fun dropFailedJob() {
        val jobId = session.value.jobId ?: return
        if (isRunning()) return
        jobs.remove(jobId)
        update { it.copy(jobId = null) }
    }

    /** Shows the answer of the finished request of this visit. */
    private fun takeResult() {
        if (isLeft) return
        val job = jobs[session.value.jobId] ?: return
        val result = when (val state = job.state) {
            is AiJobState.Done -> state.payload as? CoachJobResult
            is AiJobState.Failed -> state.payload as? CoachJobResult
            AiJobState.Running -> null
        } ?: return
        val failure = (job.state as? AiJobState.Failed)?.failure
        if (failure is GenerationFailure.Storage) screen.update { it.copy(error = failure.error) }
        // The request has already asked the card database.
        lookups.value = result.lookups
        update {
            it.copy(
                step = CoachStep.PREVIEW,
                response = result.response,
                jobId = null,
                savedReportId = result.savedReportId,
            )
        }
        jobs.remove(job.id)
    }

    /** Stops waiting. A request that has left the device may still be processed and billed. */
    fun onCancelGeneration() {
        session.value.jobId?.let { jobs.cancel(listOf(it)) }
        update { it.copy(jobId = null) }
    }

    private fun show(response: CoachResponse, validation: CoachValidation) {
        update { it.copy(step = CoachStep.PREVIEW, response = response, savedReportId = null) }
        verify(validation)
    }

    // --- Cards from outside the deck ------------------------------------------------------------

    private fun verify(validation: CoachValidation) {
        val report = validation.report ?: return
        verificationJob?.cancel()
        if (ExternalCardRules.names(report).isEmpty()) return
        screen.update { it.copy(isVerifying = true) }
        verificationJob = viewModelScope.launch {
            lookups.value = verifyCards.lookUp(report, lookups.value)
            screen.update { it.copy(isVerifying = false) }
        }
    }

    /** Looks again for the cards that could not be checked, e.g. after being offline. */
    fun onVerifyRetry() {
        val snapshot = snapshot() ?: return
        val response = session.value.response ?: return
        val checked = evaluate(response.toAnswer(), snapshot, session.value.parameters)
        if (checked is DeckAnalysisEvaluation.Checked) verify(checked.validation)
    }

    /** After the process was stopped, the cards of a restored answer are looked up again. */
    fun onPreviewShown() {
        if (lookups.value.isEmpty() && verificationJob == null) onVerifyRetry()
    }

    // --- Saving and leaving ---------------------------------------------------------------------

    fun onSave() {
        val state = uiState.value
        if (!state.canSave) return
        val response = session.value.response ?: return
        screen.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            val result = saveAnalysis(deckId, response.toAnswer(), session.value.parameters, lookups.value)
            screen.update {
                when (result) {
                    is SaveAnalysisResult.Saved -> it.copy(isSaving = false, isClosed = true)
                    // The preview shows the same checks, so it already tells why.
                    is SaveAnalysisResult.Invalid -> it.copy(isSaving = false)
                    is SaveAnalysisResult.Failed -> it.copy(isSaving = false, error = result.error)
                }
            }
        }
    }

    fun onDiscardRequest() = ask(CoachQuestion.DISCARD)

    fun onBack() {
        val state = uiState.value
        when {
            // The request goes on and saves its result.
            state.isGenerating || state.isSaved -> close()
            session.value.step == CoachStep.FORM -> close()
            session.value.step == CoachStep.EXCHANGE -> update { it.copy(step = CoachStep.FORM) }
            else -> ask(CoachQuestion.EXIT)
        }
    }

    fun onLeaveRequest() = if (uiState.value.hasUnsavedResult) ask(CoachQuestion.EXIT) else close()

    private fun ask(question: CoachQuestion) = screen.update { it.copy(question = question) }

    fun onQuestionDismiss() = screen.update { it.copy(question = null) }

    fun onQuestionConfirm() {
        val question = screen.value.question ?: return
        screen.update { it.copy(question = null) }
        when (question) {
            CoachQuestion.EXIT -> close()
            CoachQuestion.DISCARD -> {
                verificationJob?.cancel()
                screen.update { it.copy(isVerifying = false) }
                update { it.copy(step = CoachStep.FORM, response = null) }
            }
        }
    }

    private fun close() {
        verificationJob?.cancel()
        screen.update { it.copy(isClosed = true) }
    }

    /** The screen is gone for good; its request goes on and saves its result. */
    fun leave() {
        if (isLeft) return
        takeResult()
        isLeft = true
        session.value.jobId?.let(jobs::leave)
    }

    override fun onCleared() = leave()

    fun onErrorShown() = screen.update { it.copy(error = null) }

    fun onRetry() = retryTrigger.retry()

    private fun snapshot(): DeckSnapshot? = (uiState.value.deck as? UiState.Success)?.data

    private fun update(change: (CoachSession) -> CoachSession) {
        session.update(change)
        savedStateHandle[SESSION_KEY] = json.encodeToString(CoachSession.serializer(), session.value)
    }

    private fun restoreSession(): CoachSession = try {
        savedStateHandle.get<String>(SESSION_KEY)
            ?.let { json.decodeFromString(CoachSession.serializer(), it) }
            ?: CoachSession()
    } catch (_: SerializationException) {
        CoachSession()
    } catch (_: IllegalArgumentException) {
        CoachSession()
    }

    /** The language the model is asked to write in: that of the device. */
    private fun answerLanguage(): String = Locale.getDefault().getDisplayLanguage(Locale.ENGLISH).ifEmpty { "English" }

    private companion object {
        /** Argument name of `DeckCoachRoute`. */
        const val DECK_ID_ARGUMENT = "deckId"
        const val SESSION_KEY = "deck_coach_session"
    }
}
