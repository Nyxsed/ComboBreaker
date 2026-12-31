package ru.nyxsed.combobreaker.feature.sideboardadvice.domain.usecase

import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.feature.deckcoach.data.parser.toSource
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardCatalog
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardLookup
import ru.nyxsed.combobreaker.feature.sideboardadvice.data.parser.SideboardAdviceParser
import ru.nyxsed.combobreaker.feature.sideboardadvice.data.prompt.SideboardAdvicePromptBuilder
import ru.nyxsed.combobreaker.feature.sideboardadvice.data.validator.SideboardAdviceValidator
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.AdviceCardOrigin
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.SideboardAdviceGeneration
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.SideboardAdviceParameters
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.SideboardAdviceResponse
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.SideboardAdviceValidation
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ParseError
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ParseResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderType
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ResearchSource
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.SourcePolicy
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

/** An answer of an AI about a sideboard, however it arrived. */
data class SideboardAdviceAnswer(
    val text: String,
    val interaction: AIInteractionMode,
    val provider: AIProviderType? = null,
    val model: String? = null,
    val receivedAtMillis: Long,
    val citations: List<ResearchSource> = emptyList(),
    val searchPerformed: Boolean = false,
    val usedUserNotes: Boolean = false,
    val usedLocalMeta: Boolean = false,
)

fun SideboardAdviceResponse.toAnswer() = SideboardAdviceAnswer(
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

sealed interface SideboardAdviceEvaluation {
    data class Unreadable(val error: ParseError) : SideboardAdviceEvaluation
    data class Checked(val validation: SideboardAdviceValidation) : SideboardAdviceEvaluation
}

/** Reads and checks a sideboard advice answer; the same for the API and the manual mode. */
class EvaluateSideboardAdviceUseCase @Inject constructor(
    private val parser: SideboardAdviceParser,
    private val validator: SideboardAdviceValidator,
) {
    operator fun invoke(
        answer: SideboardAdviceAnswer,
        snapshot: DeckSnapshot,
        parameters: SideboardAdviceParameters,
        lookups: Map<String, CardLookup>,
    ): SideboardAdviceEvaluation {
        val dto = when (val parsed = parser.parse(answer.text)) {
            is ParseResult.Failure -> return SideboardAdviceEvaluation.Unreadable(parsed.error)
            is ParseResult.Success -> parsed.value
        }
        val isManual = answer.interaction == AIInteractionMode.MANUAL
        val (sources, origin) = if (isManual) {
            SourcePolicy.manual(dto.sources.map { it.toSource() }, parameters.knowledgeMode)
        } else {
            val day = Instant.ofEpochMilli(answer.receivedAtMillis).atZone(ZoneId.systemDefault()).toLocalDate()
            SourcePolicy.api(answer.citations, day.toString())
        }
        val generation = SideboardAdviceGeneration(
            interaction = answer.interaction,
            provider = answer.provider,
            model = answer.model,
            createdAtMillis = answer.receivedAtMillis,
            promptVersion = SideboardAdvicePromptBuilder.VERSION,
            deckFingerprint = dto.deckFingerprint.trim(),
            knowledgeMode = parameters.knowledgeMode,
            usedWebResearch = !isManual && answer.searchPerformed,
            usedUserNotes = answer.usedUserNotes,
            usedLocalMeta = answer.usedLocalMeta,
        )
        return SideboardAdviceEvaluation.Checked(
            validator.validate(dto, snapshot, generation, sources, origin, lookups),
        )
    }
}

/**
 * Looks up the names of cards outside the deck in the card database, at most [MAX_LOOKUPS] of them.
 * The names still missing or unavailable are looked up again on retry.
 */
class VerifySideboardAdviceCardsUseCase @Inject constructor(
    private val catalog: CardCatalog,
) {
    suspend fun lookUp(
        validation: SideboardAdviceValidation,
        known: Map<String, CardLookup>,
    ): Map<String, CardLookup> {
        val result = known.toMutableMap()
        pendingNames(validation, known).take(MAX_LOOKUPS).forEach { name ->
            result[CardNames.normalize(name)] = catalog.find(name)
        }
        return result
    }

    fun pendingNames(
        validation: SideboardAdviceValidation,
        known: Map<String, CardLookup>,
    ): List<String> = validation.advice?.replacements.orEmpty()
        .mapNotNull { replacement ->
            replacement.add.takeIf { it.origin == AdviceCardOrigin.EXTERNAL_UNVERIFIED }?.name
        }
        .distinctBy { CardNames.normalize(it) }
        .filter { name ->
            val key = CardNames.normalize(name)
            known[key].let { it == null || it == CardLookup.Unavailable }
        }

    private companion object {
        const val MAX_LOOKUPS = 40
    }
}
