package ru.nyxsed.combobreaker.feature.decks.details

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.SectionHeader
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.UiStateContent
import ru.nyxsed.combobreaker.core.ui.labelRes
import java.time.Instant

@Composable
fun DeckDetailsScreen(
    onNavigateBack: () -> Unit,
    onOpenMatchup: (deckId: Long, matchupId: Long?) -> Unit,
    viewModel: DeckDetailsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    DeckDetailsContent(
        state = state,
        onNavigateBack = onNavigateBack,
        onRetry = viewModel::onRetry,
        onAddMatchup = { onOpenMatchup(viewModel.deckId, null) },
        onMatchupClick = { matchupId -> onOpenMatchup(viewModel.deckId, matchupId) },
    )
}

@Composable
fun DeckDetailsContent(
    state: UiState<DeckDetails>,
    onNavigateBack: () -> Unit,
    onRetry: () -> Unit,
    onAddMatchup: () -> Unit,
    onMatchupClick: (matchupId: Long) -> Unit,
) {
    val title = (state as? UiState.Success)?.data?.deck?.name ?: stringResource(R.string.deck_details_title)
    ScreenScaffold(title = title, onNavigateBack = onNavigateBack) { padding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(padding)
        UiStateContent(state = state, modifier = contentModifier, onRetry = onRetry) { details ->
            LazyColumn(modifier = contentModifier) {
                deckHeader(details.deck)
                cardSections(details.boards)
                matchupSection(details, onAddMatchup, onMatchupClick)
            }
        }
    }
}

private fun LazyListScope.deckHeader(deck: Deck) {
    item(key = "header") {
        ListItem(
            headlineContent = {
                Text(
                    stringResource(
                        R.string.deck_details_format_and_source,
                        stringResource(deck.format.labelRes()),
                        stringResource(deck.source.type.labelRes()),
                    ),
                )
            },
            supportingContent = deck.description?.let { { Text(it) } },
        )
    }
}

private fun LazyListScope.cardSections(boards: List<BoardSection>) {
    if (boards.isEmpty()) {
        item(key = "no_cards") {
            Text(
                stringResource(R.string.deck_details_no_cards),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(Spacing.m),
            )
        }
        return
    }
    boards.forEach { section ->
        item(key = "board_${section.board}") {
            SectionHeader(
                stringResource(
                    R.string.deck_details_section_with_count,
                    stringResource(section.board.labelRes()),
                    section.totalQuantity,
                ),
            )
        }
        items(section.cards, key = { "card_${section.board}_${it.card.id}" }) { deckCard ->
            ListItem(
                headlineContent = {
                    Text(stringResource(R.string.deck_details_card_line, deckCard.quantity, deckCard.card.name))
                },
                supportingContent = deckCard.card.typeLine?.let { { Text(it) } },
            )
        }
    }
}

private fun LazyListScope.matchupSection(
    details: DeckDetails,
    onAddMatchup: () -> Unit,
    onMatchupClick: (matchupId: Long) -> Unit,
) {
    item(key = "matchups_header") {
        SectionHeader(stringResource(R.string.deck_details_matchups))
    }
    if (details.matchups.isEmpty()) {
        item(key = "no_matchups") {
            Text(
                stringResource(R.string.deck_details_no_matchups),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = Spacing.m),
            )
        }
    }
    items(details.matchups, key = { "matchup_${it.id}" }) { matchup ->
        ListItem(
            modifier = Modifier.clickable { onMatchupClick(matchup.id) },
            headlineContent = { Text(matchup.opponentName) },
            supportingContent = matchup.notes?.let { { Text(it, maxLines = 2) } },
        )
    }
    item(key = "add_matchup") {
        TextButton(onClick = onAddMatchup, modifier = Modifier.padding(horizontal = Spacing.s)) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Text(stringResource(R.string.deck_details_add_matchup))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun DeckDetailsPreview() {
    val now = Instant.now()
    val details = DeckDetails(
        deck = Deck(1, "Preview deck", DeckFormat.MODERN, createdAt = now, updatedAt = now),
        boards = listOf(BoardSection(DeckBoard.MAIN, listOf(DeckCard(Card(1, "Card name"), 4, DeckBoard.MAIN)))),
        matchups = emptyList(),
    )
    ComboBreakerTheme {
        DeckDetailsContent(UiState.Success(details), {}, {}, {}, {})
    }
}
