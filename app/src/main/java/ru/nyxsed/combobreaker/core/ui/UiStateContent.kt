package ru.nyxsed.combobreaker.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import ru.nyxsed.combobreaker.core.designsystem.component.EmptyState
import ru.nyxsed.combobreaker.core.designsystem.component.ErrorState
import ru.nyxsed.combobreaker.core.designsystem.component.LoadingState

/**
 * Renders the four [UiState] cases with the shared design-system components.
 * [onRetry] is shown only for errors that can be fixed by retrying.
 */
@Composable
fun <T> UiStateContent(
    state: UiState<T>,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
    empty: @Composable () -> Unit = { EmptyState(title = "", modifier = modifier) },
    content: @Composable (T) -> Unit,
) {
    when (state) {
        UiState.Loading -> LoadingState(modifier)
        UiState.Empty -> empty()
        is UiState.Success -> content(state.data)
        is UiState.Error -> ErrorState(
            message = stringResource(state.error.messageRes()),
            onRetry = onRetry?.takeIf { state.error.isRetryable },
            modifier = modifier,
        )
    }
}
