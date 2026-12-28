package ru.nyxsed.combobreaker.core.model

import java.time.Instant

/** The outcome of one played game. */
enum class GameResult { WIN, LOSS, DRAW }

/** One played game of a matchup, with the opponent's cards the player saw in it. */
data class MatchGame(
    val id: Long,
    val deckId: Long,
    val matchupId: Long,
    /** 1, 2 or 3 in a best-of-three match. */
    val gameNumber: Int,
    val result: GameResult,
    val playOrder: PlayOrder,
    /** Names of the opponent's cards seen by the player, in the order entered. */
    val seenCards: List<String>,
    val playedAt: Instant,
)
