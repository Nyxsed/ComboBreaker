package ru.nyxsed.combobreaker.feature.combos.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.CardImage
import ru.nyxsed.combobreaker.core.designsystem.component.ContentCard
import ru.nyxsed.combobreaker.core.designsystem.component.EmptyState
import ru.nyxsed.combobreaker.core.designsystem.component.NoticeBanner
import ru.nyxsed.combobreaker.core.designsystem.component.PrimaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.SecondaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedFilterChip
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedIconButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedTextField
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.domain.combo.ComboFilter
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
import ru.nyxsed.combobreaker.core.ui.StackedCards
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.UiStateContent
import ru.nyxsed.combobreaker.core.ui.formatAsLocalDateTime
import ru.nyxsed.combobreaker.core.ui.mana.ManaText
import ru.nyxsed.combobreaker.core.ui.message
import ru.nyxsed.combobreaker.core.ui.rememberCardImageUrls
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
    fun pictures(comboId: String) = "combos_pictures_$comboId"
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
    topPadding: Dp = Spacing.m,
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
        topPadding = topPadding,
    )
}

@Composable
fun CombosPanelContent(
    state: CombosUiState,
    actions: CombosActions,
    modifier: Modifier = Modifier,
    noDeckContent: @Composable () -> Unit = {},
    topPadding: Dp = Spacing.m,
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
            contentPadding = PaddingValues(start = Spacing.m, top = topPadding, end = Spacing.m, bottom = Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            notices(state, data, actions)
            val saved = data.combos.saved
            if (saved == null) {
                notSearchedYet(state, data, actions)
            } else {
                results(state, data, saved, actions)
            }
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
            NoticeBanner(
                stringResource(R.string.combos_not_commander_format, state.providerName),
                isError = false,
            )
        }
    } else if (data.hasCards && !data.hasCommander) {
        item(key = "no_commander") {
            NoticeBanner(
                stringResource(
                    if (state.onlyComplete) R.string.combos_no_commander_complete else R.string.combos_no_commander,
                ),
                isError = false,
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
                    PrimaryButton(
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
                NoticeBanner(
                    stringResource(R.string.combos_outdated),
                    isError = true,
                )
            }
            if (!saved.isComplete) {
                val loaded = saved.totalAvailable
                    ?.let { stringResource(R.string.combos_partial_of, saved.matches.size, it) }
                    ?: stringResource(R.string.combos_partial, saved.matches.size)
                val reason = (state.search.incompleteReason as? IncompleteReason.Failed)?.error?.message()
                NoticeBanner(
                    listOfNotNull(loaded, reason).joinToString(" "),
                    isError = false,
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
                SecondaryButton(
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
    item(key = "card_query") {
        key(data.deck.id) { CardSearchField(state.cardQuery, actions.onCardQueryChange) }
    }
    // The counts follow the search, so they tell in which categories the card is.
    item(key = "categories") {
        CategoryChips(
            data = data,
            selected = state.selectedCategory,
            count = { ComboFilter.withCard(data.matches(it), state.cardQuery).size },
            onSelected = actions.onCategorySelected,
        )
    }
    val inCategory = data.matches(state.selectedCategory)
    val matches = ComboFilter.withCard(inCategory, state.cardQuery)
    item(key = "category_explanation") {
        Text(
            stringResource(
                if (inCategory.isEmpty()) {
                    R.string.combos_category_empty
                } else {
                    state.selectedCategory.explanationRes()
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    if (inCategory.isNotEmpty() && matches.isEmpty()) {
        item(key = "no_card_matches") { NoCardMatches(state.cardQuery) }
    }
    items(matches, key = { "combo_${it.combo.id}" }) { match ->
        ComboItem(match, onClick = { actions.onComboClick(data.deck.id, match.combo.id) })
    }
}

@Composable
private fun NoCardMatches(query: String) {
    Text(
        stringResource(R.string.combos_no_card_matches, query.trim()),
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier
            .padding(vertical = Spacing.m)
            .testTag(CombosTestTags.NO_CARD_MATCHES),
    )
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
        item(key = "no_card_matches") { NoCardMatches(state.cardQuery) }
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
    ThemedTextField(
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
                ThemedIconButton(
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
private fun CategoryChips(
    data: CombosData,
    selected: ComboCategory,
    count: (ComboCategory) -> Int,
    onSelected: (ComboCategory) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        data.categories.forEach { category ->
            ThemedFilterChip(
                selected = category == selected,
                onClick = { onSelected(category) },
                label = {
                    Text(
                        stringResource(
                            R.string.deck_details_section_with_count,
                            stringResource(category.labelRes()),
                            count(category),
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
    ContentCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(CombosTestTags.combo(combo.id)),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        ComboPictures(combo)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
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
}

/** The cards of a combo, up to three of them, piled like a pair of commanders. */
@Composable
private fun ComboPictures(combo: Combo) {
    if (combo.cards.isEmpty()) return
    StackedCards(
        count = combo.cards.size,
        width = ComboPicturesWidth,
        modifier = Modifier.testTag(CombosTestTags.pictures(combo.id)),
    ) { index, modifier ->
        val card = combo.cards[index]
        CardImage(
            // The combo database's picture is of this very card; otherwise it is found by name.
            urls = listOfNotNull(card.imageUrl) + rememberCardImageUrls(card.name),
            cardName = card.name,
            modifier = modifier,
            compact = true,
        )
    }
}

private val ComboPicturesWidth = 84.dp

@Composable
private fun Searching() {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(stringResource(R.string.combos_searching), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ErrorBanner(message: String) {
    NoticeBanner(message, isError = true)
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
