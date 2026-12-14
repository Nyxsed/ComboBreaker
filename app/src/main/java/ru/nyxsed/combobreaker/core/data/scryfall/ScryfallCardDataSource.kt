package ru.nyxsed.combobreaker.core.data.scryfall

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import ru.nyxsed.combobreaker.core.data.error.remoteCall
import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.domain.card.ScryfallFormats
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.CardBatch
import ru.nyxsed.combobreaker.core.domain.integration.CardDataSource
import ru.nyxsed.combobreaker.core.domain.integration.CardSetSource
import ru.nyxsed.combobreaker.core.domain.integration.CardSearchPage
import ru.nyxsed.combobreaker.core.domain.integration.ImportedCardData
import ru.nyxsed.combobreaker.core.domain.integration.PrintingBatch
import ru.nyxsed.combobreaker.core.domain.integration.PrintingRef
import ru.nyxsed.combobreaker.core.domain.integration.ScryfallCard
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.CardRuling
import ru.nyxsed.combobreaker.core.model.CardSet
import ru.nyxsed.combobreaker.core.model.MtgColor

/** The fields of a card the app reads, named as in the answers of the Scryfall API. */
@Serializable
private data class CardDto(
    val id: String,
    @SerialName("oracle_id") val oracleId: String? = null,
    val name: String,
    val lang: String? = null,
    val layout: String? = null,
    @SerialName("mana_cost") val manaCost: String? = null,
    val cmc: Double? = null,
    @SerialName("type_line") val typeLine: String? = null,
    @SerialName("oracle_text") val oracleText: String? = null,
    val colors: List<String>? = null,
    @SerialName("color_identity") val colorIdentity: List<String> = emptyList(),
    val power: String? = null,
    val toughness: String? = null,
    val legalities: Map<String, String> = emptyMap(),
    val set: String? = null,
    @SerialName("set_name") val setName: String? = null,
    @SerialName("collector_number") val collectorNumber: String? = null,
    val rarity: String? = null,
    @SerialName("flavor_text") val flavorText: String? = null,
    @SerialName("card_faces") val faces: List<FaceDto> = emptyList(),
    @SerialName("image_uris") val imageUris: ImageUrisDto? = null,
)

@Serializable
private data class ImageUrisDto(val small: String? = null, val normal: String? = null)

/** A face of a card with several: the fields the card's own level lacks. */
@Serializable
private data class FaceDto(
    val name: String? = null,
    @SerialName("oracle_id") val oracleId: String? = null,
    @SerialName("mana_cost") val manaCost: String? = null,
    @SerialName("oracle_text") val oracleText: String? = null,
    val colors: List<String>? = null,
    val power: String? = null,
    val toughness: String? = null,
    @SerialName("image_uris") val imageUris: ImageUrisDto? = null,
)

@Serializable
private data class ListDto<T>(
    val data: List<T> = emptyList(),
    @SerialName("total_cards") val totalCards: Int? = null,
    @SerialName("has_more") val hasMore: Boolean = false,
)

@Serializable
private data class RulingDto(
    val source: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    val comment: String = "",
)

/**
 * The Scryfall API: `POST /cards/collection` (cards by name), `GET /cards/search` (search by the
 * text of cards) and `GET /cards/{id}/rulings`. The fields were checked against real answers;
 * unknown ones are ignored. Requests are spaced by the client. A request carries card names or
 * the user's own search text and nothing else. [setsOf] reads all printings of a card with the same
 * search (`unique=prints`).
 */
class ScryfallCardDataSource(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl = BASE_URL.toHttpUrl(),
    private val json: Json = Json { ignoreUnknownKeys = true; coerceInputValues = true },
) : CardDataSource, CardSetSource {

    override suspend fun findByNames(names: List<String>): AppResult<CardBatch> = remoteCall {
        require(names.size <= CardDataSource.MAX_NAMES)
        if (names.isEmpty()) return@remoteCall CardBatch(emptyList(), emptyList())
        // The collection endpoint knows a card by its full name or by the front face's, but not
        // by `A // B` written out, so the front face is what is asked for.
        val cards = collection("name", names.map(::frontFace)).map { it.toCard() }
        val foundKeys = cards.mapTo(mutableSetOf()) { CardNames.identityKey(it.name) }
        CardBatch(found = cards, notFound = names.filter { CardNames.identityKey(it) !in foundKeys })
    }

    /**
     * `POST /cards/collection` with the set code and collector number of each printing. The answer
     * carries the printing that was asked for, so the reference is taken before a foreign printing
     * gives way to the English one.
     */
    override suspend fun findByPrintings(printings: List<PrintingRef>): AppResult<PrintingBatch> = remoteCall {
        require(printings.size <= CardDataSource.MAX_NAMES)
        if (printings.isEmpty()) return@remoteCall PrintingBatch(emptyMap(), emptyList())
        val identifiers = printings.map { printing ->
            JsonObject(
                mapOf(
                    "set" to JsonPrimitive(printing.setCode.lowercase()),
                    "collector_number" to JsonPrimitive(printing.collectorNumber),
                ),
            )
        }
        val asked = collection(identifiers)
        val found = asked.zip(inEnglish(asked)).mapNotNull { (askedCard, card) ->
            askedCard.printingRef()?.let { it to card.toCard() }
        }.toMap()
        PrintingBatch(found = found, notFound = printings.filter { it !in found })
    }

    /**
     * A query with Cyrillic letters is matched against the printings of all languages
     * (`include_multilingual`); the cards found are then replaced with their English printings.
     */
    override suspend fun search(query: String, page: Int): AppResult<CardSearchPage> = remoteCall {
        val url = baseUrl.newBuilder()
            .addPathSegments("cards/search")
            .addQueryParameter("q", query)
            .addQueryParameter("unique", "cards")
            .addQueryParameter("order", "name")
            .addQueryParameter("page", page.toString())
            .apply { if (CYRILLIC.containsMatchIn(query)) addQueryParameter("include_multilingual", "true") }
            .build()
        val list = call(Request.Builder().url(url).get()) { response ->
            json.decodeFromString(ListDto.serializer(CardDto.serializer()), response.body.string())
        }
        // A query that matches nothing is not an error.
            ?: return@remoteCall CardSearchPage(emptyList(), 0, hasMore = false)
        val cards = inEnglish(list.data).map { it.toCard() }
        CardSearchPage(cards, list.totalCards ?: cards.size, list.hasMore)
    }

    /** `POST /cards/collection`: at most [CardDataSource.MAX_NAMES] cards, each known by [key]. */
    private suspend fun collection(key: String, values: List<String>): List<CardDto> =
        collection(values.map { value -> JsonObject(mapOf(key to JsonPrimitive(value))) })

    /** `POST /cards/collection`; the identifiers are as the API describes them. */
    private suspend fun collection(identifiers: List<JsonObject>): List<CardDto> {
        val body = JsonObject(mapOf("identifiers" to JsonArray(identifiers))).toString()
            .toRequestBody("application/json".toMediaType())
        val url = baseUrl.newBuilder().addPathSegments("cards/collection").build()
        val list = call(Request.Builder().url(url).post(body)) { response ->
            json.decodeFromString(ListDto.serializer(CardDto.serializer()), response.body.string())
        } ?: throw AppException(AppError.InvalidData)
        return list.data
    }

    /**
     * The app keeps and shows English cards, so a printing in another language gives way to the
     * one Scryfall answers for its oracle id. The order stays; a card with no answer is kept.
     */
    private suspend fun inEnglish(cards: List<CardDto>): List<CardDto> {
        val foreignIds = cards.filter { it.lang != null && it.lang != "en" }.mapNotNull { it.anyOracleId() }.distinct()
        if (foreignIds.isEmpty()) return cards
        val english = foreignIds.chunked(CardDataSource.MAX_NAMES)
            .flatMap { collection("oracle_id", it) }
            .associateBy { it.anyOracleId() }
        return cards.map { card ->
            if (card.lang == "en") card else english[card.anyOracleId()] ?: card
        }
    }

    private fun CardDto.anyOracleId(): String? = oracleId ?: faces.firstNotNullOfOrNull { it.oracleId }

    private fun CardDto.printingRef(): PrintingRef? {
        val setCode = set ?: return null
        val number = collectorNumber ?: return null
        return PrintingRef(setCode.uppercase(), number)
    }

    override suspend fun card(scryfallId: String): AppResult<ScryfallCard> = remoteCall {
        val url = baseUrl.newBuilder().addPathSegments("cards").addPathSegment(scryfallId).build()
        val card = call(Request.Builder().url(url).get()) { response ->
            json.decodeFromString(CardDto.serializer(), response.body.string())
        } ?: throw AppException(AppError.NotFound)
        card.toCard()
    }

    override suspend fun rulings(scryfallId: String): AppResult<List<CardRuling>> = remoteCall {
        val url = baseUrl.newBuilder().addPathSegments("cards").addPathSegment(scryfallId).addPathSegment("rulings").build()
        val list = call(Request.Builder().url(url).get()) { response ->
            json.decodeFromString(ListDto.serializer(RulingDto.serializer()), response.body.string())
        } ?: return@remoteCall emptyList()
        list.data.filter { it.comment.isNotBlank() }.map { CardRuling(it.source, it.publishedAt, it.comment) }
    }

    override suspend fun setsOf(cardName: String): AppResult<List<CardSet>> = remoteCall {
        val sets = linkedMapOf<String, CardSet>()
        var page = 1
        do {
            val url = baseUrl.newBuilder()
                .addPathSegments("cards/search")
                // `!` is an exact name; the quotes are the name's own, so they cannot be part of it.
                .addQueryParameter("q", "!\"${cardName.replace("\"", "")}\"")
                .addQueryParameter("unique", "prints")
                .addQueryParameter("page", page.toString())
                .build()
            val list = call(Request.Builder().url(url).get()) { response ->
                json.decodeFromString(ListDto.serializer(CardDto.serializer()), response.body.string())
            } ?: break
            list.data.forEach { card ->
                val code = card.set?.lowercase() ?: return@forEach
                sets.putIfAbsent(code, CardSet(code, card.setName ?: code))
            }
            page++
        } while (list.hasMore && page <= MAX_SET_PAGES)
        sets.values.toList()
    }

    /**
     * Runs the request and reads a successful answer; `null` for 404. A query Scryfall cannot
     * parse (400) is [AppError.InvalidQuery]; the others are [AppError.Remote], 429 [AppError.RateLimited].
     */
    private suspend fun <T> call(builder: Request.Builder, read: (Response) -> T): T? = withContext(Dispatchers.IO) {
        // Scryfall asks API clients for an explicit Accept header.
        val request = builder.header("Accept", "application/json").build()
        client.newCall(request).execute().use { response ->
            when {
                response.isSuccessful -> read(response)
                response.code == 404 -> null
                response.code == 400 -> throw AppException(AppError.InvalidQuery)
                response.code == 429 -> throw AppException(
                    AppError.RateLimited(response.header("Retry-After")?.toLongOrNull() ?: DEFAULT_RETRY_SECONDS),
                )
                else -> throw AppException(AppError.Remote(response.code))
            }
        }
    }

    private fun frontFace(name: String): String = name.substringBefore(" // ").trim()

    private fun CardDto.toCard(): ScryfallCard {
        val facesColors = faces.flatMap { it.colors.orEmpty() }
        return ScryfallCard(
            id = id,
            name = name,
            data = ImportedCardData(
                oracleId = anyOracleId(),
                manaCost = manaCost?.ifBlank { null } ?: joinFaces(" // ") { it.manaCost },
                manaValue = cmc,
                typeLine = typeLine?.ifBlank { null },
                oracleText = oracleText?.ifBlank { null } ?: facesText(),
                colors = (colors ?: facesColors).toColorSet(),
                colorIdentity = colorIdentity.toColorSet(),
                layout = layout,
                power = power?.ifBlank { null } ?: joinFaces(" // ") { it.power },
                toughness = toughness?.ifBlank { null } ?: joinFaces(" // ") { it.toughness },
                legalities = ScryfallFormats.legalities(legalities),
            ),
            printing = CardPrinting(
                printingId = id,
                setCode = set?.uppercase(),
                setName = setName,
                collectorNumber = collectorNumber,
                rarity = rarity,
                flavorText = flavorText?.trim()?.ifEmpty { null },
            ),
            // A card with two faces has a picture on each face; the front one stands for it.
            smallImageUrl = (imageUris ?: faces.firstNotNullOfOrNull { it.imageUris })?.small,
            imageUrl = (imageUris ?: faces.firstNotNullOfOrNull { it.imageUris })?.normal,
        )
    }

    private fun CardDto.joinFaces(separator: String, field: (FaceDto) -> String?): String? =
        faces.mapNotNull { field(it)?.ifBlank { null } }.takeIf { it.isNotEmpty() }?.joinToString(separator)

    /** For multi-faced cards the rules text lives on the faces; the same layout as the Moxfield import writes. */
    private fun CardDto.facesText(): String? =
        faces.mapNotNull { face ->
            val text = face.oracleText?.ifBlank { null } ?: return@mapNotNull null
            listOfNotNull(face.name, text).joinToString("\n")
        }.takeIf { it.isNotEmpty() }?.joinToString("\n\n")

    private fun List<String>.toColorSet(): Set<MtgColor> =
        mapNotNull { symbol -> symbol.firstOrNull()?.let(MtgColor::fromSymbol) }.toSet()

    companion object {
        const val BASE_URL = "https://api.scryfall.com/"
        private const val DEFAULT_RETRY_SECONDS = 10L
        private val CYRILLIC = Regex("\\p{IsCyrillic}")

        /** A page holds 175 printings: enough for nearly every card; a basic land has more. */
        private const val MAX_SET_PAGES = 4
    }
}
