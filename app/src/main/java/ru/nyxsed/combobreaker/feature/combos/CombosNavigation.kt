package ru.nyxsed.combobreaker.feature.combos

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.EmptyState
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.ui.GoToDecksButton
import ru.nyxsed.combobreaker.feature.combos.details.ComboDetailsScreen
import ru.nyxsed.combobreaker.feature.combos.list.CombosPanel

/** Nested graph of the bottom "Combos" tab. */
@Serializable
data object CombosGraph

/** Combos of the active deck. */
@Serializable
data object CombosRoute

/*
 * Combo details are opened from two tabs; each tab has its own destination so that it stays
 * selected. The argument names are read by ComboDetailsViewModel.
 */
@Serializable
data class ActiveComboDetailsRoute(val deckId: Long, val comboId: String)

@Serializable
data class DeckComboDetailsRoute(val deckId: Long, val comboId: String)

fun NavGraphBuilder.combosGraph(
    navController: NavController,
    onOpenDecks: () -> Unit,
) {
    navigation<CombosGraph>(startDestination = CombosRoute) {
        composable<CombosRoute> {
            CombosScreen(
                onComboClick = { deckId, comboId ->
                    navController.navigate(ActiveComboDetailsRoute(deckId, comboId)) { launchSingleTop = true }
                },
                onOpenDecks = onOpenDecks,
            )
        }
        composable<ActiveComboDetailsRoute> {
            ComboDetailsScreen(onNavigateBack = { navController.popBackStack() })
        }
    }
}

/** Combo details opened from a deck page; to be nested into the "Decks" tab. */
fun NavGraphBuilder.deckComboDetailsScreen(navController: NavController) {
    composable<DeckComboDetailsRoute> {
        ComboDetailsScreen(onNavigateBack = { navController.popBackStack() })
    }
}

@Composable
fun CombosScreen(
    onComboClick: (deckId: Long, comboId: String) -> Unit,
    onOpenDecks: () -> Unit,
) {
    ScreenScaffold(title = stringResource(R.string.combos_title)) { padding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(padding)
        CombosPanel(
            onComboClick = onComboClick,
            modifier = modifier,
            showDeckName = true,
            noDeckContent = {
                EmptyState(
                    title = stringResource(R.string.combos_no_deck_title),
                    message = stringResource(R.string.combos_no_deck_message),
                    icon = Icons.Filled.Star,
                    action = { GoToDecksButton(onOpenDecks) },
                    modifier = modifier,
                )
            },
        )
    }
}
