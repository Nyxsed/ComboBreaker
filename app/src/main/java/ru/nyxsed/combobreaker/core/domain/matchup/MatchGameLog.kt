package ru.nyxsed.combobreaker.core.domain.matchup

import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.model.GameResult
import ru.nyxsed.combobreaker.core.model.MatchGame

/** Wins, losses, draws and the total number of recorded games. */
data class GameTally(
    val played: Int = 0,
    val wins: Int = 0,
    val losses: Int = 0,
    val draws: Int = 0,
)

fun List<MatchGame>.tally(): GameTally = GameTally(
    played = size,
    wins = count { it.result == GameResult.WIN },
    losses = count { it.result == GameResult.LOSS },
    draws = count { it.result == GameResult.DRAW },
)

/**
 * Reads card names typed one per line. Blank lines are ignored and cards of the same name are
 * kept once, whatever their case. Card names themselves may contain commas, so they are not split.
 */
fun parseSeenCards(text: String): List<String> = text.lineSequence()
    .map { it.trim() }
    .filter { it.isNotEmpty() }
    .distinctBy { CardNames.identityKey(it) }
    .toList()

fun formatSeenCards(cards: List<String>): String = cards.joinToString("\n")

/**
 * All distinct opponent cards the player saw in any recorded game of the matchup, newest records
 * first. Game count and match split do not matter: the plan is for the matchup as a whole.
 */
fun List<MatchGame>.seenCards(): List<String> = flatMap { it.seenCards }
    .distinctBy { CardNames.identityKey(it) }
