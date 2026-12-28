package ru.nyxsed.combobreaker.core.data.price

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.model.ActiveAuctionLot
import ru.nyxsed.combobreaker.core.model.PriceListing
import ru.nyxsed.combobreaker.core.network.topdeck.TopdeckApi
import java.time.Instant
import java.time.LocalDate

/** One row of the offers, as the page's script receives it; only what the app reads. */
@Serializable
private data class SingleDto(
    val cost: Int? = null,
    val line: String? = null,
    /** Where the offer comes from: `topdeck` for sellers of the forum, otherwise a shop's name. */
    val source: String? = null,
    @SerialName("eng_name") val engName: String? = null,
    val url: String? = null,
    /** Forum sellers have an object with `name`, shops have a plain string. */
    val seller: JsonElement? = null,
)

/** One active auction lot, as the active auctions page's script receives it. */
@Serializable
private data class ActiveAuctionDto(
    val id: JsonElement? = null,
    val lot: JsonElement? = null,
    @SerialName("start_bid") val startBid: JsonElement? = null,
    @SerialName("current_bid") val currentBid: JsonElement? = null,
    @SerialName("bid_amount") val bidAmount: JsonElement? = null,
    @SerialName("bin_value") val binValue: JsonElement? = null,
    @SerialName("date_published") val datePublished: JsonElement? = null,
    @SerialName("date_estimated") val dateEstimated: JsonElement? = null,
    val seller: JsonElement? = null,
)

/**
 * A finished auction: the lot's title, the final bid in rubles and the day it ended. [bid] is `null`
 * for a lot that ended without bids: nothing was sold.
 */
data class AuctionRow(val title: String, val bid: Int?, val endedOn: LocalDate, val url: String? = null)

data class AuctionsPage(val rows: List<AuctionRow>)

/**
 * Reading of the pages of TOPTrade (see [ru.nyxsed.combobreaker.core.network.topdeck.TopdeckApi]).
 * A page that does not look as expected is [AppError.InvalidData].
 */
internal object TopdeckPages {

    private const val FORUM_SOURCE = "topdeck"

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    /** The JSON the pages pass to their scripts, still written as a string literal of the script. */
    private val SINGLES_DATA_START = Regex("""new SinglesSearchVM\(\s*JSON\.parse\(""" + "\"")
    private val ACTIVE_AUCTIONS_DATA_START = Regex("""new ActiveAuctionsVM\(\s*JSON\.parse\(""" + "\"")

    /**
     * The body of that literal, up to its closing quote. It is read by hand: a regular expression
     * for a string with escapes overflows the stack on a literal as long as a page of offers.
     */
    private fun jsonLiteral(html: String, marker: Regex): String? {
        val start = (marker.find(html) ?: return null).range.last + 1
        var index = start
        while (index < html.length) {
            when (html[index]) {
                '\\' -> index += 2
                '"' -> return html.substring(start, index).takeIf { html.startsWith(")", index + 1) }
                else -> index++
            }
        }
        return null
    }

    /**
     * The offers of the forum's sellers and of the shops for exactly this card. The search also
     * finds other cards whose names contain the query.
     */
    fun parseOffers(html: String, cardName: String): List<PriceListing> {
        val literal = jsonLiteral(html, SINGLES_DATA_START) ?: throw AppException(AppError.InvalidData)
        val rows = try {
            // The script's string literal uses only the escapes of JSON, so JSON reads it.
            json.decodeFromString(
                ListSerializer(SingleDto.serializer()),
                json.decodeFromString(String.serializer(), "\"$literal\""),
            )
        } catch (e: SerializationException) {
            throw AppException(AppError.InvalidData, e)
        }
        val key = CardNames.identityKey(cardName)
        return rows
            .filter { it.engName?.let(CardNames::identityKey) == key }
            .mapNotNull { row ->
                val cost = row.cost?.takeIf { it > 0 } ?: return@mapNotNull null
                // A forum seller's page is on the site itself; a shop's is on its own.
                val page = if (row.source == FORUM_SOURCE) pageOnSite(row.url) else shopPage(row.url)
                PriceListing(
                    rubles = cost,
                    description = row.line.orEmpty().trim(),
                    url = page,
                    seller = sellerName(row.seller) ?: row.source?.takeUnless { it == FORUM_SOURCE },
                )
            }
    }

    /** Reads every live auction lot of the main auctions page. */
    fun parseActiveAuctions(html: String): List<ActiveAuctionLot> {
        val literal = jsonLiteral(html, ACTIVE_AUCTIONS_DATA_START) ?: throw AppException(AppError.InvalidData)
        val rows = try {
            json.decodeFromString(
                ListSerializer(ActiveAuctionDto.serializer()),
                json.decodeFromString(String.serializer(), "\"$literal\""),
            )
        } catch (e: SerializationException) {
            throw AppException(AppError.InvalidData, e)
        }
        return rows.mapNotNull { row ->
            val id = row.id.text()?.trim()?.takeIf { it.matches(ID) } ?: return@mapNotNull null
            val title = row.lot.text()?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val current = row.currentBid.text()?.toIntOrNull()?.takeIf { it > 0 }
            val start = row.startBid.text()?.toIntOrNull()?.takeIf { it > 0 }
            val buyNow = row.binValue.text()?.toIntOrNull()?.takeIf { it > 0 }
            val price = current ?: start ?: buyNow ?: return@mapNotNull null
            ActiveAuctionLot(
                id = id,
                title = title,
                url = "${TopdeckApi.BASE_URL}apps/toptrade/auctions/$id",
                price = price,
                bidCount = row.bidAmount.text()?.toIntOrNull(),
                buyNowPrice = buyNow,
                sellerName = sellerName(row.seller),
                publishedAt = row.datePublished.text()?.toLongOrNull()?.let(Instant::ofEpochSecond),
                endsAt = row.dateEstimated.text()?.toLongOrNull()?.let(Instant::ofEpochSecond),
            )
        }
    }

    private val ID = Regex("\\d{1,12}")

    private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.contentOrNull

    private fun sellerName(seller: JsonElement?): String? = when (seller) {
        is JsonObject -> seller["name"].text()
        is JsonPrimitive -> seller.contentOrNull
        else -> null
    }

    private val ROW = Regex("""<tr>(.*?)</tr>""", RegexOption.DOT_MATCHES_ALL)
    private val TITLE = Regex("""<td data-linebreak="true">\s*<a ([^>]*)>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
    private val HREF = Regex("""href="([^"]*)"""")
    private val BID = Regex("""data-before="ставка "[^>]*>\s*([^<]*?)\s*</td>""")
    private val ENDED = Regex("""data-before="завершился ">\s*([^<]*?)\s*</td>""")
    /** What a lot without bids has in place of the bid, in a cell with no label. */
    private val NO_BIDS = Regex("""<td[^>]*>\s*без ставок\s*</td>""")
    private const val TABLE_HEADER = "<th>Лот</th>"

    /**
     * The address of a page the data links to, made absolute. Only pages of the site itself are
     * taken: the app opens these in a browser.
     */
    private fun pageOnSite(link: String?): String? =
        link?.takeIf { it.isNotBlank() }
            ?.let { TopdeckApi.BASE_URL.toHttpUrl().resolve(it) }
            ?.takeIf { it.isHttps && it.host == TopdeckApi.HOST }
            ?.toString()

    /** A shop's page of the offer; only `https` is opened. */
    private fun shopPage(link: String?): String? = link?.toHttpUrlOrNull()?.takeIf { it.isHttps }?.toString()

    /** A table of finished auctions; a page without the table is empty. */
    fun parseAuctions(html: String, expectTable: Boolean): AuctionsPage {
        if (TABLE_HEADER !in html) {
            // A page past the last one, or a query of fewer than 4 characters, has no table.
            if (expectTable) throw AppException(AppError.InvalidData)
            return AuctionsPage(emptyList())
        }
        val rows = ROW.findAll(html).mapNotNull { row ->
            val body = row.groupValues[1]
            // The header row has no such cells.
            val (attributes, title) = TITLE.find(body)?.destructured ?: return@mapNotNull null
            val bid = BID.find(body)?.groupValues?.get(1)?.filter(Char::isDigit)?.toIntOrNull()
            val ended = ENDED.find(body)?.groupValues?.get(1)?.let(RussianDates::parse)
            if (ended == null || (bid == null && !NO_BIDS.containsMatchIn(body))) throw AppException(AppError.InvalidData)
            val href = HREF.find(attributes)?.groupValues?.get(1)?.let(Html::text)
            AuctionRow(Html.text(title), bid, ended, pageOnSite(href))
        }.toList()
        return AuctionsPage(rows)
    }
}

/** Dates as the site writes them: `29 ноября 2026`. */
internal object RussianDates {
    private val MONTHS = listOf(
        "января", "февраля", "марта", "апреля", "мая", "июня",
        "июля", "августа", "сентября", "октября", "ноября", "декабря",
    )
    private val DATE = Regex("""(\d{1,2})\s+(\p{L}+)\s+(\d{4})""")

    fun parse(text: String): LocalDate? {
        val match = DATE.find(text) ?: return null
        val (day, month, year) = match.destructured
        val monthNumber = MONTHS.indexOf(month.lowercase()) + 1
        if (monthNumber == 0) return null
        return runCatching { LocalDate.of(year.toInt(), monthNumber, day.toInt()) }.getOrNull()
    }
}

/** The little of HTML a lot's title uses: entities and tags. */
internal object Html {
    private val TAG = Regex("<[^>]*>")
    private val ENTITY = Regex("&(#x[0-9a-fA-F]+|#\\d+|[a-zA-Z]+);")
    private val NAMED = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ")

    fun text(html: String): String =
        ENTITY.replace(TAG.replace(html, "")) { match ->
            val name = match.groupValues[1]
            when {
                name.startsWith("#x") -> name.drop(2).toIntOrNull(16)?.let { character(it) }
                name.startsWith("#") -> name.drop(1).toIntOrNull()?.let { character(it) }
                else -> NAMED[name]
            } ?: match.value
        }.trim()

    private fun character(codePoint: Int): String? =
        if (Character.isValidCodePoint(codePoint)) String(Character.toChars(codePoint)) else null
}
