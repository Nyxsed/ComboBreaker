package ru.nyxsed.combobreaker

import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.espresso.Espresso.pressBack
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.domain.repository.DeckContent
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.feature.cardfinder.CardFinderTestTags
import ru.nyxsed.combobreaker.feature.cardfinder.CardFinderViewMode
import ru.nyxsed.combobreaker.feature.decks.details.DeckDetailsTab
import ru.nyxsed.combobreaker.feature.decks.details.DeckDetailsTestTags
import ru.nyxsed.combobreaker.feature.decks.library.DeckLibraryTestTags

/** The card finder on local data (in-memory database): results always follow the active deck. */
@HiltAndroidTest
class CardFinderFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var decks: DeckRepository

    private var deckA = 0L
    private var deckB = 0L
    private var deckC = 0L

    private fun string(@StringRes id: Int, vararg args: Any) = composeRule.activity.getString(id, *args)

    @Before
    fun seed() {
        hiltRule.inject()
        runBlocking {
            deckA = createDeck("Deck A", card("Card X", 2), card("Card B", 1))
            deckB = createDeck("Deck B", card("Card X", 1, DeckBoard.SIDEBOARD), card("Card C", 1))
            deckC = createDeck("Deck C", card("Card C", 4), card("Card X", 3, DeckBoard.MAYBEBOARD))
        }
    }

    private fun card(name: String, quantity: Int, board: DeckBoard = DeckBoard.MAIN) =
        ImportedDeckCard(name, quantity, board)

    private suspend fun createDeck(name: String, vararg cards: ImportedDeckCard): Long = (
        decks.createDeck(
            DeckContent(
                name = name,
                format = DeckFormat.PAUPER,
                description = null,
                source = DeckSource(DeckSourceType.TEXT),
                cards = cards.toList(),
                replacedBoards = DeckBoard.entries.toSet(),
            ),
        ) as AppResult.Success
        ).data

    private fun exists(tag: String) =
        composeRule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun waitForTag(tag: String) = composeRule.waitUntil(5_000) { exists(tag) }

    private fun waitUntilGone(tag: String) = composeRule.waitUntil(5_000) { !exists(tag) }

    private fun scrollToTag(tag: String) {
        composeRule.onNodeWithTag(CardFinderTestTags.LIST).performScrollToNode(hasTestTag(tag))
    }

    private fun openFinder(deckId: Long) {
        waitForTag(DeckLibraryTestTags.deckItem(deckId))
        composeRule.onNodeWithTag(DeckLibraryTestTags.deckItem(deckId), useUnmergedTree = true).performClick()
        waitForTag(DeckDetailsTestTags.tab(DeckDetailsTab.FINDER))
        composeRule.onNodeWithTag(DeckDetailsTestTags.tab(DeckDetailsTab.FINDER)).performClick()
        waitForTag(CardFinderTestTags.LIST)
    }

    private fun switchTo(deckId: Long) {
        pressBack()
        openFinder(deckId)
    }

    private fun assertOccurrence(card: String, deckId: Long, deckName: String, quantity: Int, board: DeckBoard) {
        val tag = CardFinderTestTags.occurrence(card, deckId)
        waitForTag(tag)
        composeRule.onNodeWithTag(CardFinderTestTags.LIST)
            .performScrollToNode(hasTestTag(CardFinderTestTags.card(card)))
        val section = string(R.string.card_finder_section_suffix, string(board.labelRes()))
        listOf(quantity.toString(), deckName, section).forEach { text ->
            composeRule.onNode(hasTestTag(tag) and hasAnyDescendant(hasText(text)), useUnmergedTree = true)
                .assertIsDisplayed()
        }
    }

    @Test
    fun resultsAreOfTheOpenedDeckAndFollowTheSavedDecks() {
        openFinder(deckA)

        // Deck A: only Card X is shared; the maybeboard of Deck C does not count.
        assertOccurrence("Card X", deckB, "Deck B", 1, DeckBoard.SIDEBOARD)
        composeRule.onNodeWithText(string(R.string.card_finder_disclaimer)).assertIsDisplayed()
        assert(!exists(CardFinderTestTags.occurrence("Card X", deckC)))
        assert(!exists(CardFinderTestTags.card("Card B")))
        // Two other decks share Card C, but this deck does not have it.
        assert(!exists(CardFinderTestTags.card("Card C")))

        switchTo(deckC)
        assertOccurrence("Card C", deckB, "Deck B", 1, DeckBoard.MAIN)
        waitUntilGone(CardFinderTestTags.card("Card X"))

        switchTo(deckB)
        assertOccurrence("Card X", deckA, "Deck A", 2, DeckBoard.MAIN)
        assertOccurrence("Card C", deckC, "Deck C", 4, DeckBoard.MAIN)

        // The other view: each deck with all the found cards it lists.
        scrollToTag(CardFinderTestTags.viewMode(CardFinderViewMode.BY_DECK))
        composeRule.onNodeWithTag(CardFinderTestTags.viewMode(CardFinderViewMode.BY_DECK)).performClick()
        waitForTag(CardFinderTestTags.deckGroup(deckA))
        scrollToTag(CardFinderTestTags.deckGroupCard(deckA, "Card X"))
        scrollToTag(CardFinderTestTags.deckGroup(deckC))
        scrollToTag(CardFinderTestTags.deckGroupCard(deckC, "Card C"))
        assert(!exists(CardFinderTestTags.card("Card X")))

        scrollToTag(CardFinderTestTags.viewMode(CardFinderViewMode.BY_CARD))
        composeRule.onNodeWithTag(CardFinderTestTags.viewMode(CardFinderViewMode.BY_CARD)).performClick()
        waitForTag(CardFinderTestTags.card("Card X"))

        // Deleting a deck updates the open screen.
        runBlocking { decks.deleteDeck(deckA) }
        waitUntilGone(CardFinderTestTags.card("Card X"))
        assert(exists(CardFinderTestTags.card("Card C")))
    }
}
