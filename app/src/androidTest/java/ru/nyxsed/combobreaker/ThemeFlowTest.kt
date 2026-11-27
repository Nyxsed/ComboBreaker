package ru.nyxsed.combobreaker

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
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
import ru.nyxsed.combobreaker.core.datastore.SettingsDataSource
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ImportedCardData
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.domain.repository.DeckContent
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.model.AppTheme
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.model.MtgColor
import ru.nyxsed.combobreaker.core.model.ThemeMode
import ru.nyxsed.combobreaker.core.ui.ActiveDeckTestTags
import ru.nyxsed.combobreaker.core.ui.DeckBadgeTestTags
import ru.nyxsed.combobreaker.feature.decks.details.DeckDetailsTab
import ru.nyxsed.combobreaker.feature.decks.details.DeckDetailsTestTags
import ru.nyxsed.combobreaker.feature.decks.library.DeckLibraryTestTags
import ru.nyxsed.combobreaker.feature.settings.AppearanceTestTags
import ru.nyxsed.combobreaker.feature.settings.SettingsTestTags
import ru.nyxsed.combobreaker.feature.settings.ThemePreviewTestTags
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.screens.AiSettingsTestTags
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.screens.AssistantTestTags
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardAssistantMode
import javax.inject.Inject

/**
 * The themes on a device: choosing one with its preview, keeping the navigation, and the main
 * screens in every theme, light and dark. The appearance settings are kept in memory.
 */
@HiltAndroidTest
class ThemeFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var decks: DeckRepository

    @Inject
    lateinit var appearance: SettingsDataSource

    private var deckId = 0L

    @Before
    fun seed() {
        hiltRule.inject()
        fun card(name: String, quantity: Int, board: DeckBoard, type: String) = ImportedDeckCard(
            cardName = name,
            quantity = quantity,
            board = board,
            cardData = ImportedCardData(
                manaCost = "{1}{G}",
                manaValue = 2.0,
                typeLine = type,
                colorIdentity = setOf(MtgColor.GREEN),
            ),
        )
        runBlocking {
            deckId = (
                decks.createDeck(
                    DeckContent(
                        name = "A deck with a rather long name to see how titles wrap",
                        format = DeckFormat.PAUPER,
                        description = null,
                        source = DeckSource(DeckSourceType.TEXT),
                        cards = listOf(
                            card("Asmoranomardicadaistinaculdacar the Very Long", 4, DeckBoard.MAIN, "Creature"),
                            card("Forest", 20, DeckBoard.MAIN, "Basic Land — Forest"),
                            card("Weather the Storm", 3, DeckBoard.SIDEBOARD, "Instant"),
                        ),
                        replacedBoards = DeckBoard.entries.toSet(),
                    ),
                ) as AppResult.Success
                ).data
            decks.setActiveDeck(deckId)
        }
    }

    private fun waitForTag(tag: String) = composeRule.waitUntil(10_000) {
        composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }

    private fun click(tag: String) {
        waitForTag(tag)
        composeRule.onNodeWithTag(tag).performClick()
    }

    private fun shows(tag: String) {
        waitForTag(tag)
        composeRule.onNodeWithTag(tag).assertIsDisplayed()
    }

    private fun openTab(destination: TopLevelDestination) {
        click(AppTestTags.tab(destination))
        composeRule.onNodeWithTag(AppTestTags.tab(destination)).assertIsSelected()
    }

    private fun applied() = runBlocking { appearance.settings.first() }

    @Test
    fun aThemeIsPreviewedThenAppliedAndTheNavigationStays() {
        // A deck page is open in the first tab.
        click(DeckLibraryTestTags.deckItem(deckId))
        click(DeckDetailsTestTags.tab(DeckDetailsTab.MATCHUPS))

        openTab(TopLevelDestination.SETTINGS)
        click(SettingsTestTags.APPEARANCE)
        waitForTag(AppearanceTestTags.APPLY)
        composeRule.onNodeWithTag(AppearanceTestTags.APPLY).assertIsNotEnabled()

        click(AppearanceTestTags.theme(AppTheme.CYBERPUNK))
        composeRule.onNodeWithTag(AppearanceTestTags.LIST)
            .performScrollToNode(hasTestTag(ThemePreviewTestTags.PREVIEW))
        shows(ThemePreviewTestTags.PREVIEW)
        assertEquals("looking does not apply", AppTheme.MOXFIELD, applied().theme)

        click(AppearanceTestTags.APPLY)
        composeRule.waitUntil(5_000) { applied().theme == AppTheme.CYBERPUNK }
        // Still on the same screen: the theme did not rebuild the navigation.
        shows(AppearanceTestTags.APPLY)

        openTab(TopLevelDestination.DECKS)
        shows(DeckDetailsTestTags.tab(DeckDetailsTab.MATCHUPS))
        composeRule.onNodeWithTag(DeckDetailsTestTags.tab(DeckDetailsTab.MATCHUPS)).assertIsSelected()
    }

    @Test
    fun everyScreenOpensInEveryThemeLightAndDark() {
        AppTheme.entries.forEach { theme ->
            listOf(ThemeMode.DARK, ThemeMode.LIGHT).forEach { mode ->
                runBlocking {
                    appearance.setTheme(theme)
                    appearance.setThemeMode(mode)
                }
                composeRule.waitForIdle()
                walkThroughTheScreens()
            }
        }
    }

    private fun walkThroughTheScreens() {
        openTab(TopLevelDestination.DECKS)
        shows(DeckLibraryTestTags.deckItem(deckId))
        // Inside a clickable card the symbols are merged into it.
        composeRule.onNodeWithTag(DeckBadgeTestTags.COLOR_IDENTITY, useUnmergedTree = true).assertIsDisplayed()
        click(DeckLibraryTestTags.deckItem(deckId))
        shows(DeckDetailsTestTags.HERO)
        shows(DeckDetailsTestTags.STATS)
        click(DeckDetailsTestTags.tab(DeckDetailsTab.MATCHUPS))
        click(DeckDetailsTestTags.GENERATE_PLANS)
        click(AssistantTestTags.mode(SideboardAssistantMode.DIRECT_MATCHUP))
        shows(AssistantTestTags.OPPONENT)
        pressBack()
        pressBack()
        click(DeckDetailsTestTags.tab(DeckDetailsTab.COMBOS))
        composeRule.waitForIdle()
        click(DeckDetailsTestTags.tab(DeckDetailsTab.CARDS))
        shows(DeckDetailsTestTags.CARD_LIST)
        pressBack()

        listOf(TopLevelDestination.PLAY_MODE, TopLevelDestination.CARD_FINDER, TopLevelDestination.COMBOS)
            .forEach { destination ->
                openTab(destination)
                shows(ActiveDeckTestTags.BLOCK)
            }

        openTab(TopLevelDestination.SETTINGS)
        shows(SettingsTestTags.APPEARANCE)
        composeRule.onNodeWithTag(SettingsTestTags.AI_SETTINGS).performScrollTo().performClick()
        shows(AiSettingsTestTags.ALLOW)
        pressBack()
        click(SettingsTestTags.APPEARANCE)
        shows(AppearanceTestTags.APPLY)
        pressBack()
        waitForTag(SettingsTestTags.APPEARANCE)
    }
}
