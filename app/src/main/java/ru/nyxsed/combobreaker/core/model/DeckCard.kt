package ru.nyxsed.combobreaker.core.model

/** A card inside a deck: which card, how many copies, in which section and which printing. */
data class DeckCard(
    val card: Card,
    val quantity: Int,
    val board: DeckBoard,
    val printing: CardPrinting = CardPrinting.Unknown,
    /** The card must stay in the main deck: sideboard plans never take it out. */
    val isProtected: Boolean = false,
)

/**
 * The concrete physical card of a deck entry, as given by the import source. All fields are
 * optional: a source provides what it has.
 */
data class CardPrinting(
    /** Card identifier inside the source service (Moxfield card id). */
    val sourceCardId: String? = null,
    /** Identifier of the concrete printing (Scryfall card id). */
    val printingId: String? = null,
    /** Set code of the printing, e.g. `MH2`. */
    val setCode: String? = null,
    val setName: String? = null,
    /** Collector number inside the set, e.g. `123` or `123a`. */
    val collectorNumber: String? = null,
    /** Scryfall rarity: `common`, `uncommon`, `rare`, `mythic`, `special`, `bonus`. */
    val rarity: String? = null,
    val finish: CardFinish? = null,
    /** The story text printed on this printing. */
    val flavorText: String? = null,
) {
    val isUnknown: Boolean get() = this == Unknown

    companion object {
        val Unknown = CardPrinting()
    }
}

/** Stored in the database by [name]: never rename existing entries without a Room migration. */
enum class CardFinish {
    NONFOIL,
    FOIL,
    ETCHED,
}

/**
 * Section of a deck. Declaration order is the display order.
 * Stored in the database by [name]: never rename existing entries without a Room migration.
 */
enum class DeckBoard {
    COMMANDER,
    COMPANION,

    /** Oathbreaker signature spells. */
    SIGNATURE_SPELLS,
    MAIN,
    SIDEBOARD,
    ATTRACTIONS,
    CONTRAPTIONS,
    STICKERS,
    PLANES,
    SCHEMES,
    TOKENS,
}
