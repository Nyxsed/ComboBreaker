package ru.nyxsed.combobreaker.feature.playmode.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.EmptyState
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.SectionHeader
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSummary
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.UiStateContent
import ru.nyxsed.combobreaker.core.ui.labelRes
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
    val onActionErrorShown: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

@Composable
fun PlayModeScreen(
    onMatchupSelected: (deckId: Long, matchupId: Long) -> Unit,
    onOpenDecks: () -> Unit,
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
                is PlayHome.ChooseDeck -> ChooseDeck(content.decks, actions, modifier)
                is PlayHome.ChooseMatchup -> ChooseMatchup(content, actions, modifier)
            }
        }
    }

    if (state.isSwitchingDeck && home != null) {
        SwitchDeckDialog(home, actions)
    }
}

@Composable
private fun GoToDecksButton(onClick: () -> Unit) {
    Button(onClick = onClick) { Text(stringResource(R.string.play_mode_go_to_decks)) }
}

@Composable
private fun ChooseDeck(decks: List<DeckSummary>, actions: PlayModeActions, modifier: Modifier) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        item(key = "title") {
            Text(stringResource(R.string.play_mode_choose_deck), style = MaterialTheme.typography.titleLarge)
        }
        items(decks, key = { it.deck.id }) { summary ->
            BigChoice(
                title = summary.deck.name,
                subtitle = deckSubtitle(summary),
                onClick = { actions.onDeckSelected(summary.deck.id) },
                modifier = Modifier.testTag(PlayModeTestTags.deck(summary.deck.id)),
            )
        }
    }
}

@Composable
private fun ChooseMatchup(content: PlayHome.ChooseMatchup, actions: PlayModeActions, modifier: Modifier) {
    Column(modifier) {
        ActiveDeckHeader(content.activeDeck, actions.onSwitchDeckRequest)
        if (content.matchups.isEmpty()) {
            EmptyState(
                title = stringResource(R.string.play_mode_no_matchups_title),
                message = stringResource(R.string.play_mode_no_matchups_message),
                action = { GoToDecksButton(actions.onOpenDecks) },
            )
            return@Column
        }
        LazyColumn(
            contentPadding = PaddingValues(start = Spacing.m, end = Spacing.m, bottom = Spacing.m),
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
                    warning = if (matchup.needsReview) stringResource(R.string.matchups_needs_review) else null,
                    onClick = { actions.onMatchupSelected(content.activeDeck.id, matchup.id) },
                    modifier = Modifier.testTag(PlayModeTestTags.matchup(matchup.id)),
                )
            }
        }
    }
}

@Composable
private fun ActiveDeckHeader(deck: Deck, onSwitchDeck: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.m, vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            SectionHeader(stringResource(R.string.play_mode_active_deck), Modifier.padding(0.dp))
            Text(deck.name, style = MaterialTheme.typography.titleLarge)
        }
        TextButton(onClick = onSwitchDeck, modifier = Modifier.testTag(PlayModeTestTags.SWITCH_DECK)) {
            Text(stringResource(R.string.play_mode_switch_deck))
        }
    }
}

/** A large, easy to hit option with big text. */
@Composable
private fun BigChoice(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    warning: String? = null,
) {
    ElevatedCard(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .heightIn(min = 72.dp)
                .padding(Spacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.headlineSmall)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium)
                if (warning != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Icon(
                            Icons.Filled.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(warning, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
        }
    }
}

@Composable
private fun deckSubtitle(summary: DeckSummary): String = stringResource(
    R.string.deck_details_format_and_source,
    stringResource(summary.deck.format.labelRes()),
    pluralStringResource(R.plurals.cards_count, summary.deckCardCount, summary.deckCardCount),
)

@Composable
private fun SwitchDeckDialog(home: PlayHome, actions: PlayModeActions) {
    val activeId = (home as? PlayHome.ChooseMatchup)?.activeDeck?.id
    AlertDialog(
        onDismissRequest = actions.onSwitchDeckDismiss,
        title = { Text(stringResource(R.string.play_mode_choose_deck)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                home.decks.forEach { summary ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = summary.deck.id == activeId,
                                role = Role.RadioButton,
                                onClick = { actions.onDeckSelected(summary.deck.id) },
                            )
                            .testTag(PlayModeTestTags.deck(summary.deck.id))
                            .padding(vertical = Spacing.s),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                    ) {
                        RadioButton(selected = summary.deck.id == activeId, onClick = null)
                        Column {
                            Text(summary.deck.name, style = MaterialTheme.typography.titleMedium)
                            Text(deckSubtitle(summary), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = actions.onSwitchDeckDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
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
