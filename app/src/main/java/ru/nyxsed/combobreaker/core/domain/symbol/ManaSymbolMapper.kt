package ru.nyxsed.combobreaker.core.domain.symbol

/**
 * Tells which symbol a notation stands for. `code` is the text between the braces.
 *
 * Three groups, looked up in this order:
 * 1. cost symbols as Magic writes them (`W`, `10`, `T`, `W/U`, `2/G`, `W/P`, `G/U/P`...), in any
 *    letter case. Only the listed combinations exist: halves are never reordered or joined, so
 *    `U/W` or `1/2` stay text instead of becoming another symbol;
 * 2. notations of other game symbols whose name in the font differs, e.g. `{P}` is the pawprint
 *    (class `paw`), while the font's class `p` is the Phyrexian sign;
 * 3. any other symbol of the font by its full class name in lower case, e.g. `{flashback}`,
 *    `{loyalty-up}` or `{ability-flying}`. Lower case and three letters at least, so that
 *    ordinary words such as `{Land}` and short codes are not taken for names.
 *
 * To add symbols, extend the tables here (or update the font, see `tools/generate_mana_glyphs.py`).
 */
class ManaSymbolMapper(private val glyphs: Map<String, Char> = ManaFontGlyphs.byName) {

    private val costSymbols: Map<String, ManaSymbol> by lazy { buildCostSymbols() }

    fun map(code: String): ManaSymbol? {
        val normalized = code.lowercase()
        costSymbols[normalized]?.let { return it }
        NOTATIONS[normalized]?.let { name -> return glyphs[name]?.let(ManaSymbol::Plain) }
        if (code != normalized || normalized.length < MIN_NAME_LENGTH || normalized in COMPOSITE_CLASSES) return null
        return glyphs[normalized]?.let(ManaSymbol::Plain)
    }

    private fun buildCostSymbols(): Map<String, ManaSymbol> = buildMap {
        fun circle(code: String, fill: ManaFill, name: String = code) {
            glyphs[name]?.let { put(code, ManaSymbol.Circle(it, fill)) }
        }

        fun split(code: String, first: String, firstFill: ManaFill, second: String, secondFill: ManaFill) {
            val one = glyphs[first] ?: return
            val two = glyphs[second] ?: return
            put(code, ManaSymbol.Split(one, firstFill, two, secondFill))
        }

        COLORS.forEach { (letter, colors) -> circle(letter, colors.first) }
        GENERIC_CODES.forEach { circle(it, ManaFill.GENERIC) }
        circle("½", ManaFill.GENERIC, name = "1-2")
        circle("∞", ManaFill.GENERIC, name = "infinity")
        circle("t", ManaFill.GENERIC, name = "tap")
        circle("tap", ManaFill.GENERIC)
        circle("q", ManaFill.UNTAP, name = "untap")
        circle("untap", ManaFill.UNTAP)
        glyphs["s"]?.let { put("s", ManaSymbol.Snow(it)) }

        HYBRID_PAIRS.forEach { (first, second) ->
            split("$first/$second", first, COLORS.getValue(first).second, second, COLORS.getValue(second).second)
        }
        COLORS.forEach { (letter, colors) ->
            // Two generic or one colored mana, and colorless or colored mana.
            split("2/$letter", "2", ManaFill.HALF_COLORLESS, letter, colors.second)
            split("c/$letter", "c", ManaFill.HALF_COLORLESS, letter, colors.second)
            circle("$letter/p", colors.first, name = PHYREXIAN)
        }
        HYBRID_PAIRS.forEach { (first, second) ->
            split(
                "$first/$second/p",
                PHYREXIAN, COLORS.getValue(first).second,
                PHYREXIAN, COLORS.getValue(second).second,
            )
        }
    }

    private companion object {
        /** Class of the Phyrexian sign. */
        const val PHYREXIAN = "p"
        const val MIN_NAME_LENGTH = 3

        /** Letter to the fill of a whole circle and of a half of a hybrid one. */
        val COLORS: Map<String, Pair<ManaFill, ManaFill>> = mapOf(
            "w" to (ManaFill.WHITE to ManaFill.HALF_WHITE),
            "u" to (ManaFill.BLUE to ManaFill.HALF_BLUE),
            "b" to (ManaFill.BLACK to ManaFill.HALF_BLACK),
            "r" to (ManaFill.RED to ManaFill.HALF_RED),
            "g" to (ManaFill.GREEN to ManaFill.HALF_GREEN),
        )

        /** The ten color pairs in the order Magic prints them. */
        val HYBRID_PAIRS = listOf(
            "w" to "u", "w" to "b", "u" to "b", "u" to "r", "b" to "r",
            "b" to "g", "r" to "w", "r" to "g", "g" to "w", "g" to "u",
        )

        /**
         * Numbers, variables, colorless, Phyrexian of any color (`H`), mana from a legendary
         * source (`L`) and a land drop (`D`).
         */
        val GENERIC_CODES: List<String> =
            (0..20).map { it.toString() } + listOf("100", "1000000", "x", "y", "z", "c", "h", "l", "d")

        /** Notation to class name. */
        val NOTATIONS = mapOf(
            "e" to "e",
            "p" to "paw",
            "pw" to "planeswalker",
            "a" to "acorn",
            "tk" to "tk",
            "chaos" to "chaos",
        )

        /** Classes that are only a part of a drawing; their notation has slashes. */
        val COMPOSITE_CLASSES: Set<String> =
            HYBRID_PAIRS.flatMap { (a, b) -> listOf("$a$b", "$a${b}p") }.toSet()
    }
}
