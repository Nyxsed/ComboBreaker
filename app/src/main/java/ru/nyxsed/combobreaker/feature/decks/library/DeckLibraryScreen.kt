package ru.nyxsed.combobreaker.feature.decks.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.Instant
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.DestructiveButton
import ru.nyxsed.combobreaker.core.designsystem.component.EmptyState
import ru.nyxsed.combobreaker.core.designsystem.component.PrimaryFloatingButton
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedFilterChip
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedIconButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedSearchField
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSummary
import ru.nyxsed.combobreaker.core.ui.DeckTile
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.UiStateContent
import ru.nyxsed.combobreaker.core.ui.clipboardText
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.core.ui.messageRes

object DeckLibraryTestTags {
    const val ADD_DECK = "deck_library_add"
    const val SEARCH = "deck_library_search"
    const val METAGAME = "deck_library_metagame"
    const val SETTINGS = "deck_library_settings"
    fun deckItem(deckId: Long) = "deck_item_$deckId"
    fun deckMenu(deckId: Long) = "deck_menu_$deckId"
    fun deckActivate(deckId: Long) = "deck_activate_$deckId"
}

@Composable
fun DeckLibraryScreen(
    onDeckClick: (deckId: Long) -> Unit,
    onAddDeck: (clipboardLink: String?) -> Unit,
    onReimport: (deckId: Long) -> Unit,
    onOpenMetagame: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: DeckLibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(state.addDeck) {
        state.addDeck?.let { request ->
            viewModel.onAddDeckHandled()
            onAddDeck(request.clipboardLink)
        }
    }
    DeckLibraryContent(
        state = state,
        actions = DeckLibraryActions(
            onDeckClick = onDeckClick,
            onAddDeck = { viewModel.onAddDeck(context.clipboardText()) },
            onReimport = onReimport,
            onOpenMetagame = onOpenMetagame,
            onOpenSettings = onOpenSettings,
            onQueryChange = viewModel::onQueryChange,
            onFormatFilterChange = viewModel::onFormatFilterChange,
            onSetActive = viewModel::onSetActive,
            onDeleteRequest = viewModel::onDeleteRequest,
            onDeleteConfirm = viewModel::onDeleteConfirm,
            onDeleteDismiss = viewModel::onDeleteDismiss,
            onActionErrorShown = viewModel::onActionErrorShown,
            onRetry = viewModel::onRetry,
        ),
    )
}

data class DeckLibraryActions(
    val onDeckClick: (Long) -> Unit = {},
    val onAddDeck: () -> Unit = {},
    val onReimport: (Long) -> Unit = {},
    val onOpenMetagame: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onQueryChange: (String) -> Unit = {},
    val onFormatFilterChange: (DeckFormat?) -> Unit = {},
    val onSetActive: (Long) -> Unit = {},
    val onDeleteRequest: (DeckSummary) -> Unit = {},
    val onDeleteConfirm: () -> Unit = {},
    val onDeleteDismiss: () -> Unit = {},
    val onActionErrorShown: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

@Composable
fun DeckLibraryContent(state: DeckLibraryUiState, actions: DeckLibraryActions) {
    val snackbarHostState = remember { SnackbarHostState() }
    val errorMessage = state.actionError?.let { stringResource(it.messageRes()) }
    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            snackbarHostState.showSnackbar(errorMessage)
            actions.onActionErrorShown()
        }
    }

    ScreenScaffold(
        title = stringResource(R.string.deck_library_title),
        actions = {
            ThemedIconButton(
                onClick = actions.onOpenMetagame,
                modifier = Modifier.testTag(DeckLibraryTestTags.METAGAME),
            ) {
                Icon(painterResource(R.drawable.ic_metagame), stringResource(R.string.metagame_title))
            }
            ThemedIconButton(
                onClick = actions.onOpenSettings,
                modifier = Modifier.testTag(DeckLibraryTestTags.SETTINGS),
            ) {
                Icon(Icons.Filled.Settings, stringResource(R.string.settings_title))
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            PrimaryFloatingButton(
                onClick = actions.onAddDeck,
                text = stringResource(R.string.deck_library_add),
                icon = Icons.Filled.Add,
                modifier = Modifier.testTag(DeckLibraryTestTags.ADD_DECK),
            )
        },
    ) { padding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(padding)
        UiStateContent(
            state = state.content,
            modifier = contentModifier,
            onRetry = actions.onRetry,
            empty = {
                EmptyState(
                    title = stringResource(R.string.deck_library_empty_title),
                    message = stringResource(R.string.deck_library_empty_message),
                    icon = Icons.AutoMirrored.Filled.List,
                    modifier = contentModifier,
                )
            },
        ) { content ->
            Column(contentModifier) {
                SearchAndFilters(state, content.availableFormats, actions)
                if (content.decks.isEmpty()) {
                    EmptyState(title = "", message = stringResource(R.string.deck_library_no_matches))
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = Spacing.m, end = Spacing.m, bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(Spacing.s),
                    ) {
                        items(content.decks, key = { it.deck.id }) { summary ->
                            DeckSummaryCard(summary, actions)
                        }
                    }
                }
            }
        }
    }

    state.deckPendingDeletion?.let { pending ->
        AlertDialog(
            onDismissRequest = actions.onDeleteDismiss,
            title = { Text(stringResource(R.string.deck_delete_title)) },
            text = { Text(stringResource(R.string.deck_delete_message, pending.deck.name)) },
            confirmButton = {
                DestructiveButton(onClick = actions.onDeleteConfirm) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TertiaryButton(onClick = actions.onDeleteDismiss) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}


@Composable
private fun SearchAndFilters(state: DeckLibraryUiState, formats: List<DeckFormat>, actions: DeckLibraryActions) {
    ThemedSearchField(
        query = state.query,
        onQueryChange = actions.onQueryChange,
        placeholder = stringResource(R.string.deck_library_search),
        clearDescription = stringResource(R.string.deck_library_clear_search),
        modifier = Modifier
            .padding(horizontal = Spacing.m)
            .padding(top = Spacing.xs)
            .testTag(DeckLibraryTestTags.SEARCH),
    )
    if (formats.size > 1) {
        LazyRow(
            // A chip's touch target already leaves room above and below it.
            contentPadding = PaddingValues(horizontal = Spacing.m),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            item {
                ThemedFilterChip(
                    selected = state.formatFilter == null,
                    onClick = { actions.onFormatFilterChange(null) },
                    label = { Text(stringResource(R.string.deck_library_all_formats)) },
                )
            }
            items(formats) { format ->
                ThemedFilterChip(
                    selected = state.formatFilter == format,
                    onClick = { actions.onFormatFilterChange(if (state.formatFilter == format) null else format) },
                    label = { Text(stringResource(format.labelRes())) },
                )
            }
        }
    } else {
        Box(Modifier.padding(top = Spacing.s))
    }
}

@Composable
private fun DeckSummaryCard(summary: DeckSummary, actions: DeckLibraryActions) {
    val deckId = summary.deck.id
    DeckTile(
        summary = summary,
        onClick = { actions.onDeckClick(deckId) },
        modifier = Modifier.testTag(DeckLibraryTestTags.deckItem(deckId)),
    ) {
        DeckMenu(summary, actions)
        // The quick way to start playing with another deck.
        if (!summary.deck.isActive) {
            ThemedIconButton(
                onClick = { actions.onSetActive(deckId) },
                modifier = Modifier.testTag(DeckLibraryTestTags.deckActivate(deckId)),
            ) {
                Icon(
                    Icons.Filled.Star,
                    contentDescription = stringResource(R.string.deck_action_make_active),
                    tint = MaterialTheme.tokens.colors.textDisabled,
                )
            }
        }
    }
}

@Composable
private fun DeckMenu(summary: DeckSummary, actions: DeckLibraryActions) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val deckId = summary.deck.id
    Box {
        ThemedIconButton(onClick = { expanded = true }, modifier = Modifier.testTag(DeckLibraryTestTags.deckMenu(deckId))) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.action_more))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.deck_action_open)) },
                onClick = { expanded = false; actions.onDeckClick(deckId) },
            )
            if (!summary.deck.isActive) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.deck_action_make_active)) },
                    onClick = { expanded = false; actions.onSetActive(deckId) },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.deck_action_reimport)) },
                onClick = { expanded = false; actions.onReimport(deckId) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_delete)) },
                onClick = { expanded = false; actions.onDeleteRequest(summary) },
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun DeckLibraryPreview() {
    val now = Instant.now()
    val decks = listOf(
        DeckSummary(
            Deck(1, "Atraxa Superfriends", DeckFormat.COMMANDER, isActive = true, createdAt = now, updatedAt = now),
            deckCardCount = 100,
            sideboardCardCount = 0,
            commanderNames = listOf("Atraxa, Praetors' Voice"),
        ),
        DeckSummary(Deck(2, "Izzet Murktide", DeckFormat.MODERN, createdAt = now, updatedAt = now), 60, 15, emptyList()),
    )
    ComboBreakerTheme {
        DeckLibraryContent(
            state = DeckLibraryUiState(
                content = UiState.Success(DeckLibraryContent(decks, listOf(DeckFormat.MODERN, DeckFormat.COMMANDER))),
            ),
            actions = DeckLibraryActions(),
        )
    }
}
