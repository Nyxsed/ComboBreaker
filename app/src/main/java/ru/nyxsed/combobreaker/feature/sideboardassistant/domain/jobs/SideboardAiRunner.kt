package ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.domain.background.AiNotice
import ru.nyxsed.combobreaker.core.domain.background.AiNotifier
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.AiResponseParser
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ParseResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.Prompt
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupCandidate
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.PendingPlan
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestParameters
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardAssistantMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.StoredResponse
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ApiAnswer
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ArchetypeNames
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.AutoSaveAiMatchupUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.DiscoveryReading
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.GenerateAiAnswerUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveDeckSnapshotUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObservePreparedOpponentsUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ReadDiscoveryAnswerUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ReadPlanAnswerUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.SaveDraftResult
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

/** The parameters of the plan against a proposed opponent; [base] are those of the discovery. */
fun candidatePlanParameters(base: RequestParameters, candidate: MatchupCandidate): RequestParameters = base.copy(
    mode = SideboardAssistantMode.DIRECT_MATCHUP,
    opponentName = candidate.name,
    opponentDescription = listOf(candidate.description, candidate.whyPrepare)
        .filter { it.isNotBlank() }.joinToString(" "),
    opponentDecklist = "",
)

/**
 * The API requests of the sideboard assistant. Each one saves its result itself, so it does not
 * need its screen: a plan becomes a matchup, a failure an empty one to generate later.
 */
@Singleton
class SideboardAiRunner @Inject constructor(
    private val jobs: AiJobs,
    @AiJobScope private val scope: CoroutineScope,
    private val generate: GenerateAiAnswerUseCase,
    private val parser: AiResponseParser,
    private val readPlan: ReadPlanAnswerUseCase,
    private val readDiscovery: ReadDiscoveryAnswerUseCase,
    private val observeDeckSnapshot: ObserveDeckSnapshotUseCase,
    private val observePreparedOpponents: ObservePreparedOpponentsUseCase,
    private val autoSave: AutoSaveAiMatchupUseCase,
    private val notifier: AiNotifier,
    private val clock: Clock,
) {
    private var lastGeneratedAt = 0L

    /** The time of an answer also identifies it among saved matchups, so no two share it. */
    private fun uniqueNow(): Long = maxOf(clock.millis(), lastGeneratedAt + 1).also { lastGeneratedAt = it }

    /** @return the id of the job; its payload is the [StoredResponse]. */
    fun plan(deckId: Long, parameters: RequestParameters, isFromDiscovery: Boolean, prompt: Prompt): Long =
        jobs.start(deckId, AiJobKind.PLAN, parameters.opponentName.trim()) {
            val response = when (val result = ask(parameters, prompt)) {
                is LLMResult.Failure ->
                    return@start planFailed(deckId, parameters, GenerationFailure.Api(result.error), PendingPlan.API_ERROR)
                is LLMResult.Success -> stored(result.value)
            }
            val parsed = parser.parsePlan(response.text)
            if (parsed is ParseResult.Failure) {
                val failure = GenerationFailure.Unreadable(parsed.error)
                return@start planFailed(deckId, parameters, failure, PendingPlan.UNREADABLE)
            }
            val snapshot = observeDeckSnapshot(deckId).first()
            val reading = checkNotNull(readPlan(response, parameters, isFromDiscovery, snapshot))
            if (!reading.validation.isValid) {
                return@start planFailed(deckId, parameters, GenerationFailure.Invalid, PendingPlan.INVALID, response)
            }
            val generation = checkNotNull(reading.draft.generation)
            when (val saved = autoSave.save(deckId, reading.draft, parameters, generation)) {
                is SaveDraftResult.Saved -> {
                    notifier.notify(AiNotice.MatchupReady(reading.draft.matchupName.trim()))
                    AiJobState.Done(response)
                }
                // The deck changed between the check and the save.
                is SaveDraftResult.Invalid ->
                    planFailed(deckId, parameters, GenerationFailure.Invalid, PendingPlan.INVALID, response)
                is SaveDraftResult.Failed -> {
                    notifier.notify(AiNotice.MatchupFailed(parameters.opponentName, isEmptyCreated = false))
                    AiJobState.Failed(saved.error.asFailure(), response)
                }
            }
        }

    private suspend fun planFailed(
        deckId: Long,
        parameters: RequestParameters,
        failure: GenerationFailure,
        reason: PendingPlan,
        response: StoredResponse? = null,
    ): AiJobState {
        // A matchup that was to get a new plan stays as it is.
        val isEmptyCreated = parameters.revision == null && autoSave.createEmpty(deckId, parameters, reason)
        notifier.notify(AiNotice.MatchupFailed(parameters.opponentName, isEmptyCreated))
        return AiJobState.Failed(failure, response)
    }

    /**
     * @return the id of the job; its payload is a [DiscoveryReading.Success]. If the screen is
     *   left meanwhile, the proposals become empty matchups.
     */
    fun discovery(deckId: Long, snapshot: DeckSnapshot, parameters: RequestParameters, prompt: Prompt): Long =
        jobs.start(deckId, AiJobKind.DISCOVERY, "") { id ->
            val failure = when (val result = ask(parameters, prompt)) {
                is LLMResult.Failure -> GenerationFailure.Api(result.error)
                is LLMResult.Success -> when (val read = readDiscovery(stored(result.value), parameters, snapshot)) {
                    is DiscoveryReading.Unreadable -> GenerationFailure.Unreadable(read.error)
                    is DiscoveryReading.Rejected -> GenerationFailure.Rejected(read.errors)
                    is DiscoveryReading.Success -> return@start proposed(id, deckId, parameters, read)
                }
            }
            notifier.notify(AiNotice.DiscoveryFailed)
            AiJobState.Failed(failure)
        }

    private suspend fun proposed(
        id: Long,
        deckId: Long,
        parameters: RequestParameters,
        reading: DiscoveryReading.Success,
    ): AiJobState {
        if (jobs.isLeft(id)) {
            createEmptyNow(deckId, reading.candidates.map { candidatePlanParameters(parameters, it) })
        } else {
            val prepared = try {
                observePreparedOpponents(deckId).first().map(ArchetypeNames::key).toSet()
            } catch (_: AppException) {
                emptySet()
            }
            val count = reading.candidates.count { ArchetypeNames.key(it.name) !in prepared }
            notifier.notify(AiNotice.OpponentsProposed(count))
        }
        return AiJobState.Done(reading)
    }

    /** Empty matchups against opponents the user left without a plan, made after the screen. */
    fun createEmptyLater(deckId: Long, opponents: List<RequestParameters>) {
        if (opponents.isEmpty()) return
        scope.launch { createEmptyNow(deckId, opponents) }
    }

    private suspend fun createEmptyNow(deckId: Long, opponents: List<RequestParameters>) {
        val created = opponents.count { autoSave.createEmpty(deckId, it, PendingPlan.NOT_REQUESTED) }
        if (created > 0) notifier.notify(AiNotice.EmptyMatchupsCreated(created))
    }

    private suspend fun ask(parameters: RequestParameters, prompt: Prompt) = generate(
        instructions = prompt.instructions,
        content = prompt.content,
        schema = prompt.schema,
        webResearch = parameters.knowledgeMode == KnowledgeMode.WEB_RESEARCH,
    )

    private fun stored(answer: ApiAnswer) = StoredResponse(
        text = answer.response.text,
        interaction = AIInteractionMode.API,
        provider = answer.provider,
        model = answer.response.model,
        generatedAtMillis = uniqueNow(),
        citations = answer.response.citations,
        searchPerformed = answer.response.searchPerformed,
        cost = answer.cost,
    )
}
