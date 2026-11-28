package ru.nyxsed.combobreaker.core.domain.matchup

import ru.nyxsed.combobreaker.core.model.PlayOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.repository.SideboardEntry
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.SideboardAction.IN
import ru.nyxsed.combobreaker.core.model.SideboardAction.OUT
import ru.nyxsed.combobreaker.testutil.TestData

class SideboardPlanValidatorTest {

    private val deck = listOf(
        TestData.deckCard(1, "Lightning Bolt", 4, DeckBoard.MAIN),
        TestData.deckCard(2, "Pyroblast", 3, DeckBoard.SIDEBOARD),
        TestData.deckCard(3, "Duress", 1, DeckBoard.MAIN),
        TestData.deckCard(3, "Duress", 2, DeckBoard.SIDEBOARD),
        TestData.deckCard(4, "Commander", 1, DeckBoard.COMMANDER),
        TestData.deckCard(5, "Maybe", 4, DeckBoard.MAYBEBOARD),
    )

    private fun issues(vararg entries: SideboardEntry) =
        SideboardPlanValidator.validate(entries.toList(), deck).issues

    @Test
    fun `plan within section counts is valid and balanced`() {
        val result = SideboardPlanValidator.validate(listOf(SideboardEntry(2, IN, 3), SideboardEntry(1, OUT, 3)), deck)

        assertTrue(result.isValid)
        assertFalse(result.isUnbalanced)
        assertEquals(3, result.totalIn(PlayOrder.ON_THE_PLAY))
        assertEquals(3, result.totalOut(PlayOrder.ON_THE_PLAY))
    }

    @Test
    fun `different IN and OUT is only a warning`() {
        val result = SideboardPlanValidator.validate(listOf(SideboardEntry(2, IN, 2)), deck)

        assertTrue(result.isValid)
        assertTrue(result.isUnbalanced)
    }

    @Test
    fun `cannot bring in more copies than the sideboard has`() {
        assertEquals(listOf(SideboardIssue.TooManyCopies(2, IN, requested = 4, available = 3)), issues(SideboardEntry(2, IN, 4)))
    }

    @Test
    fun `cannot take out more copies than the main deck has`() {
        assertEquals(listOf(SideboardIssue.TooManyCopies(1, OUT, requested = 5, available = 4)), issues(SideboardEntry(1, OUT, 5)))
    }

    @Test
    fun `same card in both sections is limited by each section separately`() {
        assertTrue(issues(SideboardEntry(3, IN, 2), SideboardEntry(3, OUT, 1)).isEmpty())
        assertEquals(
            listOf(SideboardIssue.TooManyCopies(3, OUT, requested = 2, available = 1)),
            issues(SideboardEntry(3, OUT, 2)),
        )
    }

    @Test
    fun `card must be in the matching section`() {
        // Main deck card as IN, sideboard card as OUT, commander and maybeboard are not sources.
        assertEquals(listOf(SideboardIssue.NotInSection(1, IN)), issues(SideboardEntry(1, IN, 1)))
        assertEquals(listOf(SideboardIssue.NotInSection(2, OUT)), issues(SideboardEntry(2, OUT, 1)))
        assertEquals(listOf(SideboardIssue.NotInSection(4, OUT)), issues(SideboardEntry(4, OUT, 1)))
        assertEquals(listOf(SideboardIssue.NotInSection(5, IN)), issues(SideboardEntry(5, IN, 1)))
        assertEquals(listOf(SideboardIssue.NotInSection(99, IN)), issues(SideboardEntry(99, IN, 1)))
    }

    @Test
    fun `non positive quantity and split lines are checked`() {
        assertEquals(listOf(SideboardIssue.NonPositiveQuantity(2, IN)), issues(SideboardEntry(2, IN, -1)))
        assertEquals(
            listOf(SideboardIssue.TooManyCopies(2, IN, requested = 4, available = 3)),
            issues(SideboardEntry(2, IN, 2), SideboardEntry(2, IN, 2)),
        )
    }

    @Test
    fun `fit to deck lowers quantities and drops missing cards`() {
        val fitted = SideboardPlanValidator.fitToDeck(
            listOf(SideboardEntry(2, IN, 5), SideboardEntry(99, IN, 1), SideboardEntry(1, OUT, 2)),
            deck,
        )

        assertEquals(listOf(SideboardEntry(2, IN, 3), SideboardEntry(1, OUT, 2)), fitted)
        assertTrue(SideboardPlanValidator.validate(fitted, deck).isValid)
    }

    @Test
    fun `search matches opponent name ignoring case`() {
        val matchups = listOf("Моно-Красный", "Blue Tron", "Elves").mapIndexed { index, name ->
            MatchupOverview(TestData.plan(index + 1L, opponent = name), SideboardPlanValidator.validate(emptyList(), deck))
        }

        assertEquals(listOf(2L), MatchupSearch.apply(matchups, " TRON ").map { it.id })
        assertEquals(listOf(1L), MatchupSearch.apply(matchups, "красный").map { it.id })
        assertEquals(3, MatchupSearch.apply(matchups, "").size)
    }
}
