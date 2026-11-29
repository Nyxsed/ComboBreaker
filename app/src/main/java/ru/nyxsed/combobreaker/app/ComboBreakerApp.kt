package ru.nyxsed.combobreaker.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import ru.nyxsed.combobreaker.app.navigation.TopLevelDestination
import ru.nyxsed.combobreaker.app.navigation.isOnTopLevel
import ru.nyxsed.combobreaker.app.navigation.navEnterTransition
import ru.nyxsed.combobreaker.app.navigation.navExitTransition
import ru.nyxsed.combobreaker.app.navigation.navPopEnterTransition
import ru.nyxsed.combobreaker.app.navigation.navPopExitTransition
import ru.nyxsed.combobreaker.app.navigation.navPredictivePopEnterTransition
import ru.nyxsed.combobreaker.app.navigation.navPredictivePopExitTransition
import ru.nyxsed.combobreaker.app.navigation.rememberTabNavigator
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedBottomNavigation
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedNavigationItem
import ru.nyxsed.combobreaker.core.ui.LocalTabReselectGuard
import ru.nyxsed.combobreaker.core.ui.TabReselectGuard
import ru.nyxsed.combobreaker.feature.cardfinder.cardFinderGraph
import ru.nyxsed.combobreaker.feature.combos.DeckComboDetailsRoute
import ru.nyxsed.combobreaker.feature.combos.combosGraph
import ru.nyxsed.combobreaker.feature.combos.deckComboDetailsScreen
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.deckCoachScreen
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.navigateToDeckCoach
import ru.nyxsed.combobreaker.feature.decks.navigation.DecksGraph
import ru.nyxsed.combobreaker.feature.decks.navigation.decksGraph
import ru.nyxsed.combobreaker.feature.matchups.navigation.matchupEditorScreen
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.navigateToMatchupRegeneration
import ru.nyxsed.combobreaker.feature.matchups.navigation.navigateToMatchupEditor
import ru.nyxsed.combobreaker.feature.playmode.navigation.playModeGraph
import ru.nyxsed.combobreaker.feature.settings.settingsGraph
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.navigateToSideboardAssistant
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.sideboardAssistantScreen

object AppTestTags {
    fun tab(destination: TopLevelDestination) = "bottom_tab_$destination"
}

/** Root composable: bottom navigation + navigation graph of all features. */
@Composable
fun ComboBreakerApp(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    val currentDestination = navController.currentBackStackEntryAsState().value?.destination
    val reselectGuard = remember { TabReselectGuard() }
    val tabs = rememberTabNavigator(navController, reselectGuard)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        bottomBar = {
            ThemedBottomNavigation(
                TopLevelDestination.entries.map { destination ->
                    ThemedNavigationItem(
                        label = stringResource(destination.labelRes),
                        icon = destination.icon,
                        selected = currentDestination.isOnTopLevel(destination),
                        onClick = { tabs.onTabClick(destination) },
                        modifier = Modifier.testTag(AppTestTags.tab(destination)),
                    )
                },
            )
        },
    ) { innerPadding ->
        CompositionLocalProvider(LocalTabReselectGuard provides reselectGuard) {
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
                    onOpenCombo = { deckId, comboId ->
                        navController.navigate(DeckComboDetailsRoute(deckId, comboId)) { launchSingleTop = true }
                    },
                    onOpenAssistant = navController::navigateToSideboardAssistant,
                    onOpenCoach = navController::navigateToDeckCoach,
                    nestedDestinations = {
                        sideboardAssistantScreen(navController)
                        deckCoachScreen(navController)
                        matchupEditorScreen(navController, onRegenerate = navController::navigateToMatchupRegeneration)
                        deckComboDetailsScreen(navController)
                    },
                    returnAction = tabs::returnAction,
                )
                playModeGraph(
                    navController = navController,
                    onOpenDecks = { tabs.switchTo(TopLevelDestination.DECKS) },
                    onOpenDeck = { deckId -> tabs.openDeck(deckId, from = TopLevelDestination.PLAY_MODE) },
                )
                cardFinderGraph(
                    navController = navController,
                    onOpenDecks = { tabs.switchTo(TopLevelDestination.DECKS) },
                    onOpenDeck = { deckId -> tabs.openDeck(deckId, from = TopLevelDestination.CARD_FINDER) },
                )
                combosGraph(
                    navController = navController,
                    onOpenDecks = { tabs.switchTo(TopLevelDestination.DECKS) },
                    onOpenDeck = { deckId -> tabs.openDeck(deckId, from = TopLevelDestination.COMBOS) },
                )
                settingsGraph(navController)
            }
        }
    }
}
