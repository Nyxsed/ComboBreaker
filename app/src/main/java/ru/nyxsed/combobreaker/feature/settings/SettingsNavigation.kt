package ru.nyxsed.combobreaker.feature.settings

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.feature.backup.presentation.BackupScreen
import ru.nyxsed.combobreaker.feature.metagame.navigateToMetagame
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.screens.AiSettingsScreen

@Serializable
data object SettingsRoute

@Serializable
data object AppearanceRoute

@Serializable
data object AiSettingsRoute

@Serializable
data object BackupRoute

fun NavController.navigateToSettings() = navigate(SettingsRoute) { launchSingleTop = true }

fun NavGraphBuilder.settingsScreens(navController: NavController) {
    composable<SettingsRoute> {
        SettingsScreen(
            onNavigateBack = { navController.popBackStack() },
            onOpenAppearance = { navController.navigate(AppearanceRoute) { launchSingleTop = true } },
            onOpenAiSettings = { navController.navigate(AiSettingsRoute) { launchSingleTop = true } },
            onOpenMetagame = { navController.navigateToMetagame() },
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
