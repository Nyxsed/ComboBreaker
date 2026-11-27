package ru.nyxsed.combobreaker.feature.playmode.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.feature.playmode.home.PlayModeScreen
import ru.nyxsed.combobreaker.feature.playmode.plan.PlayPlanScreen

/** Nested graph of the "Play" tab. */
@Serializable
data object PlayModeGraph

/** Choice of the active deck and the opponent. */
@Serializable
data object PlayModeRoute

/** Read-only plan of one matchup. New plan variants would add arguments with defaults here. */
@Serializable
data class PlayPlanRoute(val deckId: Long, val matchupId: Long)

fun NavGraphBuilder.playModeGraph(
    navController: NavController,
    onOpenDecks: () -> Unit,
    onOpenDeck: (deckId: Long) -> Unit,
) {
    navigation<PlayModeGraph>(startDestination = PlayModeRoute) {
        composable<PlayModeRoute> {
            PlayModeScreen(
                onMatchupSelected = { deckId, matchupId ->
                    navController.navigate(PlayPlanRoute(deckId, matchupId)) { launchSingleTop = true }
                },
                onOpenDecks = onOpenDecks,
                onOpenDeck = onOpenDeck,
            )
        }
        composable<PlayPlanRoute> {
            PlayPlanScreen(
                onBackToMatchups = { navController.popBackStack(PlayModeRoute, inclusive = false) },
            )
        }
    }
}
