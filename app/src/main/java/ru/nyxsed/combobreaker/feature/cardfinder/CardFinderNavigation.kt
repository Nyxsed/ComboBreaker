package ru.nyxsed.combobreaker.feature.cardfinder

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** Cards of the active deck found in other saved decks. */
@Serializable
data object CardFinderRoute

fun NavGraphBuilder.cardFinderScreen(onOpenDecks: () -> Unit) {
    composable<CardFinderRoute> { CardFinderScreen(onOpenDecks = onOpenDecks) }
}
