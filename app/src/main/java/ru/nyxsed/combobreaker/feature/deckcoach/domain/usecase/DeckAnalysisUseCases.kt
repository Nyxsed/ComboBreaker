package ru.nyxsed.combobreaker.feature.deckcoach.domain.usecase

import kotlinx.coroutines.flow.first
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.feature.deckcoach.data.parser.DeckAnalysisParser
import ru.nyxsed.combobreaker.feature.deckcoach.data.parser.toSource
import ru.nyxsed.combobreaker.feature.deckcoach.data.prompt.DeckCoachPromptBuilder
import ru.nyxsed.combobreaker.feature.deckcoach.data.validator.DeckAnalysisValidator
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachValidation
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.DeckAnalysisParameters
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.DeckCoachGeneration
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.RequestedSideboards
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardLookup
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.DeckCoachRepository
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ParseError
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ParseResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderType
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ResearchSource
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveDeckSnapshotUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.SourcePolicy
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

/** An answer of an AI about a deck, however it arrived. */
data class DeckAnalysisAnswer(
    val text: String,
    val interaction: AIInteractionMode,
    val provider: AIProviderType? = null,
    val model: String? = null,
    val receivedAtMillis: Long,
    /** Pages an API provider reports its search used. */
    val citations: List<ResearchSource> = emptyList(),
    val searchPerformed: Boolean = false,
    /** Whether the player's notes were part of the request. */
    val usedUserNotes: Boolean = false,
    /** Whether the request carried the local metagame of the format. */
    val usedLocalMeta: Boolean = false,
)

sealed interface DeckAnalysisEvaluation {
    data class Unreadable(val error: ParseError) : DeckAnalysisEvaluation
    data class Checked(val validation: CoachValidation) : DeckAnalysisEvaluation
}

/** Reads and checks an answer; the same for the API and the manual mode. Nothing is saved. */
class EvaluateDeckAnalysisUseCase @Inject constructor(
    private val parser: DeckAnalysisParser,
    private val validator: DeckAnalysisValidator,
) {
    operator fun invoke(
        answer: DeckAnalysisAnswer,
        snapshot: DeckSnapshot,
        parameters: DeckAnalysisParameters,
    ): DeckAnalysisEvaluation {
        val sideboards = RequestedSideboards.of(snapshot.format, answer.usedLocalMeta)
        val dto = when (val parsed = parser.parse(answer.text, sideboards)) {
            is ParseResult.Failure -> return DeckAnalysisEvaluation.Unreadable(parsed.error)
            is ParseResult.Success -> parsed.value
        }
        val isManual = answer.interaction == AIInteractionMode.MANUAL
        // Through an API only the pages the provider cites are sources, never what the model wrote.
        val (sources, origin) = if (isManual) {
            SourcePolicy.manual(dto.sources.map { it.toSource() }, parameters.knowledgeMode)
        } else {
            val day = Instant.ofEpochMilli(answer.receivedAtMillis).atZone(ZoneId.systemDefault()).toLocalDate()
            SourcePolicy.api(answer.citations, day.toString())
        }
        val generation = DeckCoachGeneration(
            interaction = answer.interaction,
            provider = answer.provider,
            model = answer.model,
            createdAtMillis = answer.receivedAtMillis,
            promptVersion = DeckCoachPromptBuilder.VERSION,
            deckFingerprint = dto.deckFingerprint.trim(),
            knowledgeMode = parameters.knowledgeMode,
            usedWebResearch = !isManual && answer.searchPerformed,
            usedUserNotes = answer.usedUserNotes,
            usedLocalMeta = answer.usedLocalMeta,
        )
        return DeckAnalysisEvaluation.Checked(validator.validate(dto, snapshot, generation, sources, origin))
    }
}

sealed interface SaveAnalysisResult {
    data class Saved(val id: Long) : SaveAnalysisResult

    /** The answer does not pass the checks against the deck as it is now. */
    data class Invalid(val validation: CoachValidation?) : SaveAnalysisResult
    data class Failed(val error: AppError) : SaveAnalysisResult
}

/**
 * Saves an analysis the player confirmed, after checking it again against the current deck. The
 * deck, its notes and earlier analyses are not changed.
 */
class SaveDeckAnalysisUseCase @Inject constructor(
    private val observeSnapshot: ObserveDeckSnapshotUseCase,
    private val evaluate: EvaluateDeckAnalysisUseCase,
    private val repository: DeckCoachRepository,
) {
    suspend operator fun invoke(
        deckId: Long,
        answer: DeckAnalysisAnswer,
        parameters: DeckAnalysisParameters,
        lookups: Map<String, CardLookup>,
    ): SaveAnalysisResult {
        val snapshot = try {
            observeSnapshot(deckId).first()
        } catch (e: AppException) {
            return SaveAnalysisResult.Failed(e.error)
        }
        val checked = evaluate(answer, snapshot, parameters) as? DeckAnalysisEvaluation.Checked
            ?: return SaveAnalysisResult.Invalid(null)
        val validation = ExternalCardRules.apply(checked.validation, snapshot, lookups)
        val report = validation.report?.takeIf { validation.isValid }
            ?: return SaveAnalysisResult.Invalid(validation)
        return when (val saved = repository.save(report)) {
            is AppResult.Success -> SaveAnalysisResult.Saved(saved.data)
            is AppResult.Failure -> SaveAnalysisResult.Failed(saved.error)
        }
    }
}
