package ru.nyxsed.combobreaker.core.domain.usecase

import ru.nyxsed.combobreaker.core.model.PlayOrder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.integration.CardImageSource
import ru.nyxsed.combobreaker.core.domain.matchup.SideboardIssue
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.SideboardAction.IN
import ru.nyxsed.combobreaker.core.model.SideboardAction.OUT
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.FakeMatchupRepository
import ru.nyxsed.combobreaker.testutil.TestData

class ObservePlayPlanUseCaseTest {

    private val decks = FakeDeckRepository()
    private val matchups = FakeMatchupRepository()

    /** Encodes the arguments, so that tests see which printing was asked for. */
    private val images = object : CardImageSource {
        override fun imageUrls(cardName: String, printing: CardPrinting) = listOf("$cardName|${printing.printingId}")
    }
    private val observePlayPlan =
        ObservePlayPlanUseCase(decks, ObserveMatchupOverviewsUseCase(decks, matchups), images)

    private fun entry(id: Long, name: String, quantity: Int, board: DeckBoard, printingId: String) =
        DeckCard(Card(id, name), quantity, board, CardPrinting(printingId = printingId))

    @Test
    fun `plan has IN, OUT, totals, advice and the printing of the source section`() = runTest {
        decks.cards.value = mapOf(
            1L to listOf(
                entry(1, "Duress", 2, DeckBoard.MAIN, "main-print"),
                entry(1, "Duress", 2, DeckBoard.SIDEBOARD, "side-print"),
                entry(2, "Bolt", 4, DeckBoard.MAIN, "bolt-print"),
            ),
        )
        matchups.plans.value = listOf(
            TestData.plan(
                7, opponent = "Tron", notes = "Be fast",
                changes = listOf(
                    TestData.change(1, "Duress", IN, 2),
                    TestData.change(1, "Duress", OUT, 1),
                    TestData.change(2, "Bolt", OUT, 1),
                ),
            ),
        )

        val plan = observePlayPlan(1, 7).first()!!
        val guide = plan.guide(PlayOrder.ON_THE_PLAY)

        assertEquals("Tron", plan.matchup.opponentName)
        assertEquals("Be fast", plan.matchup.notes)
        assertEquals(2, guide.totalIn)
        assertEquals(2, guide.totalOut)
        assertFalse(guide.isUnbalanced)
        assertFalse(guide.needsReview)
        assertEquals(listOf("Duress|side-print"), guide.cardsIn.single().imageUrls)
        assertEquals(listOf("Duress|main-print", "Bolt|bolt-print"), guide.cardsOut.map { it.imageUrls.single() })
    }

    @Test
    fun `cards that left the deck stay in the plan, are marked and use the name for pictures`() = runTest {
        decks.cards.value = mapOf(1L to emptyList())
        matchups.plans.value = listOf(
            TestData.plan(7, changes = listOf(TestData.change(5, "Gone Card", IN, 2))),
        )

        val card = observePlayPlan(1, 7).first()!!.guide(PlayOrder.ON_THE_PLAY).cardsIn.single()

        assertEquals("Gone Card" to 2, card.name to card.quantity)
        assertEquals(SideboardIssue.NotInSection(5, IN), card.issue)
        assertEquals(listOf("Gone Card|null"), card.imageUrls)
        assertTrue(observePlayPlan(1, 7).first()!!.guide(PlayOrder.ON_THE_PLAY).needsReview)
    }

    @Test
    fun `matchup of another deck is not shown`() = runTest {
        matchups.plans.value = listOf(TestData.plan(7, deckId = 2))

        assertNull(observePlayPlan(1, 7).first())
    }
}
