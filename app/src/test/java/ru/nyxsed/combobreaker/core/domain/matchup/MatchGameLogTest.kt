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
    fun `seen cards come from every game of the matchup without duplicates`() {
        val games = listOf(
            game(6, GameResult.LOSS, gameNumber = 3, seen = listOf("Bojuka Bog")),
            game(5, GameResult.WIN, gameNumber = 2, seen = listOf("Relic of Progenitus")),
            game(4, GameResult.LOSS, gameNumber = 1, seen = listOf("Old card")),
            game(3, GameResult.WIN, gameNumber = 3),
            game(2, GameResult.LOSS, gameNumber = 2, seen = listOf("relic of progenitus")),
            game(1, GameResult.WIN, gameNumber = 1),
        )

        assertEquals(
            listOf("Bojuka Bog", "Relic of Progenitus", "Old card"),
            games.seenCards(),
        )
    }

    private fun game(
        id: Long,
        result: GameResult,
        gameNumber: Int = 1,
        seen: List<String> = emptyList(),
    ) = MatchGame(
        id = id,
        deckId = 1,
        matchupId = 1,
        gameNumber = gameNumber,
        result = result,
        playOrder = PlayOrder.ON_THE_PLAY,
        seenCards = seen,
        playedAt = TestData.NOW,
    )
}
