package ru.nyxsed.combobreaker.core.domain.symbol

/**
 * A game symbol that Mana Font can draw. The font holds one-color pictures only: circles, their
 * colors and two-part symbols are put together by the app, the way the CSS of Mana Font does.
 */
sealed interface ManaSymbol {

    /** A picture drawn like a letter of the text: energy, chaos, flashback, ability icons... */
    data class Plain(val glyph: Char) : ManaSymbol

    /** A symbol in a circle: mana of one color, generic mana, tap, untap, Phyrexian mana. */
    data class Circle(val glyph: Char, val fill: ManaFill) : ManaSymbol

    /** A circle cut diagonally: hybrid mana. The first part is the upper left one. */
    data class Split(
        val firstGlyph: Char,
        val firstFill: ManaFill,
        val secondGlyph: Char,
        val secondFill: ManaFill,
    ) : ManaSymbol

    /** Snow mana: a white picture with a dark one over it. */
    data class Snow(val glyph: Char) : ManaSymbol
}

/** Background of a circle; the colors themselves belong to the UI. */
enum class ManaFill {
    /** Generic and colorless mana, tap and other uncolored cost symbols. */
    GENERIC,
    WHITE,
    BLUE,
    BLACK,
    RED,
    GREEN,

    /** The untap symbol: dark circle with a light picture. */
    UNTAP,

    // Mana Font uses its own, lighter shades for the halves of hybrid symbols.
    HALF_COLORLESS,
    HALF_WHITE,
    HALF_BLUE,
    HALF_BLACK,
    HALF_RED,
    HALF_GREEN,
}
