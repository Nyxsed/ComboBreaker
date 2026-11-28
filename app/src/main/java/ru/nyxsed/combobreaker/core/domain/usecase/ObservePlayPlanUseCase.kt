package ru.nyxsed.combobreaker.core.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import ru.nyxsed.combobreaker.core.domain.integration.CardImageSource
import ru.nyxsed.combobreaker.core.domain.matchup.MatchupOverview
import ru.nyxsed.combobreaker.core.domain.matchup.sourceBoard
import ru.nyxsed.combobreaker.core.domain.play.PlayCard
import ru.nyxsed.combobreaker.core.domain.play.PlayPlan
import ru.nyxsed.combobreaker.core.domain.play.SideboardGuide
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.MatchupSideboardChange
import ru.nyxsed.combobreaker.core.model.PlayOrder
import javax.inject.Inject

/** Assembles the read-only plan of one matchup from local data only. */
class ObservePlayPlanUseCase @Inject constructor(
    private val deckRepository: DeckRepository,
    private val observeMatchupOverviews: ObserveMatchupOverviewsUseCase,
    private val cardImages: CardImageSource,
) {
    /** Emits `null` if this deck has no such matchup. */
    operator fun invoke(deckId: Long, matchupId: Long): Flow<PlayPlan?> =
        combine(
            observeMatchupOverviews(deckId),
            deckRepository.observeDeckCards(deckId),
        ) { overviews, deckCards ->
            overviews.firstOrNull { it.id == matchupId }?.toPlayPlan(deckCards)
        }

    private fun MatchupOverview.toPlayPlan(deckCards: List<DeckCard>) = PlayPlan(
        matchup = plan.matchup,
        guides = PlayOrder.entries.associateWith { order ->
            SideboardGuide(
                cardsIn = plan.cardsIn(order).map { toPlayCard(it, deckCards) },
                cardsOut = plan.cardsOut(order).map { toPlayCard(it, deckCards) },
            )
        },
    )

    private fun MatchupOverview.toPlayCard(change: MatchupSideboardChange, deckCards: List<DeckCard>): PlayCard {
        // Prefer the picture of the printing the deck actually plays in that section.
        val sameCard = deckCards.filter { it.card.id == change.card.id }
        val entry = sameCard.firstOrNull { it.board == change.action.sourceBoard } ?: sameCard.firstOrNull()
        return PlayCard(
            cardId = change.card.id,
            name = change.card.name,
            quantity = change.quantity,
            imageUrls = entry?.let { cardImages.imageUrls(change.card.name, it.printing) }
                ?: cardImages.imageUrls(change.card.name),
            issue = validation.issues.firstOrNull {
                it.cardId == change.card.id && it.action == change.action && it.playOrder == change.playOrder
            },
        )
    }
}
