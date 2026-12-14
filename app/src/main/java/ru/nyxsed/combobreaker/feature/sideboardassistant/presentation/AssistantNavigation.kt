package ru.nyxsed.combobreaker.feature.sideboardassistant.presentation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.feature.matchups.navigation.MatchupEditorRoute
import ru.nyxsed.combobreaker.feature.metagame.navigateToMetagame
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.screens.AiSettingsScreen
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.screens.SideboardAssistantScreen

/** The AI settings opened from the assistant; going back returns to it. */
@Serializable
data object AssistantAiSettingsRoute

/**
 * The AI Sideboard Assistant of one deck. With [matchupId] it makes a
 * new plan for that saved matchup.
 */
@Serializable
data class SideboardAssistantRoute(val deckId: Long, val matchupId: Long? = null)

fun NavController.navigateToSideboardAssistant(deckId: Long) =
    navigate(SideboardAssistantRoute(deckId)) { launchSingleTop = true }

/**
 * The editor is closed: after the assistant saves a new plan, the one underneath would still hold
 * the old plan and could write it back.
 */
fun NavController.navigateToMatchupRegeneration(deckId: Long, matchupId: Long) =
    navigate(SideboardAssistantRoute(deckId, matchupId)) {
        popUpTo<MatchupEditorRoute> { inclusive = true }
    }

fun NavGraphBuilder.sideboardAssistantScreen(navController: NavController) {
    composable<SideboardAssistantRoute> {
        SideboardAssistantScreen(
            onClose = { navController.popBackStack() },
            onOpenEditor = { deckId, matchupId, draftToken ->
                navController.navigate(MatchupEditorRoute(deckId, matchupId, draftToken))
            },
            onOpenAiSettings = {
                navController.navigate(AssistantAiSettingsRoute) { launchSingleTop = true }
            },
            onOpenMetagame = { navController.navigateToMetagame() },
        )
    }
    composable<AssistantAiSettingsRoute> {
        AiSettingsScreen(onNavigateBack = { navController.popBackStack() })
    }
}
