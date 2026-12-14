package ru.nyxsed.combobreaker.core.domain.integration

import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.CardRuling

/** A card as the card database (Scryfall) describes it. */
data class ScryfallCard(
    /** The id of this printing in the database. */
    val id: String,
    /** The card's name as the database writes it; `A // B` for a card with two faces. */
    val name: String,
    /** Printing-independent data, including the legality in the formats. */
    val data: ImportedCardData,
    /** The printing the database chose for the answer. */
    val printing: CardPrinting,
    /** A small picture, for lists. The database's own address: it is not limited like the API. */
    val smallImageUrl: String? = null,
    /** A picture for the page of the card. */
    val imageUrl: String? = null,
)

/** The answer to a lookup by names. */
data class CardBatch(
    val found: List<ScryfallCard>,
    /** The requested names the database has no card of. */
    val notFound: List<String>,
)

/**
 * A printing as the card itself names it: the set code printed at its bottom and the collector
 * number in that set. Used for cards whose name cannot be read (another language, a bad photo).
 */
data class PrintingRef(val setCode: String, val collectorNumber: String)

/** The answer to a lookup by printings. */
data class PrintingBatch(
    /** The card of each printing that exists. */
    val found: Map<PrintingRef, ScryfallCard>,
    /** The requested printings the database has no card of. */
    val notFound: List<PrintingRef>,
)

data class CardSearchPage(
    val cards: List<ScryfallCard>,
    /** How many cards match the query in all pages. */
    val totalCards: Int,
    val hasMore: Boolean,
)

/** The card database: cards by name, a search by the text of cards, and rulings. */
interface CardDataSource {

    /** At most [MAX_NAMES] names at a time. A card is found by its full name or the front face's. */
    suspend fun findByNames(names: List<String>): AppResult<CardBatch>

    /**
     * At most [MAX_NAMES] printings at a time, by the set code and collector number printed on the
     * card. The card is returned as the database writes it, in English.
     */
    suspend fun findByPrintings(printings: List<PrintingRef>): AppResult<PrintingBatch>

    /**
     * Cards matching [query] in the database's own search syntax (name, text, type, colors, ...),
     * one per card name, [page] counted from 1. A query that matches nothing is an empty page.
     */
    suspend fun search(query: String, page: Int = 1): AppResult<CardSearchPage>

    /** The card with this database id; [ru.nyxsed.combobreaker.core.domain.error.AppError.NotFound] if there is none. */
    suspend fun card(scryfallId: String): AppResult<ScryfallCard>

    /** The rulings of the card with this database id (the printing does not matter). */
    suspend fun rulings(scryfallId: String): AppResult<List<CardRuling>>

    companion object {
        const val MAX_NAMES = 75
    }
}
