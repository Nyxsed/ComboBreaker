package ru.nyxsed.combobreaker

import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.espresso.Espresso.pressBack
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.domain.repository.DeckContent
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.model.ComboCategory
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.di.TestComboProvider
import ru.nyxsed.combobreaker.feature.combos.details.ComboDetailsTestTags
import ru.nyxsed.combobreaker.feature.combos.list.CombosTestTags
import ru.nyxsed.combobreaker.feature.decks.details.DeckDetailsTab
import ru.nyxsed.combobreaker.feature.decks.details.DeckDetailsTestTags
import ru.nyxsed.combobreaker.feature.decks.library.DeckLibraryTestTags
import ru.nyxsed.combobreaker.feature.playmode.home.PlayModeTab
import ru.nyxsed.combobreaker.feature.playmode.home.PlayModeTestTags

/**
 * Combos from the deck page: search, categories kept apart, details, cache.
 * The combo database is replaced by [TestComboProvider]; the cache is the real Room database.
 */
@HiltAndroidTest
class ComboFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var decks: DeckRepository

    @Inject
    lateinit var provider: TestComboProvider

    private var deckId = 0L

    private fun string(@StringRes id: Int, vararg args: Any) = composeRule.activity.getString(id, *args)

    @Before
    fun seed() {
        hiltRule.inject()
        runBlocking {
            deckId = (
                decks.createDeck(
                    DeckContent(
                        name = "Commander Test",
                        format = DeckFormat.COMMANDER,
                        description = null,
                        source = DeckSource(DeckSourceType.TEXT),
                        cards = listOf(
                            ImportedDeckCard("Test Commander", 1, DeckBoard.COMMANDER),
                            ImportedDeckCard("Test Oracle", 1, DeckBoard.MAIN),
                            ImportedDeckCard("Test Pact", 1, DeckBoard.MAIN),
                        ),
                        replacedBoards = DeckBoard.entries.toSet(),
                    ),
                ) as AppResult.Success
                ).data
        }
    }

    private fun waitForTag(tag: String) = composeRule.waitUntil(5_000) {
        composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }

    private fun scrollTo(tag: String) {
        composeRule.onNodeWithTag(CombosTestTags.LIST).performScrollToNode(hasTestTag(tag))
    }

    private fun assertNoNode(tag: String) =
        assertEquals(0, composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().size)

    private fun openCombosTab() {
        waitForTag(DeckLibraryTestTags.deckItem(deckId))
        composeRule.onNodeWithTag(DeckLibraryTestTags.deckItem(deckId)).performClick()
        waitForTag(DeckDetailsTestTags.tab(DeckDetailsTab.COMBOS))
        composeRule.onNodeWithTag(DeckDetailsTestTags.tab(DeckDetailsTab.COMBOS)).performClick()
        waitForTag(CombosTestTags.LIST)
    }

    @Test
    fun searchShowsCategoriesApartAndOpensDetails() {
        assertEquals("nothing is searched before the tab is opened", 0, provider.searches.get())

        openCombosTab()

        // Complete combos only in the default category.
        waitForTag(CombosTestTags.category(ComboCategory.INCLUDED))
        scrollTo(CombosTestTags.combo("full"))
        assertNoNode(CombosTestTags.combo("short"))

        // Incomplete combos in their own category, with the missing card named.
        scrollTo(CombosTestTags.category(ComboCategory.ALMOST_INCLUDED))
        composeRule.onNodeWithTag(CombosTestTags.category(ComboCategory.ALMOST_INCLUDED)).performClick()
        scrollTo(CombosTestTags.combo("short"))
        assertNoNode(CombosTestTags.combo("full"))
        composeRule.onNodeWithText(string(R.string.combo_missing, "Absent Card")).assertIsDisplayed()

        // Details screen.
        composeRule.onNodeWithTag(CombosTestTags.combo("short")).performClick()
        waitForTag(ComboDetailsTestTags.CONTENT)
        composeRule.onNodeWithText("Second step of short.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(ComboDetailsTestTags.OPEN_SOURCE).performScrollTo().assertIsDisplayed()
        pressBack()

        // Switching tabs back and forth uses the cache.
        waitForTag(DeckDetailsTestTags.tab(DeckDetailsTab.CARDS))
        composeRule.onNodeWithTag(DeckDetailsTestTags.tab(DeckDetailsTab.CARDS)).performClick()
        composeRule.onNodeWithTag(DeckDetailsTestTags.tab(DeckDetailsTab.COMBOS)).performClick()
        waitForTag(CombosTestTags.LIST)
        assertEquals(1, provider.searches.get())
    }

    @Test
    fun reopeningTheDeckUsesTheCache_manualUpdateSearchesAgain() {
        openCombosTab()
        waitForTag(CombosTestTags.category(ComboCategory.INCLUDED))
        pressBack()

        openCombosTab()
        waitForTag(CombosTestTags.category(ComboCategory.INCLUDED))
        assertEquals(1, provider.searches.get())

        scrollTo(CombosTestTags.SEARCH)
        composeRule.onNodeWithTag(CombosTestTags.SEARCH).performClick()
        composeRule.waitUntil(5_000) { provider.searches.get() == 2 }
    }

    @Test
    fun playModeShowsTheCombosOfItsDeck() {
        composeRule.onNodeWithTag(DeckLibraryTestTags.deckItem(deckId)).performClick()
        waitForTag(DeckDetailsTestTags.PLAY)
        composeRule.onNodeWithTag(DeckDetailsTestTags.PLAY).performClick()
        waitForTag(PlayModeTestTags.tab(PlayModeTab.COMBOS))
        composeRule.onNodeWithTag(PlayModeTestTags.tab(PlayModeTab.COMBOS)).performClick()

        waitForTag(CombosTestTags.combo("full"))
        composeRule.onNodeWithText("Commander Test").assertIsDisplayed()
    }
}
