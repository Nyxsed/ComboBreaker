package ru.nyxsed.combobreaker.core.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException

/**
 * Common state of screen content loaded from a data stream.
 * Screens with extra state (dialogs, input) keep it in their own immutable state class next to a [UiState].
 */
sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>

    /** Data loaded successfully but there is nothing to show. */
    data object Empty : UiState<Nothing>

    data class Success<out T>(val data: T) : UiState<T>

    data class Error(val error: AppError) : UiState<Nothing>
}

/** Whether repeating the same operation may succeed. */
val AppError.isRetryable: Boolean
    get() = when (this) {
        AppError.Network, AppError.Timeout, is AppError.RateLimited, is AppError.Remote,
        AppError.Storage, AppError.Unknown,
        -> true
        AppError.NotFound, AppError.InvalidData, AppError.UnsupportedLink,
        AppError.DeckNotAvailable, AppError.NotAWishlist, AppError.EmptyDeckList, AppError.DeckNameRequired,
        AppError.OpponentNameRequired, AppError.InvalidSideboardPlan, AppError.DeckTooLarge, AppError.InvalidQuery,
        -> false
    }

/**
 * Converts a data stream into [UiState]: `Loading` first, then `Success`/`Empty` for each value,
 * and `Error` if the stream fails. Errors other than [AppException] are reported as [AppError.Unknown].
 */
fun <T> Flow<T>.asUiState(isEmpty: (T) -> Boolean = { false }): Flow<UiState<T>> =
    map<T, UiState<T>> { if (isEmpty(it)) UiState.Empty else UiState.Success(it) }
        .onStart { emit(UiState.Loading) }
        .catch { cause -> emit(UiState.Error((cause as? AppException)?.error ?: AppError.Unknown)) }

/** Lets a ViewModel restart a failed data stream ("Retry" button). */
class RetryTrigger {
    private val retries = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    fun retry() {
        retries.tryEmit(Unit)
    }

    /** Collects [source] now and re-collects it from scratch on every [retry]. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun <T> restartable(source: () -> Flow<T>): Flow<T> =
        retries.onStart { emit(Unit) }.flatMapLatest { source() }
}
