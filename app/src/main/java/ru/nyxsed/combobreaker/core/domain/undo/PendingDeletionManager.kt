package ru.nyxsed.combobreaker.core.domain.undo

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import javax.inject.Inject
import javax.inject.Qualifier
import javax.inject.Singleton

/** The scope of delayed deletions; it runs on the main thread. */
@Qualifier
annotation class UndoScope

/**
 * A deletion waiting to happen. An entry with [isDeleting] set can no longer be undone: the
 * database is being changed, but the item stays hidden until that finishes.
 */
data class PendingDeletion(
    val id: Long,
    val kind: Kind,
    val deckId: Long?,
    val matchupId: Long?,
    val name: String,
    val isDeleting: Boolean = false,
) {
    enum class Kind { DECK, MATCHUP }
}

/**
 * Delayed deletion of decks and matchups with an undo window. The database is not touched until
 * the window ends, so undo is always safe. Nothing survives the end of the process: a deletion
 * that has not happened yet simply does not happen.
 *
 * Used only from the main thread.
 */
@Singleton
class PendingDeletionManager @Inject constructor(
    @UndoScope private val scope: CoroutineScope,
) {
    private val _deletions = MutableStateFlow<List<PendingDeletion>>(emptyList())
    val deletions: StateFlow<List<PendingDeletion>> = _deletions.asStateFlow()

    /** Error of the last finished deletion, shown once by the active screen. */
    private val _lastError = MutableStateFlow<AppError?>(null)
    val lastError: StateFlow<AppError?> = _lastError.asStateFlow()

    private data class Entry(
        val info: PendingDeletion,
        val delete: suspend () -> AppResult<Unit>,
        var timer: Job? = null,
        var isDeleting: Boolean = false,
    )

    private val entries = linkedMapOf<Long, Entry>()
    private var nextId = 1L

    fun scheduleDeck(deckId: Long, name: String, delete: suspend () -> AppResult<Unit>): Long =
        schedule(PendingDeletion.Kind.DECK, deckId, null, name, delete)

    fun scheduleMatchup(
        deckId: Long,
        matchupId: Long,
        name: String,
        delete: suspend () -> AppResult<Unit>,
    ): Long = schedule(PendingDeletion.Kind.MATCHUP, deckId, matchupId, name, delete)

    /** Cancels the deletion and keeps the data as it is. */
    fun undo(id: Long): Boolean {
        val entry = entries[id] ?: return false
        if (entry.isDeleting) return false
        entry.timer?.cancel()
        entries.remove(id)
        removeFromState(id)
        return true
    }

    /** The user closed the offer to undo: delete now without waiting for the time to run out. */
    fun dismiss(id: Long) {
        val entry = entries[id] ?: return
        if (entry.isDeleting) return
        entry.timer?.cancel()
        markDeleting(entry)
        scope.launch { finish(entry) }
    }

    fun clearError() {
        _lastError.value = null
    }

    private fun schedule(
        kind: PendingDeletion.Kind,
        deckId: Long,
        matchupId: Long?,
        name: String,
        delete: suspend () -> AppResult<Unit>,
    ): Long {
        // A new deletion closes the undo window of the previous one: the previous one is done now.
        entries.values.filterNot { it.isDeleting }.forEach { entry ->
            entry.timer?.cancel()
            markDeleting(entry)
            scope.launch { finish(entry) }
        }
        val id = nextId++
        val info = PendingDeletion(
            id = id,
            kind = kind,
            deckId = deckId,
            matchupId = matchupId,
            name = name,
        )
        val entry = Entry(info, delete)
        entries[id] = entry
        _deletions.update { it + info }
        entry.timer = scope.launch {
            delay(UNDO_WINDOW_MILLIS)
            if (entry.isDeleting) return@launch
            markDeleting(entry)
            finish(entry)
        }
        return id
    }

    /** Stops the undo offer immediately, before the database is touched. */
    private fun markDeleting(entry: Entry) {
        entry.isDeleting = true
        _deletions.update { list ->
            list.map { if (it.id == entry.info.id) it.copy(isDeleting = true) else it }
        }
    }

    private suspend fun finish(entry: Entry) {
        val result = entry.delete()
        entries.remove(entry.info.id)
        removeFromState(entry.info.id)
        if (result is AppResult.Failure) _lastError.value = result.error
    }

    private fun removeFromState(id: Long) {
        _deletions.update { list -> list.filterNot { it.id == id } }
    }

    companion object {
        const val UNDO_WINDOW_MILLIS = 5_000L
    }
}
