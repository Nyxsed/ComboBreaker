package ru.nyxsed.combobreaker.core.domain.card

import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.Legality

/**
 * How Scryfall names the formats in `legalities` and in the search syntax (`f:`). A format
 * without a key (e.g. Explorer, which `legalities` lacks) is not checked.
 */
object ScryfallFormats {

    private val KEYS = mapOf(
        DeckFormat.STANDARD to "standard",
        DeckFormat.PIONEER to "pioneer",
        DeckFormat.MODERN to "modern",
        DeckFormat.LEGACY to "legacy",
        DeckFormat.VINTAGE to "vintage",
        DeckFormat.PAUPER to "pauper",
        DeckFormat.COMMANDER to "commander",
        DeckFormat.PAUPER_COMMANDER to "paupercommander",
        DeckFormat.DUEL_COMMANDER to "duel",
        DeckFormat.OATHBREAKER to "oathbreaker",
        DeckFormat.PREDH to "predh",
        DeckFormat.BRAWL to "brawl",
        DeckFormat.STANDARD_BRAWL to "standardbrawl",
        DeckFormat.HISTORIC to "historic",
        DeckFormat.TIMELESS to "timeless",
        DeckFormat.ALCHEMY to "alchemy",
        DeckFormat.GLADIATOR to "gladiator",
        DeckFormat.PREMODERN to "premodern",
        DeckFormat.OLD_SCHOOL to "oldschool",
        DeckFormat.PENNY_DREADFUL to "penny",
    )

    fun key(format: DeckFormat): String? = KEYS[format]

    /** The `legalities` object of a card; formats and statuses the app does not know are skipped. */
    fun legalities(raw: Map<String, String>): Map<DeckFormat, Legality> =
        KEYS.mapNotNull { (format, key) -> Legality.fromScryfall(raw[key])?.let { format to it } }.toMap()
}
