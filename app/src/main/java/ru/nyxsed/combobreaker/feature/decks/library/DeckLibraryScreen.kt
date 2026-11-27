package ru.nyxsed.combobreaker.feature.decks.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.EmptyState
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.StatusBadge
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSummary
import ru.nyxsed.combobreaker.core.ui.DeckFaceImage
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.UiStateContent
import ru.nyxsed.combobreaker.core.ui.formatAsLocalDate
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.core.ui.messageRes
import java.time.Instant

object DeckLibraryTestTags {
    const val ADD_DECK = "deck_library_add"
    const val SEARCH = "deck_library_search"
    fun deckItem(deckId: Long) = "deck_item_$deckId"
    fun deckMenu(deckId: Long) = "deck_menu_$deckId"
}

@Composable
fun DeckLibraryScreen(
    onDeckClick: (deckId: Long) -> Unit,
    onAddDeck: () -> Unit,
    onReimport: (deckId: Long) -> Unit,
    viewModel: DeckLibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    DeckLibraryContent(
        state = state,
        actions = DeckLibraryActions(
            onDeckClick = onDeckClick,
            onAddDeck = onAddDeck,
            onReimport = onReimport,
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
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = actions.onAddDeck,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.deck_library_add)) },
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
                TextButton(onClick = actions.onDeleteConfirm) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = actions.onDeleteDismiss) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}


@Composable
private fun SearchAndFilters(state: DeckLibraryUiState, formats: List<DeckFormat>, actions: DeckLibraryActions) {
    OutlinedTextField(
        value = state.query,
        onValueChange = actions.onQueryChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.m)
            .testTag(DeckLibraryTestTags.SEARCH),
        singleLine = true,
        placeholder = { Text(stringResource(R.string.deck_library_search)) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (state.query.isNotEmpty()) {
                IconButton(onClick = { actions.onQueryChange("") }) {
                    Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.deck_library_clear_search))
                }
            }
        },
    )
    if (formats.size > 1) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = Spacing.m, vertical = Spacing.s),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            item {
                FilterChip(
                    selected = state.formatFilter == null,
                    onClick = { actions.onFormatFilterChange(null) },
                    label = { Text(stringResource(R.string.deck_library_all_formats)) },
                )
            }
            items(formats) { format ->
                FilterChip(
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
    val deck = summary.deck
    ElevatedCard(
        onClick = { actions.onDeckClick(deck.id) },
        modifier = Modifier
            .fillMaxWidth()
            .testTag(DeckLibraryTestTags.deckItem(deck.id)),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            DeckFaceImage(
                faces = summary.faceCards,
                deckName = deck.name,
                width = 64.dp,
                modifier = Modifier.padding(start = Spacing.m, top = Spacing.m, bottom = Spacing.m),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = Spacing.m, top = Spacing.m, bottom = Spacing.m),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    Text(
                        deck.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (deck.isActive) ActiveBadge()
                }
                Text(
                    stringResource(
                        R.string.deck_library_counts,
                        stringResource(deck.format.labelRes()),
                        pluralStringResource(R.plurals.cards_count, summary.deckCardCount, summary.deckCardCount),
                        summary.sideboardCardCount,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (summary.commanderNames.isNotEmpty()) {
                    Text(
                        stringResource(R.string.deck_library_commanders, summary.commanderNames.joinToString(", ")),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Text(
                    stringResource(
                        R.string.deck_library_source_and_date,
                        stringResource(deck.source.type.labelRes()),
                        deck.updatedAt.formatAsLocalDate(),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            DeckMenu(summary, actions)
        }
    }
}

@Composable
fun ActiveBadge(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Filled.Star,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        StatusBadge(text = stringResource(R.string.deck_active))
    }
}

@Composable
private fun DeckMenu(summary: DeckSummary, actions: DeckLibraryActions) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val deckId = summary.deck.id
    Box {
        IconButton(onClick = { expanded = true }, modifier = Modifier.testTag(DeckLibraryTestTags.deckMenu(deckId))) {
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
