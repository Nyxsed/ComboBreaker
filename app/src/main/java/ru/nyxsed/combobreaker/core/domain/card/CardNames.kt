package ru.nyxsed.combobreaker.core.domain.card

import java.text.Normalizer

/** Comparison of card names written by different tools. Pure functions. */
object CardNames {

    private val COMBINING_MARKS = Regex("\\p{Mn}+")
    private val WHITESPACE = Regex("\\s+")
    private val FACE_SEPARATOR = Regex("\\s*/{2,}\\s*")

    /** Ignores case, accents, the `Æ` ligature, typographic apostrophes and extra spaces. */
    fun normalize(name: String): String =
        Normalizer.normalize(name.trim(), Normalizer.Form.NFD)
            .replace(COMBINING_MARKS, "")
            .lowercase()
            .replace("æ", "ae")
            .replace('’', '\'')
            .replace(WHITESPACE, " ")

    /**
     * One key for a card whichever way its name is written: the front face of a multi-faced card
     * (`A // B` and `A` give the same key), normalized.
     */
    fun identityKey(name: String): String =
        normalize(name).split(FACE_SEPARATOR).firstOrNull { it.isNotEmpty() } ?: normalize(name)

    /**
     * Names a card can be listed under: its full name and, for multi-faced cards (`A // B`), the
     * front face alone, as some deck lists write it. Face names are unique among Magic cards, so
     * the front face does not mix up different cards.
     */
    fun matchKeys(name: String): Set<String> {
        val faces = normalize(name).split(FACE_SEPARATOR).filter { it.isNotEmpty() }
        return when {
            faces.isEmpty() -> emptySet()
            faces.size == 1 -> setOf(faces.single())
            else -> setOf(faces.joinToString(" // "), faces.first())
        }
    }
}
