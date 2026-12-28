package ru.nyxsed.combobreaker.core.background

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.usecase.BackgroundRefreshOutcome

@RunWith(RobolectricTestRunner::class)
class MaintenanceWorkerTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun worker(refresh: suspend () -> AppResult<BackgroundRefreshOutcome>): MaintenanceWorker {
        val factory = object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters,
            ): ListenableWorker = MaintenanceWorker(appContext, workerParameters, refresh)
        }
        return TestListenableWorkerBuilder<MaintenanceWorker>(context)
            .setWorkerFactory(factory)
            .build()
    }

    @Test
    fun `a successful refresh ends with success`() = runTest {
        var calls = 0
        val worker = worker {
            calls++
            AppResult.Success(BackgroundRefreshOutcome(pricesUpdated = 2, cardsUpdated = 3))
        }

        assertEquals(ListenableWorker.Result.success(), worker.doWork())
        assertEquals(1, calls)
    }

    @Test
    fun `a network failure or a limit asks for a retry`() = runTest {
        assertEquals(
            ListenableWorker.Result.retry(),
            worker { AppResult.Failure(AppError.Network) }.doWork(),
        )
        assertEquals(
            ListenableWorker.Result.retry(),
            worker { AppResult.Failure(AppError.RateLimited(60)) }.doWork(),
        )
    }

    @Test
    fun `an unexpected failure ends with failure`() = runTest {
        assertEquals(
            ListenableWorker.Result.failure(),
            worker { AppResult.Failure(AppError.InvalidData) }.doWork(),
        )
    }

    @Test
    fun `an exception inside the refresh asks for a retry instead of crashing`() = runTest {
        assertEquals(
            ListenableWorker.Result.retry(),
            worker { error("boom") }.doWork(),
        )
    }
}
