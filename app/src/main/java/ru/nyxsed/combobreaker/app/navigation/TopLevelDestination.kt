package ru.nyxsed.combobreaker.app.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.ui.graphics.vector.ImageVector
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.feature.cardfinder.CardFinderRoute
import ru.nyxsed.combobreaker.feature.combos.CombosGraph
import ru.nyxsed.combobreaker.feature.decks.navigation.DecksGraph
import ru.nyxsed.combobreaker.feature.playmode.navigation.PlayModeGraph
import ru.nyxsed.combobreaker.feature.settings.SettingsRoute
import kotlin.reflect.KClass

/** Sections of the bottom navigation bar. */
enum class TopLevelDestination(
    val route: Any,
    val routeClass: KClass<*>,
    val icon: ImageVector,
    @param:StringRes val labelRes: Int,
) {
    DECKS(DecksGraph, DecksGraph::class, Icons.AutoMirrored.Filled.List, R.string.nav_decks),
    PLAY_MODE(PlayModeGraph, PlayModeGraph::class, Icons.Filled.PlayArrow, R.string.nav_play_mode),
    CARD_FINDER(CardFinderRoute, CardFinderRoute::class, Icons.Filled.Search, R.string.nav_card_finder),
    COMBOS(CombosGraph, CombosGraph::class, Icons.Filled.Star, R.string.nav_combos),
    SETTINGS(SettingsRoute, SettingsRoute::class, Icons.Filled.Settings, R.string.nav_settings),
}
