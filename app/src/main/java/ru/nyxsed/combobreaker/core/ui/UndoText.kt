package ru.nyxsed.combobreaker.core.ui

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.domain.undo.PendingDeletion

/** Message of the snackbar that offers to undo a deletion. */
@Composable
fun PendingDeletion.message(): String = when (kind) {
    PendingDeletion.Kind.DECK -> stringResource(R.string.deck_deleted_undo, name)
    PendingDeletion.Kind.MATCHUP -> stringResource(R.string.matchup_deleted_undo, name)
}

/** Shows the undo offer for [deletion] and reports the user's choice. */
@Composable
fun UndoDeletionEffect(
    deletion: PendingDeletion?,
    snackbarHostState: SnackbarHostState,
    onUndo: (Long) -> Unit,
    onDismiss: (Long) -> Unit,
) {
    val message = deletion?.message()
    val undoLabel = stringResource(R.string.action_undo)
    LaunchedEffect(deletion?.id) {
        if (deletion != null && message != null) {
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Indefinite,
            )
            when (result) {
                SnackbarResult.ActionPerformed -> onUndo(deletion.id)
                SnackbarResult.Dismissed -> onDismiss(deletion.id)
            }
        }
    }
}
