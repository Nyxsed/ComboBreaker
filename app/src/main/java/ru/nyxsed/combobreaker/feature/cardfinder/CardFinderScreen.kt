package ru.nyxsed.combobreaker.feature.cardfinder

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedSwitch
import ru.nyxsed.combobreaker.core.model.DeckFormat
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.CardImage
import ru.nyxsed.combobreaker.core.designsystem.component.CardThumbnailWidth
import ru.nyxsed.combobreaker.core.designsystem.component.ContentCard
import ru.nyxsed.combobreaker.core.designsystem.component.EmptyState
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedSegmentedControl
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.domain.cardfinder.CardLocation
import ru.nyxsed.combobreaker.core.domain.cardfinder.CardMatch
import ru.nyxsed.combobreaker.core.domain.cardfinder.DeckMatches
import ru.nyxsed.combobreaker.core.domain.cardfinder.DeckOccurrence
import ru.nyxsed.combobreaker.core.domain.usecase.CardFinderResult
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckSummary
import ru.nyxsed.combobreaker.core.ui.ActiveDeckCard
import ru.nyxsed.combobreaker.core.ui.DeckChoiceList
import ru.nyxsed.combobreaker.core.ui.DeckFaceImage
import ru.nyxsed.combobreaker.core.ui.GoToDecksButton
import ru.nyxsed.combobreaker.core.ui.SwitchDeckDialog
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.UiStateContent
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.core.ui.messageRes

object CardFinderTestTags {
    const val LIST = "card_finder_list"
    const val SWITCH_DECK = "card_finder_switch_deck"
    const val SAME_FORMAT = "card_finder_same_format"
    fun deck(deckId: Long) = "card_finder_deck_$deckId"
    fun card(cardName: String) = "card_finder_card_$cardName"
    fun occurrence(cardName: String, deckId: Long) = "card_finder_occurrence_${cardName}_$deckId"
    fun cardName(cardName: String) = "card_finder_card_name_$cardName"
    fun deckName(cardName: String, deckId: Long) = "card_finder_deck_name_${cardName}_$deckId"
    fun viewMode(mode: CardFinderViewMode) = "card_finder_view_$mode"
    fun section(board: DeckBoard) = "card_finder_section_$board"
    fun deckGroup(deckId: Long) = "card_finder_group_$deckId"
    fun deckGroupCard(deckId: Long, cardName: String) = "card_finder_group_card_${deckId}_$cardName"
}

data class CardFinderActions(
    val onDeckSelected: (Long) -> Unit = {},
    val onSwitchDeckRequest: () -> Unit = {},
    val onSwitchDeckDismiss: () -> Unit = {},
    val onOpenDecks: () -> Unit = {},
    val onOpenCard: (deckId: Long, cardId: Long) -> Unit = { _, _ -> },
    val onOpenDeck: (deckId: Long) -> Unit = {},
    val onViewModeSelected: (CardFinderViewMode) -> Unit = {},
    val onActionErrorShown: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onSameFormatOnlyChange: (Boolean) -> Unit = {},
)

@Composable
fun CardFinderScreen(
    onOpenDecks: () -> Unit,
    onOpenCard: (deckId: Long, cardId: Long) -> Unit,
    onOpenDeck: (deckId: Long) -> Unit,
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
            onOpenCard = onOpenCard,
            onOpenDeck = onOpenDeck,
            onViewModeSelected = viewModel::onViewModeSelected,
            onActionErrorShown = viewModel::onActionErrorShown,
            onRetry = viewModel::onRetry,
            onSameFormatOnlyChange = viewModel::onSameFormatOnlyChange,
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
    // Kept above the loading state: after a longer visit to another screen the data is read
    // again, and the list must still be where the user left it.
    val listStates = CardFinderViewMode.entries.associateWith { mode -> key(mode) { rememberLazyListState() } }
    val activeDeckId = (content?.result as? CardFinderResult.ForDeck)?.deckId
    var shownDeckId by rememberSaveable { mutableStateOf<Long?>(null) }
    LaunchedEffect(activeDeckId) {
        if (activeDeckId != null && activeDeckId != shownDeckId) {
            // Another active deck starts at the top.
            if (shownDeckId != null) listStates.values.forEach { it.scrollToItem(0) }
            shownDeckId = activeDeckId
        }
    }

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
                is CardFinderResult.ForDeck -> Results(
                    result = result,
                    data = data,
                    viewMode = state.viewMode,
                    listState = listStates.getValue(state.viewMode),
                    actions = actions,
                    modifier = modifier,
                )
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
    data: CardFinderContent,
    viewMode: CardFinderViewMode,
    listState: LazyListState,
    actions: CardFinderActions,
    modifier: Modifier,
) {
    val items = data.items
    val decksById = data.decks.associateBy { it.deck.id }
    LazyColumn(
        state = listState,
        modifier = modifier.testTag(CardFinderTestTags.LIST),
        contentPadding = PaddingValues(horizontal = Spacing.m, vertical = Spacing.s),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        decksById[result.deckId]?.let { activeDeck ->
            item(key = "deck") {
                ActiveDeckCard(
                    activeDeck,
                    actions.onSwitchDeckRequest,
                    CardFinderTestTags.SWITCH_DECK,
                    actions.onOpenDeck,
                    compact = true,
                )
            }
        }
        item(key = "disclaimer") {
            Text(
                stringResource(R.string.card_finder_disclaimer),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item(key = "same_format") { SameFormatSwitch(result, actions.onSameFormatOnlyChange) }
        val emptyMessage = when {
            !result.hasOtherDecks -> R.string.card_finder_no_other_decks
            result.otherDeckCount == 0 -> R.string.card_finder_no_decks_of_format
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
                    action = if (!result.hasOtherDecks) {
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
            item(key = "view_mode") { ViewModeSwitch(viewMode, actions.onViewModeSelected) }
            when (viewMode) {
                CardFinderViewMode.BY_CARD -> cardBlocks(result.deckId, items, decksById, actions)
                CardFinderViewMode.BY_DECK -> deckBlocks(result.deckId, data, decksById, actions)
            }
        }
    }
}

@Composable
private fun SameFormatSwitch(result: CardFinderResult.ForDeck, onChange: (Boolean) -> Unit) {
    // The whole line is the switch, so it is easy to hit and read as one element.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = result.sameFormatOnly, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 40.dp)
            .testTag(CardFinderTestTags.SAME_FORMAT),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Text(
            stringResource(R.string.card_finder_same_format, stringResource(result.format.labelRes())),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        ThemedSwitch(checked = result.sameFormatOnly, onCheckedChange = null)
    }
}

@Composable
private fun ViewModeSwitch(selected: CardFinderViewMode, onSelected: (CardFinderViewMode) -> Unit) {
    ThemedSegmentedControl(
        options = CardFinderViewMode.entries,
        selected = selected,
        label = {
            stringResource(
                when (it) {
                    CardFinderViewMode.BY_CARD -> R.string.card_finder_view_by_card
                    CardFinderViewMode.BY_DECK -> R.string.card_finder_view_by_deck
                },
            )
        },
        onSelected = onSelected,
        testTag = { CardFinderTestTags.viewMode(it) },
    )
}

/** A block per card: first the cards of the active deck's main part, then those of its sideboard. */
private fun LazyListScope.cardBlocks(
    activeDeckId: Long,
    items: List<CardFinderItem>,
    decksById: Map<Long, DeckSummary>,
    actions: CardFinderActions,
) {
    items.groupBy { it.match.activeBoard }.forEach { (board, ofBoard) ->
        item(key = "section_$board") { ActiveSectionTitle(board, CardFinderTestTags.section(board)) }
        items(ofBoard, key = { it.match.cardId }) { item ->
            MatchCard(
                item = item,
                decksById = decksById,
                onOpenCard = { actions.onOpenCard(activeDeckId, item.match.cardId) },
                onOpenDeck = actions.onOpenDeck,
            )
        }
    }
}

/** Each other deck followed by all the found cards it lists, in the same order of sections. */
private fun LazyListScope.deckBlocks(
    activeDeckId: Long,
    data: CardFinderContent,
    decksById: Map<Long, DeckSummary>,
    actions: CardFinderActions,
) {
    val imagesByCard = data.items.associate { it.match.cardId to it.imageUrls }
    data.deckGroups.forEach { group ->
        item(key = "group_${group.deckId}") {
            FoundDeckCard(group, decksById[group.deckId], onClick = { actions.onOpenDeck(group.deckId) })
        }
        group.cards.groupBy { it.match.activeBoard }.forEach { (board, cards) ->
            item(key = "group_${group.deckId}_section_$board") { ActiveSectionTitle(board) }
            items(cards, key = { "group_${group.deckId}_card_${it.match.cardId}" }) { card ->
                // A line per section of that deck; copies are never added up.
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable(
                            onClickLabel = stringResource(R.string.card_finder_open_card),
                            onClick = { actions.onOpenCard(activeDeckId, card.match.cardId) },
                        )
                        .testTag(CardFinderTestTags.deckGroupCard(group.deckId, card.match.name)),
                ) {
                    card.locations.forEach { location ->
                        QuantityLine(
                            quantity = location.quantity,
                            title = card.match.name,
                            section = stringResource(location.board.labelRes()),
                        ) {
                            CardImage(
                                urls = imagesByCard[card.match.cardId].orEmpty(),
                                cardName = card.match.name,
                                modifier = Modifier.width(CardThumbnailWidth),
                                compact = true,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Which section of the active deck the following cards are in. */
@Composable
private fun ActiveSectionTitle(board: DeckBoard, testTag: String? = null) {
    Text(
        stringResource(R.string.card_finder_in_active_deck, stringResource(board.labelRes())),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(top = Spacing.xs)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    )
}

/** The deck in which the cards below were found. */
@Composable
private fun FoundDeckCard(group: DeckMatches, summary: DeckSummary?, onClick: () -> Unit) {
    ContentCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.xs)
            .testTag(CardFinderTestTags.deckGroup(group.deckId)),
    ) {
        Row(
            modifier = Modifier.padding(Spacing.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            DeckFaceImage(summary?.faceCards.orEmpty(), group.deckName, width = 40.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    group.deckName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(R.string.card_finder_cards_in_deck, group.cards.size),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

/**
 * "Copies, picture, name (section)": the one line of both views. A long name is cut off with an
 * ellipsis; the section after it is always shown.
 */
@Composable
private fun QuantityLine(
    quantity: Int,
    title: String,
    section: String,
    titleColor: Color = Color.Unspecified,
    picture: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .heightIn(min = 40.dp)
            .padding(vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Text(
            quantity.toString(),
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
            // One width for any quantity keeps the pictures and names in a column.
            modifier = Modifier.widthIn(min = 20.dp),
        )
        picture()
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .alignByBaseline(),
            )
            Text(
                stringResource(R.string.card_finder_section_suffix, section),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.alignByBaseline(),
            )
        }
    }
}

@Composable
private fun MatchCard(
    item: CardFinderItem,
    decksById: Map<Long, DeckSummary>,
    onOpenCard: () -> Unit,
    onOpenDeck: (Long) -> Unit,
) {
    val match = item.match
    ContentCard(
        Modifier
            .fillMaxWidth()
            .testTag(CardFinderTestTags.card(match.name)),
    ) {
        Row(Modifier.padding(Spacing.s), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            // Small, but a tap still shows the card large.
            CardImage(
                urls = item.imageUrls,
                cardName = match.name,
                modifier = Modifier.width(44.dp),
                compact = true,
                enlargeOnClick = true,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Column {
                    Text(
                        match.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                onClickLabel = stringResource(R.string.card_finder_open_card),
                                onClick = onOpenCard,
                            )
                            .testTag(CardFinderTestTags.cardName(match.name)),
                    )
                    Text(
                        stringResource(R.string.card_finder_in_active_deck, locationsText(match.activeLocations)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                match.otherDecks.forEach { deck ->
                    Occurrence(match.name, deck, decksById[deck.deckId], onClick = { onOpenDeck(deck.deckId) })
                }
            }
        }
    }
}

/**
 * One other deck, a line per section: copies, the deck's face, its name and the section.
 * Quantities are never added up, neither across decks nor across sections.
 */
@Composable
private fun Occurrence(cardName: String, deck: DeckOccurrence, summary: DeckSummary?, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.card_finder_open_deck), onClick = onClick)
            .testTag(CardFinderTestTags.deckName(cardName, deck.deckId)),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Column(Modifier.testTag(CardFinderTestTags.occurrence(cardName, deck.deckId))) {
            deck.locations.forEach { location ->
                QuantityLine(
                    quantity = location.quantity,
                    title = deck.deckName,
                    section = stringResource(location.board.labelRes()),
                    titleColor = MaterialTheme.colorScheme.primary,
                ) {
                    DeckFaceImage(summary?.faceCards.orEmpty(), deck.deckName, width = 24.dp)
                }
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
    val result = CardFinderResult.ForDeck(
        1, "Deck A", otherDeckCount = 2, sameFormatOnly = false, format = DeckFormat.PAUPER,
        hasOtherDecks = true, hasCards = true, matches = listOf(match),
    )
    ComboBreakerTheme {
        CardFinderScreenContent(
            CardFinderUiState(
                UiState.Success(CardFinderContent(result, listOf(CardFinderItem(match, emptyList())), emptyList())),
            ),
            CardFinderActions(),
        )
    }
}
