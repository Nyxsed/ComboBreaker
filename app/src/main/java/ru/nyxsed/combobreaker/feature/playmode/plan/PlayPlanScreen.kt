package ru.nyxsed.combobreaker.feature.playmode.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.CardImage
import ru.nyxsed.combobreaker.core.designsystem.component.DestructiveButton
import ru.nyxsed.combobreaker.core.designsystem.component.NoticeBanner
import ru.nyxsed.combobreaker.core.designsystem.component.PrimaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.SecondaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedSegmentedControl
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedTextField
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.domain.matchup.SideboardIssue
import ru.nyxsed.combobreaker.core.domain.matchup.tally
import ru.nyxsed.combobreaker.core.domain.play.PlayCard
import ru.nyxsed.combobreaker.core.domain.play.PlayPlan
import ru.nyxsed.combobreaker.core.domain.play.SideboardGuide
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.GameResult
import ru.nyxsed.combobreaker.core.model.MatchGame
import ru.nyxsed.combobreaker.core.model.Matchup
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.UiStateContent
import ru.nyxsed.combobreaker.core.ui.formatAsLocalDateTime
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.core.ui.mana.ManaText
import ru.nyxsed.combobreaker.core.ui.messageRes
import java.time.Instant

object PlayPlanTestTags {
    const val LIST = "play_plan_list"
    const val TOTALS = "play_plan_totals"
    const val BACK_TO_MATCHUPS = "play_plan_back_to_matchups"
    const val COMMENT = "play_plan_comment"
    const val ADD_COMMENT = "play_plan_add_comment"
    const val ADD_GAME = "play_plan_add_game"
    const val GAME_DIALOG = "play_plan_game_dialog"
    const val GAME_DELETE_DIALOG = "play_plan_game_delete_dialog"
    fun order(order: PlayOrder) = "play_plan_order_$order"
    fun card(action: SideboardAction, cardName: String) = "play_plan_card_${action}_$cardName"
    fun game(gameId: Long) = "play_plan_game_$gameId"
    fun gameEdit(gameId: Long) = "play_plan_game_edit_$gameId"
    fun gameDelete(gameId: Long) = "play_plan_game_delete_$gameId"
}

@Composable
fun PlayPlanScreen(
    onBackToMatchups: () -> Unit,
    viewModel: PlayPlanViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val commentDraft by viewModel.commentDraft.collectAsStateWithLifecycle()
    val commentForm by viewModel.commentForm.collectAsStateWithLifecycle()
    val games by viewModel.games.collectAsStateWithLifecycle()
    val gameForm by viewModel.gameForm.collectAsStateWithLifecycle()
    PlayPlanScreenContent(
        state = state,
        onBackToMatchups = onBackToMatchups,
        onRetry = viewModel::onRetry,
        onOrderSelected = viewModel::onOrderSelected,
        commentDraft = commentDraft,
        commentForm = commentForm,
        onCommentChange = viewModel::onCommentChange,
        onCommentAdd = viewModel::onCommentAdd,
        onCommentMessageShown = viewModel::onCommentMessageShown,
        games = games,
        gameForm = gameForm,
        onAddGame = viewModel::onAddGame,
        onUpdateGame = viewModel::onUpdateGame,
        onDeleteGame = viewModel::onDeleteGame,
        onGameMessageShown = viewModel::onGameMessageShown,
    )
}

@Composable
fun PlayPlanScreenContent(
    state: UiState<PlayPlanContent>,
    onBackToMatchups: () -> Unit,
    onRetry: () -> Unit,
    onOrderSelected: (PlayOrder) -> Unit = {},
    commentDraft: String = "",
    commentForm: CommentFormState = CommentFormState(),
    onCommentChange: (String) -> Unit = {},
    onCommentAdd: () -> Unit = {},
    onCommentMessageShown: () -> Unit = {},
    games: List<MatchGame> = emptyList(),
    gameForm: GameFormState = GameFormState(),
    onAddGame: (GameResult, PlayOrder, String) -> Unit = { _, _, _ -> },
    onUpdateGame: (Long, GameResult, PlayOrder, String) -> Unit = { _, _, _, _ -> },
    onDeleteGame: (Long) -> Unit = {},
    onGameMessageShown: () -> Unit = {},
) {
    val content = (state as? UiState.Success)?.data
    val snackbarHostState = remember { SnackbarHostState() }
    val commentMessage = commentForm.error?.let { stringResource(it.messageRes()) }
        ?: stringResource(R.string.play_plan_comment_added).takeIf { commentForm.isAdded }
    val gameMessage = gameForm.error?.let { stringResource(it.messageRes()) }
        ?: stringResource(R.string.play_plan_game_saved).takeIf { gameForm.isSaved }
        ?: stringResource(R.string.play_plan_game_updated).takeIf { gameForm.isUpdated }
        ?: stringResource(R.string.play_plan_game_deleted).takeIf { gameForm.isDeleted }
    val message = commentMessage ?: gameMessage
    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onCommentMessageShown()
            onGameMessageShown()
        }
    }
    var isGameDialogShown by rememberSaveable { mutableStateOf(false) }
    var gameToEdit by remember { mutableStateOf<MatchGame?>(null) }
    var gameToDelete by remember { mutableStateOf<MatchGame?>(null) }
    if (isGameDialogShown || gameToEdit != null) {
        val editing = gameToEdit
        GameDialog(
            existing = editing,
            isSaving = gameForm.isSaving,
            onSave = { result, order, seenCards ->
                if (editing != null) {
                    onUpdateGame(editing.id, result, order, seenCards)
                } else {
                    onAddGame(result, order, seenCards)
                }
                isGameDialogShown = false
                gameToEdit = null
            },
            onDismiss = {
                isGameDialogShown = false
                gameToEdit = null
            },
        )
    }
    gameToDelete?.let { game ->
        AlertDialog(
            onDismissRequest = { gameToDelete = null },
            modifier = Modifier.testTag(PlayPlanTestTags.GAME_DELETE_DIALOG),
            title = { Text(stringResource(R.string.play_plan_game_delete_title)) },
            text = { Text(stringResource(R.string.play_plan_game_delete_message)) },
            confirmButton = {
                DestructiveButton(
                    onClick = {
                        gameToDelete = null
                        onDeleteGame(game.id)
                    },
                    modifier = Modifier.testTag(PlayPlanTestTags.gameDelete(game.id)),
                ) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TertiaryButton(onClick = { gameToDelete = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    ScreenScaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        title = content?.plan?.matchup?.opponentName ?: stringResource(R.string.play_mode_title),
        onNavigateBack = onBackToMatchups,
        bottomBar = {
            PrimaryButton(
                onClick = onBackToMatchups,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.m, vertical = Spacing.s)
                    .heightIn(min = 48.dp)
                    .testTag(PlayPlanTestTags.BACK_TO_MATCHUPS),
            ) {
                Text(stringResource(R.string.play_plan_other_opponent))
            }
        },
    ) { padding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(padding)
        UiStateContent(state = state, modifier = modifier, onRetry = onRetry) { data ->
            LazyColumn(
                modifier = modifier
                    .consumeWindowInsets(padding)
                    .imePadding()
                    .testTag(PlayPlanTestTags.LIST),
                contentPadding = PaddingValues(bottom = Spacing.m),
            ) {
                val guide = data.plan.guide(data.order)
                item(key = "order") { OrderSwitch(data.order, onOrderSelected) }
                item(key = "totals") { Totals(data.deckName, guide) }
                swapBlock(SideboardAction.IN, guide.cardsIn, guide.totalIn)
                swapBlock(SideboardAction.OUT, guide.cardsOut, guide.totalOut)
                advice(data.plan.matchup.notes(data.order))
                item(key = "games_header") {
                    GameLogHeader(
                        summary = gameSummary(games),
                        onAdd = { isGameDialogShown = true },
                    )
                }
                if (games.isEmpty()) {
                    item(key = "games_empty") {
                        Text(
                            stringResource(R.string.play_plan_games_empty),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
                        )
                    }
                } else {
                    items(games, key = { "game_${it.id}" }) { game ->
                        GameRow(
                            game = game,
                            onEdit = { gameToEdit = game },
                            onDelete = { gameToDelete = game },
                        )
                    }
                }
                item(key = "comment") {
                    CommentForm(commentDraft, commentForm.isSaving, onCommentChange, onCommentAdd)
                }
            }
        }
    }
}

@Composable
private fun OrderSwitch(order: PlayOrder, onOrderSelected: (PlayOrder) -> Unit) {
    ThemedSegmentedControl(
        options = PlayOrder.entries,
        selected = order,
        label = { stringResource(it.labelRes()) },
        onSelected = onOrderSelected,
        modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
        testTag = { PlayPlanTestTags.order(it) },
    )
}

@Composable
private fun Totals(deckName: String, guide: SideboardGuide) {
    Column(Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s)) {
        Text(
            deckName,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            stringResource(R.string.play_plan_totals, guide.totalIn, guide.totalOut),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag(PlayPlanTestTags.TOTALS),
        )
        if (guide.needsReview) {
            NoticeBanner(
                stringResource(R.string.play_plan_needs_review),
                Modifier.padding(top = Spacing.s),
                isError = true,
            )
        } else if (guide.isUnbalanced) {
            NoticeBanner(
                stringResource(R.string.play_plan_unbalanced),
                Modifier.padding(top = Spacing.s),
                isError = false,
            )
        }
    }
}

/** Colored full-width header: the blocks are told apart by text and color, not by color alone. */
@Composable
private fun BlockHeader(text: String, container: Color, content: Color) {
    Surface(color = container, contentColor = content, modifier = Modifier.fillMaxWidth()) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .padding(horizontal = Spacing.m, vertical = Spacing.xs)
                .semantics { heading() },
        )
    }
}

private fun LazyListScope.swapBlock(action: SideboardAction, cards: List<PlayCard>, total: Int) {
    val isIn = action == SideboardAction.IN
    item(key = "header_$action") {
        BlockHeader(
            text = stringResource(if (isIn) R.string.play_plan_in_header else R.string.play_plan_out_header, total),
            container = if (isIn) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.errorContainer
            },
            content = if (isIn) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onErrorContainer
            },
        )
    }
    if (cards.isEmpty()) {
        item(key = "empty_$action") {
            Text(
                stringResource(if (isIn) R.string.play_plan_nothing_in else R.string.play_plan_nothing_out),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
            )
        }
    }
    items(cards, key = { "${action}_${it.cardId}" }) { card ->
        PlayCardRow(card, Modifier.testTag(PlayPlanTestTags.card(action, card.name)))
        HorizontalDivider()
    }
}

@Composable
private fun PlayCardRow(card: PlayCard, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.m, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        // Small, but a tap still shows the card large.
        CardImage(
            urls = card.imageUrls,
            cardName = card.name,
            modifier = Modifier.width(40.dp),
            compact = true,
            enlargeOnClick = true,
        )
        Text(
            stringResource(R.string.play_plan_quantity, card.quantity),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Column(Modifier.weight(1f)) {
            Text(card.name, style = MaterialTheme.typography.titleMedium)
            card.issue?.let {
                Text(issueText(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun issueText(issue: SideboardIssue): String = when (issue) {
    is SideboardIssue.NotInSection -> stringResource(
        if (issue.action == SideboardAction.IN) {
            R.string.matchup_issue_not_in_sideboard
        } else {
            R.string.matchup_issue_not_in_mainboard
        },
    )
    is SideboardIssue.TooManyCopies -> stringResource(R.string.play_plan_only_available, issue.available)
    is SideboardIssue.NonPositiveQuantity -> stringResource(R.string.matchup_issue_quantity)
}

private fun LazyListScope.advice(notes: String?) {
    item(key = "advice_header") {
        BlockHeader(
            text = stringResource(R.string.play_plan_advice_header),
            container = MaterialTheme.colorScheme.secondaryContainer,
            content = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
    item(key = "advice") {
        SelectionContainer {
            ManaText(
                notes ?: stringResource(R.string.play_plan_no_advice),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(Spacing.m),
            )
        }
    }
}

/** What the player noticed in the match; the added comments are read on the matchup in the deck. */
@Composable
private fun CommentForm(text: String, isSaving: Boolean, onChange: (String) -> Unit, onAdd: () -> Unit) {
    Column {
        BlockHeader(
            text = stringResource(R.string.play_plan_comment_header),
            container = MaterialTheme.colorScheme.surfaceVariant,
            content = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ThemedTextField(
            value = text,
            onValueChange = onChange,
            label = { Text(stringResource(R.string.play_plan_comment_label)) },
            supportingText = { Text(stringResource(R.string.play_plan_comment_hint)) },
            minLines = 3,
            maxLines = 10,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.m, vertical = Spacing.s)
                .testTag(PlayPlanTestTags.COMMENT),
        )
        SecondaryButton(
            onClick = onAdd,
            enabled = text.isNotBlank() && !isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.m)
                .heightIn(min = 48.dp)
                .testTag(PlayPlanTestTags.ADD_COMMENT),
        ) { Text(stringResource(R.string.play_plan_comment_add)) }
    }
}

@Composable
private fun gameSummary(games: List<MatchGame>): String {
    val tally = games.tally()
    return stringResource(
        R.string.play_plan_games_summary,
        tally.played,
        tally.wins,
        tally.losses,
        tally.draws,
    )
}

private fun GameResult.labelRes(): Int = when (this) {
    GameResult.WIN -> R.string.play_plan_game_result_win
    GameResult.LOSS -> R.string.play_plan_game_result_loss
    GameResult.DRAW -> R.string.play_plan_game_result_draw
}

@Composable
private fun GameLogHeader(summary: String, onAdd: () -> Unit) {
    Column {
        BlockHeader(
            text = stringResource(R.string.play_plan_games_header),
            container = MaterialTheme.colorScheme.surfaceVariant,
            content = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            summary,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.xs),
        )
        SecondaryButton(
            onClick = onAdd,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.m, vertical = Spacing.xs)
                .testTag(PlayPlanTestTags.ADD_GAME),
        ) { Text(stringResource(R.string.play_plan_games_add)) }
    }
}

@Composable
private fun GameRow(game: MatchGame, onEdit: () -> Unit, onDelete: () -> Unit) {
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.m, vertical = Spacing.xs)
                .testTag(PlayPlanTestTags.game(game.id)),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(
                        R.string.play_plan_game_row,
                        stringResource(game.result.labelRes()),
                        stringResource(game.playOrder.labelRes()),
                    ),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    game.playedAt.formatAsLocalDateTime(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (game.seenCards.isNotEmpty()) {
                    Text(
                        stringResource(R.string.play_plan_game_seen_line, game.seenCards.joinToString(", ")),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Column {
                TextButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag(PlayPlanTestTags.gameEdit(game.id)),
                ) {
                    Text(stringResource(R.string.play_plan_game_edit))
                }
                TextButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag(PlayPlanTestTags.gameDelete(game.id)),
                ) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            }
        }
        HorizontalDivider()
    }
}

@Composable
private fun GameDialog(
    existing: MatchGame?,
    isSaving: Boolean,
    onSave: (GameResult, PlayOrder, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val key = existing?.id
    var result by rememberSaveable(key) { mutableStateOf(existing?.result ?: GameResult.WIN) }
    var order by rememberSaveable(key) { mutableStateOf(existing?.playOrder ?: PlayOrder.ON_THE_PLAY) }
    var seenCards by rememberSaveable(key) { mutableStateOf(existing?.seenCards?.joinToString("\n").orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag(PlayPlanTestTags.GAME_DIALOG),
        title = {
            Text(
                stringResource(
                    if (existing != null) R.string.play_plan_game_edit_dialog_title
                    else R.string.play_plan_game_dialog_title,
                ),
            )
        },
        text = {
            Column(
                Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                Text(stringResource(R.string.play_plan_game_result), style = MaterialTheme.typography.titleSmall)
                ThemedSegmentedControl(
                    options = GameResult.entries,
                    selected = result,
                    label = { stringResource(it.labelRes()) },
                    onSelected = { result = it },
                )
                Text(stringResource(R.string.play_plan_game_order), style = MaterialTheme.typography.titleSmall)
                ThemedSegmentedControl(
                    options = PlayOrder.entries,
                    selected = order,
                    label = { stringResource(it.labelRes()) },
                    onSelected = { order = it },
                )
                ThemedTextField(
                    value = seenCards,
                    onValueChange = { seenCards = it },
                    label = { Text(stringResource(R.string.play_plan_game_seen_label)) },
                    supportingText = { Text(stringResource(R.string.play_plan_game_seen_hint)) },
                    minLines = 2,
                    maxLines = 5,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(result, order, seenCards) },
                enabled = !isSaving,
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Preview(showBackground = true)
@Composable
private fun PlayPlanPreview() {
    val now = Instant.now()
    val plan = PlayPlan(
        Matchup(1, 1, "Mono Blue Faeries", DeckFormat.PAUPER, "Hold up removal.", createdAt = now, updatedAt = now),
        mapOf(
            PlayOrder.ON_THE_PLAY to SideboardGuide(
                cardsIn = listOf(PlayCard(1, "Faerie Macabre", 2, emptyList())),
                cardsOut = listOf(PlayCard(2, "Fyndhorn Elves", 2, emptyList())),
            ),
        ),
    )
    ComboBreakerTheme {
        val content = PlayPlanContent("Elves", plan, PlayOrder.ON_THE_PLAY)
        PlayPlanScreenContent(UiState.Success(content), {}, {})
    }
}
