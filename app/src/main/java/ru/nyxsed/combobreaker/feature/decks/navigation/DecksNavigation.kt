package ru.nyxsed.combobreaker.feature.decks.navigation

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

/** Import of a new deck, or re-import (update) of [deckId]. */
@Serializable
data class ImportDeckRoute(val deckId: Long? = null)

@Serializable
data class CardDetailsRoute(val deckId: Long, val cardId: Long)

fun NavController.navigateToDeckDetails(deckId: Long) = navigate(DeckDetailsRoute(deckId))

fun NavController.navigateToImport(deckId: Long?) = navigate(ImportDeckRoute(deckId))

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
    nestedDestinations: NavGraphBuilder.() -> Unit,
) {
    navigation<DecksGraph>(startDestination = DeckLibraryRoute) {
        composable<DeckLibraryRoute> {
            DeckLibraryScreen(
                onDeckClick = navController::navigateToDeckDetails,
                onAddDeck = { navController.navigateToImport(null) },
                onReimport = { deckId -> navController.navigateToImport(deckId) },
            )
        }
        composable<DeckDetailsRoute> {
            DeckDetailsScreen(
                onNavigateBack = navController::popBackStack,
                onOpenMatchup = onOpenMatchup,
                onOpenCombo = onOpenCombo,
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
