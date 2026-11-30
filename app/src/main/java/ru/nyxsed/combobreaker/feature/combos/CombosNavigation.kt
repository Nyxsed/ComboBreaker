package ru.nyxsed.combobreaker.feature.combos

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.feature.combos.details.ComboDetailsScreen
import ru.nyxsed.combobreaker.feature.decks.navigation.CardDetailsRoute

/*
 * Combo details, opened from a deck page and from play mode.
 * The argument names are read by ComboDetailsViewModel.
 */
@Serializable
data class DeckComboDetailsRoute(val deckId: Long, val comboId: String)

fun NavController.navigateToComboDetails(deckId: Long, comboId: String) =
    navigate(DeckComboDetailsRoute(deckId, comboId)) { launchSingleTop = true }

fun NavGraphBuilder.comboDetailsScreen(navController: NavController) {
    composable<DeckComboDetailsRoute> {
        ComboDetailsScreen(
            onNavigateBack = { navController.popBackStack() },
            onOpenCard = { deckId, comboId, entry ->
                val inDeck = entry.deckCard?.card?.id
                navController.navigate(
                    if (inDeck != null) {
                        CardDetailsRoute(deckId, cardId = inDeck)
                    } else {
                        CardDetailsRoute(
                            deckId,
                            comboId = comboId,
                            cardName = entry.card.name,
                            oracleId = entry.card.oracleId,
                        )
                    },
                ) { launchSingleTop = true }
            },
        )
    }
}
