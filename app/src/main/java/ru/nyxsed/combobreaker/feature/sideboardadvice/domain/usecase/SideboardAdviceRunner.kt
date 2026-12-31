package ru.nyxsed.combobreaker.feature.sideboardadvice.domain.usecase

import kotlinx.coroutines.flow.first
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardLookup
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.SideboardAdviceParameters
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.SideboardAdviceResponse
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.StoredAdviceAnswer
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.Prompt
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJobKind
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJobState
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJobs
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.GenerationFailure
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.GenerateAiAnswerUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveDeckSnapshotUseCase
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

/** What the advice screen needs of a finished request. */
data class SideboardAdviceJobResult(
    val response: SideboardAdviceResponse,
    val lookups: Map<String, CardLookup> = emptyMap(),
)

/**
 * The API request of sideboard advice. It checks the answer against the current deck and verifies
 * the cards from outside it; nothing is saved, the result waits for the screen that asked.
 */
@Singleton
class SideboardAdviceRunner @Inject constructor(
    private val jobs: AiJobs,
    private val generate: GenerateAiAnswerUseCase,
    private val evaluate: EvaluateSideboardAdviceUseCase,
    private val verifyCards: VerifySideboardAdviceCardsUseCase,
    private val observeDeckSnapshot: ObserveDeckSnapshotUseCase,
    private val clock: Clock,
) {
    /** @return the id of the job; its payload is a [SideboardAdviceJobResult]. */
    fun ask(
        snapshot: DeckSnapshot,
        parameters: SideboardAdviceParameters,
        prompt: Prompt,
        usedUserNotes: Boolean,
        usedLocalMeta: Boolean,
    ): Long = jobs.start(snapshot.deckId, AiJobKind.SIDEBOARD_ADVICE, snapshot.deckName) {
        val answer = when (
            val result = generate(
                instructions = prompt.instructions,
                content = prompt.content,
                schema = prompt.schema,
                webResearch = parameters.knowledgeMode == KnowledgeMode.WEB_RESEARCH,
            )
        ) {
            is LLMResult.Failure -> return@start AiJobState.Failed(GenerationFailure.Api(result.error))
            is LLMResult.Success -> result.value
        }
        val response = SideboardAdviceResponse(
            text = answer.response.text,
            answer = StoredAdviceAnswer(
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
        val validated = when (val evaluated = evaluate(response.toAnswer(), current, parameters, emptyMap())) {
            is SideboardAdviceEvaluation.Unreadable ->
                return@start AiJobState.Failed(GenerationFailure.Unreadable(evaluated.error))
            is SideboardAdviceEvaluation.Checked -> evaluated.validation
        }
        if (!validated.isValid) {
            return@start AiJobState.Failed(
                GenerationFailure.Invalid,
                SideboardAdviceJobResult(response),
            )
        }
        val lookups = verifyCards.lookUp(validated, emptyMap())
        AiJobState.Done(SideboardAdviceJobResult(response, lookups))
    }
}
