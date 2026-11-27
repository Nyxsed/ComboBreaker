package ru.nyxsed.combobreaker.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import ru.nyxsed.combobreaker.core.ui.TabReselectGuard
import ru.nyxsed.combobreaker.feature.decks.navigation.navigateToDeckDetails

/** A screen opened from another tab: going back from it returns to that tab. */
data class TabReturn(val entryId: String, val tab: TopLevelDestination)

fun NavDestination?.isOnTopLevel(destination: TopLevelDestination): Boolean =
    this?.hierarchy?.any { it.hasRoute(destination.routeClass) } == true

/**
 * All movement between the bottom bar tabs. Every tab keeps its own back stack while another one
 * is shown.
 */
@Stable
class TabNavigator(
    private val navController: NavHostController,
    private val reselectGuard: TabReselectGuard,
    private val pendingReturn: () -> TabReturn?,
    private val setPendingReturn: (TabReturn?) -> Unit,
) {

    /** A tap on the bottom bar. */
    fun onTabClick(destination: TopLevelDestination) {
        if (navController.currentDestination.isOnTopLevel(destination)) {
            reselectGuard.reselect {
                setPendingReturn(null)
                returnToRoot(destination)
            }
        } else {
            // The user moves on their own: "back" no longer jumps between tabs.
            setPendingReturn(null)
            switchTo(destination)
        }
    }

    /** Shows [destination] as the user left it. */
    fun switchTo(destination: TopLevelDestination) {
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    /** Closes the nested screens of the current tab; nothing else changes. */
    private fun returnToRoot(destination: TopLevelDestination) {
        navController.popBackStack(destination.rootRoute, inclusive = false)
    }

    /**
     * Opens the usual deck page in the "Decks" tab. Going back from it closes it and returns
     * to [from]; what the "Decks" tab showed before stays under it.
     */
    fun openDeck(deckId: Long, from: TopLevelDestination) {
        switchTo(TopLevelDestination.DECKS)
        navController.navigateToDeckDetails(deckId)
        setPendingReturn(navController.currentBackStackEntry?.let { TabReturn(it.id, from) })
    }

    /** The way back of the screen [entryId], if it leads to another tab. */
    fun returnAction(entryId: String): (() -> Unit)? {
        val pending = pendingReturn()?.takeIf { it.entryId == entryId } ?: return null
        return {
            setPendingReturn(null)
            navController.popBackStack()
            switchTo(pending.tab)
        }
    }
}

@Composable
fun rememberTabNavigator(navController: NavHostController, reselectGuard: TabReselectGuard): TabNavigator {
    // Survives rotation and process death together with the back stack.
    var returnEntryId by rememberSaveable { mutableStateOf<String?>(null) }
    var returnTab by rememberSaveable { mutableStateOf<TopLevelDestination?>(null) }
    return remember(navController, reselectGuard) {
        TabNavigator(
            navController = navController,
            reselectGuard = reselectGuard,
            pendingReturn = {
                val entryId = returnEntryId
                val tab = returnTab
                if (entryId != null && tab != null) TabReturn(entryId, tab) else null
            },
            setPendingReturn = { value ->
                returnEntryId = value?.entryId
                returnTab = value?.tab
            },
        )
    }
}
