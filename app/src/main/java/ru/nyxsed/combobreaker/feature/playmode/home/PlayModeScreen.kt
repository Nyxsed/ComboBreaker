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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.Instant
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.EmptyState
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.TabPager
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedTabRow
import ru.nyxsed.combobreaker.core.designsystem.component.rememberTabPagerState
import ru.nyxsed.combobreaker.core.designsystem.component.tabPosition
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.ui.BigChoice
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.UiStateContent
import ru.nyxsed.combobreaker.core.ui.playOrderCounts

object PlayModeTestTags {
    fun tab(tab: PlayModeTab) = "play_tab_$tab"
    fun matchup(matchupId: Long) = "play_matchup_$matchupId"
}

enum class PlayModeTab { OPPONENTS, COMBOS }

data class PlayModeActions(
    val onNavigateBack: () -> Unit = {},
    val onMatchupSelected: (deckId: Long, matchupId: Long) -> Unit = { _, _ -> },
    val onRetry: () -> Unit = {},
)

@Composable
fun PlayModeScreen(
    onNavigateBack: () -> Unit,
    onMatchupSelected: (deckId: Long, matchupId: Long) -> Unit,
    combosTab: @Composable () -> Unit,
    viewModel: PlayModeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    PlayModeContent(
        state = state,
        actions = PlayModeActions(
            onNavigateBack = onNavigateBack,
            onMatchupSelected = onMatchupSelected,
            onRetry = viewModel::onRetry,
        ),
        combosTab = combosTab,
    )
}

@Composable
fun PlayModeContent(
    state: UiState<PlayHome>,
    actions: PlayModeActions,
    combosTab: @Composable () -> Unit = {},
) {
    var selectedTab by rememberSaveable { mutableStateOf(PlayModeTab.OPPONENTS) }
    // Kept above the tabs: the list must be where the user left it after a look at the combos.
    val opponentsListState = rememberLazyListState()
    val home = (state as? UiState.Success)?.data

    ScreenScaffold(
        title = home?.deck?.name ?: stringResource(R.string.play_mode_title),
        onNavigateBack = actions.onNavigateBack,
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            val pagerState = rememberTabPagerState(
                selectedIndex = selectedTab.ordinal,
                pageCount = PlayModeTab.entries.size,
                onSelected = { selectedTab = PlayModeTab.entries[it] },
            )
            ThemedTabRow(
                labels = PlayModeTab.entries.map { tab ->
                    stringResource(
                        when (tab) {
                            PlayModeTab.OPPONENTS -> R.string.play_mode_tab_opponents
                            PlayModeTab.COMBOS -> R.string.deck_details_tab_combos
                        },
                    )
                },
                position = { pagerState.tabPosition },
                onSelected = { selectedTab = PlayModeTab.entries[it] },
                tabModifier = { Modifier.testTag(PlayModeTestTags.tab(PlayModeTab.entries[it])) },
            )
            TabPager(pagerState) { page ->
                when (PlayModeTab.entries[page]) {
                    PlayModeTab.OPPONENTS -> UiStateContent(
                        state = state,
                        modifier = Modifier.fillMaxSize(),
                        onRetry = actions.onRetry,
                    ) { content -> ChooseMatchup(content, opponentsListState, actions) }
                    PlayModeTab.COMBOS -> combosTab()
                }
            }
        }
    }
}

@Composable
private fun ChooseMatchup(content: PlayHome, listState: LazyListState, actions: PlayModeActions) {
    if (content.matchups.isEmpty()) {
        EmptyState(
            title = stringResource(R.string.play_mode_no_matchups_title),
            message = stringResource(R.string.play_mode_no_matchups_message),
        )
        return
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Spacing.m, end = Spacing.m, top = Spacing.s, bottom = Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        item(key = "hint") {
            Text(
                stringResource(R.string.play_mode_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item(key = "title") { Text(stringResource(R.string.play_mode_choose_opponent)) }
        items(content.matchups, key = { it.id }) { matchup ->
            BigChoice(
                title = matchup.plan.matchup.opponentName,
                subtitle = playOrderCounts(matchup.validation),
                warning = if (matchup.needsReview) {
                    { ReviewWarning() }
                } else {
                    null
                },
                onClick = { actions.onMatchupSelected(content.deck.id, matchup.id) },
                modifier = Modifier.testTag(PlayModeTestTags.matchup(matchup.id)),
            )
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
    val deck = Deck(1, "Elves", DeckFormat.PAUPER, createdAt = now, updatedAt = now)
    ComboBreakerTheme {
        PlayModeContent(UiState.Success(PlayHome(deck, emptyList())), PlayModeActions())
    }
}
