package ru.nyxsed.combobreaker.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import ru.nyxsed.combobreaker.app.navigation.navEnterTransition
import ru.nyxsed.combobreaker.app.navigation.navExitTransition
import ru.nyxsed.combobreaker.app.navigation.navPopEnterTransition
import ru.nyxsed.combobreaker.app.navigation.navPopExitTransition
import ru.nyxsed.combobreaker.app.navigation.navPredictivePopEnterTransition
import ru.nyxsed.combobreaker.app.navigation.navPredictivePopExitTransition
import ru.nyxsed.combobreaker.feature.combos.comboDetailsScreen
import ru.nyxsed.combobreaker.feature.combos.navigateToComboDetails
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.deckCoachScreen
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.navigateToDeckCoach
import ru.nyxsed.combobreaker.feature.decks.navigation.DecksGraph
import ru.nyxsed.combobreaker.feature.decks.navigation.WishlistRoute
import ru.nyxsed.combobreaker.feature.decks.navigation.decksGraph
import ru.nyxsed.combobreaker.feature.matchups.navigation.matchupEditorScreen
import ru.nyxsed.combobreaker.feature.settings.AiSettingsRoute
import ru.nyxsed.combobreaker.feature.matchups.navigation.navigateToBulkPlans
import ru.nyxsed.combobreaker.feature.matchups.navigation.bulkPlansScreen
import ru.nyxsed.combobreaker.feature.matchups.navigation.navigateToMatchupEditor
import ru.nyxsed.combobreaker.feature.metagame.metagameScreens
import ru.nyxsed.combobreaker.feature.playmode.navigation.navigateToPlayMode
import ru.nyxsed.combobreaker.feature.playmode.navigation.playModeScreens
import ru.nyxsed.combobreaker.feature.settings.navigateToSettings
import ru.nyxsed.combobreaker.feature.settings.settingsScreens
import ru.nyxsed.combobreaker.feature.sideboardadvice.presentation.navigateToSideboardAdvice
import ru.nyxsed.combobreaker.feature.sideboardadvice.presentation.sideboardAdviceScreen
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.navigateToMatchupRegeneration
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.navigateToSideboardAssistant
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.sideboardAssistantScreen

/** Root composable: the navigation graph of all features, starting at the list of decks. */
@Composable
fun ComboBreakerApp(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    openWishlist: Boolean = false,
    onOpenWishlistHandled: () -> Unit = {},
) {
    LaunchedEffect(openWishlist) {
        if (openWishlist) {
            navController.navigate(WishlistRoute) { launchSingleTop = true }
            onOpenWishlistHandled()
        }
    }
    // Keeps every screen clear of the system bars.
    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = DecksGraph,
            modifier = Modifier.padding(innerPadding),
            enterTransition = navEnterTransition,
            exitTransition = navExitTransition,
            popEnterTransition = navPopEnterTransition,
            popExitTransition = navPopExitTransition,
            predictivePopEnterTransition = navPredictivePopEnterTransition,
            predictivePopExitTransition = navPredictivePopExitTransition,
        ) {
            decksGraph(
                navController = navController,
                onOpenMatchup = navController::navigateToMatchupEditor,
                onOpenBulkPlans = navController::navigateToBulkPlans,
                onOpenCombo = navController::navigateToComboDetails,
                onOpenAssistant = navController::navigateToSideboardAssistant,
                onOpenCoach = navController::navigateToDeckCoach,
                onOpenSideboardAdvice = navController::navigateToSideboardAdvice,
                onOpenPlayMode = navController::navigateToPlayMode,
                onOpenWishlist = { navController.navigate(WishlistRoute) { launchSingleTop = true } },
                onOpenSettings = navController::navigateToSettings,
                nestedDestinations = {
                    sideboardAssistantScreen(navController)
                    sideboardAdviceScreen(navController)
                    deckCoachScreen(navController)
                    matchupEditorScreen(navController, onRegenerate = navController::navigateToMatchupRegeneration)
                    bulkPlansScreen(navController, onOpenAiSettings = { navController.navigate(AiSettingsRoute) { launchSingleTop = true } })
                    playModeScreens(navController, onOpenCombo = navController::navigateToComboDetails)
                    comboDetailsScreen(navController)
                    metagameScreens(navController)
                    settingsScreens(navController)
                },
            )
        }
    }
}
