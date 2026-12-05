package ru.nyxsed.combobreaker.core.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.feature.decks.card.CardDetails
import ru.nyxsed.combobreaker.feature.decks.card.CardDetailsContent
import ru.nyxsed.combobreaker.feature.decks.card.CardPricesState
import ru.nyxsed.combobreaker.feature.decks.card.CardDetailsTestTags

/** Where the page of a card puts power and toughness. */
@RunWith(AndroidJUnit4::class)
class CardDetailsLayoutTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun show(card: Card) {
        composeRule.setContent {
            ComboBreakerTheme {
                CardDetailsContent(
                    UiState.Success(CardDetails(card, emptyList())),
                    onNavigateBack = {},
                    onRetry = {},
                    prices = CardPricesState.Idle,
                    onFindPrices = {},
                    onAddToWishlist = {},
                )
            }
        }
    }

    @Test
    fun powerAndToughnessAreRightUnderTheTypeLine() {
        show(Card(1, "Test Elf", typeLine = "Creature — Elf", oracleText = "Text.", power = "1", toughness = "*"))

        val figures = composeRule.onNodeWithTag(CardDetailsTestTags.POWER_TOUGHNESS)
        figures.assertIsDisplayed().assertTextEquals("1 / *")
        val type = composeRule.onNodeWithTag(CardDetailsTestTags.TYPE_LINE).fetchSemanticsNode().boundsInRoot
        val bounds = figures.fetchSemanticsNode().boundsInRoot
        assertTrue(bounds.top >= type.bottom)
        assertTrue(bounds.left == type.left)
        // Above the rules text, next to the picture.
        val text = composeRule.onNodeWithTag(CardDetailsTestTags.TEXT).fetchSemanticsNode().boundsInRoot
        assertTrue(bounds.bottom <= text.top)
    }

    @Test
    fun aCardWithoutFiguresHasNoLineForThem() {
        show(Card(1, "Test Bolt", typeLine = "Instant", oracleText = "Text."))

        composeRule.onNodeWithTag(CardDetailsTestTags.TYPE_LINE).assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithTag(CardDetailsTestTags.POWER_TOUGHNESS).fetchSemanticsNodes().isEmpty(),
        )
    }
}
