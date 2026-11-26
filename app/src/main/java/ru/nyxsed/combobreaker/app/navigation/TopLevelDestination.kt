package ru.nyxsed.combobreaker.app.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.ui.graphics.vector.ImageVector
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.feature.decks.navigation.DecksRoute
import kotlin.reflect.KClass

/**
 * Sections reachable from the bottom navigation bar.
 * A section is added here only once its feature has a working screen.
 */
enum class TopLevelDestination(
    val route: Any,
    val routeClass: KClass<*>,
    val icon: ImageVector,
    @param:StringRes val labelRes: Int,
) {
    DECKS(
        route = DecksRoute,
        routeClass = DecksRoute::class,
        icon = Icons.AutoMirrored.Filled.List,
        labelRes = R.string.decks_title,
    ),
}
