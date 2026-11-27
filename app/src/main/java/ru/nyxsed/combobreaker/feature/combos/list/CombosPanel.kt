package ru.nyxsed.combobreaker.feature.combos.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.EmptyState
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.domain.integration.ComboQuery
import ru.nyxsed.combobreaker.core.domain.integration.ComboQueryCard
import ru.nyxsed.combobreaker.core.domain.integration.IncompleteReason
import ru.nyxsed.combobreaker.core.domain.usecase.DeckCombos
import ru.nyxsed.combobreaker.core.model.Combo
import ru.nyxsed.combobreaker.core.model.ComboCard
import ru.nyxsed.combobreaker.core.model.ComboCategory
import ru.nyxsed.combobreaker.core.model.ComboMatch
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.SavedComboSearch
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.UiStateContent
import ru.nyxsed.combobreaker.core.ui.formatAsLocalDateTime
import ru.nyxsed.combobreaker.core.ui.mana.ManaText
import ru.nyxsed.combobreaker.core.ui.message
import ru.nyxsed.combobreaker.feature.combos.comboTitle
import ru.nyxsed.combobreaker.feature.combos.explanationRes
import ru.nyxsed.combobreaker.feature.combos.labelRes
import ru.nyxsed.combobreaker.feature.combos.missingText
import java.time.Instant

object CombosTestTags {
    const val LIST = "combos_list"
    const val SEARCH = "combos_search"
    const val CARD_QUERY = "combos_card_query"
    const val CLEAR_CARD_QUERY = "combos_clear_card_query"
    const val NO_CARD_MATCHES = "combos_no_card_matches"
    fun category(category: ComboCategory) = "combos_category_$category"
    fun combo(comboId: String) = "combos_item_$comboId"
}

data class CombosActions(
    val onRefresh: () -> Unit = {},
    val onRetryLoading: () -> Unit = {},
    val onCategorySelected: (ComboCategory) -> Unit = {},
    val onComboClick: (deckId: Long, comboId: String) -> Unit = { _, _ -> },
    val onCardQueryChange: (String) -> Unit = {},
)

/**
 * Combos of a deck, used both as a tab of the deck page and by the bottom "Combos" tab.
 *
 * @param noDeckContent shown when there is no deck.
 */
@Composable
fun CombosPanel(
    onComboClick: (deckId: Long, comboId: String) -> Unit,
    modifier: Modifier = Modifier,
    noDeckContent: @Composable () -> Unit = {},
    viewModel: CombosViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    CombosPanelContent(
        state = state,
        actions = CombosActions(
            onRefresh = viewModel::onRefresh,
            onRetryLoading = viewModel::onRetryLoading,
            onCategorySelected = viewModel::onCategorySelected,
            onComboClick = onComboClick,
            onCardQueryChange = viewModel::onCardQueryChange,
        ),
        modifier = modifier,
        noDeckContent = noDeckContent,
    )
}

@Composable
fun CombosPanelContent(
    state: CombosUiState,
    actions: CombosActions,
    modifier: Modifier = Modifier,
    noDeckContent: @Composable () -> Unit = {},
) {
    val listState = rememberLazyListState()
    UiStateContent(
        state = state.content,
        modifier = modifier,
        onRetry = actions.onRetryLoading,
        empty = noDeckContent,
    ) { data ->
        LazyColumn(
            state = listState,
            modifier = modifier
                .fillMaxSize()
                .testTag(CombosTestTags.LIST),
            contentPadding = PaddingValues(Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            notices(state, data, actions)
            val saved = data.combos.saved
            if (saved == null) {
                notSearchedYet(state, data, actions)
            } else {
                results(state, data, saved, actions)
            }
            item(key = "attribution") { Attribution(state.providerName, state.providerUrl) }
        }
    }
}

private fun LazyListScope.notices(state: CombosUiState, data: CombosData, actions: CombosActions) {
    item(key = "coverage") {
        Text(
            stringResource(R.string.combos_coverage, state.providerName),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (!data.isCommanderFormat) {
        item(key = "format") {
            Banner(
                stringResource(R.string.combos_not_commander_format, state.providerName),
                MaterialTheme.colorScheme.tertiaryContainer,
                MaterialTheme.colorScheme.onTertiaryContainer,
            )
        }
    } else if (data.hasCards && !data.hasCommander) {
        item(key = "no_commander") {
            Banner(
                stringResource(
                    if (state.onlyComplete) R.string.combos_no_commander_complete else R.string.combos_no_commander,
                ),
                MaterialTheme.colorScheme.tertiaryContainer,
                MaterialTheme.colorScheme.onTertiaryContainer,
            )
        }
    }
}

private fun LazyListScope.notSearchedYet(state: CombosUiState, data: CombosData, actions: CombosActions) {
    item(key = "not_searched") {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            when {
                state.search.isSearching -> Searching()
                !data.hasCards -> Text(stringResource(R.string.combos_no_cards))
                else -> {
                    state.search.error?.let { ErrorBanner(it.message()) }
                    Button(
                        onClick = actions.onRefresh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(CombosTestTags.SEARCH),
                    ) {
                        Text(
                            stringResource(
                                if (state.search.error != null) R.string.action_retry else R.string.combos_search,
                            ),
                        )
                    }
                }
            }
        }
    }
}

private fun LazyListScope.results(
    state: CombosUiState,
    data: CombosData,
    saved: SavedComboSearch,
    actions: CombosActions,
) {
    item(key = "status") {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            if (data.combos.isOutdated) {
                Banner(
                    stringResource(R.string.combos_outdated),
                    MaterialTheme.colorScheme.errorContainer,
                    MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            if (!saved.isComplete) {
                val loaded = saved.totalAvailable
                    ?.let { stringResource(R.string.combos_partial_of, saved.matches.size, it) }
                    ?: stringResource(R.string.combos_partial, saved.matches.size)
                val reason = (state.search.incompleteReason as? IncompleteReason.Failed)?.error?.message()
                Banner(
                    listOfNotNull(loaded, reason).joinToString(" "),
                    MaterialTheme.colorScheme.tertiaryContainer,
                    MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
            // A failed update keeps the cached results on screen.
            state.search.error?.let { ErrorBanner(it.message()) }
            Text(
                stringResource(R.string.combos_fetched_at, saved.fetchedAt.formatAsLocalDateTime()),
                style = MaterialTheme.typography.bodySmall,
            )
            if (state.search.isSearching) {
                Searching()
            } else {
                OutlinedButton(
                    onClick = actions.onRefresh,
                    enabled = data.hasCards,
                    modifier = Modifier.testTag(CombosTestTags.SEARCH),
                ) {
                    Text(stringResource(R.string.combos_update))
                }
            }
        }
    }
    if (state.onlyComplete) {
        completeResults(state, data, actions)
        return
    }
    if (saved.matches.isEmpty()) {
        item(key = "nothing") {
            EmptyState(
                title = stringResource(R.string.combos_none_title),
                message = stringResource(R.string.combos_none_message, state.providerName),
                icon = Icons.Filled.Search,
                modifier = Modifier.padding(vertical = Spacing.l),
            )
        }
        return
    }
    item(key = "categories") {
        CategoryChips(data, state.selectedCategory, actions.onCategorySelected)
    }
    val matches = data.matches(state.selectedCategory)
    item(key = "category_explanation") {
        Text(
            stringResource(
                if (matches.isEmpty()) R.string.combos_category_empty else state.selectedCategory.explanationRes(),
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    items(matches, key = { "combo_${it.combo.id}" }) { match ->
        ComboItem(match, onClick = { actions.onComboClick(data.deck.id, match.combo.id) })
    }
}

/** The "Combos" tab: complete combos only, never mixed with potential ones. */
private fun LazyListScope.completeResults(state: CombosUiState, data: CombosData, actions: CombosActions) {
    val complete = state.completeMatches
    if (complete.isEmpty()) {
        item(key = "nothing") {
            EmptyState(
                title = stringResource(R.string.combos_complete_none_title),
                message = stringResource(R.string.combos_complete_none_message, state.providerName),
                icon = Icons.Filled.Search,
                modifier = Modifier.padding(vertical = Spacing.l),
            )
        }
        return
    }
    item(key = "card_query") {
        key(data.deck.id) { CardSearchField(state.cardQuery, actions.onCardQueryChange) }
    }
    val visible = state.visibleCompleteMatches
    if (visible.isEmpty()) {
        item(key = "no_card_matches") {
            Text(
                stringResource(R.string.combos_no_card_matches, state.cardQuery.trim()),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .padding(vertical = Spacing.m)
                    .testTag(CombosTestTags.NO_CARD_MATCHES),
            )
        }
    } else {
        item(key = "complete_count") {
            Text(
                stringResource(R.string.combos_complete_count, visible.size),
                style = MaterialTheme.typography.titleSmall,
            )
        }
        items(visible, key = { "combo_${it.combo.id}" }) { match ->
            ComboItem(match, onClick = { actions.onComboClick(data.deck.id, match.combo.id) })
        }
    }
}

@Composable
private fun CardSearchField(query: String, onQueryChange: (String) -> Unit) {
    // The field keeps its own text so that typing never waits for the state round trip.
    var text by remember { mutableStateOf(query) }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            onQueryChange(it)
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag(CombosTestTags.CARD_QUERY),
        singleLine = true,
        label = { Text(stringResource(R.string.combos_search_by_card)) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (text.isNotEmpty()) {
                IconButton(
                    onClick = {
                        text = ""
                        onQueryChange("")
                    },
                    modifier = Modifier.testTag(CombosTestTags.CLEAR_CARD_QUERY),
                ) {
                    Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.combos_clear_card_search))
                }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryChips(data: CombosData, selected: ComboCategory, onSelected: (ComboCategory) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        data.categories.forEach { category ->
            FilterChip(
                selected = category == selected,
                onClick = { onSelected(category) },
                label = {
                    Text(
                        stringResource(
                            R.string.deck_details_section_with_count,
                            stringResource(category.labelRes()),
                            data.count(category),
                        ),
                    )
                },
                modifier = Modifier.testTag(CombosTestTags.category(category)),
            )
        }
    }
}

@Composable
private fun ComboItem(match: ComboMatch, onClick: () -> Unit) {
    val combo = match.combo
    ElevatedCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(CombosTestTags.combo(combo.id)),
    ) {
        Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            ManaText(comboTitle(combo), style = MaterialTheme.typography.titleMedium)
            if (combo.results.isNotEmpty()) {
                ManaText(
                    combo.results.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                )
            }
            Text(
                stringResource(R.string.combo_required_cards, combo.requiredCardCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            missingText(match.missing)?.let {
                ManaText(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            if (!combo.isLegalInCommander) {
                Text(
                    stringResource(R.string.combo_not_legal_in_commander),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (combo.isSpoiler) {
                Text(stringResource(R.string.combo_spoiler), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun Searching() {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(stringResource(R.string.combos_searching), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ErrorBanner(message: String) {
    Banner(message, MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
}

@Composable
private fun Banner(text: String, container: Color, content: Color) {
    Surface(color = container, contentColor = content, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(Spacing.s))
    }
}

/** Credit and link to the data source, as its API guidelines ask. */
@Composable
fun Attribution(providerName: String, url: String) {
    val uriHandler = LocalUriHandler.current
    TextButton(onClick = { uriHandler.openUri(url) }) {
        Text(stringResource(R.string.combos_attribution, providerName))
    }
}

@Preview(showBackground = true)
@Composable
private fun CombosPanelPreview() {
    val now = Instant.now()
    val query = ComboQuery(emptyList(), listOf(ComboQueryCard("Thassa's Oracle", 1)))
    val match = ComboMatch(
        ComboCategory.INCLUDED,
        Combo(
            id = "1",
            cards = listOf(ComboCard("Demonic Consultation"), ComboCard("Thassa's Oracle")),
            results = listOf("Win the game"),
            url = "",
        ),
    )
    val saved = SavedComboSearch("Commander Spellbook", "", now, listOf(match), isComplete = true, totalAvailable = 1)
    ComboBreakerTheme {
        CombosPanelContent(
            CombosUiState(
                content = UiState.Success(
                    CombosData(
                        Deck(1, "Deck", DeckFormat.COMMANDER, createdAt = now, updatedAt = now),
                        DeckCombos(query, saved),
                    ),
                ),
                providerName = "Commander Spellbook",
            ),
            CombosActions(),
        )
    }
}
