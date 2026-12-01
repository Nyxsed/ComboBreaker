package ru.nyxsed.combobreaker

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.di.TestCardCatalogModule
import ru.nyxsed.combobreaker.di.TestLlmProvider
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.ExternalCheck
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.SavedDeckCoachReport
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.DeckCoachRepository
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.components.CoachReportTestTags
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.screens.CoachTabTestTags
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.screens.DeckCoachTestTags
import ru.nyxsed.combobreaker.feature.decks.details.DeckDetailsTab
import ru.nyxsed.combobreaker.feature.decks.details.DeckDetailsTestTags
import ru.nyxsed.combobreaker.feature.decks.importdeck.ImportDeckTestTags
import ru.nyxsed.combobreaker.feature.decks.library.DeckLibraryTestTags
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderType
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotSection
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.AiSettingsRepository
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKey
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKeyStore
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMModel
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveDeckSnapshotUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.screens.AssistantTestTags
import javax.inject.Inject

/**
 * The Coach tab on a device: a general analysis asked by hand and through the API, saved after
 * the preview, then marked as outdated when the deck changes. The AI service, the keys, the AI
 * settings and the card database are replaced.
 */
@HiltAndroidTest
class DeckCoachFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var decks: DeckRepository

    @Inject
    lateinit var reports: DeckCoachRepository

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

    private fun scrollList(list: String, tag: String) {
        waitForTag(list)
        composeRule.onNodeWithTag(list).performScrollToNode(hasTestTag(tag))
    }

    private fun importDeckAndOpenCoach() {
        composeRule.runOnUiThread { composeRule.activity.clearClipboard() }
        click(DeckLibraryTestTags.ADD_DECK)
        composeRule.onNode(
            hasText(composeRule.activity.getString(R.string.import_mode_text)) and isSelectable(),
        ).performClick()
        composeRule.onNodeWithTag(ImportDeckTestTags.TEXT)
            .performTextInput("Deck\n4 Lava Spike\n56 Mountain\n\nSideboard\n3 Pyroblast")
        composeRule.onNodeWithTag(ImportDeckTestTags.NAME).performTextInput("Burn")
        // Only a format with a sideboard gets a proposed one.
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.field_format)).performScrollTo()
            .performClick()
        composeRule.onNodeWithText(composeRule.activity.getString(DeckFormat.PAUPER.labelRes())).performClick()
        composeRule.onNodeWithTag(ImportDeckTestTags.SUBMIT).performClick()
        click(DeckDetailsTestTags.tab(DeckDetailsTab.COACH))
        waitForTag(CoachTabTestTags.GENERATE)
    }

    private fun deckId(): Long = runBlocking { decks.observeDeckSummaries().first().single().deck.id }

    private fun snapshot(): DeckSnapshot = runBlocking { snapshots(deckId()).first() }

    private fun saved(): List<SavedDeckCoachReport> = runBlocking { reports.observeReports(deckId()).first() }

    private fun answer(snapshot: DeckSnapshot, summary: String): String {
        val spike = snapshot.cardsOf(SnapshotSection.MAINBOARD).first { it.name == "Lava Spike" }.ref
        val mountain = snapshot.cardsOf(SnapshotSection.MAINBOARD).first { it.name == "Mountain" }.ref
        val hand = (List(3) { spike } + List(4) { mountain }).joinToString(",") { "\"$it\"" }
        val good = """{"cardRefs":[$hand],"explanation":"Burn and lands.","firstTurns":"Land, {R}.","keepReason":"Fast."}"""
        return """{"schemaVersion":2,"deckFingerprint":"${snapshot.fingerprint}",
            "format":"${snapshot.format.name.lowercase()}","summary":"$summary It burns the opponent.",
            "archetype":{"name":"Burn","isCertain":false},"gamePlan":{"overview":"Race.","stages":[]},
            "winConditions":[],"keyCards":[{"cardRef":"$spike","role":"Burn","importance":"Reach","usage":"Late."}],
            "openingHands":{"landCount":"2-3","principles":[]},"goodHands":[$good,$good,$good],"badHands":[],
            "mulligan":{"keep":["Two lands"],"mulligan":["No lands"],"valuableCardRefs":["$spike"],"riskyKeeps":[]},
            "mainboardSuggestions":[
              {"type":"add","card":{"cardRef":null,"name":"${TestCardCatalogModule.KNOWN_CARD}"},"quantity":2,
               "reason":"Discard.","tradeoffs":"","replaces":[{"cardRef":"$mountain","quantity":2}]},
              {"type":"add","card":{"cardRef":null,"name":"Invented Card"},"quantity":1,
               "reason":"No such card.","tradeoffs":"","replaces":[{"cardRef":"$mountain","quantity":1}]}],
            "openSideboard":{"overview":"For the field.","cards":[
              {"card":{"cardRef":null,"name":"${TestCardCatalogModule.KNOWN_CARD}"},"quantity":3,"reason":"Discard."}]},
            "notes":["Count damage."],"assumptions":[],"warnings":[],"sources":[]}"""
    }

    @Test
    fun manualMode_savesOnlyAfterThePreviewAndMarksTheAnalysisOutdated() {
        importDeckAndOpenCoach()
        composeRule.onNodeWithTag(CoachTabTestTags.GENERATE).performClick()
        scrollAndClick(AssistantTestTags.interaction(AIInteractionMode.MANUAL))
        scrollAndClick(DeckCoachTestTags.SUBMIT)

        // An answer for another version of the deck is shown, but cannot be saved.
        val snapshot = snapshot()
        waitForTag(AssistantTestTags.RESPONSE)
        composeRule.onNodeWithTag(AssistantTestTags.RESPONSE).performScrollTo()
            .performTextInput(answer(snapshot, "Old.").replace(snapshot.fingerprint, "other"))
        scrollAndClick(AssistantTestTags.IMPORT)
        waitForTag(DeckCoachTestTags.ERRORS)
        composeRule.onNodeWithTag(DeckCoachTestTags.SAVE).assertIsNotEnabled()
        click(DeckCoachTestTags.DISCARD)
        click(DeckCoachTestTags.QUESTION_CONFIRM)

        scrollAndClick(DeckCoachTestTags.SUBMIT)
        waitForTag(AssistantTestTags.RESPONSE)
        composeRule.onNodeWithTag(AssistantTestTags.RESPONSE).performScrollTo()
            .performTextReplacement(answer(snapshot, "A burn deck."))
        scrollAndClick(AssistantTestTags.IMPORT)
        waitForTag(DeckCoachTestTags.PREVIEW)
        // The invented card is left out and listed as such.
        waitForTag(DeckCoachTestTags.REJECTED)
        scrollList(DeckCoachTestTags.PREVIEW, CoachReportTestTags.suggestion(TestCardCatalogModule.KNOWN_CARD))
        assertTrue(saved().isEmpty())
        composeRule.onNodeWithTag(DeckCoachTestTags.SAVE).assertIsEnabled().performClick()

        waitForTag(CoachTabTestTags.LIST)
        composeRule.waitUntil(10_000) { saved().size == 1 }
        val report = saved().single().report
        assertEquals(snapshot.fingerprint, report.deckFingerprint)
        assertEquals(ExternalCheck.VERIFIED, report.mainboardSuggestions.single().card.external!!.check)
        assertEquals(ExternalCheck.VERIFIED, report.openSideboard!!.cards.single().card.external!!.check)
        waitForTag(CoachReportTestTags.SUMMARY)
        scrollList(CoachTabTestTags.LIST, CoachReportTestTags.goodHand(0))
        composeRule.onNodeWithTag(CoachReportTestTags.goodHand(0)).assertIsDisplayed()
        assertTrue(llm.requests.isEmpty())

        // The player's notes are theirs, and editing them does not make the analysis outdated.
        scrollList(CoachTabTestTags.LIST, CoachTabTestTags.MY_NOTES)
        click(CoachTabTestTags.EDIT_NOTES)
        waitForTag(DeckDetailsTestTags.NOTES_FIELD)
        composeRule.onNodeWithTag(DeckDetailsTestTags.NOTES_FIELD).performTextInput("Keep two lands")
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.action_save)).performClick()
        composeRule.waitUntil(10_000) {
            runBlocking { decks.observeDeck(deckId()).first()?.notes == "Keep two lands" }
        }
        composeRule.onNodeWithText("Keep two lands").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag(CoachTabTestTags.OUTDATED).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun apiMode_sendsOnlyAfterTheConfirmation() {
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
        importDeckAndOpenCoach()
        llm.answer = answer(snapshot(), "A burn deck.")
        composeRule.onNodeWithTag(CoachTabTestTags.GENERATE).performClick()
        scrollAndClick(AssistantTestTags.interaction(AIInteractionMode.API))
        scrollAndClick(DeckCoachTestTags.SUBMIT)

        waitForTag(AssistantTestTags.SEND_CONFIRM)
        assertTrue(llm.requests.isEmpty())
        click(AssistantTestTags.SEND_CONFIRM)

        waitForTag(DeckCoachTestTags.PREVIEW)
        assertEquals(1, llm.requests.size)
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithTag(DeckCoachTestTags.VERIFYING).fetchSemanticsNodes().isEmpty()
        }
        // The analysis is saved on its own; the screen only tells so.
        waitForTag(DeckCoachTestTags.SAVED)
        composeRule.waitUntil(10_000) { saved().size == 1 }
        click(DeckCoachTestTags.DONE)
        waitForTag(CoachReportTestTags.SUMMARY)
        assertEquals(AIInteractionMode.API, saved().single().report.generation.interaction)
    }
}
