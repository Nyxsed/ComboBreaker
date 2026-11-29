package ru.nyxsed.combobreaker

import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.feature.decks.details.DeckDetailsTab
import ru.nyxsed.combobreaker.feature.decks.details.DeckDetailsTestTags
import ru.nyxsed.combobreaker.feature.decks.importdeck.ImportDeckTestTags
import ru.nyxsed.combobreaker.feature.decks.library.DeckLibraryTestTags
import ru.nyxsed.combobreaker.feature.matchups.editor.MatchupEditorTestTags
import ru.nyxsed.combobreaker.feature.matchups.list.MatchupListTestTags

/**
 * Critical scenario: build a sideboard plan for a deck in the editor, save it and see it on the
 * deck page. Uses an in-memory database (TestDatabaseModule).
 */
@HiltAndroidTest
class MatchupFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun string(@StringRes id: Int, vararg args: Any) = composeRule.activity.getString(id, *args)

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    private fun waitForTag(tag: String) = composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }

    private fun scrollTo(tag: String) {
        composeRule.onNodeWithTag(MatchupEditorTestTags.LIST).performScrollToNode(hasTestTag(tag))
    }

    private fun clickInEditor(tag: String) {
        scrollTo(tag)
        composeRule.onNodeWithTag(tag).performClick()
    }

    private fun importDeckAndOpenMatchups() {
        composeRule.runOnUiThread { composeRule.activity.clearClipboard() }
        composeRule.onNodeWithTag(DeckLibraryTestTags.ADD_DECK).performClick()
        composeRule.onNode(hasText(string(R.string.import_mode_text)) and isSelectable()).performClick()
        composeRule.onNodeWithTag(ImportDeckTestTags.TEXT)
            .performTextInput("Deck\n4 Lightning Bolt\n4 Lava Spike\n\nSideboard\n3 Pyroblast")
        composeRule.onNodeWithTag(ImportDeckTestTags.NAME).performTextInput("Burn")
        composeRule.onNodeWithTag(ImportDeckTestTags.SUBMIT).performClick()
        waitForTag(DeckDetailsTestTags.tab(DeckDetailsTab.MATCHUPS))
        composeRule.onNodeWithTag(DeckDetailsTestTags.tab(DeckDetailsTab.MATCHUPS)).performClick()
    }

    @Test
    fun createMatchupWithSideboardPlan() {
        importDeckAndOpenMatchups()
        composeRule.onNodeWithTag(MatchupListTestTags.ADD).performClick()
        waitForTag(MatchupEditorTestTags.NAME)

        // Nothing can be saved without a name.
        composeRule.onNodeWithTag(MatchupEditorTestTags.SAVE).assertIsNotEnabled()
        composeRule.onNodeWithTag(MatchupEditorTestTags.NAME).performTextInput("Blue Tron")
        composeRule.onNodeWithTag(MatchupEditorTestTags.NOTES).performTextInput("Be fast on the play")

        // IN: only sideboard cards, no more copies than the sideboard has.
        val plusPyroblast = MatchupEditorTestTags.increment(SideboardAction.IN, "Pyroblast")
        repeat(3) { clickInEditor(plusPyroblast) }
        composeRule.onNodeWithTag(plusPyroblast).assertIsNotEnabled()
        composeRule
            .onNodeWithTag(MatchupEditorTestTags.quantity(SideboardAction.IN, "Pyroblast"), useUnmergedTree = true)
            .assertTextEquals("3")
        composeRule.onNodeWithTag(MatchupEditorTestTags.BALANCE_WARNING).assertIsDisplayed()

        // OUT: main deck cards.
        clickInEditor(MatchupEditorTestTags.action(SideboardAction.OUT))
        repeat(2) { clickInEditor(MatchupEditorTestTags.increment(SideboardAction.OUT, "Lava Spike")) }

        // An unbalanced plan is only a warning: saving is allowed.
        composeRule.onNodeWithTag(MatchupEditorTestTags.SAVE).performClick()

        waitForTag(MatchupListTestTags.SEARCH)
        val summary = string(
            R.string.matchups_item_summary,
            string(R.string.format_other),
            string(R.string.matchups_has_notes),
        )
        // Only the plan on the play was filled in.
        val counts = string(R.string.play_order_counts, string(PlayOrder.ON_THE_PLAY.labelRes()), 3, 2) + "\n" +
            string(R.string.play_order_counts, string(PlayOrder.ON_THE_DRAW.labelRes()), 0, 0)
        composeRule.onNodeWithText("Blue Tron").assertIsDisplayed()
        composeRule.onNodeWithText(summary).assertIsDisplayed()
        composeRule.onNodeWithText(counts).assertIsDisplayed()

        // Reopen: the stored plan and the advice are restored.
        composeRule.onNodeWithText("Blue Tron").performClick()
        waitForTag(MatchupEditorTestTags.NOTES)
        composeRule.onNodeWithText("Be fast on the play").assertIsDisplayed()
        scrollTo(MatchupEditorTestTags.increment(SideboardAction.IN, "Pyroblast"))
        composeRule
            .onNodeWithTag(MatchupEditorTestTags.quantity(SideboardAction.IN, "Pyroblast"), useUnmergedTree = true)
            .assertTextEquals("3")
    }

    @Test
    fun searchAndCopyMatchups() {
        importDeckAndOpenMatchups()
        listOf("Elves", "Affinity").forEach { opponent ->
            composeRule.onNodeWithTag(MatchupListTestTags.ADD).performClick()
            waitForTag(MatchupEditorTestTags.NAME)
            composeRule.onNodeWithTag(MatchupEditorTestTags.NAME).performTextInput(opponent)
            composeRule.onNodeWithTag(MatchupEditorTestTags.SAVE).performClick()
            waitForTag(MatchupListTestTags.ADD)
        }

        composeRule.onNodeWithTag(MatchupListTestTags.SEARCH).performTextInput("elv")
        composeRule.onNodeWithText("Elves").assertIsDisplayed()
        assert(composeRule.onAllNodesWithText("Affinity").fetchSemanticsNodes().isEmpty())

        composeRule.onNode(hasTestTagStartingWith("matchup_menu_")).performClick()
        composeRule.onNodeWithText(string(R.string.action_copy)).performClick()

        val copyName = string(R.string.matchups_copy_name, "Elves")
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithText(copyName).fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithText("Affinity").assertIsDisplayed()
    }

    private fun hasTestTagStartingWith(prefix: String) =
        androidx.compose.ui.test.SemanticsMatcher("test tag starts with $prefix") { node ->
            node.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.TestTag) { null }
                ?.startsWith(prefix) == true
        }
}
