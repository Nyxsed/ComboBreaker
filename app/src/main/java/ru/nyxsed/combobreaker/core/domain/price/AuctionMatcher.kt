package ru.nyxsed.combobreaker.core.domain.price

import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.model.ActiveAuctionLot

/**
 * Whether an active auction lot is for [cardName]. A lot title starts with the card name, then
 * usually names the language, set, finish or condition. To avoid matching a longer card name that
 * merely starts with ours (`Island` and `Island Sanctuary`), the rest after the name must look
 * like such metadata: a separator, a set code with a collector number, or a known card word.
 */
fun ActiveAuctionLot.matchesCard(cardName: String): Boolean {
    val title = CardNames.normalize(title)
    return CardNames.matchKeys(cardName).any { key ->
        if (key.isEmpty() || !title.startsWith(key)) return@any false
        val rest = title.removePrefix(key).trimStart()
        rest.isEmpty() || isCardMetadataStart(rest)
    }
}

private val METADATA_WORDS = setOf(
    // languages
    "eng", "english", "rus", "russian", "jap", "jpn", "japanese", "kor", "korean",
    "deu", "ger", "german", "fra", "fre", "french", "ita", "italian", "spa", "spanish",
    "por", "portuguese", "cht", "chs", "chinese",
    // conditions and finishes
    "nm", "sp", "mp", "hp", "lp", "mint", "near", "excellent", "good", "played", "poor",
    "foil", "nonfoil", "non-foil", "etched", "retro", "borderless", "showcase", "extended",
    "promo", "prerelease", "signed", "altered", "graded", "token",
)

/** `SET #123`, `M20 #247`, `SLD #2571` and the like. */
private val SET_AND_NUMBER = Regex("""^[a-z0-9]{2,7}\s*#\d+""")

/** A three-character set code (M20, SLD, 2X2) or a four-character promo code (PLST, PW21). */
private val SET_CODE = Regex("""^(?=.*[a-z])[a-z0-9]{3}$|^p[a-z0-9]{3}$""")

private fun isCardMetadataStart(rest: String): Boolean {
    if (rest.first() in "([—–-/,:#") return true
    if (SET_AND_NUMBER.containsMatchIn(rest)) return true
    val first = rest.substringBefore(' ')
    return first in METADATA_WORDS || SET_CODE.matches(first)
}
