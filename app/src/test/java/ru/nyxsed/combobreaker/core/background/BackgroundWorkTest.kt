package ru.nyxsed.combobreaker.core.background

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BackgroundWorkTest {

    private var starts = 0
    private val work = ForegroundBackgroundWork { starts++ }

    @Test
    fun `one start covers all work that overlaps`() = runTest(UnconfinedTestDispatcher()) {
        val first = CompletableDeferred<Unit>()
        val second = CompletableDeferred<Unit>()

        launch { work.keepAlive { first.await() } }
        launch { work.keepAlive { second.await() } }
        assertEquals(2, work.active.value)
        first.complete(Unit)
        assertEquals(1, work.active.value)
        second.complete(Unit)

        assertEquals(0, work.active.value)
        assertEquals(1, starts)
    }

    @Test
    fun `cancelled and failed work ends, and later work starts the service again`() =
        runTest(UnconfinedTestDispatcher()) {
            val job = launch { work.keepAlive { CompletableDeferred<Unit>().await() } }
            job.cancel()
            assertEquals(0, work.active.value)

            runCatching { work.keepAlive { error("failed") } }

            assertEquals(0, work.active.value)
            assertEquals(2, starts)
        }
}
