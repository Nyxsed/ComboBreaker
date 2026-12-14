package ru.nyxsed.combobreaker.feature.metagame

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.core.model.DeckFormat

/** The local metagames of all formats; opened from Settings and from the sideboard assistant menu. */
@Serializable
data object MetagameListRoute

/** @param format the name of a [DeckFormat]. */
@Serializable
data class MetagameEditorRoute(val format: String)

fun NavController.navigateToMetagame() = navigate(MetagameListRoute) { launchSingleTop = true }

fun NavGraphBuilder.metagameScreens(navController: NavController) {
    composable<MetagameListRoute> {
        MetagameListScreen(
            onNavigateBack = { navController.popBackStack() },
            onOpenFormat = { format ->
                navController.navigate(MetagameEditorRoute(format.name)) { launchSingleTop = true }
            },
        )
    }
    composable<MetagameEditorRoute> {
        MetagameEditorScreen(onClose = { navController.popBackStack() })
    }
}
