package ru.nyxsed.combobreaker.feature.decks.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.feature.cardsearch.CardSearchScreen
import ru.nyxsed.combobreaker.feature.decks.card.CardDetailsScreen
import ru.nyxsed.combobreaker.feature.decks.card.ScryfallCardDetailsScreen
import ru.nyxsed.combobreaker.feature.decks.details.DeckDetailsScreen
import ru.nyxsed.combobreaker.feature.decks.editor.DeckEditorScreen
import ru.nyxsed.combobreaker.feature.decks.importdeck.ImportDeckScreen
import ru.nyxsed.combobreaker.feature.decks.library.DeckLibraryScreen
import ru.nyxsed.combobreaker.feature.wishlist.WishlistScreen

/** The graph of the app: the library, which is the main screen, and everything opened from it. */
@Serializable
data object DecksGraph

@Serializable
data object DeckLibraryRoute

@Serializable
data class DeckDetailsRoute(val deckId: Long)

/** A card read from Scryfall, outside any deck, for reading only: by its id, or by its exact name. */
@Serializable
data class ScryfallCardRoute(val scryfallId: String = "", val cardName: String? = null)

/** A search of all cards in Scryfall, for reading. */
@Serializable
data object CardSearchRoute

/** The cards the user wants to buy, with the number of copies of each. */
@Serializable
data object WishlistRoute

/** Editing the cards of a deck by hand. */
@Serializable
data class DeckEditorRoute(val deckId: Long)

/**
 * Import of a new deck, or re-import (update) of [deckId].
 *
 * @param clipboardLink a new deck's link from the clipboard, imported without further taps.
 */
@Serializable
data class ImportDeckRoute(val deckId: Long? = null, val clipboardLink: String? = null)

/**
 * A card of a deck ([cardId]), or a card of a deck's combo that the deck does not list
 * ([comboId] with [cardName] and [oracleId]). See `CardDetailsArguments`.
 */
@Serializable
data class CardDetailsRoute(
    val deckId: Long,
    val cardId: Long = 0,
    val comboId: String? = null,
    val cardName: String? = null,
    val oracleId: String? = null,
)

fun NavController.navigateToDeckDetails(deckId: Long) = navigate(DeckDetailsRoute(deckId))

fun NavController.navigateToImport(deckId: Long?, clipboardLink: String? = null) =
    navigate(ImportDeckRoute(deckId, clipboardLink)) { launchSingleTop = true }

fun NavController.navigateToCardDetails(deckId: Long, cardId: Long) = navigate(CardDetailsRoute(deckId, cardId))

/** After a successful import: new decks open their details, re-imports return to where they came from. */
fun NavController.onImportFinished(deckId: Long, isUpdate: Boolean) {
    if (isUpdate) {
        popBackStack()
    } else {
        navigate(DeckDetailsRoute(deckId)) {
            popUpTo<ImportDeckRoute> { inclusive = true }
        }
    }
}

/**
 * @param nestedDestinations destinations of other features (e.g. the matchup editor).
 */
fun NavGraphBuilder.decksGraph(
    navController: NavController,
    onOpenMatchup: (deckId: Long, matchupId: Long?) -> Unit,
    onOpenBulkPlans: (deckId: Long, matchupIds: List<Long>) -> Unit,
    onOpenCombo: (deckId: Long, comboId: String) -> Unit,
    onOpenAssistant: (deckId: Long) -> Unit,
    onOpenCoach: (deckId: Long) -> Unit,
    onOpenSideboardAdvice: (deckId: Long) -> Unit,
    onOpenPlayMode: (deckId: Long) -> Unit,
    onOpenWishlist: () -> Unit,
    onOpenSettings: () -> Unit,
    nestedDestinations: NavGraphBuilder.() -> Unit,
) {
    navigation<DecksGraph>(startDestination = DeckLibraryRoute) {
        composable<DeckLibraryRoute> {
            DeckLibraryScreen(
                onDeckClick = navController::navigateToDeckDetails,
                onAddDeck = { link -> navController.navigateToImport(null, link) },
                onReimport = { deckId -> navController.navigateToImport(deckId) },
                onOpenWishlist = onOpenWishlist,
                onOpenCardSearch = { navController.navigate(CardSearchRoute) { launchSingleTop = true } },
                onOpenSettings = onOpenSettings,
            )
        }
        composable<DeckDetailsRoute> {
            DeckDetailsScreen(
                onNavigateBack = { navController.popBackStack() },
                onOpenMatchup = onOpenMatchup,
                onOpenCombo = onOpenCombo,
                onOpenAssistant = onOpenAssistant,
                onOpenCoach = onOpenCoach,
                onOpenSideboardAdvice = onOpenSideboardAdvice,
                onOpenPlayMode = onOpenPlayMode,
                onOpenDeck = navController::navigateToDeckDetails,
                onOpenCard = navController::navigateToCardDetails,
                onReimport = { deckId -> navController.navigateToImport(deckId) },
                onEdit = { deckId -> navController.navigate(DeckEditorRoute(deckId)) },
                onBulkUpdate = onOpenBulkPlans,
            )
        }
        composable<DeckEditorRoute> {
            DeckEditorScreen(
                onNavigateBack = navController::popBackStack,
                onOpenCard = { id -> navController.navigate(ScryfallCardRoute(id)) },
            )
        }
        composable<ScryfallCardRoute> {
            ScryfallCardDetailsScreen(onNavigateBack = navController::popBackStack)
        }
        composable<CardSearchRoute> {
            CardSearchScreen(
                onNavigateBack = navController::popBackStack,
                onOpenCard = { id -> navController.navigate(ScryfallCardRoute(id)) },
            )
        }
        composable<WishlistRoute> {
            WishlistScreen(
                onNavigateBack = navController::popBackStack,
                onOpenCard = { name -> navController.navigate(ScryfallCardRoute(cardName = name)) },
            )
        }
        composable<ImportDeckRoute> {
            ImportDeckScreen(
                onNavigateBack = navController::popBackStack,
                onFinished = navController::onImportFinished,
            )
        }
        composable<CardDetailsRoute> {
            CardDetailsScreen(onNavigateBack = navController::popBackStack)
        }
        nestedDestinations()
    }
}
