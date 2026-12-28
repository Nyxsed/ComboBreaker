package ru.nyxsed.combobreaker.core.domain.undo

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult

@OptIn(ExperimentalCoroutinesApi::class)
class PendingDeletionManagerTest {

    @Test
    fun `deletion waits for the undo window and then runs`() = runTest {
        val manager = PendingDeletionManager(backgroundScope)
        var deleted = 0

        val id = manager.scheduleDeck(1, "Deck") {
            deleted++
            AppResult.Success(Unit)
        }

        assertEquals(1, manager.deletions.value.size)
        assertEquals(PendingDeletion.Kind.DECK, manager.deletions.value.single().kind)
        assertEquals(1L, manager.deletions.value.single().deckId)

        advanceTimeBy(PendingDeletionManager.UNDO_WINDOW_MILLIS - 1)
        runCurrent()
        assertEquals(0, deleted)

        advanceTimeBy(2)
        runCurrent()
        assertEquals(1, deleted)
        assertTrue(manager.deletions.value.isEmpty())
        assertTrue(id > 0)
    }

    @Test
    fun `undo cancels the deletion and the data stays`() = runTest {
        val manager = PendingDeletionManager(backgroundScope)
        var deleted = 0

        val id = manager.scheduleMatchup(1, 7, "Elves") {
            deleted++
            AppResult.Success(Unit)
        }
        assertTrue(manager.undo(id))
        assertTrue(manager.deletions.value.isEmpty())

        advanceTimeBy(PendingDeletionManager.UNDO_WINDOW_MILLIS + 1)
        runCurrent()
        assertEquals(0, deleted)
        assertFalse(manager.undo(id))
    }

    @Test
    fun `a failed deletion removes the entry and reports the error`() = runTest {
        val manager = PendingDeletionManager(backgroundScope)
        val errors = mutableListOf<AppError>()
        backgroundScope.launch { manager.lastError.collect { error -> if (error != null) errors += error } }
        runCurrent()

        manager.scheduleDeck(1, "Deck") { AppResult.Failure(AppError.Storage) }
        advanceTimeBy(PendingDeletionManager.UNDO_WINDOW_MILLIS + 1)
        runCurrent()

        assertEquals(listOf(AppError.Storage), errors)
        assertTrue(manager.deletions.value.isEmpty())

        manager.clearError()
        assertEquals(null, manager.lastError.value)
    }

    @Test
    fun `a new deletion finishes the previous one immediately`() = runTest {
        val manager = PendingDeletionManager(backgroundScope)
        val deleted = mutableListOf<String>()

        manager.scheduleDeck(1, "First") {
            deleted += "first"
            AppResult.Success(Unit)
        }
        manager.scheduleDeck(2, "Second") {
            deleted += "second"
            AppResult.Success(Unit)
        }
        runCurrent()

        assertEquals(listOf("first"), deleted)
        assertEquals(listOf(2L), manager.deletions.value.map { it.deckId })

        advanceTimeBy(PendingDeletionManager.UNDO_WINDOW_MILLIS + 1)
        runCurrent()
        assertEquals(listOf("first", "second"), deleted)
    }

    @Test
    fun `dismissing the undo offer deletes at once`() = runTest {
        val manager = PendingDeletionManager(backgroundScope)
        var deleted = 0

        val id = manager.scheduleDeck(1, "Deck") {
            deleted++
            AppResult.Success(Unit)
        }
        manager.dismiss(id)
        assertTrue(manager.deletions.value.single().isDeleting)
        assertFalse(manager.undo(id))
        runCurrent()

        assertEquals(1, deleted)
        assertTrue(manager.deletions.value.isEmpty())
    }

    @Test
    fun `a new deletion after a dismissed one is the only undo offer`() = runTest {
        val manager = PendingDeletionManager(backgroundScope)
        val releaseFirst = CompletableDeferred<Unit>()
        val deleted = mutableListOf<String>()

        val first = manager.scheduleDeck(1, "First") {
            releaseFirst.await()
            deleted += "first"
            AppResult.Success(Unit)
        }
        manager.dismiss(first)
        val second = manager.scheduleDeck(2, "Second") {
            deleted += "second"
            AppResult.Success(Unit)
        }

        val undoable = manager.deletions.value.filterNot { it.isDeleting }
        assertEquals(listOf(2L), undoable.map { it.deckId })
        assertFalse(manager.undo(first))
        assertTrue(manager.undo(second))

        releaseFirst.complete(Unit)
        runCurrent()
        assertEquals(listOf("first"), deleted)
        assertTrue(manager.deletions.value.isEmpty())
    }
}
