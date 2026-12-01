package ru.nyxsed.combobreaker.feature.matchups.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.feature.matchups.bulk.BulkPlansScreen
import ru.nyxsed.combobreaker.feature.matchups.editor.MatchupEditorScreen

/**
 * Editor of a deck's matchup; `matchupId == null` means a new matchup. [aiDraft] is the token of
 * an unsaved draft of the AI assistant to start a new matchup from.
 */
@Serializable
data class MatchupEditorRoute(val deckId: Long, val matchupId: Long? = null, val aiDraft: String? = null)

/** New plans of several saved matchups of a deck, asked from the API with the same rules. */
@Serializable
data class BulkPlansRoute(val deckId: Long, val matchupIds: List<Long>)

fun NavController.navigateToBulkPlans(deckId: Long, matchupIds: List<Long>) =
    navigate(BulkPlansRoute(deckId, matchupIds))

fun NavGraphBuilder.bulkPlansScreen(navController: NavController, onOpenAiSettings: () -> Unit) {
    composable<BulkPlansRoute> {
        BulkPlansScreen(onNavigateBack = { navController.popBackStack() }, onOpenAiSettings = onOpenAiSettings)
    }
}

fun NavController.navigateToMatchupEditor(deckId: Long, matchupId: Long?) =
    navigate(MatchupEditorRoute(deckId, matchupId))

/** Switches the editor to another matchup (a fresh copy) without stacking editors. */
fun NavController.replaceMatchupEditor(deckId: Long, matchupId: Long) =
    navigate(MatchupEditorRoute(deckId, matchupId)) {
        popUpTo<MatchupEditorRoute> { inclusive = true }
    }

/** @param onRegenerate opens the AI assistant for a saved matchup, in place of the editor. */
fun NavGraphBuilder.matchupEditorScreen(
    navController: NavController,
    onRegenerate: (deckId: Long, matchupId: Long) -> Unit,
) {
    composable<MatchupEditorRoute> {
        MatchupEditorScreen(
            onClose = { navController.popBackStack() },
            onOpenCopy = navController::replaceMatchupEditor,
            onRegenerate = onRegenerate,
        )
    }
}
