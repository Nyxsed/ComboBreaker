package ru.nyxsed.combobreaker.core.network.spellbook

import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

/**
 * Public Commander Spellbook API (OpenAPI schema 7.4.4 at `/schema/`,
 * docs at https://spacecowmedia.github.io/commander-spellbook-backend/api.html).
 * Only documented endpoints and fields are declared here; other response fields are ignored.
 *
 * Usage guidelines of the API: name the client in User-Agent, make few requests per user action,
 * about 80 per minute at most, handle 429, credit and link to commanderspellbook.com.
 */
interface CommanderSpellbookApi {

    /**
     * Reads the card list of a public deck on a supported deck-building site (Moxfield, Archidekt, ...).
     * Errors are HTTP 400 with [SpellbookErrorDto].
     */
    @GET("card-list-from-url")
    suspend fun cardListFromUrl(@Query("url") url: String): SpellbookDeckDto

    /**
     * Combos the deck has or almost has. Results of all categories form one list ordered by the
     * server (popular first) which [limit] and [offset] cut into pages; every page repeats the
     * request body. The server returns at most 1000 results per page.
     */
    @POST("find-my-combos")
    suspend fun findMyCombos(
        @Body deck: SpellbookDeckRequestDto,
        @Query("limit") limit: Int,
        @Query("offset") offset: Int,
        /** Asks the server to fill [SpellbookCombosPageDto.count]. */
        @Query("count") count: Boolean,
    ): SpellbookCombosPageDto

    companion object {
        const val BASE_URL = "https://backend.commanderspellbook.com/"
        const val HOST = "backend.commanderspellbook.com"

        /** Combo pages of the website, as built by the backend's `Variant.spellbook_link`. */
        const val WEBSITE_URL = "https://commanderspellbook.com/"
        fun comboUrl(variantId: String) = "${WEBSITE_URL}combo/$variantId"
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

/** Schema `DeckRequest`: at most 600 main and 12 commander entries, quantities from 1. */
@Serializable
data class SpellbookDeckRequestDto(
    val main: List<SpellbookCardRequestDto>,
    val commanders: List<SpellbookCardRequestDto>,
)

/** Schema `CardInDeckRequest`. Without a default value, so the quantity is always sent. */
@Serializable
data class SpellbookCardRequestDto(
    val card: String,
    val quantity: Int,
)

/** Schema `PaginatedFindMyCombosResponseList`. */
@Serializable
data class SpellbookCombosPageDto(
    val count: Int? = null,
    /** URL of the next page, or `null` on the last one. */
    val next: String? = null,
    val results: SpellbookCombosDto,
)

/** Schema `FindMyCombosResponse`. All lists are required, so a changed format fails loudly. */
@Serializable
data class SpellbookCombosDto(
    val identity: String,
    val included: List<SpellbookVariantDto>,
    val includedByChangingCommanders: List<SpellbookVariantDto>,
    val almostIncluded: List<SpellbookVariantDto>,
    val almostIncludedByAddingColors: List<SpellbookVariantDto>,
    val almostIncludedByChangingCommanders: List<SpellbookVariantDto>,
    val almostIncludedByAddingColorsAndChangingCommanders: List<SpellbookVariantDto>,
)

/** Schema `Variant` (the fields the app uses). */
@Serializable
data class SpellbookVariantDto(
    val id: String,
    val uses: List<SpellbookCardInVariantDto>,
    val requires: List<SpellbookTemplateInVariantDto> = emptyList(),
    val produces: List<SpellbookProducedFeatureDto> = emptyList(),
    val identity: String = "",
    val manaNeeded: String = "",
    val easyPrerequisites: String = "",
    val notablePrerequisites: String = "",
    val description: String = "",
    val notes: String = "",
    val popularity: Int? = null,
    val spoiler: Boolean = false,
    val legalities: SpellbookLegalitiesDto? = null,
)

/** Schema `CardInVariant`. */
@Serializable
data class SpellbookCardInVariantDto(
    val card: SpellbookCardDto,
    val quantity: Int = 1,
    val mustBeCommander: Boolean = false,
    /** `H` hand, `B` battlefield, `C` command zone, `E` exile, `G` graveyard, `L` library. */
    val zoneLocations: List<String> = emptyList(),
    val battlefieldCardState: String = "",
    val exileCardState: String = "",
    val libraryCardState: String = "",
    val graveyardCardState: String = "",
)

@Serializable
data class SpellbookCardDto(
    val name: String,
    val oracleId: String? = null,
    val typeLine: String? = null,
    val imageUriFrontNormal: String? = null,
)

/** Schema `TemplateInVariant`: a requirement any card of a kind can satisfy. */
@Serializable
data class SpellbookTemplateInVariantDto(
    val template: SpellbookTemplateDto,
    val quantity: Int = 1,
    val zoneLocations: List<String> = emptyList(),
    val battlefieldCardState: String = "",
    val exileCardState: String = "",
    val libraryCardState: String = "",
    val graveyardCardState: String = "",
)

@Serializable
data class SpellbookTemplateDto(val name: String)

/** Schema `FeatureProducedByVariant`. */
@Serializable
data class SpellbookProducedFeatureDto(
    val feature: SpellbookFeatureDto,
    val quantity: Int = 1,
)

@Serializable
data class SpellbookFeatureDto(
    val name: String,
    /** `HU` hidden utility, `PU` public utility, `H` helper, `C` contextual, `S` standalone. */
    val status: String = "",
)

/** Schema `VariantLegalities` (only the Commander flag is used). */
@Serializable
data class SpellbookLegalitiesDto(val commander: Boolean? = null)
