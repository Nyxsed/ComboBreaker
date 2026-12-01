package ru.nyxsed.combobreaker.feature.decks.diff

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens
import ru.nyxsed.combobreaker.core.domain.deck.CardChange
import ru.nyxsed.combobreaker.core.domain.deck.DeckDiff
import ru.nyxsed.combobreaker.core.ui.labelRes

/**
 * What an update would change in a deck: the cards that appear, disappear and change their number,
 * by section. Shown before a saved deck is overwritten, and on request to compare it with its source.
 *
 * @param confirmText the label of the button that applies the change; `null` for a comparison only.
 */
@Composable
fun DeckDiffDialog(
    diff: DeckDiff,
    title: String,
    confirmText: String?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                if (diff.isEmpty) {
                    Text(stringResource(R.string.diff_identical), style = MaterialTheme.typography.bodyMedium)
                } else {
                    DiffBody(diff)
                }
            }
        },
        confirmButton = {
            if (confirmText != null) {
                TertiaryButton(onClick = onConfirm) { Text(confirmText) }
            } else {
                TertiaryButton(onClick = onDismiss) { Text(stringResource(R.string.diff_close)) }
            }
        },
        dismissButton = {
            if (confirmText != null) {
                TertiaryButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}

@Composable
private fun DiffBody(diff: DeckDiff) {
    diff.renamedTo?.let { Text(stringResource(R.string.diff_renamed, it), style = MaterialTheme.typography.bodyMedium) }
    diff.newFormat?.let {
        Text(
            stringResource(R.string.diff_new_format, stringResource(it.labelRes())),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    if (diff.cardChangeCount > 0) {
        Text(
            stringResource(R.string.diff_summary, diff.added.size, diff.removed.size, diff.changed.size),
            style = MaterialTheme.typography.bodyMedium,
        )
        ChangeList(stringResource(R.string.diff_added), diff.added) { "+${it.after} ${it.cardName}" }
        ChangeList(stringResource(R.string.diff_removed), diff.removed) { "−${it.before} ${it.cardName}" }
        ChangeList(stringResource(R.string.diff_changed), diff.changed) { "${it.cardName}: ${it.before} → ${it.after}" }
        Text(
            stringResource(R.string.diff_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.tokens.colors.textSecondary,
        )
    }
}

@Composable
private fun ChangeList(heading: String, changes: List<CardChange>, line: (CardChange) -> String) {
    if (changes.isEmpty()) return
    Text(heading, style = MaterialTheme.tokens.typography.technicalLabel, color = MaterialTheme.tokens.colors.textSecondary)
    changes.take(MAX_LINES).forEach { change ->
        Text(
            stringResource(R.string.diff_line, line(change), stringResource(change.board.labelRes())),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    if (changes.size > MAX_LINES) {
        Text(stringResource(R.string.diff_more, changes.size - MAX_LINES), style = MaterialTheme.typography.bodySmall)
    }
}

private const val MAX_LINES = 40
