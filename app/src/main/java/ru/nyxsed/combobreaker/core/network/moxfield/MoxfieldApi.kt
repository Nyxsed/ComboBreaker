package ru.nyxsed.combobreaker.core.network.moxfield

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Path

/**
 * Moxfield deck API used by the Moxfield web app (`https://api2.moxfield.com/v3`).
 *
 * It is NOT an officially documented public API: the models below declare only the fields observed
 * in real responses and needed by the app; everything is optional except what identifies the data.
 * Moxfield may change or restrict it at any time, so callers must handle failures gracefully.
 * Observed behaviour: 200 for public/unlisted decks, 404 for private or missing decks,
 * 403 without a User-Agent.
 */
interface MoxfieldApi {

    @GET("v3/decks/all/{publicId}")
    suspend fun getDeck(@Path("publicId") publicId: String): MoxfieldDeckDto

    companion object {
        const val BASE_URL = "https://api2.moxfield.com/"
    }
}

@Serializable
data class MoxfieldDeckDto(
    /** Internal deck id. */
    val id: String? = null,
    /** Id used in public links: `https://moxfield.com/decks/{publicId}`. */
    val publicId: String,
    val name: String,
    val description: String? = null,
    /** Lower-case format key, e.g. `commander`, `pauper`, `paupercommander`. */
    val format: String? = null,
    /** `public`, `unlisted`, `private`. */
    val visibility: String? = null,
    val publicUrl: String? = null,
    val createdByUser: MoxfieldUserDto? = null,
    /** ISO-8601 UTC timestamp. */
    val lastUpdatedAtUtc: String? = null,
    /** Keyed by board name: `mainboard`, `sideboard`, `maybeboard`, `commanders`, `companions`, `tokens`, ... */
    val boards: Map<String, MoxfieldBoardDto> = emptyMap(),
    /**
     * Cards related to the deck's cards (Scryfall "all_parts"), computed by Moxfield, without quantities.
     * Despite the name it contains not only tokens but also e.g. Alchemy versions of cards:
     * check [MoxfieldCardDto.isToken].
     */
    val tokens: List<MoxfieldCardDto> = emptyList(),
)

@Serializable
data class MoxfieldUserDto(
    val userName: String? = null,
    val displayName: String? = null,
)

@Serializable
data class MoxfieldBoardDto(
    val count: Int = 0,
    /** Keyed by Moxfield `uniqueCardId`. */
    val cards: Map<String, MoxfieldBoardEntryDto> = emptyMap(),
)

@Serializable
data class MoxfieldBoardEntryDto(
    val quantity: Int,
    val boardType: String? = null,
    /** `nonFoil`, `foil`, `etched`. */
    val finish: String? = null,
    val card: MoxfieldCardDto,
)

/** Card in Scryfall-like notation (snake_case fields come from Scryfall data). */
@Serializable
data class MoxfieldCardDto(
    /** Moxfield card id. */
    val id: String? = null,
    val uniqueCardId: String? = null,
    @SerialName("scryfall_id") val scryfallId: String? = null,
    val name: String,
    val set: String? = null,
    @SerialName("set_name") val setName: String? = null,
    /** Collector number. */
    val cn: String? = null,
    val rarity: String? = null,
    /** Scryfall layout: `normal`, `token`, `double_faced_token`, `emblem`, ... */
    val layout: String? = null,
    /** Moxfield's own token flag. */
    val isToken: Boolean? = null,
    val cmc: Double? = null,
    @SerialName("mana_cost") val manaCost: String? = null,
    @SerialName("type_line") val typeLine: String? = null,
    @SerialName("oracle_text") val oracleText: String? = null,
    val colors: List<String> = emptyList(),
    @SerialName("color_identity") val colorIdentity: List<String> = emptyList(),
    @SerialName("card_faces") val cardFaces: List<MoxfieldCardFaceDto> = emptyList(),
    val power: String? = null,
    val toughness: String? = null,
    @SerialName("flavor_text") val flavorText: String? = null,
)

@Serializable
data class MoxfieldCardFaceDto(
    val name: String? = null,
    @SerialName("mana_cost") val manaCost: String? = null,
    @SerialName("type_line") val typeLine: String? = null,
    @SerialName("oracle_text") val oracleText: String? = null,
    val power: String? = null,
    val toughness: String? = null,
)
