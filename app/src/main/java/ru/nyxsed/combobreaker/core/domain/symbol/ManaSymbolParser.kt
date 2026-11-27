package ru.nyxsed.combobreaker.core.domain.symbol

/**
 * A part of a text. The [source] texts of all parts, joined, are exactly the parsed text:
 * parsing never loses or changes anything.
 */
sealed interface ManaSegment {
    val source: String

    data class Text(override val source: String) : ManaSegment

    /** A notation with a symbol of the font. */
    data class Symbol(override val source: String, val symbol: ManaSymbol) : ManaSegment

    /** Something in braces that the font has no symbol for. Shown as written unless found elsewhere. */
    data class Unknown(override val source: String) : ManaSegment {
        /**
         * The notation in the form symbol databases use, e.g. `{HW}`; `null` if it cannot be a
         * game symbol (too long, or with other characters), so it is never looked up.
         */
        val lookupKey: String? = source.takeIf { LOOKUP_CANDIDATE.matches(it) }?.uppercase()

        private companion object {
            val LOOKUP_CANDIDATE = Regex("""\{[A-Za-z0-9½∞/]{1,7}\}""")
        }
    }
}

/** Finds `{SYMBOL}` notations inside ordinary text. */
class ManaSymbolParser(private val mapper: ManaSymbolMapper = ManaSymbolMapper()) {

    fun parse(text: String): List<ManaSegment> {
        val segments = mutableListOf<ManaSegment>()
        var textStart = 0
        NOTATION.findAll(text).forEach { match ->
            if (match.range.first > textStart) {
                segments += ManaSegment.Text(text.substring(textStart, match.range.first))
            }
            val symbol = mapper.map(match.groupValues[1])
            segments += if (symbol != null) {
                ManaSegment.Symbol(match.value, symbol)
            } else {
                ManaSegment.Unknown(match.value)
            }
            textStart = match.range.last + 1
        }
        if (textStart < text.length) segments += ManaSegment.Text(text.substring(textStart))
        return segments
    }

    private companion object {
        /** Braces around something without spaces or other braces. */
        val NOTATION = Regex("""\{([^{}\s]{1,40})\}""")
    }
}
