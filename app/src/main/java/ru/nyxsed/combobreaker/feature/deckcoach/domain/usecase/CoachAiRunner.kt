package ru.nyxsed.combobreaker.feature.deckcoach.domain.usecase

import kotlinx.coroutines.flow.first
import ru.nyxsed.combobreaker.core.domain.background.AiNotice
import ru.nyxsed.combobreaker.core.domain.background.AiNotifier
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachResponse
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.DeckAnalysisParameters
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.StoredAnswerInfo
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardLookup
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.Prompt
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJobKind
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJobState
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJobs
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.GenerationFailure
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.asFailure
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.GenerateAiAnswerUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveDeckSnapshotUseCase
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

/** What the screen of an analysis needs of a finished request. */
data class CoachJobResult(
    val response: CoachResponse,
    /** What the card database said about the cards from outside the deck. */
    val lookups: Map<String, CardLookup> = emptyMap(),
    /** `null` if the analysis could not be saved. */
    val savedReportId: Long? = null,
)

/**
 * The API request of a deck analysis. It checks the cards and saves the analysis itself, so it
 * does not need its screen.
 */
@Singleton
class CoachAiRunner @Inject constructor(
    private val jobs: AiJobs,
    private val generate: GenerateAiAnswerUseCase,
    private val evaluate: EvaluateDeckAnalysisUseCase,
    private val verifyCards: VerifyExternalCardsUseCase,
    private val saveAnalysis: SaveDeckAnalysisUseCase,
    private val observeDeckSnapshot: ObserveDeckSnapshotUseCase,
    private val notifier: AiNotifier,
    private val clock: Clock,
) {
    /** @return the id of the job; its payload is a [CoachJobResult]. */
    fun analyze(
        snapshot: DeckSnapshot,
        parameters: DeckAnalysisParameters,
        prompt: Prompt,
        usedUserNotes: Boolean,
        usedLocalMeta: Boolean,
    ): Long = jobs.start(snapshot.deckId, AiJobKind.COACH, snapshot.deckName) {
        fun failed(failure: GenerationFailure, result: CoachJobResult? = null): AiJobState {
            notifier.notify(AiNotice.AnalysisFailed(snapshot.deckName))
            return AiJobState.Failed(failure, result)
        }

        val result = generate(
            instructions = prompt.instructions,
            content = prompt.content,
            schema = prompt.schema,
            webResearch = parameters.knowledgeMode == KnowledgeMode.WEB_RESEARCH,
        )
        val answer = when (result) {
            is LLMResult.Failure -> return@start failed(GenerationFailure.Api(result.error))
            is LLMResult.Success -> result.value
        }
        val response = CoachResponse(
            answer.response.text,
            StoredAnswerInfo(
                interaction = AIInteractionMode.API,
                provider = answer.provider,
                model = answer.response.model,
                receivedAtMillis = clock.millis(),
                citations = answer.response.citations,
                searchPerformed = answer.response.searchPerformed,
                usedUserNotes = usedUserNotes,
                usedLocalMeta = usedLocalMeta,
                cost = answer.cost,
            ),
        )
        val current = observeDeckSnapshot(snapshot.deckId).first()
        val checked = when (val evaluation = evaluate(response.toAnswer(), current, parameters)) {
            is DeckAnalysisEvaluation.Unreadable ->
                return@start failed(GenerationFailure.Unreadable(evaluation.error))
            is DeckAnalysisEvaluation.Checked -> evaluation.validation
        }
        val report = checked.report?.takeIf { checked.isValid }
            ?: return@start failed(GenerationFailure.Invalid, CoachJobResult(response))
        val lookups = verifyCards.lookUp(report, emptyMap())
        when (val saved = saveAnalysis(snapshot.deckId, response.toAnswer(), parameters, lookups)) {
            is SaveAnalysisResult.Saved -> {
                notifier.notify(AiNotice.AnalysisReady(snapshot.deckName))
                AiJobState.Done(CoachJobResult(response, lookups, saved.id))
            }
            is SaveAnalysisResult.Invalid ->
                failed(GenerationFailure.Invalid, CoachJobResult(response, lookups))
            is SaveAnalysisResult.Failed ->
                failed(saved.error.asFailure(), CoachJobResult(response, lookups))
        }
    }
}

fun CoachResponse.toAnswer() = DeckAnalysisAnswer(
    text = text,
    interaction = answer.interaction,
    provider = answer.provider,
    model = answer.model,
    receivedAtMillis = answer.receivedAtMillis,
    citations = answer.citations,
    searchPerformed = answer.searchPerformed,
    usedUserNotes = answer.usedUserNotes,
    usedLocalMeta = answer.usedLocalMeta,
)
