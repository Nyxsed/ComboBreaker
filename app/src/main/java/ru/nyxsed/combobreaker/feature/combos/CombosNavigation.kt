package ru.nyxsed.combobreaker.feature.combos

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.EmptyState
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.ui.ActiveDeckCard
import ru.nyxsed.combobreaker.core.ui.DeckChoiceList
import ru.nyxsed.combobreaker.core.ui.GoToDecksButton
import ru.nyxsed.combobreaker.core.ui.SwitchDeckDialog
import ru.nyxsed.combobreaker.core.ui.messageRes
import ru.nyxsed.combobreaker.feature.combos.details.ComboDetailsScreen
import ru.nyxsed.combobreaker.feature.combos.list.CombosPanel
import ru.nyxsed.combobreaker.feature.decks.card.CardDetailsScreen
import ru.nyxsed.combobreaker.feature.decks.navigation.CardDetailsRoute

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

/** Card details opened from a combo of the "Combos" tab; see `CardDetailsArguments`. */
@Serializable
data class ComboTabCardDetailsRoute(
    val deckId: Long,
    val cardId: Long = 0,
    val comboId: String? = null,
    val cardName: String? = null,
    val oracleId: String? = null,
)

fun NavGraphBuilder.combosGraph(
    navController: NavController,
    onOpenDecks: () -> Unit,
    onOpenDeck: (deckId: Long) -> Unit,
) {
    navigation<CombosGraph>(startDestination = CombosRoute) {
        composable<CombosRoute> {
            CombosScreen(
                onComboClick = { deckId, comboId ->
                    navController.navigate(ActiveComboDetailsRoute(deckId, comboId)) { launchSingleTop = true }
                },
                onOpenDecks = onOpenDecks,
                onOpenDeck = onOpenDeck,
            )
        }
        composable<ActiveComboDetailsRoute> {
            ComboDetailsScreen(
                onNavigateBack = { navController.popBackStack() },
                onOpenCard = { deckId, comboId, entry ->
                    val inDeck = entry.deckCard?.card?.id
                    navController.navigate(
                        if (inDeck != null) {
                            ComboTabCardDetailsRoute(deckId, cardId = inDeck)
                        } else {
                            ComboTabCardDetailsRoute(
                                deckId,
                                comboId = comboId,
                                cardName = entry.card.name,
                                oracleId = entry.card.oracleId,
                            )
                        },
                    ) { launchSingleTop = true }
                },
            )
        }
        composable<ComboTabCardDetailsRoute> {
            CardDetailsScreen(onNavigateBack = { navController.popBackStack() })
        }
    }
}

/** Combo details opened from a deck page; to be nested into the "Decks" tab. */
fun NavGraphBuilder.deckComboDetailsScreen(navController: NavController) {
    composable<DeckComboDetailsRoute> {
        ComboDetailsScreen(
            onNavigateBack = { navController.popBackStack() },
            onOpenCard = { deckId, comboId, entry ->
                val inDeck = entry.deckCard?.card?.id
                navController.navigate(
                    if (inDeck != null) {
                        CardDetailsRoute(deckId, cardId = inDeck)
                    } else {
                        CardDetailsRoute(
                            deckId,
                            comboId = comboId,
                            cardName = entry.card.name,
                            oracleId = entry.card.oracleId,
                        )
                    },
                ) { launchSingleTop = true }
            },
        )
    }
}

object CombosTabTestTags {
    const val SWITCH_DECK = "combos_switch_deck"
    fun deck(deckId: Long) = "combos_deck_$deckId"
}

@Composable
fun CombosScreen(
    onComboClick: (deckId: Long, comboId: String) -> Unit,
    onOpenDecks: () -> Unit,
    onOpenDeck: (deckId: Long) -> Unit,
    viewModel: CombosTabViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val errorMessage = state.actionError?.let { stringResource(it.messageRes()) }
    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            snackbarHostState.showSnackbar(errorMessage)
            viewModel.onActionErrorShown()
        }
    }

    ScreenScaffold(
        title = stringResource(R.string.combos_title),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            state.activeDeck?.let { activeDeck ->
                ActiveDeckCard(
                    deck = activeDeck,
                    onSwitchDeck = viewModel::onSwitchDeckRequest,
                    switchTestTag = CombosTabTestTags.SWITCH_DECK,
                    onOpenDeck = onOpenDeck,
                    modifier = Modifier.padding(start = Spacing.m, end = Spacing.m, top = Spacing.m),
                )
            }
            CombosPanel(
                onComboClick = onComboClick,
                modifier = Modifier.fillMaxSize(),
                // Under the block of the deck the list continues with the usual gap between items.
                topPadding = if (state.activeDeck == null) Spacing.m else Spacing.s,
                noDeckContent = {
                    if (state.decks.isEmpty()) {
                        EmptyState(
                            title = stringResource(R.string.combos_no_deck_title),
                            message = stringResource(R.string.combos_no_deck_message),
                            icon = Icons.Filled.Star,
                            action = { GoToDecksButton(onOpenDecks) },
                        )
                    } else {
                        DeckChoiceList(
                            decks = state.decks,
                            onDeckSelected = viewModel::onDeckSelected,
                            deckTestTag = CombosTabTestTags::deck,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                },
            )
        }
    }

    if (state.isSwitchingDeck) {
        SwitchDeckDialog(
            decks = state.decks,
            activeDeckId = state.activeDeck?.deck?.id,
            onDeckSelected = viewModel::onDeckSelected,
            onDismiss = viewModel::onSwitchDeckDismiss,
            deckTestTag = CombosTabTestTags::deck,
        )
    }
}
