package ru.nyxsed.combobreaker.feature.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.feature.backup.data.BackupChange
import ru.nyxsed.combobreaker.feature.backup.data.BackupFile
import ru.nyxsed.combobreaker.feature.backup.data.BackupFormat
import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupResult

class BackupFormatTest {

    /** A file of version 1, written before matchups had a plan for each play order. */
    private val versionOne = """
        {"format":"combobreaker-backup","version":1,"createdAt":1,
         "cards":[{"id":1,"name":"Pyroblast"},{"id":2,"name":"Lava Spike"}],
         "decks":[{"id":7,"name":"Burn","format":"PAUPER","source":{"type":"MANUAL"},"createdAt":1,"updatedAt":1,
           "cards":[{"cardId":1,"board":"SIDEBOARD","quantity":3},{"cardId":2,"board":"MAIN","quantity":4}],
           "matchups":[{"opponentName":"Mono Blue","format":"PAUPER","notes":"Be patient","createdAt":1,"updatedAt":1,
             "changes":[{"cardId":1,"action":"IN","quantity":2},{"cardId":2,"action":"OUT","quantity":2}]}]}]}
    """.trimIndent()

    @Test
    fun `the one plan of a version 1 file serves both play orders, like the database migration`() {
        val file = (BackupFormat.read(versionOne) as BackupResult.Success<BackupFile>).value

        val matchup = file.decks.single().matchups.single()
        assertEquals("Be patient", matchup.notes)
        assertEquals("Be patient", matchup.notesOnTheDraw)
        assertEquals(
            PlayOrder.entries.flatMap { order ->
                listOf(BackupChange(1, SideboardAction.IN, 2, order), BackupChange(2, SideboardAction.OUT, 2, order))
            },
            matchup.changes,
        )
    }

    @Test
    fun `the maybeboard of an older file is left out and the rest is read`() {
        val withMaybeboard = versionOne.replace(
            """{"cardId":2,"board":"MAIN","quantity":4}""",
            """{"cardId":2,"board":"MAIN","quantity":4},{"cardId":2,"board":"MAYBEBOARD","quantity":1}""",
        )

        val deck = (BackupFormat.read(withMaybeboard) as BackupResult.Success<BackupFile>).value.decks.single()

        assertEquals(listOf(DeckBoard.SIDEBOARD to 3, DeckBoard.MAIN to 4), deck.cards.map { it.board to it.quantity })
    }

    @Test
    fun `a file of the current version is read as it is`() {
        val current = versionOne.replace("\"version\":1", "\"version\":${BackupFormat.VERSION}")

        val matchup = (BackupFormat.read(current) as BackupResult.Success<BackupFile>).value.decks.single().matchups.single()

        assertEquals(null, matchup.notesOnTheDraw)
        assertEquals(listOf(PlayOrder.ON_THE_PLAY), matchup.changes.map { it.playOrder }.distinct())
    }

    @Test
    fun `a file written before the wish list has an empty one`() {
        val file = (BackupFormat.read(versionOne) as BackupResult.Success<BackupFile>).value

        assertTrue(file.wishlist.isEmpty())
    }
}
