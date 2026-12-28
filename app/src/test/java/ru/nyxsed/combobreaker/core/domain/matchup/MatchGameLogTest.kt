package ru.nyxsed.combobreaker.core.domain.matchup

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.nyxsed.combobreaker.core.model.GameResult
import ru.nyxsed.combobreaker.core.model.MatchGame
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.testutil.TestData

class MatchGameLogTest {

    @Test
    fun `seen cards are read one per line without blanks and duplicates`() {
        assertEquals(
            listOf("Relic of Progenitus", "Bojuka Bog"),
            parseSeenCards("  Relic of Progenitus \n\nrelic of progenitus\nBojuka Bog\n"),
        )
        assertEquals(
            "Relic of Progenitus\nBojuka Bog",
            formatSeenCards(listOf("Relic of Progenitus", "Bojuka Bog")),
        )
    }

    @Test
    fun `the tally counts wins losses and draws`() {
        val games = listOf(
            game(1, GameResult.WIN),
            game(2, GameResult.LOSS),
            game(3, GameResult.DRAW),
            game(4, GameResult.WIN),
        )

        assertEquals(GameTally(played = 4, wins = 2, losses = 1, draws = 1), games.tally())
    }

    @Test
    fun `the next game number follows the match within three games`() {
        assertEquals(1, nextGameNumber(null))
        assertEquals(2, nextGameNumber(1))
        assertEquals(3, nextGameNumber(2))
        assertEquals(1, nextGameNumber(3))
    }

    private fun game(id: Long, result: GameResult) = MatchGame(
        id = id,
        deckId = 1,
        matchupId = 1,
        gameNumber = 1,
        result = result,
        playOrder = PlayOrder.ON_THE_PLAY,
        seenCards = emptyList(),
        playedAt = TestData.NOW,
    )
}
