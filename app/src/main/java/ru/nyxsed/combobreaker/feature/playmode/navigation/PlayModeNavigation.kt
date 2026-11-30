package ru.nyxsed.combobreaker.feature.playmode.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.feature.combos.list.CombosPanel
import ru.nyxsed.combobreaker.feature.playmode.home.PlayModeScreen
import ru.nyxsed.combobreaker.feature.playmode.plan.PlayPlanScreen

/**
 * Play mode of one deck: the choice of the opponent and the combos.
 *
 * The names of the arguments are read by `PlayModeViewModel` and `CombosViewModel`.
 *
 * @param completeCombosOnly during a game only the combos the deck has in full are of use.
 */
@Serializable
data class PlayModeRoute(val deckId: Long, val completeCombosOnly: Boolean = true)

/** Read-only plan of one matchup. New plan variants would add arguments with defaults here. */
@Serializable
data class PlayPlanRoute(val deckId: Long, val matchupId: Long)

fun NavController.navigateToPlayMode(deckId: Long) = navigate(PlayModeRoute(deckId)) { launchSingleTop = true }

fun NavGraphBuilder.playModeScreens(
    navController: NavController,
    onOpenCombo: (deckId: Long, comboId: String) -> Unit,
) {
    composable<PlayModeRoute> {
        PlayModeScreen(
            onNavigateBack = { navController.popBackStack() },
            onMatchupSelected = { deckId, matchupId ->
                navController.navigate(PlayPlanRoute(deckId, matchupId)) { launchSingleTop = true }
            },
            // Created only when the tab is opened, so combos are searched only then.
            combosTab = { CombosPanel(onComboClick = onOpenCombo) },
        )
    }
    composable<PlayPlanRoute> {
        PlayPlanScreen(
            onBackToMatchups = { navController.popBackStack<PlayModeRoute>(inclusive = false) },
        )
    }
}
