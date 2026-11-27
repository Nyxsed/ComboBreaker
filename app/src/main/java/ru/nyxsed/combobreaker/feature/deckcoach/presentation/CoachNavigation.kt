package ru.nyxsed.combobreaker.feature.deckcoach.presentation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.screens.DeckCoachScreen
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.AssistantAiSettingsRoute

/** A new general analysis of one deck; belongs to the "Decks" tab. */
@Serializable
data class DeckCoachRoute(val deckId: Long)

fun NavController.navigateToDeckCoach(deckId: Long) = navigate(DeckCoachRoute(deckId)) { launchSingleTop = true }

/** The AI settings are the assistant's: there is one set of providers and keys. */
fun NavGraphBuilder.deckCoachScreen(navController: NavController) {
    composable<DeckCoachRoute> {
        DeckCoachScreen(
            onClose = { navController.popBackStack() },
            onOpenAiSettings = {
                navController.navigate(AssistantAiSettingsRoute) { launchSingleTop = true }
            },
        )
    }
}
