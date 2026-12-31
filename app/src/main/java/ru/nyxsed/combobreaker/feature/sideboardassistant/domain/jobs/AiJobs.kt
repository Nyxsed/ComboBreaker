package ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import ru.nyxsed.combobreaker.core.domain.background.BackgroundWork
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import java.time.Clock
import javax.inject.Inject
import javax.inject.Qualifier
import javax.inject.Singleton

/** The scope of requests that must outlive the screens. It runs on the main thread. */
@Qualifier
annotation class AiJobScope

enum class AiJobKind { PLAN, DISCOVERY, COACH, SIDEBOARD_ADVICE }

sealed interface AiJobState {
    data object Running : AiJobState

    /** @param payload what the screen that asked needs to show the result. */
    data class Done(val payload: Any) : AiJobState

    /** @param payload the answer, if one came and can be shown with what is wrong with it. */
    data class Failed(val failure: GenerationFailure, val payload: Any? = null) : AiJobState
}

/** @param title what is asked about, e.g. the opponent; empty for a discovery. */
data class AiJob(
    val id: Long,
    val deckId: Long,
    val kind: AiJobKind,
    val title: String,
    val state: AiJobState = AiJobState.Running,
) {
    val isRunning: Boolean get() = state == AiJobState.Running
}

/**
 * The AI requests of the app. They go on when the screen that asked is left, and a finished one
 * stays known until that screen has taken its result or, if it failed, until the user hides it.
 * Nothing survives the end of the process.
 *
 * Used only from the main thread.
 */
@Singleton
class AiJobs @Inject constructor(
    @AiJobScope private val scope: CoroutineScope,
    private val backgroundWork: BackgroundWork,
    clock: Clock,
) {
    private val state = MutableStateFlow<List<AiJob>>(emptyList())
    val jobs: StateFlow<List<AiJob>> = state.asStateFlow()

    private val running = mutableMapOf<Long, Job>()
    private val left = mutableSetOf<Long>()
    private val slots = Semaphore(MAX_PARALLEL_REQUESTS)

    // From the time, so that an id kept by a restored screen never means a newer job.
    private var nextId = clock.millis()

    operator fun get(id: Long?): AiJob? = state.value.firstOrNull { it.id == id }

    /** @param block does the work and tells how it ended; it gets the id of the job. */
    fun start(deckId: Long, kind: AiJobKind, title: String, block: suspend (id: Long) -> AiJobState): Long {
        val id = nextId++
        state.update { it + AiJob(id, deckId, kind, title) }
        val job = scope.launch {
            // Each request ends on its own. A queued one is kept alive too: the service cannot
            // be started again from the background.
            val end = backgroundWork.keepAlive {
                slots.withPermit {
                    try {
                        block(id)
                    } catch (e: AppException) {
                        AiJobState.Failed(GenerationFailure.Storage(e.error))
                    }
                }
            }
            finish(id, end)
        }
        running[id] = job
        job.invokeOnCompletion { running.remove(id) }
        return id
    }

    private fun finish(id: Long, end: AiJobState) {
        // Nobody waits for the result of a left job; its failure is still shown.
        val isForgotten = id in left && end is AiJobState.Done
        state.update { jobs ->
            if (isForgotten) {
                jobs.filterNot { it.id == id }
            } else {
                jobs.map { if (it.id == id) it.copy(state = end) else it }
            }
        }
    }

    /** The screen that asked is gone: the job goes on and ends on its own. */
    fun leave(id: Long) {
        val job = get(id) ?: return
        if (job.state is AiJobState.Done) remove(id) else left += id
    }

    fun isLeft(id: Long): Boolean = id in left

    /** A new screen waits for a job that an earlier one left. */
    fun adopt(id: Long) {
        left -= id
    }

    /** Stops waiting. A request that has left the device may still be processed and billed. */
    fun cancel(ids: Collection<Long>) {
        // The latest first: they are the ones waiting for a free slot, and stopping a running
        // request first would hand its slot to one of them, which would then be sent.
        ids.sortedDescending().forEach { running.remove(it)?.cancel() }
        state.update { jobs -> jobs.filterNot { it.id in ids } }
    }

    /** Forgets a finished job. */
    fun remove(id: Long) {
        if (get(id)?.isRunning == true) return
        state.update { jobs -> jobs.filterNot { it.id == id } }
    }

    private companion object {
        /** A few at a time, to stay within the rate limits of the services. */
        const val MAX_PARALLEL_REQUESTS = 2
    }
}

/** What a failed job could not do. */
fun AppError.asFailure(): GenerationFailure = GenerationFailure.Storage(this)
