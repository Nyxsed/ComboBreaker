package ru.nyxsed.combobreaker.feature.cardfinder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.CardImage
import ru.nyxsed.combobreaker.core.designsystem.component.EmptyState
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.domain.cardfinder.CardLocation
import ru.nyxsed.combobreaker.core.domain.cardfinder.CardMatch
import ru.nyxsed.combobreaker.core.domain.cardfinder.DeckOccurrence
import ru.nyxsed.combobreaker.core.domain.usecase.CardFinderResult
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.ui.ActiveDeckHeader
import ru.nyxsed.combobreaker.core.ui.DeckChoiceList
import ru.nyxsed.combobreaker.core.ui.GoToDecksButton
import ru.nyxsed.combobreaker.core.ui.SwitchDeckDialog
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.UiStateContent
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.core.ui.messageRes
import ru.nyxsed.combobreaker.feature.decks.details.printingLabel

object CardFinderTestTags {
    const val LIST = "card_finder_list"
    const val SWITCH_DECK = "card_finder_switch_deck"
    fun deck(deckId: Long) = "card_finder_deck_$deckId"
    fun card(cardName: String) = "card_finder_card_$cardName"
    fun occurrence(cardName: String, deckId: Long) = "card_finder_occurrence_${cardName}_$deckId"
}

data class CardFinderActions(
    val onDeckSelected: (Long) -> Unit = {},
    val onSwitchDeckRequest: () -> Unit = {},
    val onSwitchDeckDismiss: () -> Unit = {},
    val onOpenDecks: () -> Unit = {},
    val onActionErrorShown: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

@Composable
fun CardFinderScreen(
    onOpenDecks: () -> Unit,
    viewModel: CardFinderViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    CardFinderScreenContent(
        state = state,
        actions = CardFinderActions(
            onDeckSelected = viewModel::onDeckSelected,
            onSwitchDeckRequest = viewModel::onSwitchDeckRequest,
            onSwitchDeckDismiss = viewModel::onSwitchDeckDismiss,
            onOpenDecks = onOpenDecks,
            onActionErrorShown = viewModel::onActionErrorShown,
            onRetry = viewModel::onRetry,
        ),
    )
}

@Composable
fun CardFinderScreenContent(state: CardFinderUiState, actions: CardFinderActions) {
    val snackbarHostState = remember { SnackbarHostState() }
    val errorMessage = state.actionError?.let { stringResource(it.messageRes()) }
    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            snackbarHostState.showSnackbar(errorMessage)
            actions.onActionErrorShown()
        }
    }
    val content = (state.content as? UiState.Success)?.data

    ScreenScaffold(
        title = stringResource(R.string.card_finder_title),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(padding)
        UiStateContent(
            state = state.content,
            modifier = modifier,
            onRetry = actions.onRetry,
            empty = {
                EmptyState(
                    title = stringResource(R.string.play_mode_no_decks_title),
                    message = stringResource(R.string.card_finder_no_decks_message),
                    icon = Icons.AutoMirrored.Filled.List,
                    action = { GoToDecksButton(actions.onOpenDecks) },
                    modifier = modifier,
                )
            },
        ) { data ->
            when (val result = data.result) {
                // Shown as the Empty state.
                CardFinderResult.NoDecks -> Unit
                CardFinderResult.NoActiveDeck -> DeckChoiceList(
                    decks = data.decks,
                    onDeckSelected = actions.onDeckSelected,
                    deckTestTag = CardFinderTestTags::deck,
                    modifier = modifier,
                )
                is CardFinderResult.ForDeck -> Results(result, data.items, actions, modifier)
            }
        }
    }

    if (state.isSwitchingDeck && content != null) {
        SwitchDeckDialog(
            decks = content.decks,
            activeDeckId = (content.result as? CardFinderResult.ForDeck)?.deckId,
            onDeckSelected = actions.onDeckSelected,
            onDismiss = actions.onSwitchDeckDismiss,
            deckTestTag = CardFinderTestTags::deck,
        )
    }
}

@Composable
private fun Results(
    result: CardFinderResult.ForDeck,
    items: List<CardFinderItem>,
    actions: CardFinderActions,
    modifier: Modifier,
) {
    // Another active deck starts at the top.
    val listState = key(result.deckId) { remember { LazyListState() } }
    LazyColumn(
        state = listState,
        modifier = modifier.testTag(CardFinderTestTags.LIST),
        contentPadding = PaddingValues(Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        item(key = "deck") {
            ActiveDeckHeader(result.deckName, actions.onSwitchDeckRequest, CardFinderTestTags.SWITCH_DECK)
        }
        item(key = "disclaimer") {
            Text(
                stringResource(R.string.card_finder_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val emptyMessage = when {
            result.otherDeckCount == 0 -> R.string.card_finder_no_other_decks
            !result.hasCards -> R.string.card_finder_active_deck_empty
            items.isEmpty() -> R.string.card_finder_no_matches
            else -> null
        }
        if (emptyMessage != null) {
            item(key = "empty") {
                EmptyState(
                    title = "",
                    message = stringResource(emptyMessage),
                    icon = Icons.Filled.Search,
                    action = if (result.otherDeckCount == 0) {
                        { GoToDecksButton(actions.onOpenDecks) }
                    } else {
                        null
                    },
                    modifier = Modifier.padding(vertical = Spacing.l),
                )
            }
        } else {
            item(key = "summary") {
                Text(
                    stringResource(R.string.card_finder_summary, items.size, result.otherDeckCount),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            items(items, key = { it.match.cardId }) { item -> MatchCard(item) }
        }
    }
}

@Composable
private fun MatchCard(item: CardFinderItem) {
    val match = item.match
    ElevatedCard(
        Modifier
            .fillMaxWidth()
            .testTag(CardFinderTestTags.card(match.name)),
    ) {
        Row(Modifier.padding(Spacing.m), horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            CardImage(urls = item.imageUrls, cardName = match.name, modifier = Modifier.width(64.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Column {
                    Text(match.name, style = MaterialTheme.typography.titleLarge)
                    Text(
                        stringResource(R.string.card_finder_in_active_deck, locationsText(match.activeLocations)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                match.otherDecks.forEach { deck -> Occurrence(match.name, deck) }
            }
        }
    }
}

/** One other deck: its quantities by section, never added up with other decks. */
@Composable
private fun Occurrence(cardName: String, deck: DeckOccurrence) {
    Column(Modifier.testTag(CardFinderTestTags.occurrence(cardName, deck.deckId))) {
        Text(deck.deckName, style = MaterialTheme.typography.titleMedium)
        deck.locations.forEach { location ->
            Text(locationText(location), style = MaterialTheme.typography.bodyLarge)
            val printings = location.printings.mapNotNull { printingLabel(it) }
            if (printings.isNotEmpty()) {
                Text(
                    printings.joinToString(", "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** "2 (Sideboard)". */
@Composable
private fun locationText(location: CardLocation): String =
    stringResource(R.string.card_finder_location, location.quantity, stringResource(location.board.labelRes()))

@Composable
private fun locationsText(locations: List<CardLocation>): String =
    locations.map { locationText(it) }.joinToString(", ")

@Preview(showBackground = true)
@Composable
private fun CardFinderPreview() {
    val match = CardMatch(
        cardId = 1,
        name = "Card X",
        printing = CardPrinting.Unknown,
        activeLocations = listOf(CardLocation(DeckBoard.MAIN, 2, emptyList())),
        otherDecks = listOf(DeckOccurrence(2, "Deck B", listOf(CardLocation(DeckBoard.MAIN, 1, emptyList())))),
    )
    val result = CardFinderResult.ForDeck(1, "Deck A", otherDeckCount = 2, hasCards = true, matches = listOf(match))
    ComboBreakerTheme {
        CardFinderScreenContent(
            CardFinderUiState(
                UiState.Success(CardFinderContent(result, listOf(CardFinderItem(match, emptyList())), emptyList())),
            ),
            CardFinderActions(),
        )
    }
}
