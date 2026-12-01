package ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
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
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.repository.MetagameRepository
import ru.nyxsed.combobreaker.core.model.textOf
import ru.nyxsed.combobreaker.core.model.MatchupPlan
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJob
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJobState
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJobs
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.GenerationFailure
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.SideboardAiRunner
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.candidatePlanParameters
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.CandidateChoice
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DiscoverySummary
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.StoredResponse
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.DiscoveryReading
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ReadDiscoveryAnswerUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ReadPlanAnswerUseCase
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
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupCandidate
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestParameters
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardAssistantMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardRecommendationDraft
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.AiMatchupRepository
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMError
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ApiTarget
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.DeckSnapshotFactory
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.DraftToMatchup
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.FindDeckMatchupUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.FindSameNameMatchupsUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ArchetypeNames
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.LoadMatchupRevisionUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObservePreparedOpponentsUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveApiTargetUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveDeckSnapshotUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.PendingAiDraftStore
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.RequestText
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.SaveAiMatchupUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.SaveDraftResult
import java.time.Clock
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

    /** Leaving makes empty matchups of the opponents that have no plan yet. */
    EXIT_WITH_EMPTY,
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
    /** The opponents the deck already has matchups against: they are not proposed again. */
    val preparedOpponents: List<String> = emptyList(),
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

    /** The candidates of the discovery without those that already have a matchup. */
    val candidates: List<CandidateChoice> get() = session.candidates.withoutPrepared(preparedOpponents)

    /** Results that would be lost by leaving: only those pasted by hand are not saved on their own. */
    val hasUnsavedResults: Boolean
        get() = plans.any { it.isUnsavedByHand }

    /** The chosen opponents of the discovery that would be left as empty matchups. */
    val emptyOnLeave: List<RequestParameters>
        get() {
            val base = session.discoveryParameters ?: return emptyList()
            if (session.plans.isEmpty()) {
                // Those the user marked; without a mark nothing was ruled out.
                val chosen = candidates.filter { it.isSelected }.ifEmpty { candidates }
                return chosen.map { candidatePlanParameters(base, it.candidate) }
            }
            // A plan with a request ends on its own, also after the screen.
            return plans.filter {
                it.status == PlanStatus.AWAITING_ANSWER || it.isUnsavedByHand
            }.map { it.item.parameters }
        }
}

private val PlanView.isUnsavedByHand: Boolean
    get() = (status == PlanStatus.READY || status == PlanStatus.INVALID) &&
        item.response?.interaction == AIInteractionMode.MANUAL

private fun List<CandidateChoice>.withoutPrepared(opponents: List<String>): List<CandidateChoice> {
    val prepared = opponents.map(ArchetypeNames::key).toSet()
    return filterNot { ArchetypeNames.key(it.candidate.name) in prepared }
}

@HiltViewModel
class SideboardAssistantViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    observeDeckSnapshot: ObserveDeckSnapshotUseCase,
    aiMatchups: AiMatchupRepository,
    private val promptBuilder: PromptBuilder,
    private val parser: AiResponseParser,
    private val validator: SideboardRecommendationValidator,
    private val readPlan: ReadPlanAnswerUseCase,
    private val readDiscovery: ReadDiscoveryAnswerUseCase,
    private val findSameName: FindSameNameMatchupsUseCase,
    private val findMatchup: FindDeckMatchupUseCase,
    private val saveAiMatchup: SaveAiMatchupUseCase,
    private val pendingDrafts: PendingAiDraftStore,
    private val jobs: AiJobs,
    private val runner: SideboardAiRunner,
    observeApiTarget: ObserveApiTargetUseCase,
    private val clock: Clock,
    private val loadRevision: LoadMatchupRevisionUseCase,
    metagameRepository: MetagameRepository,
    observePreparedOpponents: ObservePreparedOpponentsUseCase,
) : ViewModel() {

    val deckId: Long = checkNotNull(savedStateHandle[DECK_ID_ARGUMENT])

    /** The saved matchup a new plan is asked for; `null` for the assistant of the deck. */
    private val revisedMatchupId: Long? = savedStateHandle[MATCHUP_ID_ARGUMENT]

    private val json = Json { ignoreUnknownKeys = true }
    private val session = MutableStateFlow(restoreSession())
    private val screen = MutableStateFlow(AssistantUiState())
    private val retryTrigger = RetryTrigger()
    private var isLeft = false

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

    private val work = combine(session, jobs.jobs) { session, jobs -> session to generations(session, jobs) }

    // Without the metagame a request is still possible.
    private val metagames = retryTrigger.restartable {
        metagameRepository.observeMetagames().catch { emit(emptyList()) }
    }

    // Without the matchups a request is still possible; saving asks about the same name anyway.
    private val preparedOpponents = retryTrigger.restartable {
        observePreparedOpponents(deckId).catch { emit(emptyList()) }
    }

    private data class DeckData(
        val deck: UiState<DeckSnapshot>,
        val localMeta: String?,
        val preparedOpponents: List<String>,
    )

    /** The deck with the metagame of its format and its matchups. */
    private val deckData = combine(deck, metagames, preparedOpponents) { deck, metagames, prepared ->
        DeckData(deck, (deck as? UiState.Success)?.data?.let { metagames.textOf(it.format) }, prepared)
    }

    val uiState: StateFlow<AssistantUiState> =
        combine(deckData, work, aiInfo, screen, apiTarget) { data, (session, generations), info, screen, target ->
            val (deck, meta, prepared) = data
            val snapshot = (deck as? UiState.Success)?.data
            screen.copy(
                deck = deck,
                session = session,
                plans = if (snapshot == null) {
                    emptyList()
                } else {
                    session.plans.map { view(it, snapshot, info, generations) }
                },
                prompt = snapshot?.let { prompt(session, it, meta, prepared) },
                localMeta = meta,
                preparedOpponents = prepared,
                apiTarget = target,
                generations = generations,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AssistantUiState())

    // --- Mode and form -------------------------------------------------------------------------

    init {
        // Results of requests that ended, also while the screen was not shown.
        viewModelScope.launch { jobs.jobs.collect { takeResults() } }
    }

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
        val state = uiState.value
        val dropsProposals = state.session.plans.isEmpty() && state.candidates.isNotEmpty()
        if (state.hasUnsavedResults || dropsProposals) ask(AssistantQuestion.REPLACE_RESULTS) else startRequest()
    }

    private fun startRequest() {
        clearImportProblem()
        // A new request replaces a discovery; plans already asked for go on and are saved.
        session.value.discoveryJobId?.let { jobs.cancel(listOf(it)) }
        session.value.plans.mapNotNull { it.jobId }.forEach(jobs::leave)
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
                        discoveryJobId = null,
                        discoverySummary = null,
                        nextId = current.nextId + 1,
                    )
                }
                SideboardAssistantMode.MATCHUP_DISCOVERY -> current.copy(
                    step = AssistantStep.DISCOVERY_EXCHANGE,
                    discoveryParameters = form,
                    discoveryJobId = null,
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
        return when (val reading = readDiscovery(response, parameters, snapshot)) {
            is DiscoveryReading.Unreadable -> ImportProblem.Unreadable(reading.error)
            is DiscoveryReading.Rejected -> ImportProblem.Rejected(reading.errors)
            is DiscoveryReading.Success -> {
                showCandidates(reading)
                null
            }
        }
    }

    private fun showCandidates(reading: DiscoveryReading.Success) = update { current ->
        current.copy(
            step = AssistantStep.CANDIDATES,
            discoveryJobId = null,
            discoverySummary = reading.summary,
            // Nothing is chosen for the user.
            candidates = reading.candidates.mapIndexed { index, it -> CandidateChoice(current.nextId + index, it) },
            nextId = current.nextId + reading.candidates.size,
        )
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
        val waiting = ids.filterNot { it in currentGenerations().running }
        if (waiting.isEmpty()) return
        val webSearch = waiting.any { parametersOf(it)?.knowledgeMode == KnowledgeMode.WEB_RESEARCH }
        screen.update { it.copy(sendRequest = SendRequest(waiting, webSearch, estimate(waiting))) }
    }

    private fun estimate(ids: List<Int>): CostEstimate? {
        val snapshot = snapshot() ?: return null
        val requests = ids.mapNotNull { id ->
            val parameters = parametersOf(id) ?: return@mapNotNull null
            val prompt = buildPrompt(snapshot, parameters)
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
        if (id in currentGenerations().running) return
        val parameters = parametersOf(id) ?: return
        val prompt = buildPrompt(snapshot, parameters)
        if (id == Generations.DISCOVERY) {
            // A repeated request takes the place of the failed one.
            session.value.discoveryJobId?.let(jobs::remove)
            val jobId = runner.discovery(deckId, snapshot, parameters, prompt)
            update { it.copy(discoveryJobId = jobId) }
        } else {
            val plan = session.value.plans.firstOrNull { it.id == id } ?: return
            plan.jobId?.let(jobs::remove)
            val jobId = runner.plan(deckId, parameters, plan.isFromDiscovery, prompt)
            update { current -> current.withPlan(id) { it.copy(jobId = jobId, response = null) } }
        }
        // It may have ended at once.
        takeResults()
    }

    private fun generations(session: AssistantSession, all: List<AiJob>): Generations {
        val byPlan = session.plans.map { it.id to it.jobId } + (Generations.DISCOVERY to session.discoveryJobId)
        val known = byPlan.mapNotNull { (id, jobId) -> all.firstOrNull { it.id == jobId }?.let { id to it } }
        return Generations(
            running = known.filter { it.second.isRunning }.map { it.first }.toSet(),
            failures = known.mapNotNull { (id, job) ->
                (job.state as? AiJobState.Failed)?.takeIf { it.payload == null }?.let { id to it.failure }
            }.toMap(),
        )
    }

    private fun currentGenerations(): Generations = generations(session.value, jobs.jobs.value)

    /** Takes what the finished requests of this visit brought. */
    private fun takeResults() {
        if (isLeft) return
        jobs[session.value.discoveryJobId]?.let { job ->
            val reading = (job.state as? AiJobState.Done)?.payload as? DiscoveryReading.Success
            if (reading != null) {
                showCandidates(reading)
                jobs.remove(job.id)
            }
        }
        session.value.plans.forEach { plan ->
            val job = jobs[plan.jobId] ?: return@forEach
            val response = when (val state = job.state) {
                is AiJobState.Done -> state.payload as? StoredResponse
                // An answer that came is shown with what is wrong with it.
                is AiJobState.Failed -> state.payload as? StoredResponse
                AiJobState.Running -> null
            } ?: return@forEach
            val failure = (job.state as? AiJobState.Failed)?.failure
            if (failure is GenerationFailure.Storage) screen.update { it.copy(error = failure.error) }
            update { current ->
                val answered = current.withPlan(plan.id) { it.copy(response = response, jobId = null) }
                // The user is moved to the result only if they are waiting for this one.
                if (current.step == AssistantStep.PLAN_EXCHANGE && current.openPlanId == plan.id) {
                    answered.copy(step = AssistantStep.PREVIEW)
                } else {
                    answered
                }
            }
            jobs.remove(job.id)
        }
    }

    /** Stops waiting. A request that has left the device may still be processed and billed. */
    fun onCancelGeneration() = jobs.cancel(
        (session.value.plans.mapNotNull { it.jobId } + listOfNotNull(session.value.discoveryJobId))
            .filter { jobs[it]?.isRunning == true },
    )

    // --- Candidates ----------------------------------------------------------------------------

    fun onCandidateToggle(id: Int) = updateCandidate(id) { it.copy(isSelected = !it.isSelected) }

    /** Whether the deck already has a matchup against an opponent of this name. */
    fun isPrepared(name: String): Boolean =
        uiState.value.preparedOpponents.any { ArchetypeNames.key(it) == ArchetypeNames.key(name) }

    fun onCandidateRename(id: Int, name: String) {
        if (name.isBlank() || isPrepared(name)) return
        updateCandidate(id) { it.copy(candidate = it.candidate.copy(name = name.trim())) }
    }

    fun onCandidateRemove(id: Int) = update { current ->
        current.copy(candidates = current.candidates.filterNot { it.id == id })
    }

    fun onCandidateAdd(name: String, description: String) {
        if (name.isBlank() || isPrepared(name)) return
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

    private fun createPlans() = update { current ->
        current.plans.mapNotNull { it.jobId }.forEach(jobs::leave)
        val base = current.discoveryParameters ?: return@update current
        val chosen = current.candidates.withoutPrepared(uiState.value.preparedOpponents).filter { it.isSelected }
        if (chosen.isEmpty()) return@update current
        val plans = chosen.mapIndexed { index, choice ->
            PlanItem(
                id = current.nextId + index,
                parameters = candidatePlanParameters(base, choice.candidate),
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
        session.value.openPlan?.jobId?.let(jobs::remove)
        update { current ->
            current.withPlan(id) { it.copy(response = null, jobId = null) }.copy(step = AssistantStep.PLAN_EXCHANGE)
        }
    }

    private fun discard() {
        session.value.openPlan?.jobId?.let { jobs.cancel(listOf(it)) }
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
        if (previous == null) askToLeave() else update { it.copy(step = previous) }
    }

    private fun askToLeave() {
        val state = uiState.value
        when {
            state.emptyOnLeave.isNotEmpty() -> ask(AssistantQuestion.EXIT_WITH_EMPTY)
            state.hasUnsavedResults -> ask(AssistantQuestion.EXIT)
            else -> close()
        }
    }

    /** Leaving was asked for from outside, e.g. by a second tap on the tab. */
    fun onLeaveRequest() = askToLeave()

    private fun ask(question: AssistantQuestion) = screen.update { it.copy(question = question) }

    fun onQuestionDismiss() = screen.update { it.copy(question = null) }

    fun onQuestionConfirm() {
        val question = screen.value.question ?: return
        screen.update { it.copy(question = null) }
        when (question) {
            AssistantQuestion.EXIT, AssistantQuestion.EXIT_WITH_EMPTY -> close()
            AssistantQuestion.REPLACE_RESULTS ->
                if (session.value.step == AssistantStep.CANDIDATES) createPlans() else startRequest()
            AssistantQuestion.REGENERATE -> regenerate()
            AssistantQuestion.DISCARD -> discard()
        }
    }

    private fun close() = screen.update { it.copy(isClosed = true) }

    /**
     * The assistant is gone for good. Its requests go on and save their results themselves; the
     * opponents of a discovery that have no plan are left as empty matchups.
     */
    fun leave() {
        if (isLeft) return
        takeResults()
        isLeft = true
        val current = session.value
        val emptyOnLeave = uiState.value.copy(session = current).emptyOnLeave
        (current.plans.mapNotNull { it.jobId } + listOfNotNull(current.discoveryJobId)).forEach(jobs::leave)
        runner.createEmptyLater(deckId, emptyOnLeave)
    }

    override fun onCleared() = leave()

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
        val reading = readPlan(response, item.parameters, item.isFromDiscovery, snapshot)
            ?: return PlanView(item, PlanStatus.AWAITING_ANSWER)
        val draft = reading.draft
        val validation = reading.validation
        val savedId = info.values.firstOrNull { it.pending == null &&
            it.generation.generatedAtMillis == response.generatedAtMillis &&
            it.generation.deckFingerprint == draft.deckFingerprint &&
            it.opponentDescription == item.parameters.opponentDescription }?.matchupId
        val status = when {
            savedId != null -> PlanStatus.SAVED
            validation.isValid -> PlanStatus.READY
            else -> PlanStatus.INVALID
        }
        return PlanView(
            item, status, draft, validation, reading.ignoredSources, savedId,
            isSearchMissing = reading.isSearchMissing,
        )
    }

    private fun buildPrompt(snapshot: DeckSnapshot, parameters: RequestParameters): Prompt = promptBuilder.build(
        DeckSnapshotFactory.request(snapshot, parameters),
        uiState.value.localMeta,
        uiState.value.preparedOpponents,
    )

    private fun prompt(
        session: AssistantSession,
        snapshot: DeckSnapshot,
        formatMeta: String?,
        preparedOpponents: List<String>,
    ): Prompt? {
        val parameters = when (session.step) {
            AssistantStep.DISCOVERY_EXCHANGE -> session.discoveryParameters
            AssistantStep.PLAN_EXCHANGE -> session.openPlan?.parameters
            else -> null
        } ?: return null
        return promptBuilder.build(DeckSnapshotFactory.request(snapshot, parameters), formatMeta, preparedOpponents)
    }

    private fun snapshot(): DeckSnapshot? = (uiState.value.deck as? UiState.Success)?.data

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

    /** The language the model is asked to write in: that of the device. */
    private fun answerLanguage(): String = Locale.getDefault().getDisplayLanguage(Locale.ENGLISH).ifEmpty { "English" }

    private companion object {
        /** Argument names of `SideboardAssistantRoute`. */
        const val DECK_ID_ARGUMENT = "deckId"
        const val MATCHUP_ID_ARGUMENT = "matchupId"
        const val SESSION_KEY = "assistant_session"
    }
}
