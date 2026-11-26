package ru.nyxsed.combobreaker.feature.matchups.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.feature.matchups.editor.MatchupEditorScreen

/** Editor of a deck's matchup; `matchupId == null` means a new matchup. */
@Serializable
data class MatchupEditorRoute(val deckId: Long, val matchupId: Long? = null)

fun NavController.navigateToMatchupEditor(deckId: Long, matchupId: Long?) =
    navigate(MatchupEditorRoute(deckId, matchupId))

fun NavGraphBuilder.matchupEditorScreen(onNavigateBack: () -> Unit) {
    composable<MatchupEditorRoute> { entry ->
        val route = entry.toRoute<MatchupEditorRoute>()
        MatchupEditorScreen(isNewMatchup = route.matchupId == null, onNavigateBack = onNavigateBack)
    }
}
