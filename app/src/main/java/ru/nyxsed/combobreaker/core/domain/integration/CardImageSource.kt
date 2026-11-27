package ru.nyxsed.combobreaker.core.domain.integration

import ru.nyxsed.combobreaker.core.model.CardPrinting

/**
 * Where card pictures can be loaded from. Pictures are optional everywhere: screens must stay fully
 * usable without them (offline, unknown card). Loading and caching are done by the UI image loader.
 */
interface CardImageSource {
    /** Image URLs for the card, best first; the next one is tried if the previous fails. */
    fun imageUrls(cardName: String, printing: CardPrinting = CardPrinting.Unknown): List<String>

    /** The web page about the card on the service of the pictures, if it has one. */
    fun pageUrl(cardName: String, printing: CardPrinting = CardPrinting.Unknown): String? = null
}
