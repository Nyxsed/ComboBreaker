package ru.nyxsed.combobreaker

import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.espresso.Espresso.pressBack
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.app.AppTestTags
import ru.nyxsed.combobreaker.app.navigation.TopLevelDestination
import ru.nyxsed.combobreaker.core.domain.deck.CardTypeCategory
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.domain.repository.DeckContent
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.repository.MatchupContent
import ru.nyxsed.combobreaker.core.domain.repository.MatchupRepository
import ru.nyxsed.combobreaker.core.domain.repository.SideboardEntry
import ru.nyxsed.combobreaker.core.model.ComboCategory
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.core.ui.ActiveDeckTestTags
import ru.nyxsed.combobreaker.core.ui.DeckFaceTestTags
import ru.nyxsed.combobreaker.feature.cardfinder.CardFinderTestTags
import ru.nyxsed.combobreaker.feature.combos.CombosTabTestTags
import ru.nyxsed.combobreaker.feature.combos.details.ComboDetailsTestTags
import ru.nyxsed.combobreaker.feature.combos.list.CombosTestTags
import ru.nyxsed.combobreaker.feature.decks.card.CardDetailsTestTags
import ru.nyxsed.combobreaker.feature.decks.details.DeckDetailsTab
import ru.nyxsed.combobreaker.feature.decks.details.DeckDetailsTestTags
import ru.nyxsed.combobreaker.feature.decks.library.DeckLibraryTestTags
import ru.nyxsed.combobreaker.feature.matchups.editor.MatchupEditorTestTags
import ru.nyxsed.combobreaker.feature.playmode.home.PlayModeTestTags
import ru.nyxsed.combobreaker.feature.playmode.plan.PlayPlanTestTags
import javax.inject.Inject

/**
 * Moving around the app, on local data with pictures unavailable: a second tap on a tab, the
 * links of the card finder and of combo details.
 */
@HiltAndroidTest
class NavigationFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var decks: DeckRepository

    @Inject
    lateinit var matchups: MatchupRepository

    private var mainDeck = 0L
    private var otherDeck = 0L
    private var matchupId = 0L
    private var oracleId = 0L

    private fun string(@StringRes id: Int, vararg args: Any) = composeRule.activity.getString(id, *args)

    @Before
    fun seed() {
        hiltRule.inject()
        runBlocking {
            mainDeck = createDeck(
                "Main deck",
                ImportedDeckCard("Test Commander", 1, DeckBoard.COMMANDER),
                ImportedDeckCard("Test Oracle", 1, DeckBoard.MAIN),
                ImportedDeckCard("Test Pact", 1, DeckBoard.MAIN),
                ImportedDeckCard("Test Side", 2, DeckBoard.SIDEBOARD),
            )
            otherDeck = createDeck("Other deck", ImportedDeckCard("Test Oracle", 2, DeckBoard.MAIN))
            decks.setActiveDeck(mainDeck)
            val cards = decks.observeDeckCards(mainDeck).first().associate { it.card.name to it.card.id }
            oracleId = cards.getValue("Test Oracle")
            matchupId = (
                matchups.createMatchup(
                    MatchupContent(
                        deckId = mainDeck,
                        opponentName = "Tron",
                        format = DeckFormat.COMMANDER,
                        notes = null,
                        entries = listOf(SideboardEntry(cards.getValue("Test Side"), SideboardAction.IN, 1)),
                    ),
                ) as AppResult.Success
                ).data
        }
    }

    private suspend fun createDeck(name: String, vararg cards: ImportedDeckCard): Long = (
        decks.createDeck(
            DeckContent(
                name = name,
                format = DeckFormat.COMMANDER,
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

    private fun click(tag: String) {
        waitForTag(tag)
        composeRule.onNodeWithTag(tag, useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
    }

    private fun scrollAndClick(list: String, tag: String) {
        waitForTag(list)
        composeRule.onNodeWithTag(list).performScrollToNode(hasTestTag(tag))
        click(tag)
    }

    private fun tapTab(destination: TopLevelDestination) = click(AppTestTags.tab(destination))

    private fun assertTabSelected(destination: TopLevelDestination) {
        composeRule.onNodeWithTag(AppTestTags.tab(destination)).assertIsSelected()
    }

    private fun openMainDeckMatchupEditor() {
        click(DeckLibraryTestTags.deckItem(mainDeck))
        click(DeckDetailsTestTags.tab(DeckDetailsTab.MATCHUPS))
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Tron")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Tron").performClick()
        waitForTag(MatchupEditorTestTags.NAME)
    }

    private fun assertDeckLibrary() {
        waitForTag(DeckLibraryTestTags.deckItem(mainDeck))
        assert(!exists(DeckDetailsTestTags.MENU))
        assert(!exists(MatchupEditorTestTags.NAME))
    }

    @Test
    fun decksHaveFacesInTheLibraryAndTheActiveDeckBlockIsTheSameOnThreeTabs() {
        waitForTag(DeckLibraryTestTags.deckItem(mainDeck))
        // The commander deck has a face; so has the other one (its only card).
        assertEquals(2, composeRule.onAllNodesWithTag(DeckFaceTestTags.face(1), useUnmergedTree = true)
            .fetchSemanticsNodes().size)

        listOf(TopLevelDestination.PLAY_MODE, TopLevelDestination.CARD_FINDER, TopLevelDestination.COMBOS)
            .forEach { tab ->
                tapTab(tab)
                waitForTag(ActiveDeckTestTags.BLOCK)
                assert(exists(DeckFaceTestTags.face(1)))
                composeRule.onNodeWithText("Main deck").assertIsDisplayed()
            }

        // Switching on one tab is seen by the others.
        click(CombosTabTestTags.SWITCH_DECK)
        click(CombosTabTestTags.deck(otherDeck))
        tapTab(TopLevelDestination.PLAY_MODE)
        waitForTag(ActiveDeckTestTags.BLOCK)
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Other deck")).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun secondTapOnATabReturnsToItsRoot() {
        // Decks: library -> deck -> matchup editor.
        openMainDeckMatchupEditor()
        tapTab(TopLevelDestination.DECKS)
        assertDeckLibrary()

        // Play: choice -> plan.
        tapTab(TopLevelDestination.PLAY_MODE)
        click(PlayModeTestTags.matchup(matchupId))
        waitForTag(PlayPlanTestTags.TOTALS)

        // Another tab and back keeps the nested screen.
        tapTab(TopLevelDestination.SETTINGS)
        tapTab(TopLevelDestination.PLAY_MODE)
        waitForTag(PlayPlanTestTags.TOTALS)

        tapTab(TopLevelDestination.PLAY_MODE)
        waitForTag(PlayModeTestTags.matchup(matchupId))
        assert(!exists(PlayPlanTestTags.TOTALS))
        assertTabSelected(TopLevelDestination.PLAY_MODE)
        assertEquals(mainDeck, runBlocking { decks.observeActiveDeck().first()?.id })

        // Tapping the tab at its root changes nothing.
        tapTab(TopLevelDestination.PLAY_MODE)
        waitForTag(PlayModeTestTags.matchup(matchupId))
    }

    @Test
    fun secondTapAsksBeforeDroppingUnsavedChanges() {
        openMainDeckMatchupEditor()
        scrollAndClick(MatchupEditorTestTags.LIST, MatchupEditorTestTags.increment(SideboardAction.IN, "Test Side"))

        tapTab(TopLevelDestination.DECKS)
        composeRule.onNodeWithText(string(R.string.matchup_editor_discard_title)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.matchup_editor_keep_editing)).performClick()
        composeRule.onNodeWithTag(
            MatchupEditorTestTags.quantity(SideboardAction.IN, "Test Side"),
            useUnmergedTree = true,
        ).assertTextEquals("2")

        tapTab(TopLevelDestination.DECKS)
        composeRule.onNodeWithText(string(R.string.matchup_editor_discard_confirm)).performClick()
        assertDeckLibrary()
        val saved = runBlocking { matchups.observeDeckMatchups(mainDeck).first() }
        assertEquals(1, saved.single().changes.single().quantity)
    }

    private fun openFinder() {
        tapTab(TopLevelDestination.CARD_FINDER)
        waitForTag(CardFinderTestTags.card("Test Oracle"))
    }

    @Test
    fun finderCardNameOpensCardDetailsInsideTheFinderTab() {
        openFinder()
        click(CardFinderTestTags.cardName("Test Oracle"))

        waitForTag(CardDetailsTestTags.IMAGE)
        composeRule.onNodeWithText("Test Oracle").assertIsDisplayed()
        assertTabSelected(TopLevelDestination.CARD_FINDER)

        pressBack()
        waitForTag(CardFinderTestTags.card("Test Oracle"))

        // A second tap on the tab does the same.
        click(CardFinderTestTags.cardName("Test Oracle"))
        waitForTag(CardDetailsTestTags.IMAGE)
        tapTab(TopLevelDestination.CARD_FINDER)
        waitForTag(CardFinderTestTags.card("Test Oracle"))
    }

    @Test
    fun finderDeckNameOpensTheDeckInTheDecksTab_andBackReturnsToTheFinder() {
        openFinder()
        click(CardFinderTestTags.deckName("Test Oracle", otherDeck))

        waitForTag(DeckDetailsTestTags.MENU)
        composeRule.onNodeWithText("Other deck").assertIsDisplayed()
        assertTabSelected(TopLevelDestination.DECKS)

        // System back.
        pressBack()
        waitForTag(CardFinderTestTags.card("Test Oracle"))
        assertTabSelected(TopLevelDestination.CARD_FINDER)

        // The arrow of the screen does the same.
        click(CardFinderTestTags.deckName("Test Oracle", otherDeck))
        waitForTag(DeckDetailsTestTags.MENU)
        composeRule.onNodeWithContentDescription(string(R.string.action_back)).performClick()
        waitForTag(CardFinderTestTags.card("Test Oracle"))
        assertTabSelected(TopLevelDestination.CARD_FINDER)

        // The Decks tab did not keep the page that was closed.
        tapTab(TopLevelDestination.DECKS)
        assertDeckLibrary()
    }

    @Test
    fun afterTheUserChoosesATab_backNoLongerJumpsToTheFinder() {
        openFinder()
        click(CardFinderTestTags.deckName("Test Oracle", otherDeck))
        waitForTag(DeckDetailsTestTags.MENU)

        tapTab(TopLevelDestination.DECKS)
        assertDeckLibrary()
        click(DeckLibraryTestTags.deckItem(otherDeck))
        waitForTag(DeckDetailsTestTags.MENU)
        pressBack()

        assertDeckLibrary()
        assertTabSelected(TopLevelDestination.DECKS)
    }

    @Test
    fun combosTabShowsCompleteCombosAndTheirCardsOpenCardDetails() {
        tapTab(TopLevelDestination.COMBOS)
        waitForTag(CombosTestTags.combo("full"))
        assert(!exists(CombosTestTags.combo("short")))
        assert(!exists(CombosTestTags.category(ComboCategory.ALMOST_INCLUDED)))

        click(CombosTestTags.combo("full"))
        waitForTag(ComboDetailsTestTags.CONTENT)
        composeRule.onNodeWithTag(ComboDetailsTestTags.cardImage("Test Oracle"), useUnmergedTree = true)
            .performScrollTo()
            .performClick()

        waitForTag(CardDetailsTestTags.IMAGE)
        composeRule.onNodeWithText("Test Oracle").assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.card_details_quantity, string(R.string.board_main), 1))
            .performScrollTo()
            .assertIsDisplayed()
        assertTabSelected(TopLevelDestination.COMBOS)

        tapTab(TopLevelDestination.COMBOS)
        waitForTag(CombosTestTags.combo("full"))
    }

    @Test
    fun aMissingComboCardOfTheDeckPageOpensItsOwnDetails() {
        click(DeckLibraryTestTags.deckItem(mainDeck))
        click(DeckDetailsTestTags.tab(DeckDetailsTab.COMBOS))
        // The deck page still offers potential combos.
        scrollAndClick(CombosTestTags.LIST, CombosTestTags.category(ComboCategory.ALMOST_INCLUDED))
        scrollAndClick(CombosTestTags.LIST, CombosTestTags.combo("short"))
        waitForTag(ComboDetailsTestTags.CONTENT)
        composeRule.onNodeWithTag(ComboDetailsTestTags.cardImage("Absent Card"), useUnmergedTree = true)
            .performScrollTo()
            .performClick()

        waitForTag(CardDetailsTestTags.IMAGE)
        composeRule.onNodeWithText("Absent Card").assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.card_details_not_in_deck)).performScrollTo().assertIsDisplayed()
        assertTabSelected(TopLevelDestination.DECKS)
    }

    @Test
    fun deckPageListsCardsWithPicturesGroupedByType() {
        click(DeckLibraryTestTags.deckItem(mainDeck))
        waitForTag(DeckDetailsTestTags.CARD_LIST)
        val list = composeRule.onNodeWithTag(DeckDetailsTestTags.CARD_LIST)
        // A text list gives no card types.
        list.performScrollToNode(hasTestTag(DeckDetailsTestTags.type(DeckBoard.MAIN, CardTypeCategory.OTHER)))
        scrollAndClick(DeckDetailsTestTags.CARD_LIST, DeckDetailsTestTags.card(DeckBoard.MAIN, oracleId))

        waitForTag(CardDetailsTestTags.IMAGE)
        composeRule.onNodeWithText("Test Oracle").assertIsDisplayed()
    }
}
