package ru.nyxsed.combobreaker.app.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.ui.graphics.vector.ImageVector
import kotlin.reflect.KClass
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.feature.cardfinder.CardFinderGraph
import ru.nyxsed.combobreaker.feature.cardfinder.CardFinderRoute
import ru.nyxsed.combobreaker.feature.combos.CombosGraph
import ru.nyxsed.combobreaker.feature.combos.CombosRoute
import ru.nyxsed.combobreaker.feature.decks.navigation.DeckLibraryRoute
import ru.nyxsed.combobreaker.feature.decks.navigation.DecksGraph
import ru.nyxsed.combobreaker.feature.playmode.navigation.PlayModeGraph
import ru.nyxsed.combobreaker.feature.playmode.navigation.PlayModeRoute
import ru.nyxsed.combobreaker.feature.settings.SettingsGraph
import ru.nyxsed.combobreaker.feature.settings.SettingsRoute

/** Sections of the bottom navigation bar. */
enum class TopLevelDestination(
    val route: Any,
    val routeClass: KClass<*>,
    /** First screen of the tab, where a second tap on the tab returns to. */
    val rootRoute: Any,
    val icon: ImageVector,
    @param:StringRes val labelRes: Int,
) {
    DECKS(DecksGraph, DecksGraph::class, DeckLibraryRoute, Icons.AutoMirrored.Filled.List, R.string.nav_decks),
    PLAY_MODE(PlayModeGraph, PlayModeGraph::class, PlayModeRoute, Icons.Filled.PlayArrow, R.string.nav_play_mode),
    CARD_FINDER(
        CardFinderGraph,
        CardFinderGraph::class,
        CardFinderRoute,
        Icons.Filled.Search,
        R.string.nav_card_finder,
    ),
    COMBOS(CombosGraph, CombosGraph::class, CombosRoute, Icons.Filled.Star, R.string.nav_combos),
    SETTINGS(SettingsGraph, SettingsGraph::class, SettingsRoute, Icons.Filled.Settings, R.string.nav_settings),
}
