package ru.nyxsed.combobreaker.feature.matchups.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.CardListItem
import ru.nyxsed.combobreaker.core.designsystem.component.DestructiveButton
import ru.nyxsed.combobreaker.core.designsystem.component.PrimaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedIconButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedSegmentedControl
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedTextField
import ru.nyxsed.combobreaker.core.designsystem.theme.ComboBreakerTheme
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.matchup.SideboardIssue
import ru.nyxsed.combobreaker.core.domain.matchup.SideboardValidation
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.MatchupComment
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.core.ui.DeckFormatDropdown
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.UiStateContent
import ru.nyxsed.combobreaker.core.ui.mana.ManaText
import ru.nyxsed.combobreaker.core.ui.messageRes
import ru.nyxsed.combobreaker.core.ui.rememberCardImageUrls
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.AiInfoCard

object MatchupEditorTestTags {
    const val LIST = "matchup_editor_list"
    const val NAME = "matchup_editor_name"
    const val NOTES = "matchup_editor_notes"
    const val NOTES_PREVIEW = "matchup_editor_notes_preview"
    const val SAVE = "matchup_editor_save"
    const val MENU = "matchup_editor_menu"
    const val BALANCE_WARNING = "matchup_editor_balance_warning"
    const val REGENERATE = "matchup_editor_regenerate"
    const val LOCAL_META = "matchup_editor_local_meta"
    const val LOCAL_META_TEXT = "matchup_editor_local_meta_text"
    const val COMMENTS = "matchup_editor_comments"
    const val COMMENT_FIELD = "matchup_editor_comment_field"
    const val COMMENT_SAVE = "matchup_editor_comment_save"
    const val COMMENT_DELETE = "matchup_editor_comment_delete"
    fun comment(commentId: Long) = "matchup_editor_comment_$commentId"
    fun editComment(commentId: Long) = "matchup_editor_comment_edit_$commentId"
    fun deleteComment(commentId: Long) = "matchup_editor_comment_remove_$commentId"
    fun order(order: PlayOrder) = "matchup_editor_order_$order"
    fun action(action: SideboardAction) = "matchup_editor_action_$action"
    fun increment(action: SideboardAction, cardName: String) = "matchup_editor_plus_${action}_$cardName"
    fun decrement(action: SideboardAction, cardName: String) = "matchup_editor_minus_${action}_$cardName"
    fun quantity(action: SideboardAction, cardName: String) = "matchup_editor_quantity_${action}_$cardName"
}

data class MatchupEditorActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onOpponentNameChange: (String) -> Unit = {},
    val onFormatChange: (DeckFormat) -> Unit = {},
    val onNotesChange: (String) -> Unit = {},
    val onOrderSelected: (PlayOrder) -> Unit = {},
    val onActionSelected: (SideboardAction) -> Unit = {},
    val onIncrement: (SideboardRow) -> Unit = {},
    val onDecrement: (SideboardRow) -> Unit = {},
    val onFitToDeck: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onCopy: () -> Unit = {},
    val onDeleteRequest: () -> Unit = {},
    val onDeleteConfirm: () -> Unit = {},
    val onDeleteDismiss: () -> Unit = {},
    val onDiscardConfirm: () -> Unit = {},
    val onDiscardDismiss: () -> Unit = {},
    val onErrorShown: () -> Unit = {},
    val onRegenerate: () -> Unit = {},
    val onToggleLocalMeta: () -> Unit = {},
    val onToggleComments: () -> Unit = {},
    val onCommentEdit: (MatchupComment) -> Unit = {},
    val onCommentEditChange: (String) -> Unit = {},
    val onCommentEditSave: () -> Unit = {},
    val onCommentEditDismiss: () -> Unit = {},
    val onCommentDeleteRequest: (MatchupComment) -> Unit = {},
    val onCommentDeleteConfirm: () -> Unit = {},
    val onCommentDeleteDismiss: () -> Unit = {},
    val onRestoreVersion: (Long) -> Unit = {},
)

@Composable
fun MatchupEditorScreen(
    onClose: () -> Unit,
    onOpenCopy: (deckId: Long, matchupId: Long) -> Unit,
    onRegenerate: (deckId: Long, matchupId: Long) -> Unit,
    viewModel: MatchupEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    LaunchedEffect(state.isFinished) {
        if (state.isFinished) onClose()
    }
    LaunchedEffect(state.copiedMatchupId) {
        state.copiedMatchupId?.let { onOpenCopy(viewModel.deckId, it) }
    }
    // The system back button must not silently drop unsaved changes.
    val isDirty = (state.content as? UiState.Success)?.data?.isDirty == true
    BackHandler(enabled = isDirty, onBack = viewModel::onBack)

    MatchupEditorContent(
        state = state,
        actions = MatchupEditorActions(
            onBack = viewModel::onBack,
            onRetry = viewModel::onRetry,
            onOpponentNameChange = viewModel::onOpponentNameChange,
            onFormatChange = viewModel::onFormatChange,
            onNotesChange = viewModel::onNotesChange,
            onOrderSelected = viewModel::onOrderSelected,
            onActionSelected = viewModel::onActionSelected,
            onIncrement = viewModel::onIncrement,
            onDecrement = viewModel::onDecrement,
            onFitToDeck = viewModel::onFitToDeck,
            onSave = viewModel::onSave,
            onCopy = {
                val name = (state.content as? UiState.Success)?.data?.draft?.opponentName.orEmpty()
                viewModel.onCopy(resources.getString(R.string.matchups_copy_name, name))
            },
            onDeleteRequest = viewModel::onDeleteRequest,
            onDeleteConfirm = viewModel::onDeleteConfirm,
            onDeleteDismiss = viewModel::onDeleteDismiss,
            onDiscardConfirm = viewModel::onDiscardConfirm,
            onDiscardDismiss = viewModel::onDiscardDismiss,
            onErrorShown = viewModel::onErrorShown,
            onRegenerate = { viewModel.matchupId?.let { onRegenerate(viewModel.deckId, it) } },
            onToggleLocalMeta = viewModel::onToggleLocalMeta,
            onToggleComments = viewModel::onToggleComments,
            onCommentEdit = viewModel::onCommentEdit,
            onCommentEditChange = viewModel::onCommentEditChange,
            onCommentEditSave = viewModel::onCommentEditSave,
            onCommentEditDismiss = viewModel::onCommentEditDismiss,
            onCommentDeleteRequest = viewModel::onCommentDeleteRequest,
            onCommentDeleteConfirm = viewModel::onCommentDeleteConfirm,
            onCommentDeleteDismiss = viewModel::onCommentDeleteDismiss,
            onRestoreVersion = viewModel::onRestoreVersion,
        ),
    )
}

@Composable
fun MatchupEditorContent(state: MatchupEditorUiState, actions: MatchupEditorActions) {
    val content = (state.content as? UiState.Success)?.data
    val snackbarHostState = remember { SnackbarHostState() }
    val errorMessage = state.error?.let { stringResource(it.messageRes()) }
    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            snackbarHostState.showSnackbar(errorMessage)
            actions.onErrorShown()
        }
    }

    ScreenScaffold(
        title = stringResource(
            if (content?.isNew != false) R.string.matchup_editor_title_new else R.string.matchup_editor_title_edit,
        ),
        onNavigateBack = actions.onBack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        actions = { if (content != null && !content.isNew) EditorMenu(content, actions) },
        bottomBar = { if (content != null) SaveBar(content, state.selectedOrder, state.isSaving, actions) },
    ) { padding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(padding)
        UiStateContent(state = state.content, modifier = modifier, onRetry = actions.onRetry) { editor ->
            LazyColumn(
                modifier = modifier
                    .imePadding()
                    .testTag(MatchupEditorTestTags.LIST),
            ) {
                editor.aiInfo?.takeIf { it.pending == null }?.let { info ->
                    item(key = "ai_info") {
                        AiInfoCard(
                            info = info,
                            versions = editor.aiVersions,
                            isOutdated = editor.isAiInfoOutdated,
                            isDirty = editor.isDirty,
                            onRestoreVersion = actions.onRestoreVersion,
                            modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.xs),
                        )
                    }
                }
                detailsFields(editor, state.error, actions)
                state.localMeta?.let { localMetaSuggestion(it, state.isLocalMetaShown, actions.onToggleLocalMeta) }
                matchupHistory(editor, state, actions)
                orderedPlan(editor, state.selectedOrder, actions)
                sideboardPlan(editor, state.selectedOrder, state.selectedAction, actions)
            }
        }
    }

    EditorDialogs(state, content, actions)
    CommentDialogs(state, actions)
}

private fun LazyListScope.detailsFields(editor: EditorContent, error: AppError?, actions: MatchupEditorActions) {
    item(key = "name") {
        ThemedTextField(
            value = editor.draft.opponentName,
            onValueChange = actions.onOpponentNameChange,
            label = { Text(stringResource(R.string.matchup_editor_opponent)) },
            singleLine = true,
            isError = error == AppError.OpponentNameRequired,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.m, vertical = Spacing.xs)
                .testTag(MatchupEditorTestTags.NAME),
        )
    }
    item(key = "format") {
        DeckFormatDropdown(
            format = editor.draft.format,
            onFormatChange = actions.onFormatChange,
            modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.xs),
        )
    }
}

/** The metagame of the matchup's format to look into while naming the opponent; collapsed at first. */
private fun LazyListScope.localMetaSuggestion(text: String, isShown: Boolean, onToggle: () -> Unit) {
    item(key = "local_meta") {
        Column(Modifier.padding(horizontal = Spacing.m)) {
            TertiaryButton(onClick = onToggle, modifier = Modifier.testTag(MatchupEditorTestTags.LOCAL_META)) {
                Text(
                    stringResource(
                        if (isShown) R.string.matchup_editor_hide_meta else R.string.matchup_editor_show_meta,
                    ),
                )
            }
            if (isShown) {
                SelectionContainer {
                    ManaText(
                        text,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag(MatchupEditorTestTags.LOCAL_META_TEXT),
                    )
                }
            }
        }
    }
}

/** The play order switch and the advice of the selected order; the IN/OUT lists follow it. */
private fun LazyListScope.orderedPlan(editor: EditorContent, order: PlayOrder, actions: MatchupEditorActions) {
    item(key = "order") {
        ThemedSegmentedControl(
            options = PlayOrder.entries,
            selected = order,
            label = { stringResource(it.labelRes()) },
            onSelected = actions.onOrderSelected,
            modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
            testTag = { MatchupEditorTestTags.order(it) },
        )
    }
    val notes = editor.draft.notes(order)
    item(key = "notes") {
        ThemedTextField(
            value = notes,
            onValueChange = actions.onNotesChange,
            label = { Text(stringResource(R.string.matchup_editor_notes)) },
            placeholder = { Text(stringResource(R.string.matchup_editor_notes_hint)) },
            minLines = 4,
            maxLines = 12,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.m, vertical = Spacing.xs)
                .testTag(MatchupEditorTestTags.NOTES),
        )
    }
    // The field keeps the notations as typed; below it the notes look as in play mode.
    if (NotesPreview.isUseful(notes)) {
        item(key = "notes_preview") { NotesPreview(notes) }
    }
}

private object NotesPreview {
    private val NOTATION = Regex("""\{[^{}\s]+\}""")

    /** Only notes with something in braces differ from what the field already shows. */
    fun isUseful(notes: String): Boolean = NOTATION.containsMatchIn(notes)
}

@Composable
private fun NotesPreview(notes: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.m, vertical = Spacing.xs)
            .testTag(MatchupEditorTestTags.NOTES_PREVIEW),
    ) {
        Text(
            stringResource(R.string.matchup_editor_notes_preview),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        ManaText(notes, style = MaterialTheme.typography.bodyLarge)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
private fun LazyListScope.sideboardPlan(
    editor: EditorContent,
    order: PlayOrder,
    selected: SideboardAction,
    actions: MatchupEditorActions,
) {
    if (!editor.validation.isValid) {
        item(key = "issues") { IssuesBanner(editor.validation, actions.onFitToDeck) }
    }
    item(key = "selector") {
        val totals = mapOf(
            SideboardAction.IN to editor.validation.totalIn(order),
            SideboardAction.OUT to editor.validation.totalOut(order),
        )
        ThemedSegmentedControl(
            options = SideboardAction.entries,
            selected = selected,
            label = {
                stringResource(
                    if (it == SideboardAction.IN) R.string.matchup_editor_in else R.string.matchup_editor_out,
                    totals.getValue(it),
                )
            },
            onSelected = actions.onActionSelected,
            modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
            testTag = { MatchupEditorTestTags.action(it) },
        )
    }
    item(key = "list_title") {
        Text(
            stringResource(
                if (selected == SideboardAction.IN) R.string.matchup_editor_in_title else R.string.matchup_editor_out_title,
            ),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = Spacing.m),
        )
    }
    val rows = editor.rows(order, selected)
    if (rows.isEmpty()) {
        item(key = "no_cards") {
            Text(
                stringResource(
                    if (selected == SideboardAction.IN) {
                        R.string.matchup_editor_no_sideboard
                    } else {
                        R.string.matchup_editor_no_mainboard
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(Spacing.m),
            )
        }
    }
    items(rows, key = { "${it.playOrder}_${it.action}_${it.cardId}" }) { row ->
        SideboardRowItem(row, actions)
        HorizontalDivider()
    }
}

@Composable
private fun SideboardRowItem(row: SideboardRow, actions: MatchupEditorActions) {
    val issueText = row.issue?.let { issueText(it) }
    CardListItem(
        cardName = row.name,
        imageUrls = rememberCardImageUrls(row.name, row.printing),
        // A chosen card is also told by its quantity, not only by the color of the row.
        containerColor = if (row.quantity > 0) {
            MaterialTheme.tokens.colors.selected
        } else {
            Color.Transparent
        },
        supportingContent = {
            Column {
                Text(stringResource(R.string.matchup_editor_available, row.available))
                if (row.isProtected) Text(stringResource(R.string.matchup_editor_protected_card))
                if (issueText != null) Text(issueText, color = MaterialTheme.colorScheme.error)
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val removeDescription = stringResource(R.string.matchup_editor_remove_copy, row.name)
                FilledTonalIconButton(
                    shape = MaterialTheme.tokens.shapes.chip,
                    onClick = { actions.onDecrement(row) },
                    enabled = row.canDecrement,
                    modifier = Modifier
                        .testTag(MatchupEditorTestTags.decrement(row.action, row.name))
                        .semantics { contentDescription = removeDescription },
                ) {
                    // The core icon set has no "minus" icon.
                    Text("−", style = MaterialTheme.typography.titleLarge)
                }
                Text(
                    row.quantity.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .width(36.dp)
                        .testTag(MatchupEditorTestTags.quantity(row.action, row.name)),
                )
                FilledTonalIconButton(
                    shape = MaterialTheme.tokens.shapes.chip,
                    onClick = { actions.onIncrement(row) },
                    enabled = row.canIncrement,
                    modifier = Modifier.testTag(MatchupEditorTestTags.increment(row.action, row.name)),
                ) {
                    Icon(
                        Icons.Filled.Add,
                        contentDescription = stringResource(R.string.matchup_editor_add_copy, row.name),
                    )
                }
            }
        },
    )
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
    is SideboardIssue.TooManyCopies ->
        stringResource(R.string.matchup_issue_too_many, issue.requested, issue.available)
    is SideboardIssue.NonPositiveQuantity -> stringResource(R.string.matchup_issue_quantity)
}

@Composable
private fun IssuesBanner(validation: SideboardValidation, onFitToDeck: () -> Unit) {
    Surface(
        color = MaterialTheme.tokens.colors.errorContainer,
        contentColor = MaterialTheme.tokens.colors.onErrorContainer,
        shape = MaterialTheme.tokens.shapes.card,
        border = BorderStroke(MaterialTheme.tokens.shapes.borderWidth, MaterialTheme.tokens.colors.error),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.m, vertical = Spacing.s),
    ) {
        Column(Modifier.padding(Spacing.m)) {
            val inIssues = validation.issues.count { it.action == SideboardAction.IN }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Icon(Icons.Filled.Warning, contentDescription = stringResource(R.string.notice_error))
                Text(stringResource(R.string.matchup_editor_issues, inIssues, validation.issues.size - inIssues))
            }
            TertiaryButton(onClick = onFitToDeck) { Text(stringResource(R.string.matchup_editor_fit_to_deck)) }
        }
    }
}

/** Always visible: the IN/OUT balance and the save button. */
@Composable
private fun SaveBar(editor: EditorContent, order: PlayOrder, isSaving: Boolean, actions: MatchupEditorActions) {
    Surface(color = MaterialTheme.tokens.colors.surfaceElevated) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.m, vertical = Spacing.s),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            if (editor.validation.isUnbalanced(order)) {
                Text(
                    stringResource(
                        R.string.matchup_editor_unbalanced,
                        editor.validation.totalIn(order),
                        editor.validation.totalOut(order),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.testTag(MatchupEditorTestTags.BALANCE_WARNING),
                )
            }
            if (editor.protectedOut.isNotEmpty()) {
                Text(
                    stringResource(
                        R.string.matchup_editor_protected_warning,
                        editor.protectedOut.joinToString(", "),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
            PrimaryButton(
                onClick = actions.onSave,
                enabled = editor.canSave && !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(MatchupEditorTestTags.SAVE),
            ) {
                Text(stringResource(R.string.action_save))
            }
        }
    }
}

@Composable
private fun EditorMenu(editor: EditorContent, actions: MatchupEditorActions) {
    var expanded by remember { mutableStateOf(false) }
    ThemedIconButton(onClick = { expanded = true }, modifier = Modifier.testTag(MatchupEditorTestTags.MENU)) {
        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.action_more))
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        DropdownMenuItem(
            text = {
                Text(
                    stringResource(
                        if (editor.isDirty) R.string.matchup_editor_copy_needs_save else R.string.action_copy,
                    ),
                )
            },
            enabled = !editor.isDirty,
            onClick = { expanded = false; actions.onCopy() },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.action_delete)) },
            onClick = { expanded = false; actions.onDeleteRequest() },
        )
    }
}

@Composable
private fun EditorDialogs(state: MatchupEditorUiState, editor: EditorContent?, actions: MatchupEditorActions) {
    if (state.isConfirmingDiscard) {
        AlertDialog(
            onDismissRequest = actions.onDiscardDismiss,
            title = { Text(stringResource(R.string.matchup_editor_discard_title)) },
            text = { Text(stringResource(R.string.matchup_editor_discard_message)) },
            confirmButton = {
                DestructiveButton(onClick = actions.onDiscardConfirm) {
                    Text(stringResource(R.string.matchup_editor_discard_confirm))
                }
            },
            dismissButton = {
                TertiaryButton(onClick = actions.onDiscardDismiss) {
                    Text(stringResource(R.string.matchup_editor_keep_editing))
                }
            },
        )
    }
    if (state.isConfirmingDelete && editor != null) {
        AlertDialog(
            onDismissRequest = actions.onDeleteDismiss,
            title = { Text(stringResource(R.string.matchup_delete_title)) },
            text = { Text(stringResource(R.string.matchup_delete_message, editor.draft.opponentName)) },
            confirmButton = {
                DestructiveButton(onClick = actions.onDeleteConfirm) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TertiaryButton(onClick = actions.onDeleteDismiss) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun MatchupEditorPreview() {
    val rows = listOf(SideboardRow(1, "Pyroblast", SideboardAction.IN, quantity = 2, available = 3))
    ComboBreakerTheme {
        MatchupEditorContent(
            state = MatchupEditorUiState(
                content = UiState.Success(
                    EditorContent(
                        isNew = true,
                        draft = MatchupDraft("Blue Tron", DeckFormat.PAUPER, "", emptyList()),
                        rows = mapOf((PlayOrder.ON_THE_PLAY to SideboardAction.IN) to rows),
                        validation = SideboardValidation(emptyList(), mapOf(PlayOrder.ON_THE_PLAY to (2 to 0))),
                        isDirty = true,
                    ),
                ),
            ),
            actions = MatchupEditorActions(),
        )
    }
}
