package ru.nyxsed.combobreaker.core.background

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.withTimeoutOrNull
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.usecase.BackgroundRefreshOutcome
import kotlin.coroutines.cancellation.CancellationException

/**
 * Refreshes stale wish list prices and library card data in the background.
 * The work is cut short before WorkManager's own time limit; what was saved so far stays,
 * and the rest is taken up by the next retry.
 */
class MaintenanceWorker(
    appContext: Context,
    params: WorkerParameters,
    private val refresh: suspend () -> AppResult<BackgroundRefreshOutcome>,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val result = try {
            withTimeoutOrNull(WORK_TIME_BUDGET_MILLIS) { refresh() } ?: return Result.retry()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return Result.retry()
        }
        return when (result) {
            is AppResult.Success -> Result.success()
            is AppResult.Failure -> if (result.error.isRetryable) Result.retry() else Result.failure()
        }
    }

    private val AppError.isRetryable: Boolean
        get() = this == AppError.Network ||
            this == AppError.Timeout ||
            this == AppError.Storage ||
            this is AppError.RateLimited ||
            (this is AppError.Remote && httpCode >= 500)

    companion object {
        /** Less than WorkManager's limit of about ten minutes, leaving time to save and finish. */
        const val WORK_TIME_BUDGET_MILLIS = 8 * 60_000L
    }
}
