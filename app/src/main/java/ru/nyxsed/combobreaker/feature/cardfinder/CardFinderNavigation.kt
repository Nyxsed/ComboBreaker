package ru.nyxsed.combobreaker.feature.cardfinder

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.feature.decks.card.CardDetailsScreen

/** Nested graph of the "Finder" tab. */
@Serializable
data object CardFinderGraph

/** Cards of the active deck found in other saved decks. */
@Serializable
data object CardFinderRoute

/** Card details opened from a result; argument names are those of `CardDetailsArguments`. */
@Serializable
data class FinderCardDetailsRoute(val deckId: Long, val cardId: Long)

/** @param onOpenDeck opens the deck page in the "Decks" tab. */
fun NavGraphBuilder.cardFinderGraph(
    navController: NavController,
    onOpenDecks: () -> Unit,
    onOpenDeck: (deckId: Long) -> Unit,
) {
    navigation<CardFinderGraph>(startDestination = CardFinderRoute) {
        composable<CardFinderRoute> {
            CardFinderScreen(
                onOpenDecks = onOpenDecks,
                onOpenCard = { deckId, cardId ->
                    navController.navigate(FinderCardDetailsRoute(deckId, cardId)) { launchSingleTop = true }
                },
                onOpenDeck = onOpenDeck,
            )
        }
        composable<FinderCardDetailsRoute> {
            CardDetailsScreen(onNavigateBack = { navController.popBackStack() })
        }
    }
}
