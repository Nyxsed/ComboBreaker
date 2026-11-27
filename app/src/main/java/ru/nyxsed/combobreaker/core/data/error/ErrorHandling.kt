package ru.nyxsed.combobreaker.core.data.error

import android.database.SQLException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import java.io.IOException
import java.io.InterruptedIOException
import kotlin.coroutines.cancellation.CancellationException

/*
 * Translation of technical exceptions into AppError. Only the data layer knows about
 * SQLite/IO/HTTP exceptions; everything above it sees AppError / AppException.
 */

/** Errors of local storage (Room, DataStore, files). */
fun Throwable.toLocalAppError(): AppError = when (this) {
    is AppException -> error
    is SQLException, is IOException -> AppError.Storage
    else -> AppError.Unknown
}

/** Errors of remote services (Retrofit/OkHttp + kotlinx.serialization). */
fun Throwable.toRemoteAppError(): AppError = when (this) {
    is AppException -> error
    is HttpException -> AppError.Remote(code())
    is SerializationException -> AppError.InvalidData
    // Socket read and whole-call timeouts of OkHttp.
    is InterruptedIOException -> AppError.Timeout
    is IOException -> AppError.Network
    else -> AppError.Unknown
}

/** Runs a one-shot local operation and wraps its outcome into [AppResult]. */
suspend fun <T> localCall(block: suspend () -> T): AppResult<T> = resultOf(block, Throwable::toLocalAppError)

/** Runs a one-shot request to a remote service and wraps its outcome into [AppResult]. */
suspend fun <T> remoteCall(block: suspend () -> T): AppResult<T> = resultOf(block, Throwable::toRemoteAppError)

/** Re-throws failures of a local data stream as [AppException] with a mapped [AppError]. */
fun <T> Flow<T>.mapLocalErrors(): Flow<T> = catch { cause ->
    throw cause as? AppException ?: AppException(cause.toLocalAppError(), cause)
}

private suspend fun <T> resultOf(
    block: suspend () -> T,
    mapError: (Throwable) -> AppError,
): AppResult<T> = try {
    AppResult.Success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    AppResult.Failure(mapError(e))
}
