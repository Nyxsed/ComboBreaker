package ru.nyxsed.combobreaker.core.domain.price

import ru.nyxsed.combobreaker.core.model.CardSet

/** What the text of a position says about the card itself. */
data class ListingKind(val set: CardSet?, val isFoil: Boolean)

/**
 * Reads the set and the finish out of the free text a seller wrote: the order, the language and
 * the markup differ from seller to seller (`1 Field of the Dead 1400 M20 RU NM`, `(SLC 6 EN)`,
 * `pm20-247p`, `[RU] FOIL PRE ...`).
 *
 * A set is recognized only by its code and only among [sets], the sets the card was printed in,
 * so that codes of other cards' sets and ordinary words are never taken for it. A text naming no
 * such set, or several different ones, has no set. Pure; the language and the condition
 * (`NM`, `SP`) are not looked at.
 *
 * When the sets of the card are unknown, [guessing] takes any word that looks like a set code.
 */
class ListingClassifier private constructor(private val setOf: (String) -> CardSet?) {

    constructor(sets: List<CardSet>) : this(sets.associateBy { it.code.lowercase() }::get)

    fun classify(description: String): ListingKind {
        val text = TAGS.replace(description, " ").lowercase()
        val found = WORD.findAll(text).mapNotNull { setOf(it.value) }.distinct().toList()
        return ListingKind(found.singleOrNull(), isFoil(text))
    }

    /** "foil", "фойл", "фоил" and "фольга", but not "non-foil" or "не фойл". */
    private fun isFoil(text: String): Boolean = FOIL.containsMatchIn(NOT_FOIL.replace(text, " "))

    companion object {
        /**
         * Reads codes by their shape: three Latin letters or digits with at least one letter, or a
         * promo code with a number (`pm20`). Words of [cardName], common words of sellers and
         * quantities (`10x`) are not codes. A set found this way is named by its code.
         */
        fun guessing(cardName: String): ListingClassifier {
            val nameWords = WORD.findAll(cardName.lowercase()).map { it.value }.toSet()
            return ListingClassifier { word ->
                word.takeIf { CODE.matches(it) && !QUANTITY.matches(it) && it !in NOT_CODES && it !in nameWords }
                    ?.let { CardSet(it, it.uppercase()) }
            }
        }

        private val CODE = Regex("(?=.*[a-z])[a-z0-9]{3}|p(?=[a-z0-9]*[0-9])[a-z0-9]{3}")
        private val QUANTITY = Regex("[0-9]+x|x[0-9]+")

        /** Three-letter words of sellers' texts: languages, conditions, treatments, money. */
        private val NOT_CODES = setOf(
            "eng", "rus", "jpn", "jap", "ger", "deu", "fra", "fre", "ita", "spa", "esp", "por", "kor",
            "chn", "chi", "the", "and", "for", "not", "non", "pre", "exc", "mtg", "art", "alt", "ext",
            "old", "new", "set", "lot", "box", "pcs", "rub", "rur", "usd", "etc",
        )

        private val TAGS = Regex("<[^>]*>")
        private val WORD = Regex("[\\p{L}\\p{N}]+")
        private val FOIL = Regex("foil|фойл|фоил|фольг")
        private val NOT_FOIL = Regex("(?<![\\p{L}\\p{N}])(non|no|не)[\\s-]*(foil|фойл|фоил|фольг\\p{L}*)")
    }
}
