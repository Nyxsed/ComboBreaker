package ru.nyxsed.combobreaker

import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso.pressBack
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.screens.CoachTabTestTags
import ru.nyxsed.combobreaker.feature.decks.details.DeckDetailsTab
import ru.nyxsed.combobreaker.feature.decks.details.DeckDetailsTestTags
import ru.nyxsed.combobreaker.feature.decks.importdeck.ImportDeckTestTags
import ru.nyxsed.combobreaker.feature.decks.library.DeckLibraryTestTags

/**
 * Critical offline scenario end to end: import a deck from text, see it in the library,
 * open it, open a card, make it active, edit notes. Uses an in-memory database (TestDatabaseModule).
 */
@HiltAndroidTest
class DeckImportFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun string(@StringRes id: Int) = composeRule.activity.getString(id)

    private fun text(value: String): SemanticsNodeInteraction = composeRule.onNodeWithText(value)

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    private fun importTextDeck(name: String, list: String) {
        composeRule.runOnUiThread { composeRule.activity.clearClipboard() }
        composeRule.onNodeWithTag(DeckLibraryTestTags.ADD_DECK).performClick()
        composeRule.onNode(hasText(string(R.string.import_mode_text)) and isSelectable()).performClick()
        composeRule.onNodeWithTag(ImportDeckTestTags.TEXT).performTextInput(list)
        composeRule.onNodeWithTag(ImportDeckTestTags.NAME).performTextInput(name)
        composeRule.onNodeWithTag(ImportDeckTestTags.SUBMIT).performClick()
    }

    @Test
    fun importFromText_thenBrowseDeckAndCard() {
        importTextDeck(
            name = "Izzet Tempo",
            list = "Deck\n4 Lightning Bolt (2XM) 129\n4 Counterspell\n\nSideboard\n2 Pyroblast",
        )

        // Without warnings the app opens the new deck right away.
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("4 × Lightning Bolt").fetchSemanticsNodes().isNotEmpty()
        }
        text("2 × Pyroblast").assertIsDisplayed()
        text(string(R.string.board_sideboard) + " · 2").assertIsDisplayed()

        // Card details
        text("4 × Lightning Bolt").performClick()
        text("2XM #129").assertIsDisplayed()
        text(string(R.string.card_details_no_data)).assertIsDisplayed()
        pressBack()

        // Make active and edit notes
        composeRule.onNodeWithTag(DeckDetailsTestTags.MAKE_ACTIVE).performClick()
        composeRule.onNodeWithTag(DeckDetailsTestTags.MAKE_ACTIVE).assertIsNotEnabled()
        composeRule.onNodeWithTag(DeckDetailsTestTags.tab(DeckDetailsTab.COACH)).performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag(CoachTabTestTags.EDIT_NOTES).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag(CoachTabTestTags.LIST).performScrollToNode(hasTestTag(CoachTabTestTags.EDIT_NOTES))
        composeRule.onNodeWithTag(CoachTabTestTags.EDIT_NOTES).performClick()
        composeRule.onNodeWithTag(DeckDetailsTestTags.NOTES_FIELD).performTextInput("Keep Pyroblast for Tron")
        text(string(R.string.action_save)).performClick()
        text("Keep Pyroblast for Tron").assertIsDisplayed()

        // Back in the library the deck is listed as active with counts
        pressBack()
        text("Izzet Tempo").assertIsDisplayed()
        composeRule.onAllNodesWithText(string(R.string.deck_active)).onFirst().assertIsDisplayed()
    }

    @Test
    fun importWithUnrecognizedLines_showsWarningsBeforeOpening() {
        importTextDeck(name = "Burn", list = "4 Lightning Bolt\nthis line is junk")

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(string(R.string.import_done_title)).fetchSemanticsNodes().isNotEmpty()
        }
        // The junk line is also in the text field behind the dialog; check the dialog text only.
        composeRule.onNode(hasText("this line is junk", substring = true) and !hasSetTextAction()).assertIsDisplayed()
        text(string(R.string.import_done_open)).performClick()
        // The deck page loads after the navigation.
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("4 × Lightning Bolt").fetchSemanticsNodes().isNotEmpty()
        }
        text("4 × Lightning Bolt").assertIsDisplayed()
    }

    @Test
    fun searchFiltersLibrary() {
        importTextDeck(name = "Alpha Deck", list = "1 Opt")
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithText("1 × Opt").fetchSemanticsNodes().isNotEmpty() }
        pressBack()
        importTextDeck(name = "Beta Deck", list = "1 Island")
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithText("1 × Island").fetchSemanticsNodes().isNotEmpty() }
        pressBack()

        composeRule.onNodeWithTag(DeckLibraryTestTags.SEARCH).performTextInput("beta")

        text("Beta Deck").assertIsDisplayed()
        composeRule.onAllNodesWithText("Alpha Deck").fetchSemanticsNodes().let { assert(it.isEmpty()) }
    }
}
