package ru.nyxsed.combobreaker.core.domain.deck

import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSummary

/** Search and filtering rules of the deck library. */
object DeckLibraryFilter {

    /** Case-insensitive search by deck name plus optional format filter; keeps the input order. */
    fun apply(decks: List<DeckSummary>, query: String, format: DeckFormat?): List<DeckSummary> {
        val needle = query.trim()
        return decks.filter { summary ->
            (format == null || summary.deck.format == format) &&
                (needle.isEmpty() || summary.deck.name.contains(needle, ignoreCase = true))
        }
    }

    /** Formats present in the library, in [DeckFormat] order — only these are offered as filters. */
    fun availableFormats(decks: List<DeckSummary>): List<DeckFormat> {
        val present = decks.mapTo(mutableSetOf()) { it.deck.format }
        return DeckFormat.entries.filter { it in present }
    }
}
