package ru.nyxsed.combobreaker

import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasSetTextAction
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
import ru.nyxsed.combobreaker.core.domain.repository.MatchupCommentRepository
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.domain.repository.DeckContent
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.repository.MatchupContent
import ru.nyxsed.combobreaker.core.domain.repository.MatchupRepository
import ru.nyxsed.combobreaker.core.domain.repository.SideboardEntry
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.feature.playmode.home.PlayModeTestTags
import ru.nyxsed.combobreaker.feature.playmode.plan.PlayPlanTestTags
import javax.inject.Inject

/**
 * The whole play mode scenario on local data only (in-memory database, pictures unavailable):
 * open play mode, choose the active deck, choose a matchup, read IN / OUT and the advice.
 */
@HiltAndroidTest
class PlayModeFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var decks: DeckRepository

    @Inject
    lateinit var matchups: MatchupRepository

    @Inject
    lateinit var comments: MatchupCommentRepository

    private var elvesId = 0L
    private var burnId = 0L
    private var matchupId = 0L

    private fun string(@StringRes id: Int, vararg args: Any) = composeRule.activity.getString(id, *args)

    @Before
    fun seed() {
        hiltRule.inject()
        runBlocking {
            elvesId = createDeck("Elves", "Llanowar Elves", "Faerie Macabre")
            burnId = createDeck("Burn", "Lightning Bolt", "Pyroblast")
            val cards = decks.observeDeckCards(elvesId).first().associate { it.card.name to it.card.id }
            matchupId = (
                matchups.createMatchup(
                    MatchupContent(
                        deckId = elvesId,
                        opponentName = "Mono Blue Faeries",
                        format = DeckFormat.PAUPER,
                        notes = "Hold up removal",
                        entries = listOf(
                            SideboardEntry(cards.getValue("Faerie Macabre"), SideboardAction.IN, 2),
                            SideboardEntry(cards.getValue("Llanowar Elves"), SideboardAction.OUT, 2),
                        ),
                    ),
                ) as AppResult.Success
                ).data
        }
    }

    private suspend fun createDeck(name: String, main: String, side: String): Long = (
        decks.createDeck(
            DeckContent(
                name = name,
                format = DeckFormat.PAUPER,
                description = null,
                source = DeckSource(DeckSourceType.TEXT),
                cards = listOf(
                    ImportedDeckCard(main, 4, DeckBoard.MAIN),
                    ImportedDeckCard(side, 3, DeckBoard.SIDEBOARD),
                ),
                replacedBoards = DeckBoard.entries.toSet(),
            ),
        ) as AppResult.Success
        ).data

    private fun waitForTag(tag: String) = composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }

    private fun openPlayTab() = composeRule.onNode(hasText(string(R.string.nav_play_mode)) and isSelectable())
        .performClick()

    private fun assertCardRow(action: SideboardAction, name: String, quantity: Int) {
        val tag = PlayPlanTestTags.card(action, name)
        composeRule.onNodeWithTag(PlayPlanTestTags.LIST).performScrollToNode(hasTestTag(tag))
        composeRule.onNode(
            hasTestTag(tag) and hasAnyDescendant(hasText(string(R.string.play_plan_quantity, quantity))),
            useUnmergedTree = true,
        ).assertIsDisplayed()
    }

    @Test
    fun chooseDeckThenMatchupAndReadThePlan() {
        openPlayTab()

        // 2. No active deck yet: the app asks to choose one.
        waitForTag(PlayModeTestTags.deck(elvesId))
        composeRule.onNodeWithText(string(R.string.deck_picker_title)).assertIsDisplayed()
        composeRule.onNodeWithTag(PlayModeTestTags.deck(elvesId)).performClick()

        // 3. Choose the matchup of the active deck.
        waitForTag(PlayModeTestTags.matchup(matchupId))
        composeRule.onNodeWithTag(PlayModeTestTags.matchup(matchupId)).performClick()

        // 4. The full plan.
        waitForTag(PlayPlanTestTags.TOTALS)
        composeRule.onNodeWithTag(PlayPlanTestTags.TOTALS)
            .assertTextEquals(string(R.string.play_plan_totals, 2, 2))
        assertCardRow(SideboardAction.IN, "Faerie Macabre", 2)
        assertCardRow(SideboardAction.OUT, "Llanowar Elves", 2)
        composeRule.onNodeWithTag(PlayPlanTestTags.LIST).performScrollToNode(hasText("Hold up removal"))
        composeRule.onNodeWithText("Hold up removal").assertIsDisplayed()
        // The plan cannot be edited; the only thing to type is a comment about the match.
        composeRule.onNodeWithTag(PlayPlanTestTags.LIST)
            .performScrollToNode(hasTestTag(PlayPlanTestTags.ADD_COMMENT))
        assert(composeRule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size == 1)
        composeRule.onNodeWithTag(PlayPlanTestTags.COMMENT).performTextInput("The advice helped")
        composeRule.onNodeWithTag(PlayPlanTestTags.LIST)
            .performScrollToNode(hasTestTag(PlayPlanTestTags.ADD_COMMENT))
        composeRule.onNodeWithTag(PlayPlanTestTags.ADD_COMMENT).performClick()
        composeRule.waitUntil(5_000) {
            runBlocking { comments.observeComments(matchupId).first() }.map { it.text } == listOf("The advice helped")
        }

        // Quick return to the opponent list.
        composeRule.onNodeWithTag(PlayPlanTestTags.BACK_TO_MATCHUPS).performClick()
        waitForTag(PlayModeTestTags.matchup(matchupId))
    }

    @Test
    fun switchActiveDeck() {
        runBlocking { decks.setActiveDeck(elvesId) }
        openPlayTab()

        // 1. The active deck is used automatically.
        waitForTag(PlayModeTestTags.matchup(matchupId))
        composeRule.onNodeWithTag(PlayModeTestTags.SWITCH_DECK).performClick()
        composeRule.onNodeWithTag(PlayModeTestTags.deck(burnId)).performClick()

        // The other deck has no matchups of its own.
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(string(R.string.play_mode_no_matchups_title))
                .fetchSemanticsNodes().isNotEmpty()
        }
        assert(composeRule.onAllNodesWithText("Mono Blue Faeries").fetchSemanticsNodes().isEmpty())
    }
}
