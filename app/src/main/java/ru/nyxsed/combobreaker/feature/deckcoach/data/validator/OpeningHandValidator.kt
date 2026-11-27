package ru.nyxsed.combobreaker.feature.deckcoach.data.validator

import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachIssue
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotCard
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotSection

/**
 * Checks that an example hand can really be drawn: seven cards of the main deck, no card more
 * often than the deck has it. Commanders and companions start outside the library, so they are
 * never part of a hand.
 */
object OpeningHandValidator {

    const val HAND_SIZE = 7

    sealed interface Result {
        data class Valid(val cards: List<SnapshotCard>) : Result
        data class Invalid(val issue: CoachIssue) : Result
    }

    fun check(refs: List<String>, snapshot: DeckSnapshot): Result {
        if (refs.size != HAND_SIZE) return Result.Invalid(CoachIssue.HandSize(refs.size))
        val cards = refs.map { raw ->
            val ref = raw.trim()
            val card = snapshot.card(ref) ?: return Result.Invalid(CoachIssue.UnknownCard(ref))
            if (card.section != SnapshotSection.MAINBOARD) {
                return Result.Invalid(CoachIssue.NotInMainDeck(card.name))
            }
            card
        }
        cards.groupingBy { it }.eachCount().forEach { (card, used) ->
            if (used > card.quantity) return Result.Invalid(CoachIssue.TooManyInHand(card.name, used, card.quantity))
        }
        return Result.Valid(cards)
    }
}
