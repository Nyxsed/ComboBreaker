package ru.nyxsed.combobreaker.core.model

/**
 * A Magic: The Gathering card known to the app (one row per card name, i.e. printing-independent data).
 *
 * Only [name] is required: some sources (text lists) provide nothing but names. Sources with full
 * card data (Moxfield) fill the rest; the latest import wins.
 */
data class Card(
    val id: Long,
    val name: String,
    /** Stable cross-printing identifier (Scryfall Oracle ID), if a source provided it. */
    val oracleId: String? = null,
    /**
     * Another printing-independent identifier from an import source, prefixed with the source,
     * e.g. `moxfield:YnN3B` (Moxfield's `uniqueCardId`).
     */
    val sourceKey: String? = null,
    /** Mana cost in Scryfall notation, e.g. `{2}{G}{G}`. */
    val manaCost: String? = null,
    /** Mana value (converted mana cost). */
    val manaValue: Double? = null,
    val typeLine: String? = null,
    /** Rules text; for multi-faced cards the texts of all faces. */
    val oracleText: String? = null,
    val colors: Set<MtgColor> = emptySet(),
    val colorIdentity: Set<MtgColor> = emptySet(),
    /** Scryfall layout, e.g. `normal`, `transform`, `modal_dfc`, `token`. */
    val layout: String? = null,
    /** Of a creature or vehicle, as printed: may be `*`. For several faces, joined by ` // `. */
    val power: String? = null,
    val toughness: String? = null,
)

/** The five colors of Magic. [symbol] is the standard single-letter mana symbol. */
enum class MtgColor(val symbol: Char) {
    WHITE('W'),
    BLUE('U'),
    BLACK('B'),
    RED('R'),
    GREEN('G'),
    ;

    companion object {
        fun fromSymbol(symbol: Char): MtgColor? = entries.firstOrNull { it.symbol == symbol.uppercaseChar() }
    }
}
