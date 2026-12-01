package ru.nyxsed.combobreaker.feature.decks.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.CardListItem
import ru.nyxsed.combobreaker.core.designsystem.component.DestructiveButton
import ru.nyxsed.combobreaker.core.designsystem.component.ErrorState
import ru.nyxsed.combobreaker.core.designsystem.component.LoadingState
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.SectionHeader
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedIconButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedSegmentedControl
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedSwitch
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedTextField
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens
import ru.nyxsed.combobreaker.core.domain.integration.ScryfallCard
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.Legality
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.core.ui.message
import ru.nyxsed.combobreaker.core.ui.messageRes
import ru.nyxsed.combobreaker.core.ui.rememberCardImageUrls
import ru.nyxsed.combobreaker.feature.decks.validation.DeckIssue
import ru.nyxsed.combobreaker.feature.decks.validation.ValidationBadge
import ru.nyxsed.combobreaker.feature.decks.validation.ValidationDialog
import ru.nyxsed.combobreaker.feature.decks.validation.text

object DeckEditorTestTags {
    const val SAVE = "deck_editor_save"
    const val SEARCH_FIELD = "deck_editor_search"
    fun tab(tab: EditorTab) = "deck_editor_tab_$tab"
    fun entry(key: String) = "deck_editor_entry_$key"
    fun result(name: String) = "deck_editor_result_$name"
}

@Composable
fun DeckEditorScreen(
    onNavigateBack: () -> Unit,
    viewModel: DeckEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.isSaved) {
        if (state.isSaved) onNavigateBack()
    }
    val onBack = { if (viewModel.onBackRequest()) onNavigateBack() }
    BackHandler(enabled = state.isDirty, onBack = onBack)
    DeckEditorContent(
        state = state,
        actions = DeckEditorActions(
            onBack = onBack,
            onRetry = viewModel::onRetry,
            onTabSelected = viewModel::onTabSelected,
            onQuantityChange = viewModel::onQuantityChange,
            onRemove = viewModel::onRemove,
            onMove = viewModel::onMove,
            onAdd = viewModel::onAdd,
            onQueryChange = viewModel::onQueryChange,
            onSearchNow = viewModel::onSearchNow,
            onOnlyLegalChange = viewModel::onOnlyLegalChange,
            onTargetBoardChange = viewModel::onTargetBoardChange,
            onLoadMore = viewModel::onLoadMore,
            onSave = viewModel::onSaveRequest,
            onSaveConfirm = viewModel::onSaveConfirm,
            onSaveDismiss = viewModel::onSaveDismiss,
            onSaveErrorShown = viewModel::onSaveErrorShown,
            onDiscardConfirm = onNavigateBack,
            onDiscardDismiss = viewModel::onDiscardDismiss,
        ),
    )
}

data class DeckEditorActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onTabSelected: (EditorTab) -> Unit = {},
    val onQuantityChange: (key: String, delta: Int) -> Unit = { _, _ -> },
    val onRemove: (key: String) -> Unit = {},
    val onMove: (key: String, board: DeckBoard) -> Unit = { _, _ -> },
    val onAdd: (ScryfallCard) -> Unit = {},
    val onQueryChange: (String) -> Unit = {},
    val onSearchNow: () -> Unit = {},
    val onOnlyLegalChange: (Boolean) -> Unit = {},
    val onTargetBoardChange: (DeckBoard) -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onSaveConfirm: () -> Unit = {},
    val onSaveDismiss: () -> Unit = {},
    val onSaveErrorShown: () -> Unit = {},
    val onDiscardConfirm: () -> Unit = {},
    val onDiscardDismiss: () -> Unit = {},
)

@Composable
fun DeckEditorContent(state: DeckEditorUiState, actions: DeckEditorActions) {
    val snackbarHostState = remember { SnackbarHostState() }
    val saveError = state.saveError?.let { stringResource(it.messageRes()) }
    LaunchedEffect(saveError) {
        if (saveError != null) {
            snackbarHostState.showSnackbar(saveError)
            actions.onSaveErrorShown()
        }
    }
    var isValidationOpen by rememberSaveable { mutableStateOf(false) }
    ScreenScaffold(
        title = stringResource(R.string.editor_title, state.deckName),
        onNavigateBack = actions.onBack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        actions = {
            TertiaryButton(
                onClick = actions.onSave,
                enabled = state.isDirty && !state.isSaving,
                modifier = Modifier.testTag(DeckEditorTestTags.SAVE),
            ) {
                if (state.isSaving) {
                    CircularProgressIndicator(modifier = Modifier.padding(horizontal = Spacing.s), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(R.string.action_save))
                }
            }
        },
    ) { padding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(padding)
        when {
            state.isLoading -> LoadingState(modifier)
            state.loadError != null -> ErrorState(stringResource(state.loadError.messageRes()), modifier, actions.onRetry)
            else -> Column(modifier.imePadding(), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Column(
                    Modifier.padding(horizontal = Spacing.m).padding(top = Spacing.s),
                    verticalArrangement = Arrangement.spacedBy(Spacing.s),
                ) {
                    ThemedSegmentedControl(
                        options = EditorTab.entries,
                        selected = state.tab,
                        label = {
                            if (it == EditorTab.DECK) {
                                stringResource(R.string.editor_tab_deck, state.entries.sumOf { e -> e.quantity })
                            } else {
                                stringResource(R.string.editor_tab_search)
                            }
                        },
                        onSelected = actions.onTabSelected,
                        testTag = { DeckEditorTestTags.tab(it) },
                    )
                    ValidationBadge(state.validation, onClick = { isValidationOpen = true }, alwaysShown = true)
                }
                when (state.tab) {
                    EditorTab.DECK -> DeckTab(state, actions)
                    EditorTab.SEARCH -> SearchTab(state, actions)
                }
            }
        }
    }

    if (isValidationOpen) {
        ValidationDialog(state.validation, onDismiss = { isValidationOpen = false })
    }
    if (state.isConfirmingSave) {
        AlertDialog(
            onDismissRequest = actions.onSaveDismiss,
            title = { Text(stringResource(R.string.editor_save_errors_title)) },
            text = { Text(stringResource(R.string.editor_save_errors_message, state.validation.errors.size)) },
            confirmButton = { TertiaryButton(onClick = actions.onSaveConfirm) { Text(stringResource(R.string.editor_save_anyway)) } },
            dismissButton = { TertiaryButton(onClick = actions.onSaveDismiss) { Text(stringResource(R.string.editor_keep_editing)) } },
        )
    }
    if (state.isConfirmingDiscard) {
        AlertDialog(
            onDismissRequest = actions.onDiscardDismiss,
            title = { Text(stringResource(R.string.editor_discard_title)) },
            text = { Text(stringResource(R.string.editor_discard_message)) },
            confirmButton = { DestructiveButton(onClick = actions.onDiscardConfirm) { Text(stringResource(R.string.editor_discard)) } },
            dismissButton = { TertiaryButton(onClick = actions.onDiscardDismiss) { Text(stringResource(R.string.editor_keep_editing)) } },
        )
    }
}

@Composable
private fun DeckTab(state: DeckEditorUiState, actions: DeckEditorActions) {
    if (state.entries.isEmpty()) {
        Text(
            stringResource(R.string.editor_empty),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(Spacing.m),
        )
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        EDITABLE_BOARDS.forEach { board ->
            val entries = state.entries.filter { it.board == board }
            if (entries.isEmpty()) return@forEach
            item(key = "board_$board") {
                SectionHeader(
                    stringResource(R.string.deck_details_section_with_count, stringResource(board.labelRes()), entries.sumOf { it.quantity }),
                )
            }
            items(entries, key = { it.key }) { entry ->
                EntryRow(entry, state, actions)
            }
        }
    }
}

@Composable
private fun EntryRow(entry: EditorEntry, state: DeckEditorUiState, actions: DeckEditorActions) {
    val issues = state.validation.issuesOf(entry.card.name)
    CardListItem(
        cardName = entry.card.name,
        imageUrls = rememberCardImageUrls(entry.card.name, entry.printing),
        headline = entry.card.name,
        manaCost = entry.card.manaCost,
        modifier = Modifier.testTag(DeckEditorTestTags.entry(entry.key)),
        supportingContent = if (issues.isEmpty()) {
            null
        } else {
            { IssueLines(issues) }
        },
        trailingContent = {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                ThemedIconButton(onClick = { actions.onQuantityChange(entry.key, -1) }) {
                    Text("−", style = MaterialTheme.typography.titleLarge)
                }
                Text(entry.quantity.toString(), style = MaterialTheme.typography.titleMedium)
                ThemedIconButton(onClick = { actions.onQuantityChange(entry.key, 1) }) {
                    Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.editor_more_copies))
                }
                EntryMenu(entry, state, actions)
            }
        },
    )
}

@Composable
private fun EntryMenu(entry: EditorEntry, state: DeckEditorUiState, actions: DeckEditorActions) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        ThemedIconButton(onClick = { expanded = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.action_more))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            state.boardOptions.filter { it != entry.board }.forEach { board ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.editor_move_to, stringResource(board.labelRes()))) },
                    onClick = { expanded = false; actions.onMove(entry.key, board) },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_delete)) },
                onClick = { expanded = false; actions.onRemove(entry.key) },
            )
        }
    }
}

/** What is wrong with a card, in the color of an error; the details are in the validation. */
@Composable
private fun IssueLines(issues: List<DeckIssue>) {
    issues.forEach { issue ->
        Text(issue.text(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.tokens.colors.error)
    }
}

@Composable
private fun SearchTab(state: DeckEditorUiState, actions: DeckEditorActions) {
    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "controls") {
            Column(
                Modifier.padding(horizontal = Spacing.m),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                ThemedTextField(
                    value = state.query,
                    onValueChange = actions.onQueryChange,
                    label = { Text(stringResource(R.string.editor_search_label)) },
                    placeholder = { Text(stringResource(R.string.editor_search_placeholder)) },
                    supportingText = { Text(stringResource(R.string.editor_search_hint)) },
                    singleLine = true,
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            ThemedIconButton(onClick = { actions.onQueryChange("") }) {
                                Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.action_clear))
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { actions.onSearchNow() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(DeckEditorTestTags.SEARCH_FIELD),
                )
                Row(
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                ) {
                    ThemedSwitch(checked = state.onlyLegal, onCheckedChange = actions.onOnlyLegalChange)
                    Text(
                        stringResource(R.string.editor_only_legal, stringResource(state.format.labelRes())),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(stringResource(R.string.editor_add_to), style = MaterialTheme.typography.labelMedium)
                ThemedSegmentedControl(
                    options = state.boardOptions,
                    selected = state.targetBoard,
                    label = { stringResource(it.labelRes()) },
                    onSelected = actions.onTargetBoardChange,
                )
            }
        }
        when (val search = state.search) {
            EditorSearch.Idle -> Unit
            EditorSearch.Loading -> item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(Spacing.l), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            EditorSearch.NothingFound -> item(key = "nothing") {
                Text(
                    stringResource(R.string.editor_nothing_found),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(Spacing.m),
                )
            }
            is EditorSearch.Failed -> item(key = "failed") {
                Text(
                    search.error.message(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.tokens.colors.error,
                    modifier = Modifier.padding(Spacing.m),
                )
            }
            is EditorSearch.Results -> {
                item(key = "total") {
                    Text(
                        stringResource(R.string.editor_results, search.total),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.tokens.colors.textSecondary,
                        modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
                    )
                }
                items(search.cards, key = { it.id }) { card -> ResultRow(card, state, actions) }
                if (search.hasMore) {
                    item(key = "more") {
                        Box(Modifier.fillMaxWidth().padding(Spacing.s), contentAlignment = androidx.compose.ui.Alignment.Center) {
                            if (search.isLoadingMore) {
                                CircularProgressIndicator()
                            } else {
                                TertiaryButton(onClick = actions.onLoadMore) { Text(stringResource(R.string.editor_load_more)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultRow(card: ScryfallCard, state: DeckEditorUiState, actions: DeckEditorActions) {
    val legality = card.data.legalities[state.format]
    val inDeck = state.quantityOf(card)
    CardListItem(
        cardName = card.name,
        imageUrls = rememberCardImageUrls(card.name, card.printing),
        headline = card.name,
        manaCost = card.data.manaCost,
        modifier = Modifier.testTag(DeckEditorTestTags.result(card.name)),
        supportingContent = {
            card.data.typeLine?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            if (legality != null && legality != Legality.LEGAL) {
                Text(
                    stringResource(legality.labelRes()),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (legality.isPlayable) MaterialTheme.tokens.colors.textSecondary else MaterialTheme.tokens.colors.error,
                )
            }
            if (inDeck > 0) {
                Text(stringResource(R.string.editor_in_deck, inDeck), style = MaterialTheme.typography.bodySmall)
            }
        },
        trailingContent = {
            ThemedIconButton(onClick = { actions.onAdd(card) }) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.editor_add))
            }
        },
    )
}

private fun Legality.labelRes(): Int = when (this) {
    Legality.LEGAL -> R.string.legality_legal
    Legality.RESTRICTED -> R.string.legality_restricted
    Legality.BANNED -> R.string.legality_banned
    Legality.NOT_LEGAL -> R.string.legality_not_legal
}
