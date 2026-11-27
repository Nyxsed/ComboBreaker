package ru.nyxsed.combobreaker.feature.decks.details

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.CardListItem
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.SectionHeader
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.domain.deck.CardTypeCategory
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.CardFinish
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.DeckFaceCard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.ui.DeckFaceImage
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.UiStateContent
import ru.nyxsed.combobreaker.core.ui.formatAsLocalDate
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.core.ui.mana.ManaText
import ru.nyxsed.combobreaker.core.ui.messageRes
import ru.nyxsed.combobreaker.core.ui.rememberCardImageUrls
import ru.nyxsed.combobreaker.feature.combos.list.CombosPanel
import ru.nyxsed.combobreaker.feature.decks.library.ActiveBadge
import ru.nyxsed.combobreaker.feature.matchups.list.MatchupListActions
import ru.nyxsed.combobreaker.feature.matchups.list.matchupList
import java.time.Instant

object DeckDetailsTestTags {
    const val MAKE_ACTIVE = "deck_details_make_active"
    const val MENU = "deck_details_menu"
    const val CARD_LIST = "deck_details_cards"
    const val GENERATE_PLANS = "deck_details_generate_plans"
    const val EDIT_NOTES = "deck_details_edit_notes"
    const val NOTES_FIELD = "deck_details_notes_field"
    fun tab(tab: DeckDetailsTab) = "deck_details_tab_$tab"
    fun card(board: DeckBoard, cardId: Long) = "deck_card_${board}_$cardId"
    fun type(board: DeckBoard, category: CardTypeCategory) = "deck_type_${board}_$category"
}

data class DeckDetailsActions(
    val onNavigateBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onSetActive: () -> Unit = {},
    val onReimport: () -> Unit = {},
    val onDeleteRequest: () -> Unit = {},
    val onDeleteConfirm: () -> Unit = {},
    val onDeleteDismiss: () -> Unit = {},
    val onEditNotes: () -> Unit = {},
    val onNotesDraftChange: (String) -> Unit = {},
    val onNotesSave: () -> Unit = {},
    val onNotesDismiss: () -> Unit = {},
    val onTabSelected: (DeckDetailsTab) -> Unit = {},
    val matchups: MatchupListActions = MatchupListActions(),
    val onDeleteMatchupConfirm: () -> Unit = {},
    val onDeleteMatchupDismiss: () -> Unit = {},
    val onCardClick: (Long) -> Unit = {},
    val onGeneratePlans: () -> Unit = {},
    val onActionErrorShown: () -> Unit = {},
)

@Composable
fun DeckDetailsScreen(
    onNavigateBack: () -> Unit,
    onOpenMatchup: (deckId: Long, matchupId: Long?) -> Unit,
    onOpenCard: (deckId: Long, cardId: Long) -> Unit,
    onReimport: (deckId: Long) -> Unit,
    onOpenCombo: (deckId: Long, comboId: String) -> Unit,
    onOpenAssistant: (deckId: Long) -> Unit,
    viewModel: DeckDetailsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.isDeleted) {
        if (state.isDeleted) onNavigateBack()
    }
    val deckId = viewModel.deckId
    val resources = LocalResources.current
    DeckDetailsContent(
        state = state,
        actions = DeckDetailsActions(
            onNavigateBack = onNavigateBack,
            onRetry = viewModel::onRetry,
            onSetActive = viewModel::onSetActive,
            onReimport = { onReimport(deckId) },
            onDeleteRequest = viewModel::onDeleteRequest,
            onDeleteConfirm = viewModel::onDeleteConfirm,
            onDeleteDismiss = viewModel::onDeleteDismiss,
            onEditNotes = viewModel::onEditNotes,
            onNotesDraftChange = viewModel::onNotesDraftChange,
            onNotesSave = viewModel::onNotesSave,
            onNotesDismiss = viewModel::onNotesDismiss,
            onTabSelected = viewModel::onTabSelected,
            matchups = MatchupListActions(
                onQueryChange = viewModel::onMatchupQueryChange,
                onAdd = { onOpenMatchup(deckId, null) },
                onOpen = { matchupId -> onOpenMatchup(deckId, matchupId) },
                onCopy = { matchup ->
                    val name = resources.getString(R.string.matchups_copy_name, matchup.plan.matchup.opponentName)
                    viewModel.onCopyMatchup(matchup, name)
                },
                onDelete = viewModel::onDeleteMatchupRequest,
            ),
            onDeleteMatchupConfirm = viewModel::onDeleteMatchupConfirm,
            onDeleteMatchupDismiss = viewModel::onDeleteMatchupDismiss,
            onCardClick = { cardId -> onOpenCard(deckId, cardId) },
            onGeneratePlans = { onOpenAssistant(deckId) },
            onActionErrorShown = viewModel::onActionErrorShown,
        ),
        // Created only when the tab is opened, so combos are searched only then.
        combosTab = { CombosPanel(onComboClick = onOpenCombo) },
    )
}

@Composable
fun DeckDetailsContent(
    state: DeckDetailsUiState,
    actions: DeckDetailsActions,
    combosTab: @Composable () -> Unit = {},
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val errorMessage = state.actionError?.let { stringResource(it.messageRes()) }
    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            snackbarHostState.showSnackbar(errorMessage)
            actions.onActionErrorShown()
        }
    }
    val details = (state.content as? UiState.Success)?.data
    ScreenScaffold(
        title = details?.deck?.name ?: stringResource(R.string.deck_details_title),
        onNavigateBack = actions.onNavigateBack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        actions = { if (details != null) TopBarActions(details.deck, actions) },
    ) { padding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(padding)
        UiStateContent(state = state.content, modifier = contentModifier, onRetry = actions.onRetry) { content ->
            Column(modifier = contentModifier) {
                DeckTabs(state.tab, content.matchups.size, actions.onTabSelected)
                // Separate list states: each tab keeps its own scroll position.
                val cardsListState = rememberLazyListState()
                val matchupsListState = rememberLazyListState()
                when (state.tab) {
                    DeckDetailsTab.CARDS -> LazyColumn(
                        Modifier
                            .fillMaxSize()
                            .testTag(DeckDetailsTestTags.CARD_LIST),
                        state = cardsListState,
                    ) {
                        deckHeader(content.deck, content.faceCards)
                        if (content.deck.isActive) generatePlansButton(actions.onGeneratePlans)
                        notesSection(content.deck, actions)
                        cardSections(content.boards, actions)
                    }
                    DeckDetailsTab.MATCHUPS -> LazyColumn(Modifier.fillMaxSize(), state = matchupsListState) {
                        generatePlansButton(actions.onGeneratePlans)
                        matchupList(
                            state.visibleMatchups,
                            content.matchups.size,
                            state.matchupQuery,
                            actions.matchups,
                            content.aiMatchups,
                        )
                    }
                    DeckDetailsTab.COMBOS -> combosTab()
                }
            }
        }
    }

    state.notesDraft?.let { draft ->
        AlertDialog(
            onDismissRequest = actions.onNotesDismiss,
            title = { Text(stringResource(R.string.deck_details_notes)) },
            text = {
                OutlinedTextField(
                    value = draft.text,
                    onValueChange = actions.onNotesDraftChange,
                    minLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(DeckDetailsTestTags.NOTES_FIELD),
                )
            },
            confirmButton = { TextButton(onClick = actions.onNotesSave) { Text(stringResource(R.string.action_save)) } },
            dismissButton = { TextButton(onClick = actions.onNotesDismiss) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    state.matchupPendingDeletion?.let { matchup ->
        AlertDialog(
            onDismissRequest = actions.onDeleteMatchupDismiss,
            title = { Text(stringResource(R.string.matchup_delete_title)) },
            text = { Text(stringResource(R.string.matchup_delete_message, matchup.plan.matchup.opponentName)) },
            confirmButton = {
                TextButton(onClick = actions.onDeleteMatchupConfirm) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = actions.onDeleteMatchupDismiss) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    if (state.isConfirmingDelete && details != null) {
        AlertDialog(
            onDismissRequest = actions.onDeleteDismiss,
            title = { Text(stringResource(R.string.deck_delete_title)) },
            text = { Text(stringResource(R.string.deck_delete_message, details.deck.name)) },
            confirmButton = { TextButton(onClick = actions.onDeleteConfirm) { Text(stringResource(R.string.action_delete)) } },
            dismissButton = { TextButton(onClick = actions.onDeleteDismiss) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeckTabs(selected: DeckDetailsTab, matchupCount: Int, onSelected: (DeckDetailsTab) -> Unit) {
    PrimaryTabRow(selectedTabIndex = selected.ordinal) {
        DeckDetailsTab.entries.forEach { tab ->
            Tab(
                selected = tab == selected,
                onClick = { onSelected(tab) },
                text = {
                    Text(
                        when (tab) {
                            DeckDetailsTab.CARDS -> stringResource(R.string.deck_details_tab_cards)
                            DeckDetailsTab.MATCHUPS -> stringResource(R.string.deck_details_tab_matchups, matchupCount)
                            DeckDetailsTab.COMBOS -> stringResource(R.string.deck_details_tab_combos)
                        },
                    )
                },
                modifier = Modifier.testTag(DeckDetailsTestTags.tab(tab)),
            )
        }
    }
}

@Composable
private fun TopBarActions(deck: Deck, actions: DeckDetailsActions) {
    IconButton(
        onClick = actions.onSetActive,
        enabled = !deck.isActive,
        modifier = Modifier.testTag(DeckDetailsTestTags.MAKE_ACTIVE),
    ) {
        Icon(
            Icons.Filled.Star,
            contentDescription = stringResource(if (deck.isActive) R.string.deck_active else R.string.deck_action_make_active),
            // The core icon set has no outlined star: an inactive deck shows a faded one.
            tint = if (deck.isActive) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
            },
        )
    }
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, modifier = Modifier.testTag(DeckDetailsTestTags.MENU)) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.action_more))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.deck_action_reimport)) },
                onClick = { expanded = false; actions.onReimport() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_delete)) },
                onClick = { expanded = false; actions.onDeleteRequest() },
            )
        }
    }
}

private fun LazyListScope.deckHeader(deck: Deck, faceCards: List<DeckFaceCard>) {
    item(key = "header") {
        val uriHandler = LocalUriHandler.current
        ListItem(
            leadingContent = { DeckFaceImage(faceCards, deck.name, width = 56.dp) },
            headlineContent = {
                Text(
                    stringResource(
                        R.string.deck_details_format_and_source,
                        stringResource(deck.format.labelRes()),
                        stringResource(deck.source.type.labelRes()),
                    ),
                )
            },
            supportingContent = {
                val updated = stringResource(R.string.deck_details_updated, deck.updatedAt.formatAsLocalDate())
                val author = deck.source.author?.let { stringResource(R.string.deck_details_author, it) }
                Text(listOfNotNull(author, updated).joinToString("\n"))
            },
            trailingContent = if (deck.isActive) {
                { ActiveBadge() }
            } else {
                null
            },
        )
        deck.source.externalUrl?.let { url ->
            TextButton(onClick = { uriHandler.openUri(url) }, modifier = Modifier.padding(horizontal = Spacing.s)) {
                Text(stringResource(R.string.deck_details_open_source))
            }
        }
        deck.description?.let {
            ManaText(
                it,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = Spacing.m),
            )
        }
    }
}

/** Entry point of the AI Sideboard Assistant. */
private fun LazyListScope.generatePlansButton(onClick: () -> Unit) {
    item(key = "generate_plans") {
        Button(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.m, vertical = Spacing.xs)
                .testTag(DeckDetailsTestTags.GENERATE_PLANS),
        ) { Text(stringResource(R.string.ai_generate_plans)) }
    }
}

private fun LazyListScope.notesSection(deck: Deck, actions: DeckDetailsActions) {
    item(key = "notes") {
        ListItem(
            headlineContent = { Text(stringResource(R.string.deck_details_notes)) },
            supportingContent = { ManaText(deck.notes ?: stringResource(R.string.deck_details_no_notes)) },
            trailingContent = {
                IconButton(onClick = actions.onEditNotes, modifier = Modifier.testTag(DeckDetailsTestTags.EDIT_NOTES)) {
                    Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.deck_details_edit_notes))
                }
            },
        )
    }
}

private fun LazyListScope.cardSections(boards: List<BoardSection>, actions: DeckDetailsActions) {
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
        section.groups.forEach { group ->
            item(key = "type_${section.board}_${group.category}") {
                Text(
                    stringResource(
                        R.string.deck_details_section_with_count,
                        stringResource(group.category.labelRes()),
                        group.totalQuantity,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(horizontal = Spacing.m, vertical = Spacing.xs)
                        .testTag(DeckDetailsTestTags.type(section.board, group.category)),
                )
            }
            items(group.cards, key = { "card_${section.board}_${it.card.id}" }) { deckCard ->
                CardListItem(
                    cardName = deckCard.card.name,
                    imageUrls = rememberCardImageUrls(deckCard.card.name, deckCard.printing),
                    headline = stringResource(
                        R.string.deck_details_card_line,
                        deckCard.quantity,
                        deckCard.card.name,
                    ),
                    modifier = Modifier
                        .clickable { actions.onCardClick(deckCard.card.id) }
                        .testTag(DeckDetailsTestTags.card(section.board, deckCard.card.id)),
                )
            }
        }
    }
}

@Composable
internal fun printingLabel(printing: CardPrinting): String? {
    val set = printing.setCode ?: return null
    val setAndNumber = printing.collectorNumber?.let { stringResource(R.string.printing_set_and_number, set, it) } ?: set
    val finish = printing.finish?.takeIf { it != CardFinish.NONFOIL }?.let { stringResource(it.labelRes()) }
    return listOfNotNull(setAndNumber, finish).joinToString(" · ")
}

@Preview(showBackground = true)
@Composable
private fun DeckDetailsPreview() {
    val now = Instant.now()
    val details = DeckDetails(
        deck = Deck(1, "Preview deck", DeckFormat.MODERN, isActive = true, createdAt = now, updatedAt = now),
        boards = listOf(
            BoardSection(
                DeckBoard.MAIN,
                listOf(DeckCard(Card(1, "Lightning Bolt"), 4, DeckBoard.MAIN, CardPrinting(setCode = "2XM", collectorNumber = "129"))),
            ),
        ),
        matchups = emptyList(),
    )
    ComboBreakerTheme {
        DeckDetailsContent(DeckDetailsUiState(content = UiState.Success(details)), DeckDetailsActions())
    }
}
