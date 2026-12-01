package ru.nyxsed.combobreaker.core.background

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import ru.nyxsed.combobreaker.core.domain.background.BackgroundWork

/**
 * Counts the running work and starts the service that keeps the process alive for it. The service
 * watches [active] and stops itself: stopping it from here could come before it is in the
 * foreground, which the system treats as a crash.
 */
class ForegroundBackgroundWork(private val startService: () -> Unit) : BackgroundWork {

    private val running = MutableStateFlow(0)

    /** How much work is running now. */
    val active: StateFlow<Int> = running.asStateFlow()

    override suspend fun <T> keepAlive(block: suspend () -> T): T {
        val wasIdle = running.getAndUpdate { it + 1 } == 0
        try {
            if (wasIdle) startService()
            return block()
        } finally {
            running.update { it - 1 }
        }
    }
}
