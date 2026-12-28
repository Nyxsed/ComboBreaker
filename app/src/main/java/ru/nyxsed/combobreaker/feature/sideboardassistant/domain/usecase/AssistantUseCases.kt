package ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.repository.MatchupContent
import ru.nyxsed.combobreaker.core.domain.repository.MatchupRepository
import ru.nyxsed.combobreaker.core.domain.repository.SideboardEntry
import ru.nyxsed.combobreaker.core.domain.usecase.SaveMatchupUseCase
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.MatchupPlan
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.validator.PlanValidation
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.validator.SideboardRecommendationValidator
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ChangeExplanation
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.GenerationInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestParameters
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ResearchSource
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardRecommendationDraft
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SourceOrigin
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.AiMatchupRepository
import javax.inject.Inject

/** The deck of the assistant, following its changes. Fails with `NotFound` if it is deleted. */
class ObserveDeckSnapshotUseCase @Inject constructor(
    private val deckRepository: DeckRepository,
) {
    operator fun invoke(deckId: Long): Flow<DeckSnapshot> =
        combine(deckRepository.observeDeck(deckId), deckRepository.observeDeckCards(deckId)) { deck, cards ->
            DeckSnapshotFactory.create(deck ?: throw AppException(AppError.NotFound), cards)
        }
}

/** What research sources of a result are worth, by how it was obtained. */
object SourcePolicy {

    /**
     * Sources of an answer pasted from an external AI. Without web research there can be none;
     * with it they are kept as statements of that AI, only web addresses.
     *
     * @return the sources to keep and their origin.
     */
    fun manual(stated: List<ResearchSource>, mode: KnowledgeMode): Pair<List<ResearchSource>, SourceOrigin> {
        if (mode != KnowledgeMode.WEB_RESEARCH) return emptyList<ResearchSource>() to SourceOrigin.NONE
        val usable = stated.filter { isWebAddress(it.url) }.distinctBy { it.url }
        return usable to if (usable.isEmpty()) SourceOrigin.NONE else SourceOrigin.STATED_BY_AI
    }

    /**
     * Sources of an API answer: only the pages the provider reports its search used. What the
     * model wrote into the answer is never shown as a source.
     *
     * @param accessedAt when the search was made, i.e. the answer was received.
     */
    fun api(cited: List<ResearchSource>, accessedAt: String? = null): Pair<List<ResearchSource>, SourceOrigin> {
        val usable = cited.filter { isWebAddress(it.url) }.distinctBy { it.url }
            .map { it.copy(accessedAt = it.accessedAt ?: accessedAt) }
        return usable to if (usable.isEmpty()) SourceOrigin.NONE else SourceOrigin.PROVIDER_SEARCH
    }

    fun isWebAddress(url: String): Boolean =
        (url.startsWith("https://") || url.startsWith("http://")) && url.none { it.isWhitespace() }
}

/** A validated draft as the data of the existing matchup system. */
data class MatchupFromDraft(val content: MatchupContent, val info: MatchupAiInfo)

object DraftToMatchup {

    /**
     * @param validation of [draft] against the current deck; must be valid.
     * @param format the deck's format (the answer's format text only has to agree with it).
     */
    fun convert(
        deckId: Long,
        format: DeckFormat,
        draft: SideboardRecommendationDraft,
        validation: PlanValidation,
        generation: GenerationInfo,
        parameters: RequestParameters,
    ): MatchupFromDraft {
        require(validation.isValid) { "Only a valid plan becomes a matchup" }
        val content = MatchupContent(
            deckId = deckId,
            opponentName = draft.matchupName.trim(),
            format = format,
            // The game plan of each play order is its advice, like one written by hand.
            notes = advice(draft, PlayOrder.ON_THE_PLAY),
            notesOnTheDraw = advice(draft, PlayOrder.ON_THE_DRAW),
            entries = validation.changes.map {
                SideboardEntry(
                    cardId = it.card.cardId,
                    action = if (it.isIn) SideboardAction.IN else SideboardAction.OUT,
                    quantity = it.quantity,
                    playOrder = it.playOrder,
                )
            },
        )
        val info = MatchupAiInfo(
            matchupId = 0,
            generation = generation,
            explanations = validation.changes.map {
                ChangeExplanation(it.card.cardId, it.card.name, it.isIn, it.quantity, it.reason, it.playOrder)
            },
            assumptions = draft.assumptions,
            warnings = draft.warnings,
            sources = draft.sources,
            sourceOrigin = draft.sourceOrigin,
            opponentDescription = parameters.opponentDescription,
        )
        return MatchupFromDraft(content, info)
    }

    private fun advice(draft: SideboardRecommendationDraft, order: PlayOrder): String =
        listOf(draft.variant(order).gamePlan, draft.notes).filter { it.isNotBlank() }.joinToString("\n\n")
}

/** How two archetype names are compared: letter case, spaces and punctuation do not matter. */
object ArchetypeNames {
    private val SEPARATORS = Regex("[^\\p{L}\\p{N}]+")

    fun key(name: String): String = name.lowercase().replace(SEPARATORS, " ").trim()
        // A name of signs only is still compared as it is written.
        .ifEmpty { name.trim().lowercase() }
}

/** The opponents the deck has saved matchups against, in the order of the names. */
class ObservePreparedOpponentsUseCase @Inject constructor(
    private val matchupRepository: MatchupRepository,
) {
    operator fun invoke(deckId: Long): Flow<List<String>> =
        matchupRepository.observeDeckMatchups(deckId).map { matchups ->
            matchups.map { it.matchup.opponentName.trim() }
                .distinctBy(ArchetypeNames::key)
                .sortedBy { it.lowercase() }
        }
}

/** Matchups of the deck with the same opponent name: saving must ask what to do with them. */
class FindSameNameMatchupsUseCase @Inject constructor(
    private val matchupRepository: MatchupRepository,
) {
    suspend operator fun invoke(deckId: Long, name: String): List<MatchupPlan> =
        matchupRepository.observeDeckMatchups(deckId).first()
            .filter { ArchetypeNames.key(it.matchup.opponentName) == ArchetypeNames.key(name) }
}

/** The matchup of this deck with this id, or `null` if there is none any more. */
class FindDeckMatchupUseCase @Inject constructor(
    private val matchupRepository: MatchupRepository,
) {
    suspend operator fun invoke(deckId: Long, matchupId: Long): MatchupPlan? =
        matchupRepository.observeDeckMatchups(deckId).first().firstOrNull { it.matchup.id == matchupId }
}

/** Why a draft was not saved. */
sealed interface SaveDraftResult {
    data class Saved(val matchupId: Long) : SaveDraftResult

    /** The deck changed or the draft is wrong: see the validation. Nothing was saved. */
    data class Invalid(val validation: PlanValidation) : SaveDraftResult

    data class Failed(val error: AppError) : SaveDraftResult
}

/**
 * Saves a confirmed draft as an ordinary matchup. The draft is checked again against the deck as
 * it is now, and the plan once more by [SaveMatchupUseCase] like any matchup.
 */
class SaveAiMatchupUseCase @Inject constructor(
    private val observeDeckSnapshot: ObserveDeckSnapshotUseCase,
    private val validator: SideboardRecommendationValidator,
    private val saveMatchup: SaveMatchupUseCase,
    private val aiMatchups: AiMatchupRepository,
) {
    /**
     * @param replaceMatchupId an existing matchup to overwrite, which the user has explicitly
     *   chosen; `null` creates a new one.
     */
    suspend operator fun invoke(
        deckId: Long,
        draft: SideboardRecommendationDraft,
        parameters: RequestParameters,
        generation: GenerationInfo,
        replaceMatchupId: Long? = null,
        isCopy: Boolean = false,
    ): SaveDraftResult {
        val snapshot = try {
            observeDeckSnapshot(deckId).first()
        } catch (e: AppException) {
            return SaveDraftResult.Failed(e.error)
        }
        val validation = validator.validate(draft, DeckSnapshotFactory.request(snapshot, parameters))
        if (!validation.isValid) return SaveDraftResult.Invalid(validation)
        val matchup = DraftToMatchup.convert(deckId, snapshot.format, draft, validation, generation, parameters)
        return when (
            val result = aiMatchups.saveWithInfo(
                info = matchup.info.copy(isCopy = isCopy, matchupId = replaceMatchupId ?: 0),
                replaceMatchupId = replaceMatchupId,
            ) {
                saveMatchup(replaceMatchupId, matchup.content)
            }
        ) {
            is AppResult.Success -> SaveDraftResult.Saved(result.data)
            is AppResult.Failure -> SaveDraftResult.Failed(result.error)
        }
    }
}
