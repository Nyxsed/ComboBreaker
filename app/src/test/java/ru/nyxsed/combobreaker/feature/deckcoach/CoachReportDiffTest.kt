package ru.nyxsed.combobreaker.feature.deckcoach

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CardMention
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CardSuggestion
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachChangeKind
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachReportDiffCalculator
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachTextSection
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.ProposedCard
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.ProposedSideboard
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.SuggestionKind
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.SuggestedCard
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotSection

class CoachReportDiffTest {

    private val base = CoachFixtures.validate(CoachFixtures.json()).report!!

    private fun mention(name: String) = CardMention("MB_001", 1, name, SnapshotSection.MAINBOARD, 4)

    private fun suggestion(kind: SuggestionKind, name: String, quantity: Int?) = CardSuggestion(
        kind = kind,
        card = SuggestedCard(inDeck = mention(name)),
        quantity = quantity,
        reason = "reason",
    )

    private fun proposed(name: String, quantity: Int) = ProposedCard(
        card = SuggestedCard(inDeck = mention(name)),
        quantity = quantity,
        reason = "reason",
    )

    @Test
    fun `identical reports have no changes`() {
        val diff = CoachReportDiffCalculator.compare(base, base)

        assertFalse(diff.hasChanges)
        assertTrue(diff.changedSections.isEmpty())
    }

    @Test
    fun `main deck ideas and sideboard cards are compared by card and quantity`() {
        val before = base.copy(
            mainboardSuggestions = listOf(
                suggestion(SuggestionKind.ADD, "Opt", 2),
                suggestion(SuggestionKind.CUT, "Island", 1),
            ),
            openSideboard = ProposedSideboard(
                overview = "Old",
                cards = listOf(proposed("Hydroblast", 2), proposed("Blue Elemental Blast", 1)),
                size = 15,
            ),
        )
        val after = base.copy(
            mainboardSuggestions = listOf(
                suggestion(SuggestionKind.ADD, "Opt", 3),
                suggestion(SuggestionKind.DECREASE, "Island", 1),
            ),
            openSideboard = ProposedSideboard(
                overview = "New",
                cards = listOf(proposed("Hydroblast", 1), proposed("Pyroblast", 2)),
                size = 15,
            ),
        )

        val diff = CoachReportDiffCalculator.compare(before, after)

        assertEquals(
            listOf(
                "Island DECREASE ADDED null->1",
                "Island CUT REMOVED 1->null",
                "Opt ADD CHANGED 2->3",
            ),
            diff.mainboard.map { "${it.cardName} ${it.suggestionKind} ${it.change} ${it.beforeQuantity}->${it.afterQuantity}" },
        )
        assertTrue(diff.openSideboard.overviewChanged)
        assertEquals(
            listOf("Blue Elemental Blast REMOVED 1->0", "Hydroblast CHANGED 2->1", "Pyroblast ADDED 0->2"),
            diff.openSideboard.cards.map { "${it.cardName} ${it.change} ${it.before}->${it.after}" },
        )
        assertTrue(diff.hasChanges)
    }

    @Test
    fun `changed sections, mulligan and assumptions are named`() {
        val before = base.copy(
            summary = "Old summary",
            gamePlan = "Old plan",
            notes = listOf("Old note"),
            assumptions = listOf("Old assumption", "Same"),
            warnings = listOf("Keep warning"),
        )
        val after = base.copy(
            summary = "New summary",
            gamePlan = "Old plan",
            notes = listOf("Old note"),
            assumptions = listOf("New assumption", "Same"),
            warnings = listOf("Keep warning", "New warning"),
            mulligan = base.mulligan.copy(keep = base.mulligan.keep + "A new rule"),
        )

        val diff = CoachReportDiffCalculator.compare(before, after)

        assertEquals(listOf(CoachTextSection.SUMMARY), diff.changedSections)
        assertTrue(diff.mulliganChanged)
        assertEquals(listOf("New assumption"), diff.assumptionsAdded)
        assertEquals(listOf("Old assumption"), diff.assumptionsRemoved)
        assertEquals(listOf("New warning"), diff.warningsAdded)
        assertTrue(diff.warningsRemoved.isEmpty())
    }

    @Test
    fun `key cards added, removed or changed are reported`() {
        val keyCard = base.keyCards.first()
        val before = base.copy(keyCards = listOf(keyCard))
        val after = base.copy(
            keyCards = listOf(
                keyCard.copy(importance = "Changed importance"),
                keyCard.copy(card = mention("Another Card"), role = "New role"),
            ),
        )

        val diff = CoachReportDiffCalculator.compare(before, after)

        assertEquals(
            listOf("Another Card ADDED", "${keyCard.card.name} CHANGED"),
            diff.keyCards.map { "${it.cardName} ${it.change}" },
        )
    }
}
