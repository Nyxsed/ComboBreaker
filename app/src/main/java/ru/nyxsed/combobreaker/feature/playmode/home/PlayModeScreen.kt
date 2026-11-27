package ru.nyxsed.combobreaker.feature.playmode.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.EmptyState
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSummary
import ru.nyxsed.combobreaker.core.ui.ActiveDeckCard
import ru.nyxsed.combobreaker.core.ui.BigChoice
import ru.nyxsed.combobreaker.core.ui.DeckChoiceList
import ru.nyxsed.combobreaker.core.ui.GoToDecksButton
import ru.nyxsed.combobreaker.core.ui.SwitchDeckDialog
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.UiStateContent
import ru.nyxsed.combobreaker.core.ui.messageRes
import java.time.Instant

object PlayModeTestTags {
    const val SWITCH_DECK = "play_switch_deck"
    fun deck(deckId: Long) = "play_deck_$deckId"
    fun matchup(matchupId: Long) = "play_matchup_$matchupId"
}

data class PlayModeActions(
    val onDeckSelected: (Long) -> Unit = {},
    val onSwitchDeckRequest: () -> Unit = {},
    val onSwitchDeckDismiss: () -> Unit = {},
    val onMatchupSelected: (deckId: Long, matchupId: Long) -> Unit = { _, _ -> },
    val onOpenDecks: () -> Unit = {},
    val onOpenDeck: (deckId: Long) -> Unit = {},
    val onActionErrorShown: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

@Composable
fun PlayModeScreen(
    onMatchupSelected: (deckId: Long, matchupId: Long) -> Unit,
    onOpenDecks: () -> Unit,
    onOpenDeck: (deckId: Long) -> Unit,
    viewModel: PlayModeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    PlayModeContent(
        state = state,
        actions = PlayModeActions(
            onDeckSelected = viewModel::onDeckSelected,
            onSwitchDeckRequest = viewModel::onSwitchDeckRequest,
            onSwitchDeckDismiss = viewModel::onSwitchDeckDismiss,
            onMatchupSelected = onMatchupSelected,
            onOpenDecks = onOpenDecks,
            onOpenDeck = onOpenDeck,
            onActionErrorShown = viewModel::onActionErrorShown,
            onRetry = viewModel::onRetry,
        ),
    )
}

@Composable
fun PlayModeContent(state: PlayModeUiState, actions: PlayModeActions) {
    val snackbarHostState = remember { SnackbarHostState() }
    val errorMessage = state.actionError?.let { stringResource(it.messageRes()) }
    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            snackbarHostState.showSnackbar(errorMessage)
            actions.onActionErrorShown()
        }
    }
    val home = (state.content as? UiState.Success)?.data

    ScreenScaffold(
        title = stringResource(R.string.play_mode_title),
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
                    message = stringResource(R.string.play_mode_no_decks_message),
                    icon = Icons.AutoMirrored.Filled.List,
                    action = { GoToDecksButton(actions.onOpenDecks) },
                    modifier = modifier,
                )
            },
        ) { content ->
            when (content) {
                is PlayHome.ChooseDeck -> DeckChoiceList(
                    decks = content.decks,
                    onDeckSelected = actions.onDeckSelected,
                    deckTestTag = PlayModeTestTags::deck,
                    modifier = modifier,
                )
                is PlayHome.ChooseMatchup -> ChooseMatchup(content, actions, modifier)
            }
        }
    }

    if (state.isSwitchingDeck && home != null) {
        SwitchDeckDialog(
            decks = home.decks,
            activeDeckId = (home as? PlayHome.ChooseMatchup)?.activeDeck?.id,
            onDeckSelected = actions.onDeckSelected,
            onDismiss = actions.onSwitchDeckDismiss,
            deckTestTag = PlayModeTestTags::deck,
        )
    }
}

@Composable
private fun ChooseMatchup(content: PlayHome.ChooseMatchup, actions: PlayModeActions, modifier: Modifier) {
    Column(modifier) {
        content.decks.firstOrNull { it.deck.id == content.activeDeck.id }?.let { activeDeck ->
            ActiveDeckCard(
                deck = activeDeck,
                onSwitchDeck = actions.onSwitchDeckRequest,
                switchTestTag = PlayModeTestTags.SWITCH_DECK,
                onOpenDeck = actions.onOpenDeck,
                modifier = Modifier.padding(start = Spacing.m, end = Spacing.m, top = Spacing.m),
            )
        }
        if (content.matchups.isEmpty()) {
            EmptyState(
                title = stringResource(R.string.play_mode_no_matchups_title),
                message = stringResource(R.string.play_mode_no_matchups_message),
                action = { GoToDecksButton(actions.onOpenDecks) },
            )
            return@Column
        }
        LazyColumn(
            contentPadding = PaddingValues(start = Spacing.m, end = Spacing.m, top = Spacing.s, bottom = Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            item(key = "title") { Text(stringResource(R.string.play_mode_choose_opponent)) }
            items(content.matchups, key = { it.id }) { matchup ->
                BigChoice(
                    title = matchup.plan.matchup.opponentName,
                    subtitle = stringResource(
                        R.string.play_mode_matchup_counts,
                        matchup.validation.totalIn,
                        matchup.validation.totalOut,
                    ),
                    warning = if (matchup.needsReview) {
                        { ReviewWarning() }
                    } else {
                        null
                    },
                    onClick = { actions.onMatchupSelected(content.activeDeck.id, matchup.id) },
                    modifier = Modifier.testTag(PlayModeTestTags.matchup(matchup.id)),
                )
            }
        }
    }
}

@Composable
private fun ReviewWarning() {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Icon(
            Icons.Filled.Warning,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(16.dp),
        )
        Text(
            stringResource(R.string.matchups_needs_review),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PlayModePreview() {
    val now = Instant.now()
    val deck = Deck(1, "Elves", DeckFormat.PAUPER, isActive = true, createdAt = now, updatedAt = now)
    ComboBreakerTheme {
        PlayModeContent(
            PlayModeUiState(UiState.Success(PlayHome.ChooseDeck(listOf(DeckSummary(deck, 60, 15, emptyList()))))),
            PlayModeActions(),
        )
    }
}
