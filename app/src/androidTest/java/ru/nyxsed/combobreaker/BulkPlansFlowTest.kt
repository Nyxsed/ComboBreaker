package ru.nyxsed.combobreaker

import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.di.TestLlmProvider
import ru.nyxsed.combobreaker.feature.decks.details.DeckDetailsTab
import ru.nyxsed.combobreaker.feature.decks.details.DeckDetailsTestTags
import ru.nyxsed.combobreaker.feature.decks.library.DeckLibraryTestTags
import ru.nyxsed.combobreaker.feature.matchups.bulk.BulkPlansTestTags
import ru.nyxsed.combobreaker.feature.matchups.list.MatchupListTestTags
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderType
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.AiSettingsRepository
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKey
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKeyStore
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMModel
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.screens.AssistantTestTags

/** New plans of several matchups at once, with the same rules (test AI service, in-memory database). */
@HiltAndroidTest
class BulkPlansFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var decks: DeckRepository

    @Inject
    lateinit var matchups: MatchupRepository

    @Inject
    lateinit var llm: TestLlmProvider

    @Inject
    lateinit var aiSettings: AiSettingsRepository

    @Inject
    lateinit var apiKeys: ApiKeyStore

    private var deckId = 0L
    private val ids = mutableMapOf<String, Long>()

    private fun string(@StringRes id: Int, vararg args: Any) = composeRule.activity.getString(id, *args)

    @Before
    fun setUp() {
        allowNotifications()
        hiltRule.inject()
        runBlocking {
            apiKeys.save(AIProviderType.GEMINI, ApiKey("not-a-real-key"))
            aiSettings.update {
                it.copy(
                    isApiAllowed = true,
                    provider = AIProviderType.GEMINI,
                    models = mapOf(AIProviderType.GEMINI to LLMModel("test-model")),
                )
            }
            deckId = (
                decks.createDeck(
                    DeckContent(
                        "Burn", DeckFormat.PAUPER, null, DeckSource(DeckSourceType.TEXT),
                        listOf(
                            ImportedDeckCard("Lava Spike", 4, DeckBoard.MAIN),
                            ImportedDeckCard("Mountain", 56, DeckBoard.MAIN),
                            ImportedDeckCard("Pyroblast", 3, DeckBoard.SIDEBOARD),
                        ),
                        DeckBoard.entries.toSet(),
                    ),
                ) as AppResult.Success
                ).data
            val pyroblast = decks.observeDeckCards(deckId).first().first { it.card.name == "Pyroblast" }.card.id
            listOf("Mono Blue", "Elves", "Control").forEach { name ->
                ids[name] = (
                    matchups.createMatchup(
                        MatchupContent(deckId, name, DeckFormat.PAUPER, null, listOf(SideboardEntry(pyroblast, SideboardAction.IN, 1))),
                    ) as AppResult.Success
                    ).data
            }
        }
    }

    private fun exists(tag: String) =
        composeRule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun waitForTag(tag: String) = composeRule.waitUntil(10_000) { exists(tag) }

    private fun openMatchups() {
        waitForTag(DeckLibraryTestTags.deckItem(deckId))
        composeRule.onNodeWithTag(DeckLibraryTestTags.deckItem(deckId), useUnmergedTree = true).performClick()
        waitForTag(DeckDetailsTestTags.tab(DeckDetailsTab.MATCHUPS))
        composeRule.onNodeWithTag(DeckDetailsTestTags.tab(DeckDetailsTab.MATCHUPS)).performClick()
        waitForTag(MatchupListTestTags.item(ids.getValue("Elves")))
    }

    private fun longPress(name: String) =
        composeRule.onNodeWithTag(MatchupListTestTags.item(ids.getValue(name)), useUnmergedTree = true)
            .performTouchInput { longClick() }

    @Test
    fun matchupsAreChosenByALongPressAndATapThenCleared() {
        openMatchups()
        assertTrue(!exists(MatchupListTestTags.SELECTED))

        longPress("Elves")
        waitForTag(MatchupListTestTags.SELECTED)
        composeRule.onNodeWithText(string(R.string.matchups_selected, 1)).assertIsDisplayed()

        // While something is chosen, a tap chooses instead of opening the matchup.
        composeRule.onNodeWithTag(MatchupListTestTags.item(ids.getValue("Control")), useUnmergedTree = true).performClick()
        composeRule.onNodeWithText(string(R.string.matchups_selected, 2)).assertIsDisplayed()

        composeRule.onNodeWithText(string(R.string.matchups_select_all)).performClick()
        composeRule.onNodeWithText(string(R.string.matchups_selected, 3)).assertIsDisplayed()

        composeRule.onNodeWithText(string(R.string.action_cancel)).performClick()
        composeRule.waitUntil(5_000) { !exists(MatchupListTestTags.SELECTED) }
    }

    @Test
    fun theChosenMatchupsAreAskedWithTheSameRulesAfterTheUserSawWhereTheyGo() {
        openMatchups()
        longPress("Elves")
        composeRule.onNodeWithTag(MatchupListTestTags.item(ids.getValue("Mono Blue")), useUnmergedTree = true).performClick()
        composeRule.onNodeWithTag(MatchupListTestTags.BULK_UPDATE).performClick()

        waitForTag(BulkPlansTestTags.SEND)
        composeRule.onNodeWithText("• Elves").assertExists()
        composeRule.onNodeWithText("• Mono Blue").assertExists()
        assertTrue(composeRule.onAllNodesWithText("• Control").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag(BulkPlansTestTags.INSTRUCTIONS).performTextInput("Be brief")
        composeRule.onNodeWithTag(BulkPlansTestTags.knowledge(KnowledgeMode.MODEL_KNOWLEDGE)).performClick()

        composeRule.onNodeWithTag(BulkPlansTestTags.SEND).performScrollTo().performClick()
        // Nothing is sent before the confirmation.
        waitForTag(AssistantTestTags.SEND_CONFIRM)
        assertTrue(llm.requests.isEmpty())
        composeRule.onNodeWithTag(AssistantTestTags.SEND_CONFIRM).performClick()

        composeRule.waitUntil(10_000) { llm.requests.size == 2 }
        val contents = llm.requests.map { it.content }
        // The same rules in both requests, and the opponent of each in its own.
        assertTrue(contents.all { "Be brief" in it })
        assertEquals(1, contents.count { "Elves" in it })
        assertEquals(1, contents.count { "Mono Blue" in it })
        assertTrue(contents.none { "Control" in it })
        // Back on the deck page, where the matchups are.
        waitForTag(MatchupListTestTags.item(ids.getValue("Elves")))
        assertEquals(3, runBlocking { matchups.observeDeckMatchups(deckId).first() }.size)
    }
}
