package ru.nyxsed.combobreaker.feature.decks.navigation

import androidx.activity.compose.BackHandler
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.feature.decks.card.CardDetailsScreen
import ru.nyxsed.combobreaker.feature.decks.details.DeckDetailsScreen
import ru.nyxsed.combobreaker.feature.decks.importdeck.ImportDeckScreen
import ru.nyxsed.combobreaker.feature.decks.library.DeckLibraryScreen

/** Nested graph of the "Decks" tab: library, deck details and screens opened from them. */
@Serializable
data object DecksGraph

@Serializable
data object DeckLibraryRoute

@Serializable
data class DeckDetailsRoute(val deckId: Long)

/**
 * Import of a new deck, or re-import (update) of [deckId].
 *
 * @param clipboardLink a new deck's link from the clipboard, imported without further taps.
 */
@Serializable
data class ImportDeckRoute(val deckId: Long? = null, val clipboardLink: String? = null)

/**
 * A card of a deck ([cardId]), or a card of a deck's combo that the deck does not list
 * ([comboId] with [cardName] and [oracleId]). See `CardDetailsArguments`.
 */
@Serializable
data class CardDetailsRoute(
    val deckId: Long,
    val cardId: Long = 0,
    val comboId: String? = null,
    val cardName: String? = null,
    val oracleId: String? = null,
)

fun NavController.navigateToDeckDetails(deckId: Long) = navigate(DeckDetailsRoute(deckId))

fun NavController.navigateToImport(deckId: Long?, clipboardLink: String? = null) =
    navigate(ImportDeckRoute(deckId, clipboardLink)) { launchSingleTop = true }

fun NavController.navigateToCardDetails(deckId: Long, cardId: Long) = navigate(CardDetailsRoute(deckId, cardId))

/** After a successful import: new decks open their details, re-imports return to where they came from. */
fun NavController.onImportFinished(deckId: Long, isUpdate: Boolean) {
    if (isUpdate) {
        popBackStack()
    } else {
        navigate(DeckDetailsRoute(deckId)) {
            popUpTo<ImportDeckRoute> { inclusive = true }
        }
    }
}

/**
 * @param nestedDestinations destinations of other features that belong to the "Decks" tab
 *   (e.g. the matchup editor), so the tab stays selected and keeps its back stack.
 */
fun NavGraphBuilder.decksGraph(
    navController: NavController,
    onOpenMatchup: (deckId: Long, matchupId: Long?) -> Unit,
    onOpenCombo: (deckId: Long, comboId: String) -> Unit,
    onOpenAssistant: (deckId: Long) -> Unit,
    onOpenCoach: (deckId: Long) -> Unit,
    nestedDestinations: NavGraphBuilder.() -> Unit,
    returnAction: (entryId: String) -> (() -> Unit)? = { null },
) {
    navigation<DecksGraph>(startDestination = DeckLibraryRoute) {
        composable<DeckLibraryRoute> {
            DeckLibraryScreen(
                onDeckClick = navController::navigateToDeckDetails,
                onAddDeck = { link -> navController.navigateToImport(null, link) },
                onReimport = { deckId -> navController.navigateToImport(deckId) },
            )
        }
        composable<DeckDetailsRoute> { entry ->
            // A deck page opened from another tab leads back there.
            val returnToTab = returnAction(entry.id)
            BackHandler(enabled = returnToTab != null) { returnToTab?.invoke() }
            DeckDetailsScreen(
                onNavigateBack = { returnToTab?.invoke() ?: navController.popBackStack() },
                onOpenMatchup = onOpenMatchup,
                onOpenCombo = onOpenCombo,
                onOpenAssistant = onOpenAssistant,
                onOpenCoach = onOpenCoach,
                onOpenCard = navController::navigateToCardDetails,
                onReimport = { deckId -> navController.navigateToImport(deckId) },
            )
        }
        composable<ImportDeckRoute> {
            ImportDeckScreen(
                onNavigateBack = navController::popBackStack,
                onFinished = navController::onImportFinished,
            )
        }
        composable<CardDetailsRoute> {
            CardDetailsScreen(onNavigateBack = navController::popBackStack)
        }
        nestedDestinations()
    }
}
