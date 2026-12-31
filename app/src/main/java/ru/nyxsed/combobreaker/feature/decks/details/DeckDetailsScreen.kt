package ru.nyxsed.combobreaker.feature.decks.details

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.Instant
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.AiJobRow
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.ArtBackdrop
import ru.nyxsed.combobreaker.core.designsystem.component.CardListItem
import ru.nyxsed.combobreaker.core.designsystem.component.DestructiveButton
import ru.nyxsed.combobreaker.core.designsystem.component.PrimaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.PrimaryFloatingButton
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.SectionHeader
import ru.nyxsed.combobreaker.core.designsystem.component.SparklesIcon
import ru.nyxsed.combobreaker.core.designsystem.component.TabPager
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedIconButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedTabRow
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedTextField
import ru.nyxsed.combobreaker.core.designsystem.component.rememberTabPagerState
import ru.nyxsed.combobreaker.core.designsystem.component.tabPosition
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens
import ru.nyxsed.combobreaker.core.domain.deck.CardTypeCategory
import ru.nyxsed.combobreaker.core.domain.matchup.SideboardUsage
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.CardFinish
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.feature.decks.diff.DeckDiffDialog
import ru.nyxsed.combobreaker.feature.decks.validation.ValidationDialog
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.UiStateContent
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.core.ui.mana.ManaText
import ru.nyxsed.combobreaker.core.ui.UndoDeletionEffect
import ru.nyxsed.combobreaker.core.ui.messageRes
import ru.nyxsed.combobreaker.core.ui.rememberCardImageUrls
import ru.nyxsed.combobreaker.feature.cardfinder.CardFinderPanel
import ru.nyxsed.combobreaker.feature.cardfinder.CardFinderViewMode
import ru.nyxsed.combobreaker.feature.cardfinder.rememberCardFinderListStates
import ru.nyxsed.combobreaker.feature.combos.list.CombosPanel
import ru.nyxsed.combobreaker.feature.deckcoach.presentation.screens.CoachPanel
import ru.nyxsed.combobreaker.feature.matchups.list.MatchupControlGap
import ru.nyxsed.combobreaker.feature.matchups.list.MatchupControlHeight
import ru.nyxsed.combobreaker.feature.matchups.list.MatchupListActions
import ru.nyxsed.combobreaker.feature.matchups.list.matchupList

object DeckDetailsTestTags {
    const val MENU = "deck_details_menu"
    const val EDIT = "deck_details_edit"
    const val CARD_LIST = "deck_details_cards"
    const val HERO = "deck_details_hero"
    const val FACE = "deck_details_face"
    const val FACE_LIST = "deck_face_list"
    const val FACE_AUTO = "deck_face_auto"
    const val PLAY = "deck_details_play"
    const val GENERATE_PLANS = "deck_details_generate_plans"
    const val NOTES_FIELD = "deck_details_notes_field"
    fun tab(tab: DeckDetailsTab) = "deck_details_tab_$tab"
    fun card(board: DeckBoard, cardId: Long) = "deck_card_${board}_$cardId"
    fun sideboardUsage(cardId: Long) = "deck_sideboard_usage_$cardId"
    fun type(board: DeckBoard, category: CardTypeCategory) = "deck_type_${board}_$category"
    fun faceCardOption(cardId: Long) = "deck_face_option_$cardId"
}

data class DeckDetailsActions(
    val onNavigateBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onReimport: () -> Unit = {},
    val onDeleteRequest: () -> Unit = {},
    val onDeleteConfirm: () -> Unit = {},
    val onDeleteDismiss: () -> Unit = {},
    val onEditNotes: () -> Unit = {},
    val onNotesDraftChange: (String) -> Unit = {},
    val onNotesSave: () -> Unit = {},
    val onNotesDismiss: () -> Unit = {},
    val onFaceCardRequest: () -> Unit = {},
    val onFaceCardDismiss: () -> Unit = {},
    val onFaceCardChoose: (Long?) -> Unit = {},
    val onTabSelected: (DeckDetailsTab) -> Unit = {},
    val matchups: MatchupListActions = MatchupListActions(),
    val onDeleteMatchupConfirm: () -> Unit = {},
    val onDeleteMatchupDismiss: () -> Unit = {},
    val onDeleteMatchupUndo: (deletionId: Long) -> Unit = {},
    val onDeleteMatchupUndoDismiss: (deletionId: Long) -> Unit = {},
    val onCardClick: (Long) -> Unit = {},
    val onGeneratePlans: () -> Unit = {},
    val onPlay: () -> Unit = {},
    val onAiJobCancel: (jobId: Long) -> Unit = {},
    val onAiJobHide: (jobId: Long) -> Unit = {},
    val onActionErrorShown: () -> Unit = {},
    val onEdit: () -> Unit = {},
    val onBusyCancel: () -> Unit = {},
    val onCompare: () -> Unit = {},
    val onComparisonApply: () -> Unit = {},
    val onComparisonDismiss: () -> Unit = {},
    val onUpdateIssuesDismiss: () -> Unit = {},
)

@Composable
fun DeckDetailsScreen(
    onNavigateBack: () -> Unit,
    onOpenMatchup: (deckId: Long, matchupId: Long?) -> Unit,
    onOpenCard: (deckId: Long, cardId: Long) -> Unit,
    onReimport: (deckId: Long) -> Unit,
    onEdit: (deckId: Long) -> Unit,
    onBulkUpdate: (deckId: Long, matchupIds: List<Long>) -> Unit,
    onOpenCombo: (deckId: Long, comboId: String) -> Unit,
    onOpenAssistant: (deckId: Long) -> Unit,
    onOpenCoach: (deckId: Long) -> Unit,
    onOpenSideboardAdvice: (deckId: Long) -> Unit = {},
    onOpenPlayMode: (deckId: Long) -> Unit,
    onOpenDeck: (deckId: Long) -> Unit,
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
            onReimport = { onReimport(deckId) },
            onDeleteRequest = viewModel::onDeleteRequest,
            onDeleteConfirm = viewModel::onDeleteConfirm,
            onDeleteDismiss = viewModel::onDeleteDismiss,
            onEditNotes = viewModel::onEditNotes,
            onNotesDraftChange = viewModel::onNotesDraftChange,
            onNotesSave = viewModel::onNotesSave,
            onNotesDismiss = viewModel::onNotesDismiss,
            onFaceCardRequest = viewModel::onFaceCardRequest,
            onFaceCardDismiss = viewModel::onFaceCardDismiss,
            onFaceCardChoose = viewModel::onFaceCardChoose,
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
                onToggleSelect = viewModel::onMatchupToggleSelect,
                onSelectAll = viewModel::onMatchupSelectAll,
                onClearSelection = viewModel::onMatchupClearSelection,
                onBulkUpdate = {
                    val ids = state.selectedMatchups.toList()
                    viewModel.onMatchupClearSelection()
                    onBulkUpdate(deckId, ids)
                },
                onSideboardAdvice = { onOpenSideboardAdvice(deckId) },
            ),
            onDeleteMatchupConfirm = viewModel::onDeleteMatchupConfirm,
            onDeleteMatchupDismiss = viewModel::onDeleteMatchupDismiss,
            onDeleteMatchupUndo = viewModel::onDeleteMatchupUndo,
            onDeleteMatchupUndoDismiss = viewModel::onDeleteMatchupUndoDismiss,
            onCardClick = { cardId -> onOpenCard(deckId, cardId) },
            onGeneratePlans = { onOpenAssistant(deckId) },
            onPlay = { onOpenPlayMode(deckId) },
            onAiJobCancel = viewModel::onAiJobCancel,
            onAiJobHide = viewModel::onAiJobHide,
            onActionErrorShown = viewModel::onActionErrorShown,
            onEdit = { onEdit(deckId) },
            onBusyCancel = viewModel::onBusyCancel,
            onCompare = viewModel::onCompareWithSource,
            onComparisonApply = viewModel::onComparisonApply,
            onComparisonDismiss = viewModel::onComparisonDismiss,
            onUpdateIssuesDismiss = viewModel::onUpdateIssuesDismiss,
        ),
        // Created only when the tab is opened, so combos are searched only then.
        combosTab = { CombosPanel(onComboClick = onOpenCombo) },
        coachTab = { notes ->
            CoachPanel(
                userNotes = notes,
                onEditNotes = viewModel::onEditNotes,
                onGenerate = { onOpenCoach(deckId) },
                onOpenCard = { cardId -> onOpenCard(deckId, cardId) },
            )
        },
        finderTab = { listStates ->
            CardFinderPanel(listStates, onOpenCard = onOpenCard, onOpenDeck = onOpenDeck)
        },
    )
}

@Composable
fun DeckDetailsContent(
    state: DeckDetailsUiState,
    actions: DeckDetailsActions,
    combosTab: @Composable () -> Unit = {},
    coachTab: @Composable (userNotes: String?) -> Unit = {},
    finderTab: @Composable (listStates: Map<CardFinderViewMode, LazyListState>) -> Unit = {},
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val errorMessage = state.actionError?.let { stringResource(it.messageRes()) }
    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            snackbarHostState.showSnackbar(errorMessage)
            actions.onActionErrorShown()
        }
    }
    UndoDeletionEffect(
        deletion = state.undoDeletion,
        snackbarHostState = snackbarHostState,
        onUndo = actions.onDeleteMatchupUndo,
        onDismiss = actions.onDeleteMatchupUndoDismiss,
    )
    val details = (state.content as? UiState.Success)?.data
    // Separate list states: each tab keeps its own scroll position.
    val cardsListState = rememberLazyListState()
    val matchupsListState = rememberLazyListState()
    val finderListStates = rememberCardFinderListStates()
    // While the large title of the deck is on screen, the bar does not repeat it.
    val isDeckTitleVisible by remember {
        derivedStateOf { cardsListState.firstVisibleItemIndex == 0 }
    }
    val barTitle = details?.deck?.name
        ?.takeUnless { state.tab == DeckDetailsTab.CARDS && isDeckTitleVisible }
        ?: stringResource(R.string.deck_details_title)
    // On every tab the art of the face card lies behind the bar, the tabs and the top of the page.
    val face = details?.faceCards?.firstOrNull()
    val faceUrl = face?.let { rememberCardImageUrls(it.name, it.printing).firstOrNull() }
    var tabsHeight by remember { mutableIntStateOf(0) }
    // Saved: the other tabs need it too, also after a return from another screen.
    var heroHeight by rememberSaveable { mutableIntStateOf(0) }
    ScreenScaffold(
        title = barTitle,
        isOverArt = face != null,
        onNavigateBack = actions.onNavigateBack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        actions = {
            if (details != null) {
                val source = details.deck.source
                TopBarActions(actions, canCompare = source.type == DeckSourceType.MOXFIELD && source.externalUrl != null)
            }
        },
        floatingActionButton = {
            // On the card list only: on the other tabs it would cover their own controls.
            if (details != null && state.tab == DeckDetailsTab.CARDS) {
                PrimaryFloatingButton(
                    onClick = actions.onPlay,
                    text = stringResource(R.string.play_mode_title),
                    icon = Icons.Filled.PlayArrow,
                    modifier = Modifier.testTag(DeckDetailsTestTags.PLAY),
                )
            }
        },
    ) { padding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(padding)
        UiStateContent(state = state.content, modifier = contentModifier, onRetry = actions.onRetry) { content ->
            Box(contentModifier) {
                if (face != null) {
                    ArtBackdrop(
                        url = faceUrl,
                        heightAbove = padding.calculateTopPadding(),
                        headerHeight = { tabsHeight + heroHeight },
                        // It belongs to the deck, not to a list: it stays while any tab scrolls.
                        scrolled = { 0 },
                    )
                }
                Column(Modifier.fillMaxSize()) {
                    val pagerState = rememberTabPagerState(
                        selectedIndex = state.tab.ordinal,
                        pageCount = DeckDetailsTab.entries.size,
                        onSelected = { actions.onTabSelected(DeckDetailsTab.entries[it]) },
                    )
                    DeckTabs(
                        position = { pagerState.tabPosition },
                        onSelected = actions.onTabSelected,
                        hasDivider = face == null,
                        modifier = Modifier.onSizeChanged { tabsHeight = it.height },
                    )
                    TabPager(pagerState) { page ->
                        when (DeckDetailsTab.entries[page]) {
                            DeckDetailsTab.CARDS -> LazyColumn(
                                Modifier
                                    .fillMaxSize()
                                    .testTag(DeckDetailsTestTags.CARD_LIST),
                                state = cardsListState,
                                // The last card can be scrolled out from under the button.
                                contentPadding = PaddingValues(bottom = 88.dp),
                            ) {
                                deckHeader(
                                    content,
                                    actions.onEdit,
                                    actions.onFaceCardRequest,
                                    onHeroHeight = { heroHeight = it },
                                )
                                deckStatus(state.busy, actions)
                                cardSections(content.boards, content.sideboardUsage, actions)
                            }
                            DeckDetailsTab.MATCHUPS -> LazyColumn(Modifier.fillMaxSize(), state = matchupsListState) {
                                generatePlansButton(actions.onGeneratePlans)
                                items(state.aiJobs, key = { "ai_job_${it.id}" }) { job ->
                                    AiJobRow(
                                        job,
                                        onCancel = { actions.onAiJobCancel(job.id) },
                                        onHide = { actions.onAiJobHide(job.id) },
                                        modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.xs),
                                    )
                                }
                                matchupList(
                                    state.visibleMatchups,
                                    content.matchups.size,
                                    state.matchupQuery,
                                    actions.matchups,
                                    content.aiMatchups,
                                    state.selectedMatchups,
                                    summary = content.sideboardSummary.takeIf { it.hasPlans },
                                )
                            }
                            DeckDetailsTab.COMBOS -> combosTab()
                            DeckDetailsTab.COACH -> coachTab(content.deck.notes)
                            DeckDetailsTab.FINDER -> finderTab(finderListStates)
                        }
                    }
                }
            }
        }
    }

    state.updateIssues?.let { issues ->
        ValidationDialog(validation = issues, onDismiss = actions.onUpdateIssuesDismiss)
    }

    state.comparison?.let { diff ->
        DeckDiffDialog(
            diff = diff,
            title = stringResource(R.string.diff_title_compare),
            confirmText = if (diff.isEmpty) null else stringResource(R.string.diff_apply),
            onConfirm = actions.onComparisonApply,
            onDismiss = actions.onComparisonDismiss,
        )
    }

    state.notesDraft?.let { draft ->
        AlertDialog(
            onDismissRequest = actions.onNotesDismiss,
            title = { Text(stringResource(R.string.deck_details_notes)) },
            text = {
                ThemedTextField(
                    value = draft.text,
                    onValueChange = actions.onNotesDraftChange,
                    minLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(DeckDetailsTestTags.NOTES_FIELD),
                )
            },
            confirmButton = { TertiaryButton(onClick = actions.onNotesSave) { Text(stringResource(R.string.action_save)) } },
            dismissButton = { TertiaryButton(onClick = actions.onNotesDismiss) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    if (state.isPickingFaceCard && details != null) {
        FaceCardPickerDialog(
            cards = details.boards.flatMap { it.cards },
            selectedCardIds = details.deck.faceCardIds.toSet(),
            onSelect = actions.onFaceCardChoose,
            onDismiss = actions.onFaceCardDismiss,
        )
    }

    state.matchupPendingDeletion?.let { matchup ->
        AlertDialog(
            onDismissRequest = actions.onDeleteMatchupDismiss,
            title = { Text(stringResource(R.string.matchup_delete_title)) },
            text = { Text(stringResource(R.string.matchup_delete_message, matchup.plan.matchup.opponentName)) },
            confirmButton = {
                DestructiveButton(onClick = actions.onDeleteMatchupConfirm) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TertiaryButton(onClick = actions.onDeleteMatchupDismiss) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    if (state.isConfirmingDelete && details != null) {
        AlertDialog(
            onDismissRequest = actions.onDeleteDismiss,
            title = { Text(stringResource(R.string.deck_delete_title)) },
            text = { Text(stringResource(R.string.deck_delete_message, details.deck.name)) },
            confirmButton = { DestructiveButton(onClick = actions.onDeleteConfirm) { Text(stringResource(R.string.action_delete)) } },
            dismissButton = { TertiaryButton(onClick = actions.onDeleteDismiss) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun DeckTabs(
    position: () -> Float,
    onSelected: (DeckDetailsTab) -> Unit,
    hasDivider: Boolean,
    modifier: Modifier = Modifier,
) {
    ThemedTabRow(
        labels = DeckDetailsTab.entries.map { stringResource(it.labelRes()) },
        position = position,
        onSelected = { onSelected(DeckDetailsTab.entries[it]) },
        modifier = modifier,
        hasDivider = hasDivider,
        tabModifier = { Modifier.testTag(DeckDetailsTestTags.tab(DeckDetailsTab.entries[it])) },
    )
}

private fun DeckDetailsTab.labelRes(): Int = when (this) {
    DeckDetailsTab.CARDS -> R.string.deck_details_tab_cards
    DeckDetailsTab.MATCHUPS -> R.string.deck_details_tab_matchups
    DeckDetailsTab.COMBOS -> R.string.deck_details_tab_combos
    DeckDetailsTab.COACH -> R.string.deck_details_tab_coach
    DeckDetailsTab.FINDER -> R.string.deck_details_tab_finder
}

@Composable
private fun TopBarActions(actions: DeckDetailsActions, canCompare: Boolean) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        ThemedIconButton(onClick = { expanded = true }, modifier = Modifier.testTag(DeckDetailsTestTags.MENU)) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.action_more))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.deck_face_choose)) },
                onClick = { expanded = false; actions.onFaceCardRequest() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.deck_action_reimport)) },
                onClick = { expanded = false; actions.onReimport() },
            )
            if (canCompare) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.deck_action_compare)) },
                    onClick = { expanded = false; actions.onCompare() },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_delete)) },
                onClick = { expanded = false; actions.onDeleteRequest() },
            )
        }
    }
}

private fun LazyListScope.deckHeader(
    details: DeckDetails,
    onEdit: () -> Unit,
    onFaceCardClick: () -> Unit,
    onHeroHeight: (Int) -> Unit,
) {
    item(key = "header") {
        val deck = details.deck
        DeckHero(
            onEdit = onEdit,
            onFaceCardClick = onFaceCardClick,
            deck = deck,
            faceCards = details.faceCards,
            colorIdentity = remember(details.boards) { details.colorIdentity() },
            stats = remember(details.boards) { details.stats() },
            modifier = Modifier.onSizeChanged { onHeroHeight(it.height) },
        )
        deck.description?.let {
            ManaText(
                it,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = Spacing.m),
            )
        }
    }
}

/** What the page waits for. */
private fun LazyListScope.deckStatus(busy: DeckBusy?, actions: DeckDetailsActions) {
    if (busy == null) return
    item(key = "status") {
        Column(
            Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            BusyRow(busy, actions.onBusyCancel)
        }
    }
}

@Composable
private fun BusyRow(busy: DeckBusy, onCancel: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                when {
                    busy is DeckBusy.Comparing -> stringResource(R.string.busy_comparing)
                    else -> stringResource(R.string.busy_applying)
                },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            if (busy !is DeckBusy.Applying) {
                TertiaryButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
            }
        }
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }
}

/** Entry point of the AI Sideboard Assistant. */
private fun LazyListScope.generatePlansButton(onClick: () -> Unit) {
    item(key = "generate_plans") {
        PrimaryButton(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                // The same gap as between the other controls above the list.
                .padding(start = Spacing.m, end = Spacing.m, top = MatchupControlGap)
                .heightIn(min = MatchupControlHeight)
                .testTag(DeckDetailsTestTags.GENERATE_PLANS),
        ) {
            Icon(SparklesIcon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(Spacing.s))
            Text(stringResource(R.string.ai_generate_plans))
        }
    }
}

private fun LazyListScope.cardSections(
    boards: List<BoardSection>,
    sideboardUsage: Map<Long, SideboardUsage>,
    actions: DeckDetailsActions,
) {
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
        if (section.board == DeckBoard.MAIN) {
            section.groups.forEach { group ->
                item(key = "type_${section.board}_${group.category}") {
                    Text(
                        stringResource(
                            R.string.deck_details_section_with_count,
                            stringResource(group.category.labelRes()),
                            group.totalQuantity,
                        ),
                        style = MaterialTheme.tokens.typography.technicalLabel,
                        color = MaterialTheme.tokens.colors.textSecondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.tokens.colors.surfaceVariant)
                            .padding(horizontal = Spacing.m, vertical = 6.dp)
                            .testTag(DeckDetailsTestTags.type(section.board, group.category)),
                    )
                }
                cardRows(section.board, group.cards, actions, sideboardUsage)
            }
        } else {
            // The same order, by type and then by name, without headers between the types.
            cardRows(section.board, section.groups.flatMap { it.cards }, actions, sideboardUsage)
        }
    }
}

private fun LazyListScope.cardRows(
    board: DeckBoard,
    cards: List<DeckCard>,
    actions: DeckDetailsActions,
    sideboardUsage: Map<Long, SideboardUsage>,
) {
    items(cards, key = { "card_${board}_${it.card.id}" }) { deckCard ->
        CardListItem(
            supportingContent = if (board == DeckBoard.SIDEBOARD) {
                {
                    val max = (sideboardUsage[deckCard.card.id] ?: SideboardUsage.Unused).maxQuantity
                    Text(
                        if (max > 0) {
                            stringResource(R.string.sideboard_used_in_matchups, max)
                        } else {
                            stringResource(R.string.sideboard_not_used_in_matchups)
                        },
                        modifier = Modifier.testTag(DeckDetailsTestTags.sideboardUsage(deckCard.card.id)),
                    )
                }
            } else {
                null
            },
            cardName = deckCard.card.name,
            imageUrls = rememberCardImageUrls(deckCard.card.name, deckCard.printing),
            headline = stringResource(R.string.deck_details_card_line, deckCard.quantity, deckCard.card.name),
            manaCost = deckCard.card.manaCost,
            modifier = Modifier
                .clickable { actions.onCardClick(deckCard.card.id) }
                .testTag(DeckDetailsTestTags.card(board, deckCard.card.id)),
        )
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
        deck = Deck(1, "Preview deck", DeckFormat.MODERN, createdAt = now, updatedAt = now),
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
