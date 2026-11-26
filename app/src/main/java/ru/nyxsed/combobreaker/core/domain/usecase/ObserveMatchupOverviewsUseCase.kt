package ru.nyxsed.combobreaker.core.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import ru.nyxsed.combobreaker.core.domain.matchup.MatchupOverview
import ru.nyxsed.combobreaker.core.domain.matchup.SideboardPlanValidator
import ru.nyxsed.combobreaker.core.domain.matchup.toEntry
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.repository.MatchupRepository
import javax.inject.Inject

/**
 * Matchups of a deck, each re-validated whenever the deck contents or the plans change.
 * Used by the deck page and by the import to report plans broken by a deck update.
 */
class ObserveMatchupOverviewsUseCase @Inject constructor(
    private val deckRepository: DeckRepository,
    private val matchupRepository: MatchupRepository,
) {
    operator fun invoke(deckId: Long): Flow<List<MatchupOverview>> =
        combine(
            deckRepository.observeDeckCards(deckId),
            matchupRepository.observeDeckMatchups(deckId),
        ) { cards, plans ->
            plans.map { plan ->
                MatchupOverview(plan, SideboardPlanValidator.validate(plan.changes.map { it.toEntry() }, cards))
            }
        }
}
