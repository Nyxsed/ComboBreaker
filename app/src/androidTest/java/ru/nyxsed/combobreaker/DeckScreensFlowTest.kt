package ru.nyxsed.combobreaker

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.espresso.Espresso.pressBack
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.app.AppTestTags
import ru.nyxsed.combobreaker.app.navigation.TopLevelDestination
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ImportedCardData
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.domain.repository.DeckContent
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.ComboCategory
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.ui.ActiveDeckTestTags
import ru.nyxsed.combobreaker.feature.combos.list.CombosTestTags
import ru.nyxsed.combobreaker.feature.decks.card.CardDetailsTestTags
import ru.nyxsed.combobreaker.feature.decks.details.DeckDetailsTab
import ru.nyxsed.combobreaker.feature.decks.details.DeckDetailsTestTags
import ru.nyxsed.combobreaker.feature.decks.importdeck.ImportDeckTestTags
import ru.nyxsed.combobreaker.feature.decks.library.DeckLibraryTestTags
import ru.nyxsed.combobreaker.core.domain.deck.CardTypeCategory
import javax.inject.Inject

/**
 * The deck page, the card page, the block of the active deck, combo cards and adding a deck from
 * the clipboard. Links and combos are answered by test sources (TestImportModule,
 * TestComboProviderModule).
 */
@HiltAndroidTest
class DeckScreensFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var decks: DeckRepository

    private var deckId = 0L
    private var elfId = 0L
    private var sideId = 0L

    @Before
    fun seed() {
        hiltRule.inject()
        fun card(name: String, board: DeckBoard, type: String) = ImportedDeckCard(
            cardName = name,
            quantity = 1,
            board = board,
            cardData = ImportedCardData(typeLine = type),
        )
        runBlocking {
            deckId = (
                decks.createDeck(
                    DeckContent(
                        name = "Commander Test",
                        format = DeckFormat.COMMANDER,
                        description = null,
                        source = DeckSource(DeckSourceType.MOXFIELD, externalId = "saved-deck"),
                        cards = listOf(
                            card("Test Commander", DeckBoard.COMMANDER, "Legendary Creature"),
                            ImportedDeckCard(
                                cardName = "Test Oracle",
                                quantity = 1,
                                board = DeckBoard.MAIN,
                                printing = CardPrinting(flavorText = "A story of the test."),
                                cardData = ImportedCardData(
                                    manaCost = "{U}{U}",
                                    typeLine = "Creature — Merfolk",
                                    oracleText = "{T}: Test.",
                                    power = "1",
                                    toughness = "3",
                                ),
                            ),
                            card("Test Pact", DeckBoard.MAIN, "Instant"),
                            card("Side Creature", DeckBoard.SIDEBOARD, "Creature"),
                            card("Side Instant", DeckBoard.SIDEBOARD, "Instant"),
                        ),
                        replacedBoards = DeckBoard.entries.toSet(),
                    ),
                ) as AppResult.Success
                ).data
            decks.setActiveDeck(deckId)
            val ids = decks.observeDeckCards(deckId).first().associate { it.card.name to it.card.id }
            elfId = ids.getValue("Test Oracle")
            sideId = ids.getValue("Side Instant")
        }
    }

    @After
    fun emptyTheClipboard() {
        composeRule.runOnUiThread { composeRule.activity.clearClipboard() }
    }

    private fun nodes(tag: String) =
        composeRule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size

    private fun waitForTag(tag: String) = composeRule.waitUntil(10_000) { nodes(tag) > 0 }

    private fun click(tag: String) {
        waitForTag(tag)
        composeRule.onNodeWithTag(tag, useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
    }

    private fun scrollTo(list: String, tag: String) {
        waitForTag(list)
        composeRule.onNodeWithTag(list).performScrollToNode(hasTestTag(tag))
    }

    @Test
    fun theDeckPageGroupsOnlyTheMainDeckAndOffersTheAssistantOnTheMatchupsTab() {
        click(DeckLibraryTestTags.deckItem(deckId))
        waitForTag(DeckDetailsTestTags.CARD_LIST)
        assertEquals(0, nodes(DeckDetailsTestTags.GENERATE_PLANS))
        scrollTo(DeckDetailsTestTags.CARD_LIST, DeckDetailsTestTags.type(DeckBoard.MAIN, CardTypeCategory.CREATURE))
        // The last card of the sideboard: everything above it has been laid out on the way.
        scrollTo(DeckDetailsTestTags.CARD_LIST, DeckDetailsTestTags.card(DeckBoard.SIDEBOARD, sideId))
        CardTypeCategory.entries.forEach {
            assertEquals(0, nodes(DeckDetailsTestTags.type(DeckBoard.SIDEBOARD, it)))
        }

        click(DeckDetailsTestTags.tab(DeckDetailsTab.MATCHUPS))
        waitForTag(DeckDetailsTestTags.GENERATE_PLANS)
    }

    @Test
    fun theCardPageShowsItsTextFiguresAndTheScryfallLink() {
        click(DeckLibraryTestTags.deckItem(deckId))
        scrollTo(DeckDetailsTestTags.CARD_LIST, DeckDetailsTestTags.card(DeckBoard.MAIN, elfId))
        click(DeckDetailsTestTags.card(DeckBoard.MAIN, elfId))

        waitForTag(CardDetailsTestTags.IMAGE)
        composeRule.onNodeWithText("Test Oracle").assertIsDisplayed()
        composeRule.onNodeWithText("Creature — Merfolk").assertIsDisplayed()
        composeRule.onNodeWithText("A story of the test.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("1 / 3").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(CardDetailsTestTags.SCRYFALL).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theActiveDeckBlockOpensTheDeckAndBackReturnsToTheTab() {
        listOf(TopLevelDestination.PLAY_MODE, TopLevelDestination.CARD_FINDER, TopLevelDestination.COMBOS)
            .forEach { destination ->
                click(AppTestTags.tab(destination))
                waitForTag(ActiveDeckTestTags.BLOCK)
                composeRule.onNodeWithTag(ActiveDeckTestTags.BLOCK).performClick()

                waitForTag(DeckDetailsTestTags.HERO)
                composeRule.onNodeWithTag(AppTestTags.tab(TopLevelDestination.DECKS)).assertIsSelected()
                pressBack()

                waitForTag(ActiveDeckTestTags.BLOCK)
                composeRule.onNodeWithTag(AppTestTags.tab(destination)).assertIsSelected()
            }
    }

    @Test
    fun combosShowTheirCardsAndTheDeckPageSearchesByCard() {
        click(DeckLibraryTestTags.deckItem(deckId))
        click(DeckDetailsTestTags.tab(DeckDetailsTab.COMBOS))
        scrollTo(CombosTestTags.LIST, CombosTestTags.combo("full"))
        assertEquals(1, nodes(CombosTestTags.pictures("full")))

        scrollTo(CombosTestTags.LIST, CombosTestTags.CARD_QUERY)
        composeRule.onNodeWithTag(CombosTestTags.CARD_QUERY).performTextInput("pact")
        closeSoftKeyboard()
        scrollTo(CombosTestTags.LIST, CombosTestTags.combo("full"))
        // The other combo does not use the card.
        scrollTo(CombosTestTags.LIST, CombosTestTags.category(ComboCategory.ALMOST_INCLUDED))
        click(CombosTestTags.category(ComboCategory.ALMOST_INCLUDED))
        scrollTo(CombosTestTags.LIST, CombosTestTags.NO_CARD_MATCHES)
        assertEquals(0, nodes(CombosTestTags.combo("short")))
    }

    private fun copy(text: String) {
        composeRule.runOnUiThread { composeRule.activity.putOnClipboard(text) }
    }

    private fun deckNames() = runBlocking { decks.observeDeckSummaries().first().map { it.deck.name }.toSet() }

    @Test
    fun addingADeckImportsANewLinkFromTheClipboardAtOnce() {
        waitForTag(DeckLibraryTestTags.ADD_DECK)
        copy("https://www.moxfield.com/decks/brand-new")

        click(DeckLibraryTestTags.ADD_DECK)

        // No further taps: the new deck opens.
        waitForTag(DeckDetailsTestTags.HERO)
        assertEquals(setOf("Commander Test", "Deck brand-new"), deckNames())
    }

    @Test
    fun aLinkOfASavedDeckIsNotAddedAgain() {
        waitForTag(DeckLibraryTestTags.ADD_DECK)
        copy("https://moxfield.com/decks/saved-deck")

        click(DeckLibraryTestTags.ADD_DECK)

        // The ordinary, empty import form.
        waitForTag(ImportDeckTestTags.LINK)
        composeRule.waitForIdle()
        assertEquals(setOf("Commander Test"), deckNames())
        assertEquals(0, composeRule.onAllNodesWithText("saved-deck", substring = true).fetchSemanticsNodes().size)
    }
}
