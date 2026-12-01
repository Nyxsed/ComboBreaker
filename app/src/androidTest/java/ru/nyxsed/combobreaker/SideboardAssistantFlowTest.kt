package ru.nyxsed.combobreaker

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.espresso.Espresso.pressBack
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
import ru.nyxsed.combobreaker.feature.matchups.list.MatchupListTestTags
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.repository.MatchupRepository
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.di.TestLlmProvider
import ru.nyxsed.combobreaker.feature.decks.details.DeckDetailsTab
import ru.nyxsed.combobreaker.feature.decks.details.DeckDetailsTestTags
import ru.nyxsed.combobreaker.feature.decks.importdeck.ImportDeckTestTags
import ru.nyxsed.combobreaker.feature.decks.library.DeckLibraryTestTags
import ru.nyxsed.combobreaker.feature.settings.SettingsTestTags
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderType
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.CandidatePriority
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardAssistantMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotSection
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.AiSettingsRepository
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKey
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKeyStore
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMModel
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveDeckSnapshotUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.screens.AiSettingsTestTags
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.screens.AssistantTestTags

/**
 * The AI Sideboard Assistant on a device: the manual mode and the API mode up to a saved
 * matchup. The AI service, the keys and the AI settings are replaced (TestAiModules).
 */
@HiltAndroidTest
class SideboardAssistantFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var decks: DeckRepository

    @Inject
    lateinit var matchups: MatchupRepository

    @Inject
    lateinit var snapshots: ObserveDeckSnapshotUseCase

    @Inject
    lateinit var llm: TestLlmProvider

    @Inject
    lateinit var aiSettings: AiSettingsRepository

    @Inject
    lateinit var apiKeys: ApiKeyStore

    @Before
    fun setUp() {
        allowNotifications()
        hiltRule.inject()
    }

    private fun waitForTag(tag: String) = composeRule.waitUntil(10_000) {
        composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }

    private fun click(tag: String) {
        waitForTag(tag)
        composeRule.onNodeWithTag(tag).performClick()
    }

    private fun scrollAndClick(tag: String) {
        waitForTag(tag)
        composeRule.onNodeWithTag(tag).performScrollTo().performClick()
    }

    private fun importDeck() {
        composeRule.runOnUiThread { composeRule.activity.clearClipboard() }
        click(DeckLibraryTestTags.ADD_DECK)
        composeRule.onNode(
            hasText(composeRule.activity.getString(R.string.import_mode_text)) and isSelectable(),
        ).performClick()
        composeRule.onNodeWithTag(ImportDeckTestTags.TEXT)
            .performTextInput("Deck\n4 Lava Spike\n56 Mountain\n\nSideboard\n3 Pyroblast")
        composeRule.onNodeWithTag(ImportDeckTestTags.NAME).performTextInput("Burn")
        composeRule.onNodeWithTag(ImportDeckTestTags.SUBMIT).performClick()
        waitForTag(DeckDetailsTestTags.tab(DeckDetailsTab.MATCHUPS))
    }

    private fun openAssistant() {
        click(DeckDetailsTestTags.tab(DeckDetailsTab.MATCHUPS))
        click(DeckDetailsTestTags.GENERATE_PLANS)
    }

    private fun deckId(): Long = runBlocking { decks.observeDeckSummaries().first().single().deck.id }

    private fun snapshot(): DeckSnapshot = runBlocking { checkNotNull(snapshots(deckId()).first()) }

    private fun savedOpponents(): List<String> = runBlocking {
        matchups.observeDeckMatchups(deckId()).first().map { it.matchup.opponentName }
    }

    private fun plan(snapshot: DeckSnapshot, fingerprint: String = snapshot.fingerprint): String {
        val side = snapshot.cardsOf(SnapshotSection.SIDEBOARD).first { it.name == "Pyroblast" }.ref
        val main = snapshot.cardsOf(SnapshotSection.MAINBOARD).first { it.name == "Lava Spike" }.ref
        val variant = """{"in":[{"cardRef":"$side","quantity":2,"reason":"Counters {U} spells."}],
            "out":[{"cardRef":"$main","quantity":2,"reason":"Too slow."}],"gamePlan":"Hold {R} up."}"""
        return """{"schemaVersion":2,"deckFingerprint":"$fingerprint",
            "matchup":{"name":"Mono Blue","format":"${snapshot.format.name.lowercase()}"},
            "onThePlay":$variant,"onTheDraw":$variant,
            "assumptions":[],"warnings":[],"sources":[]}"""
    }

    private fun startDirect(interaction: AIInteractionMode) {
        click(AssistantTestTags.mode(SideboardAssistantMode.DIRECT_MATCHUP))
        waitForTag(AssistantTestTags.OPPONENT)
        composeRule.onNodeWithTag(AssistantTestTags.OPPONENT).performTextInput("Mono Blue")
        scrollAndClick(AssistantTestTags.interaction(interaction))
    }

    /** An answer of the API is saved on its own. */
    private fun checkSavedByItself() {
        waitForTag(AssistantTestTags.PREVIEW)
        composeRule.waitUntil(10_000) { savedOpponents() == listOf("Mono Blue") }
        composeRule.onNodeWithTag(AssistantTestTags.PREVIEW)
            .performScrollToNode(hasTestTag(AssistantTestTags.change(PlayOrder.ON_THE_PLAY, true, "Pyroblast")))
        composeRule.onNodeWithTag(AssistantTestTags.change(PlayOrder.ON_THE_PLAY, true, "Pyroblast")).assertIsDisplayed()
    }

    /** From the preview of a direct matchup back to the deck, where the matchup is marked as made by AI. */
    private fun checkAiBadge() {
        val id = runBlocking { matchups.observeDeckMatchups(deckId()).first().single().matchup.id }
        repeat(3) {
            composeRule.waitForIdle()
            pressBack()
        }
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithTag(MatchupListTestTags.aiBadge(id), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun saveAndCheck() {
        waitForTag(AssistantTestTags.PREVIEW)
        assertTrue("nothing is saved before the confirmation", savedOpponents().isEmpty())
        composeRule.onNodeWithTag(AssistantTestTags.PREVIEW)
            .performScrollToNode(hasTestTag(AssistantTestTags.change(PlayOrder.ON_THE_PLAY, true, "Pyroblast")))
        composeRule.onNodeWithTag(AssistantTestTags.change(PlayOrder.ON_THE_PLAY, true, "Pyroblast")).assertIsDisplayed()
        composeRule.onNodeWithTag(AssistantTestTags.SAVE).assertIsEnabled().performClick()
        composeRule.waitUntil(10_000) { savedOpponents() == listOf("Mono Blue") }
    }

    @Test
    fun manualMode_rejectsAWrongAnswerThenSavesAValidOne() {
        importDeck()
        openAssistant()
        startDirect(AIInteractionMode.MANUAL)
        scrollAndClick(AssistantTestTags.SUBMIT)

        waitForTag(AssistantTestTags.RESPONSE)
        composeRule.onNodeWithTag(AssistantTestTags.IMPORT).performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag(AssistantTestTags.RESPONSE).performScrollTo()
            .performTextInput("Bring in Pyroblast.")
        scrollAndClick(AssistantTestTags.IMPORT)
        waitForTag(AssistantTestTags.IMPORT_ERROR)

        // An answer for another deck is shown, but cannot be saved.
        val snapshot = snapshot()
        composeRule.onNodeWithTag(AssistantTestTags.RESPONSE).performScrollTo()
            .performTextReplacement(plan(snapshot, fingerprint = "other"))
        scrollAndClick(AssistantTestTags.IMPORT)
        waitForTag(AssistantTestTags.PREVIEW)
        composeRule.onNodeWithTag(AssistantTestTags.SAVE).assertIsNotEnabled()
        click(AssistantTestTags.REGENERATE)
        click(AssistantTestTags.QUESTION_CONFIRM)

        waitForTag(AssistantTestTags.RESPONSE)
        composeRule.onNodeWithTag(AssistantTestTags.RESPONSE).performScrollTo()
            .performTextReplacement("```json\n${plan(snapshot)}\n```")
        scrollAndClick(AssistantTestTags.IMPORT)

        saveAndCheck()
        assertTrue(llm.requests.isEmpty())
    }

    @Test
    fun discovery_filtersTheProposalsAndMakesPlansForTheChosenOnes() {
        runBlocking {
            apiKeys.save(AIProviderType.GEMINI, ApiKey("not-a-real-key"))
            aiSettings.update {
                it.copy(
                    isApiAllowed = true,
                    provider = AIProviderType.GEMINI,
                    models = mapOf(AIProviderType.GEMINI to LLMModel("test-model")),
                )
            }
        }
        importDeck()
        openAssistant()
        click(AssistantTestTags.mode(SideboardAssistantMode.MATCHUP_DISCOVERY))
        scrollAndClick(AssistantTestTags.SUBMIT)
        val snapshot = snapshot()
        fun candidate(name: String, priority: String) =
            """{"name":"$name","description":"d","whyPrepare":"w","deckReason":"r",
                "priority":"$priority","basis":"b","sources":[]}"""
        waitForTag(AssistantTestTags.RESPONSE)
        composeRule.onNodeWithTag(AssistantTestTags.RESPONSE).performScrollTo().performTextInput(
            """{"schemaVersion":1,"deckFingerprint":"${snapshot.fingerprint}",
                "format":"${snapshot.format.name.lowercase()}",
                "candidates":[${candidate("Mono Blue", "high")},${candidate("Elves", "low")}],
                "assumptions":[],"warnings":[]}""",
        )
        scrollAndClick(AssistantTestTags.IMPORT)

        waitForTag(AssistantTestTags.CANDIDATES)
        composeRule.onNodeWithTag(AssistantTestTags.FRESHNESS).assertIsDisplayed()
        composeRule.onNodeWithTag(AssistantTestTags.CONFIRM_CANDIDATES).assertIsNotEnabled()
        click(AssistantTestTags.filter(CandidatePriority.HIGH))
        composeRule.waitForIdle()
        assertTrue(
            composeRule.onAllNodesWithTag(AssistantTestTags.candidate("Elves")).fetchSemanticsNodes().isEmpty(),
        )
        click(AssistantTestTags.SELECT_SHOWN)
        click(AssistantTestTags.CONFIRM_CANDIDATES)

        waitForTag(AssistantTestTags.BATCH)
        llm.answer = plan(snapshot)
        click(AssistantTestTags.interaction(AIInteractionMode.API))
        click(AssistantTestTags.GENERATE_ALL)
        click(AssistantTestTags.SEND_CONFIRM)
        composeRule.waitUntil(10_000) { llm.requests.size == 1 }
        // The plan counts as done once it is saved, a moment after the answer.
        val done = composeRule.activity.getString(R.string.ai_batch_progress, 1, 0, 0)
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText(done).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag(AssistantTestTags.PROGRESS).assertTextEquals(done)

        click(AssistantTestTags.plan("Mono Blue"))
        checkSavedByItself()
    }

    @Test
    fun apiMode_isSetUpInTheSettingsAndSendsOnlyAfterTheConfirmation() {
        importDeck()
        // The settings are opened from the main screen.
        pressBack()
        click(DeckLibraryTestTags.SETTINGS)
        waitForTag(SettingsTestTags.AI_SETTINGS)
        composeRule.onNodeWithTag(SettingsTestTags.AI_SETTINGS).performScrollTo().performClick()
        click(AiSettingsTestTags.ALLOW)
        fun scrollSettings(tag: String) {
            waitForTag(AiSettingsTestTags.LIST)
            composeRule.onNodeWithTag(AiSettingsTestTags.LIST).performScrollToNode(hasTestTag(tag))
        }
        scrollSettings(AiSettingsTestTags.provider(AIProviderType.GEMINI))
        click(AiSettingsTestTags.provider(AIProviderType.GEMINI))
        waitForTag(AiSettingsTestTags.KEY_STATUS)
        scrollSettings(AiSettingsTestTags.KEY_FIELD)
        composeRule.onNodeWithTag(AiSettingsTestTags.KEY_FIELD).performTextInput("not-a-real-key")
        // The keyboard would cover the button while the list settles.
        closeSoftKeyboard()
        scrollSettings(AiSettingsTestTags.KEY_SAVE)
        composeRule.onNodeWithTag(AiSettingsTestTags.KEY_SAVE).performScrollTo()
        click(AiSettingsTestTags.KEY_SAVE)
        waitForTag(AiSettingsTestTags.KEY_DELETE)
        scrollSettings(AiSettingsTestTags.REFRESH)
        click(AiSettingsTestTags.REFRESH)
        composeRule.waitForIdle()
        scrollSettings(AiSettingsTestTags.model("test-model"))
        click(AiSettingsTestTags.model("test-model"))
        composeRule.waitForIdle()

        // Back to the library: from the AI settings to the settings, then to the main screen.
        pressBack()
        waitForTag(SettingsTestTags.AI_SETTINGS)
        pressBack()
        click(DeckLibraryTestTags.deckItem(deckId()))
        openAssistant()
        llm.answer = plan(snapshot())
        startDirect(AIInteractionMode.API)
        // The model is shown before anything is sent.
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("test-model", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        scrollAndClick(AssistantTestTags.SUBMIT)

        waitForTag(AssistantTestTags.SEND_CONFIRM)
        assertEquals(0, llm.requests.size)
        click(AssistantTestTags.SEND_CONFIRM)

        checkSavedByItself()
        checkAiBadge()
        assertEquals(listOf("test-model"), llm.requests.map { it.model })
    }
}
