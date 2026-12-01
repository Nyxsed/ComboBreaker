package ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel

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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import ru.nyxsed.combobreaker.core.domain.background.BackgroundWork
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.repository.MetagameRepository
import ru.nyxsed.combobreaker.core.model.textOf
import ru.nyxsed.combobreaker.core.model.MatchupPlan
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.AiResponseParser
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ParseError
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ParseResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.Prompt
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.PromptBuilder
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.validator.PlanError
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.validator.PlanValidation
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.validator.SideboardRecommendationValidator
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.CostEstimate
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.GenerationInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupCandidate
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestParameters
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardAssistantMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardRecommendationDraft
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.AiMatchupRepository
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMError
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ApiAnswer
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ApiTarget
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.CardRefNames
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.DeckSnapshotFactory
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.DraftToMatchup
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.FindDeckMatchupUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.FindSameNameMatchupsUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.GenerateAiAnswerUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.LoadMatchupRevisionUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveApiTargetUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveDeckSnapshotUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.PendingAiDraftStore
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.RequestText
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.SaveAiMatchupUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.SaveDraftResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.SourcePolicy
import java.time.Clock
import java.time.Instant
import java.util.Locale
import javax.inject.Inject

enum class PlanStatus {
    /** No answer yet. */
    AWAITING_ANSWER,

    /** A valid draft, not saved. */
    READY,

    /** An answer that cannot be saved: see the validation. */
    INVALID,
    SAVED,

    /** An API request is running. */
    GENERATING,

    /** The API request failed; it can be retried. */
    FAILED,
}

/** A plan item with what is derived from its answer and the current deck. */
data class PlanView(
    val item: PlanItem,
    val status: PlanStatus,
    val draft: SideboardRecommendationDraft? = null,
    val validation: PlanValidation? = null,
    /** The answer named sources although no web research was asked for; they are not shown. */
    val ignoredSources: Int = 0,
    val savedMatchupId: Long? = null,
    /** Why the last API request of this plan gave no result. */
    val failure: GenerationFailure? = null,
    /** Web research was asked of the API, but the service reports no search. */
    val isSearchMissing: Boolean = false,
)

/** Why an API request gave no result. It is sent again only when the user asks. */
sealed interface GenerationFailure {
    data class Api(val error: LLMError) : GenerationFailure

    /** The service answered, but not with a result that can be read. */
    data class Unreadable(val error: ParseError) : GenerationFailure

    /** A discovery answer that does not belong to this request. */
    data class Rejected(val errors: List<PlanError>) : GenerationFailure
}

/** The state of the API requests of this visit; not kept when the process ends. */
data class Generations(
    /** The plans being asked about; [DISCOVERY] stands for the discovery. */
    val running: Set<Int> = emptySet(),
    val failures: Map<Int, GenerationFailure> = emptyMap(),
) {
    companion object {
        /** Plan ids start at 1. */
        const val DISCOVERY = 0
    }
}

/** Requests waiting for the user's "send", shown with the service, the model and the cost. */
data class SendRequest(
    /** The plans to ask about; [Generations.DISCOVERY] stands for the discovery. */
    val ids: List<Int>,
    val webSearch: Boolean,
    /** What all of them may cost; `null` when the price is unknown. */
    val estimate: CostEstimate? = null,
)

/** Why a pasted answer was not accepted. */
sealed interface ImportProblem {
    data class Unreadable(val error: ParseError) : ImportProblem

    /** A discovery answer that does not belong to this request. */
    data class Rejected(val errors: List<PlanError>) : ImportProblem
}

/** Questions that must be answered before something is lost. */
enum class AssistantQuestion {
    /** Leaving the assistant drops results that are not saved. */
    EXIT,

    /** A new request replaces the current results. */
    REPLACE_RESULTS,

    /** The open result is dropped to ask again. */
    REGENERATE,

    DISCARD,

    /** Going back leaves a running request without a place for its answer. */
    STOP_REQUEST,
}

/**
 * A matchup with the same name exists, or the plan is a new one for a saved matchup: the user
 * decides, nothing is overwritten silently. For a [isRevision] that matchup comes first.
 */
data class DuplicateName(val existing: List<MatchupPlan>, val isRevision: Boolean = false)

/** Opens the ordinary matchup editor, either with a saved matchup or with an unsaved draft. */
data class EditorRequest(val matchupId: Long?, val draftToken: String?)

data class AssistantUiState(
    val deck: UiState<DeckSnapshot> = UiState.Loading,
    val session: AssistantSession = AssistantSession(),
    val plans: List<PlanView> = emptyList(),
    /** The prompt of the current exchange step. */
    val prompt: Prompt? = null,
    /** The saved local metagame of the deck's format, if the player has written one. */
    val localMeta: String? = null,
    val importProblem: ImportProblem? = null,
    val question: AssistantQuestion? = null,
    val duplicateName: DuplicateName? = null,
    val isSaving: Boolean = false,
    val error: AppError? = null,
    val editorRequest: EditorRequest? = null,
    /** Where API requests would go. */
    val apiTarget: ApiTarget = ApiTarget(),
    val generations: Generations = Generations(),
    val sendRequest: SendRequest? = null,
    /** The assistant should be closed. */
    val isClosed: Boolean = false,
) {
    val openPlan: PlanView? get() = plans.firstOrNull { it.item.id == session.openPlanId }

    /** Results that would be lost by leaving. */
    val hasUnsavedResults: Boolean
        get() = generations.running.isNotEmpty() ||
            plans.any { it.status == PlanStatus.READY || it.status == PlanStatus.INVALID } ||
            (plans.isEmpty() && session.candidates.isNotEmpty())
}

@HiltViewModel
class SideboardAssistantViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    observeDeckSnapshot: ObserveDeckSnapshotUseCase,
    aiMatchups: AiMatchupRepository,
    private val promptBuilder: PromptBuilder,
    private val parser: AiResponseParser,
    private val validator: SideboardRecommendationValidator,
    private val findSameName: FindSameNameMatchupsUseCase,
    private val findMatchup: FindDeckMatchupUseCase,
    private val saveAiMatchup: SaveAiMatchupUseCase,
    private val pendingDrafts: PendingAiDraftStore,
    private val generate: GenerateAiAnswerUseCase,
    observeApiTarget: ObserveApiTargetUseCase,
    private val clock: Clock,
    private val loadRevision: LoadMatchupRevisionUseCase,
    metagameRepository: MetagameRepository,
    private val backgroundWork: BackgroundWork,
) : ViewModel() {

    val deckId: Long = checkNotNull(savedStateHandle[DECK_ID_ARGUMENT])

    /** The saved matchup a new plan is asked for; `null` for the assistant of the deck. */
    private val revisedMatchupId: Long? = savedStateHandle[MATCHUP_ID_ARGUMENT]

    private val json = Json { ignoreUnknownKeys = true }
    private val session = MutableStateFlow(restoreSession())
    private val screen = MutableStateFlow(AssistantUiState())
    private val retryTrigger = RetryTrigger()
    private val generations = MutableStateFlow(Generations())
    private val jobs = mutableMapOf<Int, Job>()
    private val requestSlots = Semaphore(MAX_PARALLEL_REQUESTS)

    // Unreadable settings leave only the manual mode, which needs none of them.
    private val apiTarget = observeApiTarget().catch { emit(ApiTarget()) }

    private val deck = retryTrigger.restartable {
        // The form must not appear before it knows the matchup: its fields keep their first text.
        observeDeckSnapshot(deckId).onStart { prepareRevision() }.asUiState()
    }

    /** Fills the form for [revisedMatchupId] once; a restored session already has it. */
    private suspend fun prepareRevision() {
        val matchupId = revisedMatchupId ?: return
        if (session.value.form.revision != null) return
        val form = loadRevision(deckId, matchupId).copy(answerLanguage = answerLanguage())
        update { it.copy(step = AssistantStep.FORM, form = form) }
    }

    // Without the AI information only the "saved" marks are missing.
    private val aiInfo = retryTrigger.restartable {
        aiMatchups.observeDeckInfo(deckId).catch { emit(emptyMap()) }
    }

    private val work = combine(session, generations, ::Pair)

    // Without the metagame a request is still possible.
    private val metagames = retryTrigger.restartable {
        metagameRepository.observeMetagames().catch { emit(emptyList()) }
    }

    /** The deck with the metagame of its format. */
    private val deckData = combine(deck, metagames) { deck, metagames ->
        deck to (deck as? UiState.Success)?.data?.let { metagames.textOf(it.format) }
    }

    val uiState: StateFlow<AssistantUiState> =
        combine(deckData, work, aiInfo, screen, apiTarget) { (deck, meta), (session, generations), info, screen, target ->
            val snapshot = (deck as? UiState.Success)?.data
            screen.copy(
                deck = deck,
                session = session,
                plans = if (snapshot == null) {
                    emptyList()
                } else {
                    session.plans.map { view(it, snapshot, info, generations) }
                },
                prompt = snapshot?.let { prompt(session, it, meta) },
                localMeta = meta,
                apiTarget = target,
                generations = generations,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AssistantUiState())

    // --- Mode and form -------------------------------------------------------------------------

    fun onModeChosen(mode: SideboardAssistantMode) = update {
        it.copy(
            step = AssistantStep.FORM,
            form = it.form.copy(mode = mode, answerLanguage = answerLanguage()),
        )
    }

    fun onFormChange(change: (RequestParameters) -> RequestParameters) = update { it.copy(form = change(it.form)) }

    /** How the requests are made: by hand or through the API of the chosen service. */
    fun onInteractionChange(interaction: AIInteractionMode) = update { it.copy(interaction = interaction) }

    /** Starts a request with the parameters of the form. */
    fun onFormSubmit() {
        if (uiState.value.hasUnsavedResults) ask(AssistantQuestion.REPLACE_RESULTS) else startRequest()
    }

    private fun startRequest() {
        clearImportProblem()
        cancelAll()
        val before = session.value
        update { current ->
            val form = current.form
            when (form.mode) {
                SideboardAssistantMode.DIRECT_MATCHUP -> {
                    if (form.opponentName.isBlank()) return@update current
                    val plan = PlanItem(current.nextId, form)
                    current.copy(
                        step = AssistantStep.PLAN_EXCHANGE,
                        plans = listOf(plan),
                        openPlanId = plan.id,
                        candidates = emptyList(),
                        discoveryParameters = null,
                        discoverySummary = null,
                        nextId = current.nextId + 1,
                    )
                }
                SideboardAssistantMode.MATCHUP_DISCOVERY -> current.copy(
                    step = AssistantStep.DISCOVERY_EXCHANGE,
                    discoveryParameters = form,
                    discoverySummary = null,
                    candidates = emptyList(),
                    plans = emptyList(),
                    openPlanId = null,
                )
            }
        }
        val started = session.value
        if (started == before || started.interaction != AIInteractionMode.API) return
        val isDiscovery = started.step == AssistantStep.DISCOVERY_EXCHANGE
        val id = if (isDiscovery) Generations.DISCOVERY else started.openPlanId ?: return
        askToSend(listOf(id))
    }

    // --- Manual exchange -----------------------------------------------------------------------

    fun onImport(response: String) {
        val snapshot = snapshot() ?: return
        clearImportProblem()
        val stored = StoredResponse(response, AIInteractionMode.MANUAL, generatedAtMillis = clock.millis())
        when (session.value.step) {
            AssistantStep.DISCOVERY_EXCHANGE -> importDiscovery(stored, snapshot)?.let(::reportImport)
            AssistantStep.PLAN_EXCHANGE -> {
                val planId = session.value.openPlanId ?: return
                when (val parsed = parser.parsePlan(response)) {
                    is ParseResult.Failure -> reportImport(ImportProblem.Unreadable(parsed.error))
                    is ParseResult.Success -> update { current ->
                        current.withPlan(planId) { it.copy(response = stored) }.copy(step = AssistantStep.PREVIEW)
                    }
                }
            }
            else -> Unit
        }
    }

    /** @return why the answer was not accepted, or `null` when the candidates are shown. */
    private fun importDiscovery(response: StoredResponse, snapshot: DeckSnapshot): ImportProblem? {
        val parameters = session.value.discoveryParameters ?: return null
        val answer = when (val result = parser.parseDiscovery(response.text)) {
            is ParseResult.Failure -> return ImportProblem.Unreadable(result.error)
            is ParseResult.Success -> result.value
        }
        val request = DeckSnapshotFactory.request(snapshot, parameters)
        val errors = validator.validate(answer, request)
        if (errors.isNotEmpty()) return ImportProblem.Rejected(errors)
        val parsed = CardRefNames(request).apply(answer)
        // Per candidate sources can only be those an external AI states; an API's citations
        // belong to the whole search and are shown as such.
        val isManual = response.interaction == AIInteractionMode.MANUAL
        val candidates = parsed.candidates.map { candidate ->
            candidate.copy(
                sources = if (isManual) {
                    SourcePolicy.manual(candidate.sources, parameters.knowledgeMode).first
                } else {
                    emptyList()
                },
            )
        }
        val (summarySources, origin) = if (isManual) {
            SourcePolicy.manual(candidates.flatMap { it.sources }, parameters.knowledgeMode)
        } else {
            SourcePolicy.api(response.citations, dateOf(response.generatedAtMillis))
        }
        update { current ->
            current.copy(
                step = AssistantStep.CANDIDATES,
                discoverySummary = DiscoverySummary(
                    assumptions = parsed.assumptions,
                    warnings = parsed.warnings,
                    sources = summarySources,
                    sourceOrigin = origin,
                    interaction = response.interaction,
                    receivedAtMillis = response.generatedAtMillis,
                    knowledgeMode = parameters.knowledgeMode,
                    isSearchReported = !isManual && response.searchPerformed,
                    cost = response.cost,
                ),
                // Nothing is chosen for the user.
                candidates = candidates.mapIndexed { index, it -> CandidateChoice(current.nextId + index, it) },
                nextId = current.nextId + candidates.size,
            )
        }
        return null
    }

    fun clearImportProblem() = screen.update { it.copy(importProblem = null) }

    private fun reportImport(problem: ImportProblem) = screen.update { it.copy(importProblem = problem) }

    // --- API requests ----------------------------------------------------------------------------

    /** Asks to send the request of the current exchange step. */
    fun onGenerateRequest() {
        val current = session.value
        when (current.step) {
            AssistantStep.DISCOVERY_EXCHANGE -> askToSend(listOf(Generations.DISCOVERY))
            AssistantStep.PLAN_EXCHANGE, AssistantStep.PREVIEW -> current.openPlanId?.let { askToSend(listOf(it)) }
            else -> Unit
        }
    }

    /** Asks to send every plan of the batch that has no answer yet. */
    fun onGenerateAllRequest() = askToSend(
        uiState.value.plans
            .filter { it.status == PlanStatus.AWAITING_ANSWER || it.status == PlanStatus.FAILED }
            .map { it.item.id },
    )

    /** Asks to send one plan of the batch again or for the first time. */
    fun onGeneratePlanRequest(id: Int) = askToSend(listOf(id))

    private fun askToSend(ids: List<Int>) {
        val waiting = ids.filterNot { it in generations.value.running }
        if (waiting.isEmpty()) return
        val webSearch = waiting.any { parametersOf(it)?.knowledgeMode == KnowledgeMode.WEB_RESEARCH }
        screen.update { it.copy(sendRequest = SendRequest(waiting, webSearch, estimate(waiting))) }
    }

    private fun estimate(ids: List<Int>): CostEstimate? {
        val snapshot = snapshot() ?: return null
        val requests = ids.mapNotNull { id ->
            val parameters = parametersOf(id) ?: return@mapNotNull null
            val prompt = promptBuilder.build(DeckSnapshotFactory.request(snapshot, parameters), uiState.value.localMeta)
            RequestText(prompt.instructions, prompt.content, prompt.schema)
        }
        return uiState.value.apiTarget.estimate(requests, clock.instant())
    }

    private fun parametersOf(id: Int): RequestParameters? = if (id == Generations.DISCOVERY) {
        session.value.discoveryParameters
    } else {
        session.value.plans.firstOrNull { it.id == id }?.parameters
    }

    fun onSendDismiss() = screen.update { it.copy(sendRequest = null) }

    /** The only place that starts API requests: after the user saw where they go. */
    fun onSendConfirm() {
        val request = screen.value.sendRequest ?: return
        screen.update { it.copy(sendRequest = null) }
        val snapshot = snapshot() ?: return
        request.ids.forEach { send(it, snapshot) }
    }

    private fun send(id: Int, snapshot: DeckSnapshot) {
        if (id in generations.value.running) return
        val parameters = parametersOf(id) ?: return
        val prompt = promptBuilder.build(DeckSnapshotFactory.request(snapshot, parameters), uiState.value.localMeta)
        generations.update { Generations(it.running + id, it.failures - id) }
        jobs[id] = viewModelScope.launch {
            // Each request ends on its own: a failure does not stop the others. A queued one
            // is kept alive too: the service cannot be started again from the background.
            val failure = backgroundWork.keepAlive {
                requestSlots.withPermit {
                    val result = generate(
                        instructions = prompt.instructions,
                        content = prompt.content,
                        schema = prompt.schema,
                        webResearch = parameters.knowledgeMode == KnowledgeMode.WEB_RESEARCH,
                    )
                    when (result) {
                        is LLMResult.Failure -> GenerationFailure.Api(result.error)
                        is LLMResult.Success -> accept(id, result.value, snapshot)
                    }
                }
            }
            jobs.remove(id)
            generations.update {
                Generations(it.running - id, if (failure == null) it.failures else it.failures + (id to failure))
            }
        }
    }

    /** Takes a received answer into the session; returns why it cannot be used, if it cannot. */
    private fun accept(id: Int, answer: ApiAnswer, snapshot: DeckSnapshot): GenerationFailure? {
        val stored = StoredResponse(
            text = answer.response.text,
            interaction = AIInteractionMode.API,
            provider = answer.provider,
            model = answer.response.model,
            generatedAtMillis = uniqueNow(),
            citations = answer.response.citations,
            searchPerformed = answer.response.searchPerformed,
            cost = answer.cost,
        )
        if (id == Generations.DISCOVERY) {
            return when (val problem = importDiscovery(stored, snapshot)) {
                null -> null
                is ImportProblem.Unreadable -> GenerationFailure.Unreadable(problem.error)
                is ImportProblem.Rejected -> GenerationFailure.Rejected(problem.errors)
            }
        }
        val parsed = parser.parsePlan(stored.text)
        if (parsed is ParseResult.Failure) return GenerationFailure.Unreadable(parsed.error)
        update { current ->
            val answered = current.withPlan(id) { it.copy(response = stored) }
            // The user is moved to the result only if they are waiting for this one.
            if (current.step == AssistantStep.PLAN_EXCHANGE && current.openPlanId == id) {
                answered.copy(step = AssistantStep.PREVIEW)
            } else {
                answered
            }
        }
        return null
    }

    /** Stops waiting. A request that has left the device may still be processed and billed. */
    fun onCancelGeneration() = cancelAll()

    private fun cancelAll() {
        // The latest first: they are the ones waiting for a free slot, and stopping a running
        // request first would hand its slot to one of them, which would then be sent.
        jobs.values.toList().asReversed().forEach { it.cancel() }
        jobs.clear()
        generations.value = Generations()
    }

    // --- Candidates ----------------------------------------------------------------------------

    fun onCandidateToggle(id: Int) = updateCandidate(id) { it.copy(isSelected = !it.isSelected) }

    fun onCandidateRename(id: Int, name: String) {
        if (name.isBlank()) return
        updateCandidate(id) { it.copy(candidate = it.candidate.copy(name = name.trim())) }
    }

    fun onCandidateRemove(id: Int) = update { current ->
        current.copy(candidates = current.candidates.filterNot { it.id == id })
    }

    fun onCandidateAdd(name: String, description: String) {
        if (name.isBlank()) return
        update { current ->
            val added = MatchupCandidate(name.trim(), description = description.trim(), isAddedByUser = true)
            current.copy(
                candidates = current.candidates + CandidateChoice(current.nextId, added, isSelected = true),
                nextId = current.nextId + 1,
            )
        }
    }

    private fun updateCandidate(id: Int, change: (CandidateChoice) -> CandidateChoice) = update { current ->
        current.copy(candidates = current.candidates.map { if (it.id == id) change(it) else it })
    }

    /** One plan item per chosen candidate; nothing is saved or sent yet. */
    fun onCandidatesConfirm() {
        if (uiState.value.plans.any { it.status == PlanStatus.READY || it.status == PlanStatus.INVALID }) {
            ask(AssistantQuestion.REPLACE_RESULTS)
        } else {
            createPlans()
        }
    }

    private fun createPlans() {
        cancelAll()
        replacePlans()
    }

    private fun replacePlans() = update { current ->
        val base = current.discoveryParameters ?: return@update current
        val chosen = current.candidates.filter { it.isSelected }
        if (chosen.isEmpty()) return@update current
        val plans = chosen.mapIndexed { index, choice ->
            val candidate = choice.candidate
            PlanItem(
                id = current.nextId + index,
                parameters = base.copy(
                    mode = SideboardAssistantMode.DIRECT_MATCHUP,
                    opponentName = candidate.name,
                    opponentDescription = listOf(candidate.description, candidate.whyPrepare)
                        .filter { it.isNotBlank() }.joinToString(" "),
                    opponentDecklist = "",
                ),
                isFromDiscovery = true,
            )
        }
        current.copy(
            step = AssistantStep.BATCH,
            plans = plans,
            openPlanId = null,
            nextId = current.nextId + plans.size,
        )
    }

    // --- Plans ---------------------------------------------------------------------------------

    fun onPlanOpen(id: Int) {
        clearImportProblem()
        update { current ->
            val plan = current.plans.firstOrNull { it.id == id } ?: return@update current
            current.copy(
                openPlanId = id,
                step = if (plan.response == null) AssistantStep.PLAN_EXCHANGE else AssistantStep.PREVIEW,
            )
        }
    }

    fun onRegenerateRequest() = ask(AssistantQuestion.REGENERATE)

    fun onDiscardRequest() = ask(AssistantQuestion.DISCARD)

    private fun regenerate() {
        val id = session.value.openPlanId ?: return
        generations.update { it.copy(failures = it.failures - id) }
        update { current ->
            current.withPlan(id) { it.copy(response = null) }.copy(step = AssistantStep.PLAN_EXCHANGE)
        }
    }

    private fun discard() {
        session.value.openPlanId?.let { id ->
            jobs.remove(id)?.cancel()
            generations.update { Generations(it.running - id, it.failures - id) }
        }
        removeOpenPlan()
    }

    private fun removeOpenPlan() = update { current ->
        val remaining = current.plans.filterNot { it.id == current.openPlanId }
        current.copy(
            plans = remaining,
            openPlanId = null,
            step = if (current.discoveryParameters != null) AssistantStep.BATCH else AssistantStep.FORM,
        )
    }

    // --- Saving --------------------------------------------------------------------------------

    fun onSaveRequest() {
        val plan = uiState.value.openPlan?.takeIf { it.status == PlanStatus.READY } ?: return
        val name = plan.draft?.matchupName ?: return
        if (screen.value.isSaving) return
        screen.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            try {
                val sameName = findSameName(deckId, name)
                val revised = plan.item.parameters.revision?.let { findMatchup(deckId, it.matchupId) }
                val existing = (listOfNotNull(revised) + sameName).distinctBy { it.matchup.id }
                if (existing.isEmpty()) {
                    save(plan, replaceMatchupId = null)
                } else {
                    screen.update { it.copy(duplicateName = DuplicateName(existing, isRevision = revised != null)) }
                }
            } catch (e: AppException) {
                screen.update { it.copy(error = e.error) }
            } finally {
                screen.update { it.copy(isSaving = false) }
            }
        }
    }

    fun onDuplicateCreateAnother() = saveAfterQuestion(replaceMatchupId = null)

    fun onDuplicateUpdate(matchupId: Long) = saveAfterQuestion(matchupId)

    fun onDuplicateCancel() = screen.update { it.copy(duplicateName = null) }

    private fun saveAfterQuestion(replaceMatchupId: Long?) {
        val plan = uiState.value.openPlan?.takeIf { it.status == PlanStatus.READY } ?: return
        screen.update { it.copy(duplicateName = null, isSaving = true) }
        viewModelScope.launch {
            save(plan, replaceMatchupId)
            screen.update { it.copy(isSaving = false) }
        }
    }

    private suspend fun save(plan: PlanView, replaceMatchupId: Long?) {
        val draft = plan.draft ?: return
        val generation = draft.generation ?: return
        val result = saveAiMatchup(deckId, draft, plan.item.parameters, generation, replaceMatchupId)
        // A saved plan shows as such through its AI information; an invalid one through its validation.
        if (result is SaveDraftResult.Failed) screen.update { it.copy(error = result.error) }
    }

    /** Opens the draft in the ordinary matchup editor, where saving stays the user's decision. */
    fun onEditRequest() {
        val plan = uiState.value.openPlan ?: return
        plan.savedMatchupId?.let { id ->
            screen.update { it.copy(editorRequest = EditorRequest(id, null)) }
            return
        }
        val snapshot = snapshot() ?: return
        val draft = plan.draft ?: return
        val validation = plan.validation?.takeIf { it.isValid } ?: return
        val generation = draft.generation ?: return
        val matchup = DraftToMatchup.convert(
            deckId, snapshot.format, draft, validation, generation, plan.item.parameters,
        )
        val token = pendingDrafts.put(matchup)
        // A new plan of a saved matchup is edited in that matchup.
        val matchupId = plan.item.parameters.revision?.matchupId
        screen.update { it.copy(editorRequest = EditorRequest(matchupId, token)) }
    }

    fun onEditorOpened() = screen.update { it.copy(editorRequest = null) }

    // --- Navigation inside the assistant --------------------------------------------------------

    fun onBack() {
        clearImportProblem()
        val current = session.value
        val previous = when (current.step) {
            AssistantStep.MODE -> null
            // A new plan of a matchup is asked from its form: there is no mode to go back to.
            AssistantStep.FORM -> AssistantStep.MODE.takeIf { revisedMatchupId == null }
            AssistantStep.DISCOVERY_EXCHANGE -> AssistantStep.FORM
            AssistantStep.CANDIDATES -> AssistantStep.FORM
            AssistantStep.BATCH -> AssistantStep.CANDIDATES
            AssistantStep.PLAN_EXCHANGE, AssistantStep.PREVIEW ->
                if (current.discoveryParameters != null) AssistantStep.BATCH else AssistantStep.FORM
        }
        // These steps are the only place the answer of their request would be shown.
        val isLeavingRequest = when (current.step) {
            AssistantStep.DISCOVERY_EXCHANGE -> Generations.DISCOVERY in generations.value.running
            AssistantStep.PLAN_EXCHANGE ->
                current.discoveryParameters == null && current.openPlanId in generations.value.running
            else -> false
        }
        if (isLeavingRequest) {
            ask(AssistantQuestion.STOP_REQUEST)
        } else if (previous == null) {
            if (uiState.value.hasUnsavedResults) ask(AssistantQuestion.EXIT) else close()
        } else {
            update { it.copy(step = previous) }
        }
    }

    /** Leaving was asked for from outside, e.g. by a second tap on the tab. */
    fun onLeaveRequest() = ask(AssistantQuestion.EXIT)

    private fun ask(question: AssistantQuestion) = screen.update { it.copy(question = question) }

    fun onQuestionDismiss() = screen.update { it.copy(question = null) }

    fun onQuestionConfirm() {
        val question = screen.value.question ?: return
        screen.update { it.copy(question = null) }
        when (question) {
            AssistantQuestion.EXIT -> close()
            AssistantQuestion.REPLACE_RESULTS ->
                if (session.value.step == AssistantStep.CANDIDATES) createPlans() else startRequest()
            AssistantQuestion.REGENERATE -> regenerate()
            AssistantQuestion.DISCARD -> discard()
            AssistantQuestion.STOP_REQUEST -> {
                cancelAll()
                update { it.copy(step = AssistantStep.FORM) }
            }
        }
    }

    private fun close() {
        cancelAll()
        screen.update { it.copy(isClosed = true) }
    }

    fun onErrorShown() = screen.update { it.copy(error = null) }

    fun onRetry() = retryTrigger.retry()

    // --- Derivation ----------------------------------------------------------------------------

    private fun view(
        item: PlanItem,
        snapshot: DeckSnapshot,
        info: Map<Long, MatchupAiInfo>,
        generations: Generations,
    ): PlanView {
        if (item.id in generations.running) return PlanView(item, PlanStatus.GENERATING)
        val failure = generations.failures[item.id]
        if (failure != null) return PlanView(item, PlanStatus.FAILED, failure = failure)
        val response = item.response ?: return PlanView(item, PlanStatus.AWAITING_ANSWER)
        val parsed = (parser.parsePlan(response.text) as? ParseResult.Success)?.value
            ?: return PlanView(item, PlanStatus.AWAITING_ANSWER)
        val isManual = response.interaction == AIInteractionMode.MANUAL
        val (sources, origin) = if (isManual) {
            SourcePolicy.manual(parsed.sources, item.parameters.knowledgeMode)
        } else {
            SourcePolicy.api(response.citations, dateOf(response.generatedAtMillis))
        }
        val request = DeckSnapshotFactory.request(snapshot, item.parameters)
        // After the deck changed, the references of an older answer may mean other cards.
        val texts = if (parsed.deckFingerprint == snapshot.fingerprint) CardRefNames(request).apply(parsed) else parsed
        val draft = texts.copy(
            // A new plan keeps the name of its matchup, however the answer spells the opponent.
            matchupName = if (item.parameters.revision != null) item.parameters.opponentName else texts.matchupName,
            sources = sources,
            sourceOrigin = origin,
            generation = GenerationInfo(
                interaction = response.interaction,
                provider = response.provider,
                model = response.model,
                generatedAtMillis = response.generatedAtMillis,
                promptVersion = PromptBuilder.VERSION,
                deckFingerprint = parsed.deckFingerprint,
                mode = if (item.isFromDiscovery) {
                    SideboardAssistantMode.MATCHUP_DISCOVERY
                } else {
                    SideboardAssistantMode.DIRECT_MATCHUP
                },
                knowledgeMode = item.parameters.knowledgeMode,
                usedWebResearch = !isManual && response.searchPerformed,
            ),
        )
        val validation = validator.validate(draft, request)
        val savedId = info.values.firstOrNull { it.generation.generatedAtMillis == response.generatedAtMillis &&
            it.generation.deckFingerprint == draft.deckFingerprint &&
            it.opponentDescription == item.parameters.opponentDescription }?.matchupId
        val status = when {
            savedId != null -> PlanStatus.SAVED
            validation.isValid -> PlanStatus.READY
            else -> PlanStatus.INVALID
        }
        val ignored = if (isManual) parsed.sources.size - sources.size else 0
        val isSearchMissing = !isManual && !response.searchPerformed &&
            item.parameters.knowledgeMode == KnowledgeMode.WEB_RESEARCH
        return PlanView(item, status, draft, validation, ignored, savedId, isSearchMissing = isSearchMissing)
    }

    private fun prompt(session: AssistantSession, snapshot: DeckSnapshot, formatMeta: String?): Prompt? {
        val parameters = when (session.step) {
            AssistantStep.DISCOVERY_EXCHANGE -> session.discoveryParameters
            AssistantStep.PLAN_EXCHANGE -> session.openPlan?.parameters
            else -> null
        } ?: return null
        return promptBuilder.build(DeckSnapshotFactory.request(snapshot, parameters), formatMeta)
    }

    private fun snapshot(): DeckSnapshot? = (uiState.value.deck as? UiState.Success)?.data

    private var lastGeneratedAt = 0L

    /** The time of an answer also identifies it among saved matchups, so no two share it. */
    private fun uniqueNow(): Long = maxOf(clock.millis(), lastGeneratedAt + 1).also { lastGeneratedAt = it }

    private fun update(change: (AssistantSession) -> AssistantSession) {
        session.update(change)
        savedStateHandle[SESSION_KEY] = json.encodeToString(AssistantSession.serializer(), session.value)
    }

    private fun restoreSession(): AssistantSession = try {
        savedStateHandle.get<String>(SESSION_KEY)
            ?.let { json.decodeFromString(AssistantSession.serializer(), it) }
            ?: AssistantSession()
    } catch (_: SerializationException) {
        AssistantSession()
    } catch (_: IllegalArgumentException) {
        AssistantSession()
    }

    private fun dateOf(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(clock.zone).toLocalDate().toString()

    /** The language the model is asked to write in: that of the device. */
    private fun answerLanguage(): String = Locale.getDefault().getDisplayLanguage(Locale.ENGLISH).ifEmpty { "English" }

    private companion object {
        /** Argument names of `SideboardAssistantRoute`. */
        const val DECK_ID_ARGUMENT = "deckId"
        const val MATCHUP_ID_ARGUMENT = "matchupId"
        const val SESSION_KEY = "assistant_session"

        /** A few at a time, to stay within the rate limits of the services. */
        const val MAX_PARALLEL_REQUESTS = 2
    }
}
