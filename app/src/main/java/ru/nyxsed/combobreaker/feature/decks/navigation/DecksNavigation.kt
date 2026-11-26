package ru.nyxsed.combobreaker.feature.decks.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.feature.decks.DecksScreen

@Serializable
data object DecksRoute

fun NavGraphBuilder.decksScreen() {
    composable<DecksRoute> {
        DecksScreen()
    }
}
