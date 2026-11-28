package ru.nyxsed.combobreaker.core.domain.usecase

import kotlinx.coroutines.flow.first
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.error.map
import ru.nyxsed.combobreaker.core.domain.matchup.SideboardPlanValidator
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.repository.MatchupContent
import ru.nyxsed.combobreaker.core.domain.repository.MatchupRepository
import javax.inject.Inject

/**
 * Creates or updates a matchup. The plan is checked against the latest deck contents, so an invalid
 * plan can never be saved, whatever the UI shows.
 */
class SaveMatchupUseCase @Inject constructor(
    private val deckRepository: DeckRepository,
    private val matchupRepository: MatchupRepository,
) {
    /** @param matchupId matchup to update, or `null` to create one. Returns the matchup id. */
    suspend operator fun invoke(matchupId: Long?, content: MatchupContent): AppResult<Long> {
        val normalized = content.copy(
            opponentName = content.opponentName.trim(),
            notes = content.notes?.trim()?.ifEmpty { null },
            notesOnTheDraw = content.notesOnTheDraw?.trim()?.ifEmpty { null },
            // Zero means "not selected"; negative values are left for the validator to reject.
            entries = content.entries.filter { it.quantity != 0 },
        )
        if (normalized.opponentName.isEmpty()) return AppResult.Failure(AppError.OpponentNameRequired)

        val deckCards = try {
            deckRepository.observeDeckCards(normalized.deckId).first()
        } catch (e: AppException) {
            return AppResult.Failure(e.error)
        }
        val keys = normalized.entries.map { Triple(it.playOrder, it.cardId, it.action) }
        val hasDuplicates = keys.toSet().size != keys.size
        if (hasDuplicates || !SideboardPlanValidator.validate(normalized.entries, deckCards).isValid) {
            return AppResult.Failure(AppError.InvalidSideboardPlan)
        }

        return if (matchupId == null) {
            matchupRepository.createMatchup(normalized)
        } else {
            matchupRepository.updateMatchup(matchupId, normalized).map { matchupId }
        }
    }
}
