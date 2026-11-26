package ru.nyxsed.combobreaker.feature.matchups.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.feature.matchups.editor.MatchupEditorScreen

/** Editor of a deck's matchup; `matchupId == null` means a new matchup. */
@Serializable
data class MatchupEditorRoute(val deckId: Long, val matchupId: Long? = null)

fun NavController.navigateToMatchupEditor(deckId: Long, matchupId: Long?) =
    navigate(MatchupEditorRoute(deckId, matchupId))

/** Switches the editor to another matchup (a fresh copy) without stacking editors. */
fun NavController.replaceMatchupEditor(deckId: Long, matchupId: Long) =
    navigate(MatchupEditorRoute(deckId, matchupId)) {
        popUpTo<MatchupEditorRoute> { inclusive = true }
    }

fun NavGraphBuilder.matchupEditorScreen(navController: NavController) {
    composable<MatchupEditorRoute> {
        MatchupEditorScreen(
            onClose = { navController.popBackStack() },
            onOpenCopy = navController::replaceMatchupEditor,
        )
    }
}
