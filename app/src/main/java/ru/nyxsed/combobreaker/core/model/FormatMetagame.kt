package ru.nyxsed.combobreaker.core.model

import java.time.Instant

/** The player's description of the local metagame of a format: free text, one per format. */
data class FormatMetagame(
    val format: DeckFormat,
    val text: String,
    val updatedAt: Instant,
)

/** The text for [format], or `null` if the player has not written one. */
fun List<FormatMetagame>.textOf(format: DeckFormat): String? = firstOrNull { it.format == format }?.text
