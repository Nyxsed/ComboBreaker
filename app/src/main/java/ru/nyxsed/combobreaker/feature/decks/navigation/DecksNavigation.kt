package ru.nyxsed.combobreaker.feature.decks.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.feature.decks.details.DeckDetailsScreen
import ru.nyxsed.combobreaker.feature.decks.library.DeckLibraryScreen

/** Nested graph of the "Decks" tab: library, deck details and screens opened from them. */
@Serializable
data object DecksGraph

@Serializable
data object DeckLibraryRoute

@Serializable
data class DeckDetailsRoute(val deckId: Long)

fun NavController.navigateToDeckDetails(deckId: Long) = navigate(DeckDetailsRoute(deckId))

/**
 * @param nestedDestinations destinations of other features that belong to the "Decks" tab
 *   (e.g. the matchup editor), so the tab stays selected and keeps its back stack.
 */
fun NavGraphBuilder.decksGraph(
    onDeckClick: (deckId: Long) -> Unit,
    onOpenMatchup: (deckId: Long, matchupId: Long?) -> Unit,
    onNavigateBack: () -> Unit,
    nestedDestinations: NavGraphBuilder.() -> Unit,
) {
    navigation<DecksGraph>(startDestination = DeckLibraryRoute) {
        composable<DeckLibraryRoute> {
            DeckLibraryScreen(onDeckClick = onDeckClick)
        }
        composable<DeckDetailsRoute> {
            DeckDetailsScreen(
                onNavigateBack = onNavigateBack,
                onOpenMatchup = onOpenMatchup,
            )
        }
        nestedDestinations()
    }
}
