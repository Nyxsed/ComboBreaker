package ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model

import ru.nyxsed.combobreaker.core.model.DeckFormat

/** What the app knows about sideboarding in a format. For other formats it only warns. */
sealed interface SideboardRules {

    /** Cards may be swapped with the sideboard between the games of a match. */
    data class Constructed(val minimumMainDeck: Int, val maximumSideboard: Int) : SideboardRules

    /** Commander has no sideboard by its standard rules; a play group may allow one. */
    data object Commander : SideboardRules

    data object Unknown : SideboardRules

    companion object {
        private val CONSTRUCTED = Constructed(minimumMainDeck = 60, maximumSideboard = 15)

        fun of(format: DeckFormat): SideboardRules = when (format) {
            DeckFormat.STANDARD,
            DeckFormat.PIONEER,
            DeckFormat.MODERN,
            DeckFormat.LEGACY,
            DeckFormat.VINTAGE,
            DeckFormat.PAUPER,
            DeckFormat.HISTORIC,
            DeckFormat.TIMELESS,
            DeckFormat.ALCHEMY,
            DeckFormat.EXPLORER,
            DeckFormat.PREMODERN,
            DeckFormat.OLD_SCHOOL,
            DeckFormat.PENNY_DREADFUL,
            -> CONSTRUCTED
            DeckFormat.COMMANDER -> Commander
            else -> Unknown
        }
    }
}

/** How a format is written in requests and answers, e.g. `pauper_commander`. */
val DeckFormat.contractCode: String get() = name.lowercase()
