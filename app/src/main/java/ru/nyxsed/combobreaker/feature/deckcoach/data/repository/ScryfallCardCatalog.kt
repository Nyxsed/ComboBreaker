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
import ru.nyxsed.combobreaker.core.domain.card.ScryfallFormats
import ru.nyxsed.combobreaker.core.model.Legality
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
                legalities = ScryfallFormats.legalities(card.legalities).mapValues { (_, legality) ->
                    when (legality) {
                        Legality.LEGAL -> CardLegality.LEGAL
                        Legality.RESTRICTED -> CardLegality.RESTRICTED
                        Legality.BANNED, Legality.NOT_LEGAL -> CardLegality.ILLEGAL
                    }
                },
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

    }
}
