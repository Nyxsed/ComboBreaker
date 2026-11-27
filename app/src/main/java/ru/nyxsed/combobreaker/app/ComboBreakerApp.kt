package ru.nyxsed.combobreaker.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import ru.nyxsed.combobreaker.app.navigation.rememberTabNavigator
import ru.nyxsed.combobreaker.core.ui.LocalTabReselectGuard
import ru.nyxsed.combobreaker.core.ui.TabReselectGuard
import ru.nyxsed.combobreaker.feature.cardfinder.cardFinderGraph
import ru.nyxsed.combobreaker.feature.combos.DeckComboDetailsRoute
import ru.nyxsed.combobreaker.feature.combos.combosGraph
import ru.nyxsed.combobreaker.feature.combos.deckComboDetailsScreen
import ru.nyxsed.combobreaker.feature.decks.navigation.DecksGraph
import ru.nyxsed.combobreaker.feature.decks.navigation.decksGraph
import ru.nyxsed.combobreaker.feature.matchups.navigation.matchupEditorScreen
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
            NavigationBar {
                TopLevelDestination.entries.forEach { destination ->
                    NavigationBarItem(
                        selected = currentDestination.isOnTopLevel(destination),
                        onClick = { tabs.onTabClick(destination) },
                        modifier = Modifier.testTag(AppTestTags.tab(destination)),
                        icon = { Icon(destination.icon, contentDescription = null) },
                        label = { Text(stringResource(destination.labelRes)) },
                    )
                }
            }
        },
    ) { innerPadding ->
        CompositionLocalProvider(LocalTabReselectGuard provides reselectGuard) {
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
                    onOpenAssistant = navController::navigateToSideboardAssistant,
                    nestedDestinations = {
                        sideboardAssistantScreen(navController)
                        matchupEditorScreen(navController)
                        deckComboDetailsScreen(navController)
                    },
                    returnAction = tabs::returnAction,
                )
                playModeGraph(
                    navController = navController,
                    onOpenDecks = { tabs.switchTo(TopLevelDestination.DECKS) },
                )
                cardFinderGraph(
                    navController = navController,
                    onOpenDecks = { tabs.switchTo(TopLevelDestination.DECKS) },
                    onOpenDeck = { deckId -> tabs.openDeck(deckId, from = TopLevelDestination.CARD_FINDER) },
                )
                combosGraph(
                    navController = navController,
                    onOpenDecks = { tabs.switchTo(TopLevelDestination.DECKS) },
                )
                settingsGraph(navController)
            }
        }
    }
}
