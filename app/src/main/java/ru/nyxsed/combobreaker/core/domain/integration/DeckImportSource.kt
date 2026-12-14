package ru.nyxsed.combobreaker.core.domain.integration

import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.model.Legality
import ru.nyxsed.combobreaker.core.model.MtgColor

/**
 * Contract of a deck import integration (text list, Moxfield link, ...).
 *
 * Implementations are bound into a Hilt `Set<DeckImportSource>` (`@IntoSet`).
 * [ru.nyxsed.combobreaker.core.domain.usecase.ImportDeckUseCase] picks a source by [kind] and
 * [canHandle], so adding a source touches neither screens nor use cases.
 */
interface DeckImportSource {
    val type: DeckSourceType

    val kind: ImportInputKind

    /** Quick offline check whether [input] looks like something this source understands. */
    fun canHandle(input: String): Boolean

    suspend fun import(input: String): AppResult<ImportedDeck>

    /**
     * The service's id of the deck [input] links to, found without the network; `null` for what
     * is not a deck link of this source.
     */
    fun externalDeckId(input: String): String? = null
}

/** What the user gives to the importer. */
enum class ImportInputKind {
    /** A link to a deck on an external service. Name and format come from the service. */
    LINK,

    /** A pasted deck list. Name and format are entered by the user. */
    TEXT,
}

/** Deck data produced by an import source, before it is saved to the local library. */
data class ImportedDeck(
    val source: DeckSource,
    val cards: List<ImportedDeckCard>,
    /**
     * Sections this source reports authoritatively. On re-import only these sections are replaced;
     * sections the source could not provide (e.g. after a fallback) are kept.
     */
    val providedBoards: Set<DeckBoard>,
    /** Deck name, if the source provides one. */
    val name: String? = null,
    /** Deck format, if the source provides one. */
    val format: DeckFormat? = null,
    val description: String? = null,
    /** Non-fatal problems the user should know about. */
    val warnings: List<ImportWarning> = emptyList(),
)

data class ImportedDeckCard(
    val cardName: String,
    val quantity: Int,
    val board: DeckBoard,
    val printing: CardPrinting = CardPrinting.Unknown,
    /** Printing-independent card data, if the source provides it. */
    val cardData: ImportedCardData? = null,
    /**
     * Whether sideboard plans may never take the card out. `null` keeps the choice stored in the
     * deck: an import does not know it and must not clear it.
     */
    val isProtected: Boolean? = null,
)

/** Printing-independent card data from a source; stored on the shared card row. */
data class ImportedCardData(
    val oracleId: String? = null,
    /** See [ru.nyxsed.combobreaker.core.model.Card.sourceKey]. */
    val sourceKey: String? = null,
    val manaCost: String? = null,
    val manaValue: Double? = null,
    val typeLine: String? = null,
    val oracleText: String? = null,
    val colors: Set<MtgColor> = emptySet(),
    val colorIdentity: Set<MtgColor> = emptySet(),
    val layout: String? = null,
    val power: String? = null,
    val toughness: String? = null,
    /** Only Scryfall knows them; stored together with the moment they were loaded. */
    val legalities: Map<DeckFormat, Legality> = emptyMap(),
)

sealed interface ImportWarning {
    /** Lines of a text list that could not be understood and were skipped. */
    data class UnrecognizedLines(val lines: List<String>) : ImportWarning

    /** The source could not provide these sections; existing ones are kept on re-import. */
    data class SectionsUnavailable(val boards: Set<DeckBoard>) : ImportWarning

    /** The source returned sections the app does not know; they were skipped. */
    data class UnsupportedSections(val names: List<String>) : ImportWarning

    /** The primary source refused the request; a reduced fallback source was used. */
    data object LimitedFallbackUsed : ImportWarning

    /** The source returns the companion mixed into the main deck. */
    data object CompanionMergedIntoMain : ImportWarning

    /** Scryfall has no card of these names: a typo, or a card that does not exist. */
    data class CardsNotFound(val names: List<String>) : ImportWarning

    /** The deck is saved, but Scryfall could not be asked for the data of its cards. */
    data object CardDataUnavailable : ImportWarning
}
