package ru.nyxsed.combobreaker.core.domain.usecase

import kotlinx.coroutines.flow.first
import ru.nyxsed.combobreaker.core.domain.deck.DeckDiff
import ru.nyxsed.combobreaker.core.domain.deck.DeckDiffer
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.error.map
import ru.nyxsed.combobreaker.core.domain.integration.DeckImportSource
import ru.nyxsed.combobreaker.core.domain.integration.ImportInputKind
import ru.nyxsed.combobreaker.core.domain.integration.ImportWarning
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.domain.repository.DeckContent
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.model.DeckFormat
import javax.inject.Inject

data class DeckImportRequest(
    val kind: ImportInputKind,
    /** Link or pasted deck list. */
    val input: String,
    /** Name entered by the user (text import); `null`/blank means "take it from the source". */
    val name: String? = null,
    /** Format chosen by the user (text import); `null` means "take it from the source". */
    val format: DeckFormat? = null,
    /** Existing deck to update (re-import); `null` creates a new deck. */
    val targetDeckId: Long? = null,
)

/**
 * An import that is read and checked but not saved yet. For an update [diff] says what saving it
 * would change, so that the user can look before the saved deck is overwritten.
 */
data class PreparedImport(
    internal val content: DeckContent,
    internal val warnings: List<ImportWarning>,
    /** The deck to update; `null` for a new deck. */
    val targetDeckId: Long?,
    /** `null` for a new deck, or when the saved deck could not be read to compare with. */
    val diff: DeckDiff?,
)

data class DeckImportOutcome(
    val deckId: Long,
    val warnings: List<ImportWarning>,
    /** After a re-import: opponents whose saved sideboard plans no longer fit the deck. */
    val matchupsNeedingReview: List<String> = emptyList(),
)

/**
 * Imports a deck from any registered [DeckImportSource] and stores it locally,
 * either as a new deck or as an update of an existing one (keeping notes and matchups).
 *
 * Name and format: the user's value wins, then the source's. For a new deck a missing name
 * falls back to the source's external id; on update missing values keep the stored ones.
 */
class ImportDeckUseCase @Inject constructor(
    private val sources: Set<@JvmSuppressWildcards DeckImportSource>,
    private val deckRepository: DeckRepository,
    private val observeMatchupOverviews: ObserveMatchupOverviewsUseCase,
) {

    suspend operator fun invoke(request: DeckImportRequest): AppResult<DeckImportOutcome> =
        when (val prepared = prepare(request)) {
            is AppResult.Failure -> prepared
            is AppResult.Success -> apply(prepared.data)
        }

    /** Reads the source and checks the result; nothing is saved. */
    suspend fun prepare(request: DeckImportRequest): AppResult<PreparedImport> {
        val input = request.input.trim()
        val source = sources
            .filter { it.kind == request.kind }
            .firstOrNull { input.isNotEmpty() && it.canHandle(input) }
            ?: return AppResult.Failure(
                if (request.kind == ImportInputKind.LINK) AppError.UnsupportedLink else AppError.EmptyDeckList,
            )

        val imported = when (val result = source.import(input)) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.data
        }

        val cards = normalizeCards(imported.cards)
        if (cards.isEmpty()) return AppResult.Failure(AppError.EmptyDeckList)

        val targetId = request.targetDeckId
        val name = request.name?.trim()?.ifEmpty { null }
            ?: imported.name?.trim()?.ifEmpty { null }
            ?: if (targetId == null) imported.source.externalId else null
        val format = request.format ?: imported.format ?: if (targetId == null) DeckFormat.OTHER else null
        if (targetId == null && name == null) return AppResult.Failure(AppError.DeckNameRequired)

        val content = DeckContent(
            name = name,
            format = format,
            description = imported.description,
            source = imported.source,
            cards = cards,
            replacedBoards = imported.providedBoards,
        )
        return AppResult.Success(PreparedImport(content, imported.warnings, targetId, targetId?.let { diffOf(it, content) }))
    }

    /** Saves a prepared import: a new deck, or the update of the deck it was prepared for. */
    suspend fun apply(prepared: PreparedImport): AppResult<DeckImportOutcome> {
        val targetId = prepared.targetDeckId
        return if (targetId == null) {
            deckRepository.createDeck(prepared.content).map { DeckImportOutcome(it, prepared.warnings) }
        } else {
            deckRepository.updateDeckContent(targetId, prepared.content).map {
                DeckImportOutcome(targetId, prepared.warnings, matchupsNeedingReview(targetId))
            }
        }
    }

    /** The saved deck is read only to compare; if that fails the update still works, just without the list. */
    private suspend fun diffOf(deckId: Long, content: DeckContent): DeckDiff? =
        try {
            val deck = deckRepository.observeDeck(deckId).first() ?: return null
            DeckDiffer.compare(deck, deckRepository.observeDeckCards(deckId).first(), content)
        } catch (e: AppException) {
            null
        }

    /** Re-checks the saved plans of an updated deck. The import has succeeded either way. */
    private suspend fun matchupsNeedingReview(deckId: Long): List<String> =
        try {
            observeMatchupOverviews(deckId).first().filter { it.needsReview }.map { it.plan.matchup.opponentName }
        } catch (e: AppException) {
            // The deck page checks the plans again, so nothing is lost.
            emptyList()
        }

    companion object {
        /**
         * Merges duplicate entries of the same card in the same section (names compared
         * case-insensitively, first spelling and identifiers win) and drops non-positive quantities.
         * Sections are never mixed.
         */
        fun normalizeCards(cards: List<ImportedDeckCard>): List<ImportedDeckCard> =
            cards
                .filter { it.quantity > 0 && it.cardName.isNotBlank() }
                .groupBy { it.cardName.trim().lowercase() to it.board }
                .values
                .map { duplicates ->
                    duplicates.first().copy(
                        cardName = duplicates.first().cardName.trim(),
                        quantity = duplicates.sumOf { it.quantity },
                    )
                }
    }
}
