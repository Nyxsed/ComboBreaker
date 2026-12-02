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
 */
class ListingClassifier(sets: List<CardSet>) {

    private val byCode = sets.associateBy { it.code.lowercase() }

    fun classify(description: String): ListingKind {
        val text = TAGS.replace(description, " ").lowercase()
        val found = WORD.findAll(text).mapNotNull { byCode[it.value] }.distinct().toList()
        return ListingKind(found.singleOrNull(), isFoil(text))
    }

    /** "foil", "фойл", "фоил" and "фольга", but not "non-foil" or "не фойл". */
    private fun isFoil(text: String): Boolean = FOIL.containsMatchIn(NOT_FOIL.replace(text, " "))

    private companion object {
        val TAGS = Regex("<[^>]*>")
        val WORD = Regex("[\\p{L}\\p{N}]+")
        val FOIL = Regex("foil|фойл|фоил|фольг")
        val NOT_FOIL = Regex("(?<![\\p{L}\\p{N}])(non|no|не)[\\s-]*(foil|фойл|фоил|фольг\\p{L}*)")
    }
}
