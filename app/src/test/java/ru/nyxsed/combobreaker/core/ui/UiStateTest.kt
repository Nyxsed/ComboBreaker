package ru.nyxsed.combobreaker.core.ui

import app.cash.turbine.test
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException

class UiStateTest {

    @Test
    fun `emits Loading then Success`() = runTest {
        flowOf(listOf(1, 2)).asUiState().test {
            assertEquals(UiState.Loading, awaitItem())
            assertEquals(UiState.Success(listOf(1, 2)), awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun `emits Empty when predicate matches`() = runTest {
        flowOf(emptyList<Int>()).asUiState(isEmpty = List<Int>::isEmpty).test {
            assertEquals(UiState.Loading, awaitItem())
            assertEquals(UiState.Empty, awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun `AppException becomes Error with its AppError`() = runTest {
        flow<Int> { throw AppException(AppError.Storage) }.asUiState().test {
            assertEquals(UiState.Loading, awaitItem())
            assertEquals(UiState.Error(AppError.Storage), awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun `unexpected exception becomes Unknown error`() = runTest {
        flow<Int> { error("boom") }.asUiState().test {
            assertEquals(UiState.Loading, awaitItem())
            assertEquals(UiState.Error(AppError.Unknown), awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun `retry trigger re-collects the source`() = runTest {
        val trigger = RetryTrigger()
        var attempts = 0
        val source = MutableStateFlow(0)
        trigger.restartable {
            attempts++
            source
        }.test {
            assertEquals(0, awaitItem())
            trigger.retry()
            assertEquals(0, awaitItem())
            assertEquals(2, attempts)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `not found and invalid data are not retryable`() {
        assertFalse(AppError.NotFound.isRetryable)
        assertFalse(AppError.InvalidData.isRetryable)
        assertTrue(AppError.Network.isRetryable)
        assertTrue(AppError.Storage.isRetryable)
    }
}
