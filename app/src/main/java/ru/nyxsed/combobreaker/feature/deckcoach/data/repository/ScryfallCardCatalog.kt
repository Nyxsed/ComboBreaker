package ru.nyxsed.combobreaker.feature.deckcoach.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.MtgColor
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardCatalog
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardLegality
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardLookup
import java.io.IOException

/** The fields of a card the app reads, named as in the answers of `cards/named`. */
@Serializable
private data class ScryfallCardDto(
    @SerialName("object") val kind: String,
    val name: String,
    @SerialName("oracle_id") val oracleId: String? = null,
    @SerialName("type_line") val typeLine: String? = null,
    @SerialName("color_identity") val colorIdentity: List<String> = emptyList(),
    val legalities: Map<String, String> = emptyMap(),
    @SerialName("scryfall_uri") val pageUrl: String? = null,
)

/**
 * Cards by exact name from the Scryfall API (`GET /cards/named?exact=`): a card, or 404 when
 * there is none. Requests are spaced by the client; they send nothing but the card's name.
 */
class ScryfallCardCatalog(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl = BASE_URL.toHttpUrl(),
) : CardCatalog {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun find(name: String): CardLookup = withContext(Dispatchers.IO) {
        val url = baseUrl.newBuilder()
            .addPathSegments("cards/named")
            .addQueryParameter("exact", name)
            .build()
        // Scryfall asks API clients for an explicit Accept header.
        val request = Request.Builder().url(url).header("Accept", "application/json").build()
        try {
            client.newCall(request).execute().use { response ->
                when {
                    response.code == 404 -> CardLookup.NotFound
                    !response.isSuccessful -> CardLookup.Unavailable
                    else -> read(response.body.string())
                }
            }
        } catch (_: IOException) {
            CardLookup.Unavailable
        }
    }

    private fun read(body: String): CardLookup = try {
        val card = json.decodeFromString(ScryfallCardDto.serializer(), body)
        if (card.kind != "card") {
            CardLookup.Unavailable
        } else {
            CardLookup.Found(
                name = card.name,
                oracleId = card.oracleId,
                typeLine = card.typeLine,
                colorIdentity = card.colorIdentity.mapNotNull { it.singleOrNull()?.let(MtgColor::fromSymbol) }.toSet(),
                legalities = FORMAT_KEYS.mapNotNull { (format, key) ->
                    when (card.legalities[key]) {
                        "legal" -> format to CardLegality.LEGAL
                        "restricted" -> format to CardLegality.RESTRICTED
                        "not_legal", "banned" -> format to CardLegality.ILLEGAL
                        else -> null
                    }
                }.toMap(),
                pageUrl = card.pageUrl?.substringBefore('?'),
            )
        }
    } catch (_: SerializationException) {
        CardLookup.Unavailable
    } catch (_: IllegalArgumentException) {
        CardLookup.Unavailable
    }

    companion object {
        const val BASE_URL = "https://api.scryfall.com/"

        /** The keys of `legalities`; a format without a key is not checked. */
        private val FORMAT_KEYS = mapOf(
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
    }
}
