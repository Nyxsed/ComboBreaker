package ru.nyxsed.combobreaker

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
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
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ImportedCardData
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.domain.integration.ScryfallCard
import ru.nyxsed.combobreaker.core.domain.repository.CardRepository
import ru.nyxsed.combobreaker.core.domain.repository.DeckContent
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.repository.MatchupContent
import ru.nyxsed.combobreaker.core.domain.repository.MatchupRepository
import ru.nyxsed.combobreaker.core.domain.repository.SideboardEntry
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.feature.cardsearch.CardSearchTestTags
import ru.nyxsed.combobreaker.feature.decks.details.DeckDetailsTab
import ru.nyxsed.combobreaker.feature.matchups.list.MatchupListTestTags
import ru.nyxsed.combobreaker.feature.settings.SettingsTestTags
import ru.nyxsed.combobreaker.core.model.CardRuling
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.model.Legality
import ru.nyxsed.combobreaker.di.TestCardDataSource
import ru.nyxsed.combobreaker.feature.decks.card.CardDetailsTestTags
import ru.nyxsed.combobreaker.feature.decks.details.DeckDetailsTestTags
import ru.nyxsed.combobreaker.feature.decks.editor.DeckEditorTestTags
import ru.nyxsed.combobreaker.feature.decks.editor.EditorTab
import ru.nyxsed.combobreaker.feature.decks.importdeck.ImportDeckTestTags
import ru.nyxsed.combobreaker.feature.decks.library.DeckLibraryTestTags

/**
 * The deck editor with the Scryfall search, the rules check, the comparison with the source and
 * the rulings, on local data and a card database the test controls (in-memory database).
 */
@HiltAndroidTest
class DeckEditorFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var decks: DeckRepository

    @Inject
    lateinit var cards: CardRepository

    @Inject
    lateinit var matchups: MatchupRepository

    @Inject
    lateinit var scryfall: TestCardDataSource

    private fun string(@StringRes id: Int, vararg args: Any) = composeRule.activity.getString(id, *args)

    private fun plural(@PluralsRes id: Int, count: Int, vararg args: Any) =
        composeRule.activity.resources.getQuantityString(id, count, *args)

    @Before
    fun setUp() {
        hiltRule.inject()
        scryfall.reset()
    }

    private fun legalIn(name: String, legality: Legality) = ScryfallCard(
        id = "test-$name",
        name = name,
        data = ImportedCardData(typeLine = "Instant", legalities = mapOf(DeckFormat.PAUPER to legality)),
        printing = CardPrinting.Unknown,
    )

    private fun createDeck(
        name: String,
        source: DeckSource = DeckSource(DeckSourceType.TEXT),
        vararg entries: ImportedDeckCard,
    ): Long = runBlocking {
        (
            decks.createDeck(
                DeckContent(name, DeckFormat.PAUPER, null, source, entries.toList(), DeckBoard.entries.toSet()),
            ) as AppResult.Success
            ).data
    }

    private fun exists(tag: String) =
        composeRule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun waitForTag(tag: String) = composeRule.waitUntil(5_000) { exists(tag) }

    private fun waitForText(text: String) = composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun openDeck(deckId: Long) {
        waitForTag(DeckLibraryTestTags.deckItem(deckId))
        composeRule.onNodeWithTag(DeckLibraryTestTags.deckItem(deckId), useUnmergedTree = true).performClick()
        waitForTag(DeckDetailsTestTags.MENU)
    }

    private fun menu(@StringRes item: Int) {
        composeRule.onNodeWithTag(DeckDetailsTestTags.MENU).performClick()
        composeRule.onNodeWithText(string(item)).performClick()
    }

    private fun openEditor(deckId: Long) {
        openDeck(deckId)
        composeRule.onNodeWithTag(DeckDetailsTestTags.EDIT).performClick()
        waitForTag(DeckEditorTestTags.SAVE)
    }

    private fun search(query: String, vararg found: ScryfallCard) {
        scryfall.searchResults = found.toList()
        composeRule.onNodeWithTag(DeckEditorTestTags.tab(EditorTab.SEARCH)).performClick()
        composeRule.onNodeWithTag(DeckEditorTestTags.SEARCH_FIELD).performTextInput(query)
        waitForTag(DeckEditorTestTags.result(found.first().name))
    }

    private fun addFound() = composeRule.onNode(hasContentDescription(string(R.string.editor_add))).performClick()

    @Test
    fun aCardFoundByTextIsAddedAndSavedWithTheDeck() {
        val deckId = createDeck("Burn", entries = arrayOf(ImportedDeckCard("Opt", 4, DeckBoard.MAIN)))
        openEditor(deckId)
        waitForTag(DeckEditorTestTags.entry("opt|MAIN"))
        // Nothing is changed yet, so there is nothing to save.
        composeRule.onNodeWithTag(DeckEditorTestTags.SAVE).assertIsNotEnabled()

        search("o:\"deals 2\"", legalIn("Shock", Legality.LEGAL))
        addFound()
        composeRule.onNodeWithText(string(R.string.editor_in_deck, 1)).assertExists()

        composeRule.onNodeWithTag(DeckEditorTestTags.tab(EditorTab.DECK)).performClick()
        waitForTag(DeckEditorTestTags.entry("shock|MAIN"))
        composeRule.onNodeWithTag(DeckEditorTestTags.SAVE).performClick()
        // Sixty cards are missing, so the editor asks before it saves.
        composeRule.onNodeWithText(string(R.string.editor_save_errors_title)).assertExists()
        composeRule.onNodeWithText(string(R.string.editor_save_anyway)).performClick()

        waitForTag(DeckDetailsTestTags.MENU)
        val saved = runBlocking { decks.observeDeckCards(deckId).first() }
        assertEquals(setOf("Opt", "Shock"), saved.map { it.card.name }.toSet())
        assertEquals(mapOf(DeckFormat.PAUPER to Legality.LEGAL), saved.first { it.card.name == "Shock" }.card.legalities)
    }

    @Test
    fun aBannedCardIsFlaggedAtOnceAndTheDeckPageStaysQuiet() {
        val deckId = createDeck("Burn", entries = arrayOf(ImportedDeckCard("Opt", 4, DeckBoard.MAIN)))
        openDeck(deckId)
        // The page of a deck that breaks the rules (it is short) shows no marks of it.
        assertTrue(
            composeRule.onAllNodesWithText(string(R.string.validation_errors, 1), substring = true)
                .fetchSemanticsNodes().isEmpty(),
        )
        composeRule.onNodeWithTag(DeckDetailsTestTags.EDIT).performClick()
        waitForTag(DeckEditorTestTags.SAVE)

        search("mental", legalIn("Mental Misstep", Legality.BANNED))
        composeRule.onNodeWithText(string(R.string.legality_banned)).assertExists()
        addFound()
        composeRule.onNodeWithTag(DeckEditorTestTags.tab(EditorTab.DECK)).performClick()

        waitForText(string(R.string.issue_banned, "Mental Misstep"))
    }

    @Test
    fun leavingWithUnsavedChangesAsksFirst() {
        val deckId = createDeck("Burn", entries = arrayOf(ImportedDeckCard("Opt", 4, DeckBoard.MAIN)))
        openEditor(deckId)
        waitForTag(DeckEditorTestTags.entry("opt|MAIN"))
        composeRule.onNode(hasContentDescription(string(R.string.editor_more_copies))).performClick()

        pressBack()
        composeRule.onNodeWithText(string(R.string.editor_discard_title)).assertExists()
        composeRule.onNodeWithText(string(R.string.editor_keep_editing)).performClick()
        composeRule.onNodeWithTag(DeckEditorTestTags.SAVE).assertExists()

        pressBack()
        composeRule.onNodeWithText(string(R.string.editor_discard)).performClick()
        waitForTag(DeckDetailsTestTags.MENU)
        // Nothing was saved.
        assertEquals(4, runBlocking { decks.observeDeckCards(deckId).first() }.single().quantity)
    }

    @Test
    fun theCardPageLoadsItsRulingsWhenItIsOpened() {
        val deckId = createDeck("Burn", entries = arrayOf(ImportedDeckCard("Opt", 4, DeckBoard.MAIN)))
        scryfall.known["Opt"] = legalIn("Opt", Legality.LEGAL)
        scryfall.rulingsOf["test-Opt"] = listOf(CardRuling("wotc", "2024-01-02", "Scry before you draw."))
        val cardId = runBlocking { decks.observeDeckCards(deckId).first() }.single().card.id
        openDeck(deckId)

        composeRule.onNodeWithTag(DeckDetailsTestTags.card(DeckBoard.MAIN, cardId)).performClick()

        waitForText("Scry before you draw.")
        assertEquals(listOf("Scry before you draw."), runBlocking { cards.observeRulings(cardId).first() }.map { it.comment })
        assertTrue(runBlocking { decks.observeDeckCards(deckId).first() }.single().card.rulingsSyncedAt != null)
    }

    @Test
    fun theSettingsUpdateTheDataOfAllCards() {
        val deckId = createDeck("Burn", entries = arrayOf(ImportedDeckCard("Opt", 4, DeckBoard.MAIN)))
        scryfall.known["Opt"] = legalIn("Opt", Legality.LEGAL)
        scryfall.rulingsOf["test-Opt"] = listOf(CardRuling("wotc", "2024-01-02", "Scry."))
        waitForTag(DeckLibraryTestTags.deckItem(deckId))
        // The deck page has no such command any more.
        composeRule.onNodeWithTag(DeckLibraryTestTags.deckItem(deckId), useUnmergedTree = true).performClick()
        waitForTag(DeckDetailsTestTags.MENU)
        composeRule.onNodeWithTag(DeckDetailsTestTags.MENU).performClick()
        assertTrue(composeRule.onAllNodesWithText(string(R.string.settings_update_cards)).fetchSemanticsNodes().isEmpty())
        pressBack()
        pressBack()

        waitForTag(DeckLibraryTestTags.SETTINGS)
        composeRule.onNodeWithTag(DeckLibraryTestTags.SETTINGS).performClick()
        waitForTag(SettingsTestTags.UPDATE_CARDS)
        composeRule.onNodeWithTag(SettingsTestTags.UPDATE_CARDS).performClick()

        waitForText(string(R.string.card_refresh_done, 1))
        val card = runBlocking { decks.observeDeckCards(deckId).first() }.single().card
        assertEquals(Legality.LEGAL, card.legalities[DeckFormat.PAUPER])
        assertEquals(listOf("Scry."), runBlocking { cards.observeRulings(card.id).first() }.map { it.comment })
    }

    @Test
    fun aCardFoundInTheEditorOpensLikeAnyOther() {
        val deckId = createDeck("Burn", entries = arrayOf(ImportedDeckCard("Opt", 4, DeckBoard.MAIN)))
        val shock = legalIn("Shock", Legality.LEGAL)
        scryfall.rulingsOf[shock.id] = listOf(CardRuling("wotc", "2024-01-02", "Two damage."))
        openEditor(deckId)
        search("shock", shock)

        composeRule.onNodeWithTag(DeckEditorTestTags.result("Shock")).performClick()

        waitForTag(CardDetailsTestTags.IMAGE)
        waitForText("Two damage.")
        // Nothing is added by looking at it.
        pressBack()
        composeRule.onNodeWithTag(DeckEditorTestTags.tab(EditorTab.DECK)).performClick()
        assertTrue(!exists(DeckEditorTestTags.entry("shock|MAIN")))
    }

    @Test
    fun theSearchOfTheMainScreenOnlyReadsCards() {
        val deckId = createDeck("Burn", entries = arrayOf(ImportedDeckCard("Opt", 4, DeckBoard.MAIN)))
        val shock = legalIn("Shock", Legality.LEGAL)
        scryfall.searchResults = listOf(shock)
        scryfall.rulingsOf[shock.id] = listOf(CardRuling("wotc", "2024-01-02", "Two damage."))
        waitForTag(DeckLibraryTestTags.CARD_SEARCH)

        composeRule.onNodeWithTag(DeckLibraryTestTags.CARD_SEARCH).performClick()
        waitForTag(CardSearchTestTags.FIELD)
        composeRule.onNodeWithTag(CardSearchTestTags.FIELD).performTextInput("shock")
        waitForTag(CardSearchTestTags.result("Shock"))
        // The syntax of the search is one tap away.
        composeRule.onNodeWithText(string(R.string.search_syntax_link)).assertExists()
        composeRule.onNodeWithTag(CardSearchTestTags.result("Shock")).performClick()

        waitForText("Two damage.")
        assertEquals(listOf("Opt"), runBlocking { decks.observeDeckCards(deckId).first() }.map { it.card.name })
    }

    @Test
    fun aMatchupWhoseCardsAreGoneFromTheDeckGetsARedBadge() {
        val deckId = createDeck(
            "Burn",
            entries = arrayOf(
                ImportedDeckCard("Opt", 4, DeckBoard.MAIN),
                ImportedDeckCard("Duress", 2, DeckBoard.SIDEBOARD),
            ),
        )
        val duress = runBlocking { decks.observeDeckCards(deckId).first() }.first { it.card.name == "Duress" }.card.id
        fun matchup(name: String, copies: Int) = runBlocking {
            (
                matchups.createMatchup(
                    MatchupContent(deckId, name, DeckFormat.PAUPER, null, listOf(SideboardEntry(duress, SideboardAction.IN, copies))),
                ) as AppResult.Success
                ).data
        }
        val fine = matchup("Fine", 1)
        val broken = matchup("Broken", 2)
        // The deck changes: one copy of the card is left in the sideboard.
        runBlocking {
            decks.updateDeckCards(
                deckId,
                listOf(ImportedDeckCard("Opt", 4, DeckBoard.MAIN), ImportedDeckCard("Duress", 1, DeckBoard.SIDEBOARD)),
                setOf(DeckBoard.MAIN, DeckBoard.SIDEBOARD),
            )
        }
        openDeck(deckId)

        composeRule.onNodeWithTag(DeckDetailsTestTags.tab(DeckDetailsTab.MATCHUPS)).performClick()

        waitForTag(MatchupListTestTags.brokenBadge(broken))
        assertTrue(!exists(MatchupListTestTags.brokenBadge(fine)))
    }

    private fun moxfieldDeck(): Long = createDeck(
        "Deck abc",
        DeckSource(DeckSourceType.MOXFIELD, externalUrl = "https://moxfield.com/decks/abc", externalId = "abc"),
        ImportedDeckCard("Old Card", 2, DeckBoard.MAIN),
    )

    @Test
    fun comparingWithTheSourceShowsTheDifferencesWithoutChangingTheDeck() {
        val deckId = moxfieldDeck()
        openDeck(deckId)

        menu(R.string.deck_action_compare)

        waitForText(string(R.string.diff_title_compare))
        composeRule.onNode(hasText("+4 Linked Elf", substring = true)).assertExists()
        composeRule.onNode(hasText("−2 Old Card", substring = true)).assertExists()
        composeRule.onNodeWithText(string(R.string.diff_apply)).assertExists()

        composeRule.onNodeWithText(string(R.string.action_cancel)).performClick()
        assertEquals(listOf("Old Card"), runBlocking { decks.observeDeckCards(deckId).first() }.map { it.card.name })
    }

    @Test
    fun applyingTheComparisonUpdatesTheDeckAndTellsWhatItBreaks() {
        val deckId = moxfieldDeck()
        openDeck(deckId)
        menu(R.string.deck_action_compare)
        waitForText(string(R.string.diff_title_compare))

        composeRule.onNodeWithText(string(R.string.diff_apply)).performClick()

        // Four cards are not a Pauper deck: the one place the rules are reported is after an update.
        waitForText(string(R.string.validation_title))
        composeRule.onNode(hasText(plural(R.plurals.issue_too_few_cards, 4, 4, 60), substring = true)).assertExists()
        composeRule.onNodeWithText(string(R.string.diff_close)).performClick()
        assertEquals(listOf("Linked Elf"), runBlocking { decks.observeDeckCards(deckId).first() }.map { it.card.name })
    }

    @Test
    fun anUpdateFromTheSourceIsSavedOnlyAfterTheDifferencesAreConfirmed() {
        val deckId = moxfieldDeck()
        openDeck(deckId)

        menu(R.string.deck_action_reimport)
        waitForTag(ImportDeckTestTags.SUBMIT)
        composeRule.onNodeWithTag(ImportDeckTestTags.SUBMIT).performClick()
        waitForText(string(R.string.diff_title_update))
        // Declining leaves the deck as it was.
        composeRule.onNodeWithText(string(R.string.action_cancel)).performClick()
        assertEquals(listOf("Old Card"), runBlocking { decks.observeDeckCards(deckId).first() }.map { it.card.name })

        composeRule.onNodeWithTag(ImportDeckTestTags.SUBMIT).performClick()
        waitForText(string(R.string.diff_title_update))
        // The form's own button says the same; the dialog's is the last one.
        composeRule.onAllNodesWithText(string(R.string.diff_apply)).onLast().performClick()

        // The result lists what the new version breaks.
        waitForText(plural(R.plurals.issue_too_few_cards, 4, 4, 60))
        composeRule.onNodeWithText(string(R.string.import_done_open)).performClick()
        waitForTag(DeckDetailsTestTags.MENU)
        assertEquals(listOf("Linked Elf"), runBlocking { decks.observeDeckCards(deckId).first() }.map { it.card.name })
    }
}
