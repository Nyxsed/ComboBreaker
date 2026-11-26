package ru.nyxsed.combobreaker.core.model

/**
 * A Magic: The Gathering card known to the app.
 *
 * Cards are stored once and shared between decks and matchups. Only [name] is required:
 * text deck lists contain nothing but names, richer data can be filled in by later integrations.
 */
data class Card(
    val id: Long,
    val name: String,
    val manaCost: String? = null,
    val typeLine: String? = null,
    val oracleText: String? = null,
    val colorIdentity: Set<MtgColor> = emptySet(),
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
