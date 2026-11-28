package ru.nyxsed.combobreaker.feature.settings

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.feature.backup.presentation.BackupScreen
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.screens.AiSettingsScreen

/** Nested graph of the "Settings" tab. */
@Serializable
data object SettingsGraph

@Serializable
data object SettingsRoute

@Serializable
data object AppearanceRoute

@Serializable
data object AiSettingsRoute

@Serializable
data object BackupRoute

fun NavGraphBuilder.settingsGraph(navController: NavController) {
    navigation<SettingsGraph>(startDestination = SettingsRoute) {
        composable<SettingsRoute> {
            SettingsScreen(
                onOpenAppearance = { navController.navigate(AppearanceRoute) { launchSingleTop = true } },
                onOpenAiSettings = { navController.navigate(AiSettingsRoute) { launchSingleTop = true } },
                onOpenBackup = { navController.navigate(BackupRoute) { launchSingleTop = true } },
            )
        }
        composable<AppearanceRoute> {
            AppearanceScreen(onNavigateBack = { navController.popBackStack() })
        }
        composable<BackupRoute> {
            BackupScreen(onNavigateBack = { navController.popBackStack() })
        }
        composable<AiSettingsRoute> {
            AiSettingsScreen(onNavigateBack = { navController.popBackStack() })
        }
    }
}
