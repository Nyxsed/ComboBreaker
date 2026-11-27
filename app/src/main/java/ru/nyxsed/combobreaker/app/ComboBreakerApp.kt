package ru.nyxsed.combobreaker.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import ru.nyxsed.combobreaker.app.navigation.TopLevelDestination
import ru.nyxsed.combobreaker.feature.cardfinder.cardFinderScreen
import ru.nyxsed.combobreaker.feature.combos.DeckComboDetailsRoute
import ru.nyxsed.combobreaker.feature.combos.combosGraph
import ru.nyxsed.combobreaker.feature.combos.deckComboDetailsScreen
import ru.nyxsed.combobreaker.feature.decks.navigation.DecksGraph
import ru.nyxsed.combobreaker.feature.decks.navigation.decksGraph
import ru.nyxsed.combobreaker.feature.matchups.navigation.matchupEditorScreen
import ru.nyxsed.combobreaker.feature.matchups.navigation.navigateToMatchupEditor
import ru.nyxsed.combobreaker.feature.playmode.navigation.playModeGraph
import ru.nyxsed.combobreaker.feature.settings.settingsScreen

/** Root composable: bottom navigation + navigation graph of all features. */
@Composable
fun ComboBreakerApp(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    val currentDestination = navController.currentBackStackEntryAsState().value?.destination

    Scaffold(
        modifier = modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar {
                TopLevelDestination.entries.forEach { destination ->
                    NavigationBarItem(
                        selected = currentDestination.isOnTopLevel(destination),
                        onClick = { navController.navigateToTopLevel(destination) },
                        icon = { Icon(destination.icon, contentDescription = null) },
                        label = { Text(stringResource(destination.labelRes)) },
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = DecksGraph,
            modifier = Modifier.padding(innerPadding),
        ) {
            decksGraph(
                navController = navController,
                onOpenMatchup = navController::navigateToMatchupEditor,
                onOpenCombo = { deckId, comboId ->
                    navController.navigate(DeckComboDetailsRoute(deckId, comboId)) { launchSingleTop = true }
                },
                nestedDestinations = {
                    matchupEditorScreen(navController)
                    deckComboDetailsScreen(navController)
                },
            )
            playModeGraph(
                navController = navController,
                onOpenDecks = { navController.navigateToTopLevel(TopLevelDestination.DECKS) },
            )
            cardFinderScreen(
                onOpenDecks = { navController.navigateToTopLevel(TopLevelDestination.DECKS) },
            )
            combosGraph(
                navController = navController,
                onOpenDecks = { navController.navigateToTopLevel(TopLevelDestination.DECKS) },
            )
            settingsScreen()
        }
    }
}

private fun NavDestination?.isOnTopLevel(destination: TopLevelDestination): Boolean =
    this?.hierarchy?.any { it.hasRoute(destination.routeClass) } == true

private fun NavHostController.navigateToTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
