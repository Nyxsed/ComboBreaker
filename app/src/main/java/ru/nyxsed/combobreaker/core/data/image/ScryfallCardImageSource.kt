package ru.nyxsed.combobreaker.core.data.image

import okhttp3.HttpUrl.Companion.toHttpUrl
import ru.nyxsed.combobreaker.core.domain.integration.CardImageSource
import ru.nyxsed.combobreaker.core.model.CardPrinting
import javax.inject.Inject

/**
 * Card pictures from the Scryfall API with `format=image`: the API answers with a redirect to the
 * picture on its image host. Image URLs are deliberately not built by hand.
 *
 * Order: the exact printing by Scryfall id (known for Moxfield decks), then the card by exact name.
 * Set code and collector number of text lists are not used: they may come from other tools'
 * numbering, and a wrong picture right before a game is worse than a different printing.
 */
class ScryfallCardImageSource @Inject constructor() : CardImageSource {

    override fun imageUrls(cardName: String, printing: CardPrinting): List<String> = buildList {
        printing.printingId?.takeIf(SCRYFALL_ID::matches)?.let { id ->
            add(imageUrl { addPathSegment(id) })
        }
        if (cardName.isNotBlank()) {
            add(imageUrl { addPathSegment("named").addQueryParameter("exact", cardName) })
        }
    }

    private fun imageUrl(path: okhttp3.HttpUrl.Builder.() -> Unit): String =
        CARDS_URL.newBuilder()
            .apply(path)
            .addQueryParameter("format", "image")
            .addQueryParameter("version", "normal")
            .build()
            .toString()

    companion object {
        const val API_HOST = "api.scryfall.com"
        private val CARDS_URL = "https://$API_HOST/cards".toHttpUrl()
        private val SCRYFALL_ID =
            Regex("""[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}""")
    }
}
