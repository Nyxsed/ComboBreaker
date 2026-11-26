package ru.nyxsed.combobreaker.core.data.error

import app.cash.turbine.test
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import java.io.IOException

class ErrorHandlingTest {

    @Test
    fun `local call wraps value into Success`() = runTest {
        assertEquals(AppResult.Success(42), localCall { 42 })
    }

    @Test
    fun `local IO failure is a storage error`() = runTest {
        assertEquals(AppResult.Failure(AppError.Storage), localCall { throw IOException("disk") })
    }

    @Test
    fun `AppException keeps its error`() = runTest {
        assertEquals(AppResult.Failure(AppError.NotFound), localCall { throw AppException(AppError.NotFound) })
    }

    @Test
    fun `remote failures are mapped by type`() = runTest {
        val http404 = HttpException(Response.error<Any>(404, "".toResponseBody()))

        assertEquals(AppResult.Failure(AppError.Remote(404)), remoteCall { throw http404 })
        assertEquals(AppResult.Failure(AppError.Network), remoteCall { throw IOException("offline") })
        assertEquals(AppResult.Failure(AppError.InvalidData), remoteCall { throw SerializationException("bad") })
        assertEquals(AppResult.Failure(AppError.Unknown), remoteCall { error("bug") })
    }

    @Test(expected = CancellationException::class)
    fun `cancellation is not swallowed`() = runTest {
        localCall { throw CancellationException("cancelled") }
    }

    @Test
    fun `flow failure is rethrown as AppException`() = runTest {
        flow<Int> { throw IOException("db file") }.mapLocalErrors().test {
            val error = awaitError()
            assertTrue(error is AppException)
            assertEquals(AppError.Storage, (error as AppException).error)
        }
    }
}
