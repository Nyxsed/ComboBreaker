package ru.nyxsed.combobreaker.feature.deckcoach.domain.repository

import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.MtgColor

/** Whether a card may be played in a format. */
enum class CardLegality { LEGAL, RESTRICTED, ILLEGAL }

/** What a card database says about a name. */
sealed interface CardLookup {
    data class Found(
        /** The card's name as the database writes it. */
        val name: String,
        val oracleId: String?,
        val typeLine: String?,
        val colorIdentity: Set<MtgColor>,
        /** Only the formats the database knows. */
        val legalities: Map<DeckFormat, CardLegality>,
        val pageUrl: String?,
    ) : CardLookup

    /** The database has no card of this name. */
    data object NotFound : CardLookup

    /** The database could not be asked. */
    data object Unavailable : CardLookup
}

/** A database of all cards, to check cards a deck does not have. */
interface CardCatalog {
    /** Looks for a card of exactly this name. Never throws, except for cancellation. */
    suspend fun find(name: String): CardLookup
}
