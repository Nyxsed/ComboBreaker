package ru.nyxsed.combobreaker.feature.sideboardadvice.presentation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.feature.sideboardadvice.presentation.screens.SideboardAdviceScreen
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.AssistantAiSettingsRoute

/** Sideboard advice for one deck, opened from its matchup tab. */
@Serializable
data class SideboardAdviceRoute(val deckId: Long)

fun NavController.navigateToSideboardAdvice(deckId: Long) =
    navigate(SideboardAdviceRoute(deckId)) { launchSingleTop = true }

fun NavGraphBuilder.sideboardAdviceScreen(navController: NavController) {
    composable<SideboardAdviceRoute> {
        SideboardAdviceScreen(
            onClose = { navController.popBackStack() },
            onOpenAiSettings = {
                navController.navigate(AssistantAiSettingsRoute) { launchSingleTop = true }
            },
        )
    }
}
