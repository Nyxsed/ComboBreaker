package ru.nyxsed.combobreaker.feature.decks.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.EmptyState
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSummary
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.UiStateContent
import ru.nyxsed.combobreaker.core.ui.labelRes
import java.time.Instant

@Composable
fun DeckLibraryScreen(
    onDeckClick: (deckId: Long) -> Unit,
    viewModel: DeckLibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    DeckLibraryContent(state = state, onDeckClick = onDeckClick, onRetry = viewModel::onRetry)
}

@Composable
fun DeckLibraryContent(
    state: UiState<List<DeckSummary>>,
    onDeckClick: (deckId: Long) -> Unit,
    onRetry: () -> Unit,
) {
    ScreenScaffold(title = stringResource(R.string.deck_library_title)) { padding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(padding)
        UiStateContent(
            state = state,
            modifier = contentModifier,
            onRetry = onRetry,
            empty = {
                EmptyState(
                    title = stringResource(R.string.deck_library_empty_title),
                    message = stringResource(R.string.deck_library_empty_message),
                    icon = Icons.AutoMirrored.Filled.List,
                    modifier = contentModifier,
                )
            },
        ) { decks ->
            LazyColumn(modifier = contentModifier) {
                items(decks, key = { it.deck.id }) { summary ->
                    DeckSummaryItem(summary = summary, onClick = { onDeckClick(summary.deck.id) })
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun DeckSummaryItem(summary: DeckSummary, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(summary.deck.name) },
        supportingContent = {
            Text(
                stringResource(R.string.deck_details_format_and_source,
                    stringResource(summary.deck.format.labelRes()),
                    pluralStringResource(R.plurals.cards_count, summary.mainboardCardCount, summary.mainboardCardCount),
                ),
            )
        },
    )
}

@Preview(showBackground = true)
@Composable
private fun DeckLibraryEmptyPreview() {
    ComboBreakerTheme { DeckLibraryContent(state = UiState.Empty, onDeckClick = {}, onRetry = {}) }
}

@Preview(showBackground = true)
@Composable
private fun DeckLibrarySuccessPreview() {
    val now = Instant.now()
    val decks = listOf(
        DeckSummary(Deck(1, "Preview deck", DeckFormat.MODERN, createdAt = now, updatedAt = now), 60),
    )
    ComboBreakerTheme { DeckLibraryContent(state = UiState.Success(decks), onDeckClick = {}, onRetry = {}) }
}
