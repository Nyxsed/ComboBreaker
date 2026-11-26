package ru.nyxsed.combobreaker.core.network.spellbook

import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Public Commander Spellbook API (https://backend.commanderspellbook.com, OpenAPI schema at `/schema/`).
 * Only documented endpoints and fields are declared here.
 */
interface CommanderSpellbookApi {

    /**
     * Reads the card list of a public deck on a supported deck-building site (Moxfield, Archidekt, ...).
     * Errors are HTTP 400 with [SpellbookErrorDto].
     */
    @GET("card-list-from-url")
    suspend fun cardListFromUrl(@Query("url") url: String): SpellbookDeckDto

    companion object {
        const val BASE_URL = "https://backend.commanderspellbook.com/"
    }
}

/** Schema `Deck`: both lists are required by the API. */
@Serializable
data class SpellbookDeckDto(
    val main: List<SpellbookCardInDeckDto>,
    val commanders: List<SpellbookCardInDeckDto>,
)

/** Schema `CardInDeck`. */
@Serializable
data class SpellbookCardInDeckDto(
    val card: String,
    val quantity: Int = 1,
)

/** Schema `InvalidUrlResponse` (body of HTTP 400). */
@Serializable
data class SpellbookErrorDto(
    val detail: String,
)
