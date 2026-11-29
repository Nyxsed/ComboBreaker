package ru.nyxsed.combobreaker.feature.matchups.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.DestructiveButton
import ru.nyxsed.combobreaker.core.designsystem.component.SecondaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.SparklesIcon
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedIconButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedTextField
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.model.MatchupComment
import ru.nyxsed.combobreaker.core.ui.formatAsLocalDateTime

/** A comment being edited in its dialog. */
data class CommentEdit(val commentId: Long, val text: String)

/**
 * Regeneration of the plan and the comments about played matches, of a saved matchup. The comments
 * are stored on their own: editing them is not a change of the matchup draft.
 */
internal fun LazyListScope.matchupHistory(
    editor: EditorContent,
    state: MatchupEditorUiState,
    actions: MatchupEditorActions,
) {
    if (editor.isNew) return
    item(key = "regenerate") {
        Column(Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s)) {
            SecondaryButton(
                onClick = actions.onRegenerate,
                // The assistant works with the saved matchup, so unsaved changes would be lost.
                enabled = !editor.isDirty,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(MatchupEditorTestTags.REGENERATE),
            ) {
                Icon(SparklesIcon, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(Spacing.s))
                Text(stringResource(R.string.matchup_regenerate))
            }
            Text(
                if (editor.isDirty) {
                    stringResource(R.string.matchup_regenerate_needs_save)
                } else {
                    stringResource(R.string.matchup_regenerate_info, state.comments.size)
                },
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = Spacing.xs),
            )
        }
    }
    item(key = "comments_header") {
        val title = stringResource(R.string.matchup_comments_title, state.comments.size)
        TertiaryButton(
            onClick = actions.onToggleComments,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.s)
                .testTag(MatchupEditorTestTags.COMMENTS),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Icon(
                if (state.areCommentsShown) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = stringResource(
                    if (state.areCommentsShown) R.string.matchup_comments_hide else R.string.matchup_comments_show,
                ),
            )
        }
    }
    if (!state.areCommentsShown) return
    if (state.comments.isEmpty()) {
        item(key = "no_comments") {
            Text(
                stringResource(R.string.matchup_comments_empty),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
            )
        }
    }
    // The newest first: they are what the player has just written.
    items(state.comments.asReversed(), key = { "comment_${it.id}" }) { comment ->
        CommentRow(comment, actions)
        HorizontalDivider()
    }
}

@Composable
private fun CommentRow(comment: MatchupComment, actions: MatchupEditorActions) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Spacing.m, top = Spacing.xs, bottom = Spacing.xs, end = Spacing.xs)
            .testTag(MatchupEditorTestTags.comment(comment.id)),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                comment.createdAt.formatAsLocalDateTime(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SelectionContainer {
                Text(comment.text, style = MaterialTheme.typography.bodyLarge)
            }
        }
        ThemedIconButton(
            onClick = { actions.onCommentEdit(comment) },
            modifier = Modifier.testTag(MatchupEditorTestTags.editComment(comment.id)),
        ) { Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.action_edit)) }
        ThemedIconButton(
            onClick = { actions.onCommentDeleteRequest(comment) },
            modifier = Modifier.testTag(MatchupEditorTestTags.deleteComment(comment.id)),
        ) { Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete)) }
    }
}

@Composable
internal fun CommentDialogs(state: MatchupEditorUiState, actions: MatchupEditorActions) {
    state.commentEdit?.let { edit ->
        AlertDialog(
            onDismissRequest = actions.onCommentEditDismiss,
            title = { Text(stringResource(R.string.matchup_comment_edit_title)) },
            text = {
                ThemedTextField(
                    value = edit.text,
                    onValueChange = actions.onCommentEditChange,
                    minLines = 4,
                    maxLines = 10,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(MatchupEditorTestTags.COMMENT_FIELD),
                )
            },
            confirmButton = {
                TertiaryButton(
                    onClick = actions.onCommentEditSave,
                    enabled = edit.text.isNotBlank(),
                    modifier = Modifier.testTag(MatchupEditorTestTags.COMMENT_SAVE),
                ) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TertiaryButton(onClick = actions.onCommentEditDismiss) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    if (state.commentPendingDeletion != null) {
        AlertDialog(
            onDismissRequest = actions.onCommentDeleteDismiss,
            title = { Text(stringResource(R.string.matchup_comment_delete_title)) },
            text = { Text(stringResource(R.string.matchup_comment_delete_message)) },
            confirmButton = {
                DestructiveButton(
                    onClick = actions.onCommentDeleteConfirm,
                    modifier = Modifier.testTag(MatchupEditorTestTags.COMMENT_DELETE),
                ) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TertiaryButton(onClick = actions.onCommentDeleteDismiss) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}
