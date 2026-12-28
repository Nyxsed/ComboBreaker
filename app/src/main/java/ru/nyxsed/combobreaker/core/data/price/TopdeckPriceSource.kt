package ru.nyxsed.combobreaker.core.data.price

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.ResponseBody
import retrofit2.HttpException
import ru.nyxsed.combobreaker.core.data.error.toRemoteAppError
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.CardPriceSource
import ru.nyxsed.combobreaker.core.domain.integration.SalesResult
import ru.nyxsed.combobreaker.core.model.ActiveAuctionLot
import ru.nyxsed.combobreaker.core.model.PriceListing
import ru.nyxsed.combobreaker.core.network.topdeck.TopdeckApi
import java.time.LocalDate
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt

/**
 * TOPTrade of topdeck.ru: the offers of its sellers and of the shops it lists, and its finished
 * auctions with the price of one card.
 *
 * Auctions are read page by page, the newest first, until a page reaches back past the start date.
 */
class TopdeckPriceSource @Inject constructor(
    private val api: TopdeckApi,
) : CardPriceSource {

    override val shopName: String = "TOPdeck"

    override fun offersPageUrl(cardName: String): String = pageUrl("apps/toptrade/singles/search", cardName)

    override fun salesPageUrl(cardName: String): String = pageUrl("apps/toptrade/auctions/search", cardName)

    override suspend fun findOffers(cardName: String): AppResult<List<PriceListing>> = priceCall {
        val html = api.singles(searchText(cardName)).text()
        TopdeckPages.parseOffers(html, cardName)
    }

    override suspend fun findActiveAuctions(): AppResult<List<ActiveAuctionLot>> = priceCall {
        TopdeckPages.parseActiveAuctions(api.activeAuctions().text())
    }

    override suspend fun findSales(cardName: String, since: LocalDate): AppResult<SalesResult> = priceCall {
        val query = searchText(cardName)
        val sales = mutableListOf<PriceListing>()
        var page = 1
        while (true) {
            val rows = try {
                val html = (if (page == 1) api.auctions(query) else api.auctions(page, query)).text()
                // A page with no table is normal after the last one; on the first it is a changed site.
                TopdeckPages.parseAuctions(html, expectTable = page == 1 && query.length >= MIN_AUCTION_QUERY).rows
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A later page failing keeps what was read; the first has nothing to keep.
                if (page == 1) throw e
                return@priceCall SalesResult(sales, isIncomplete = true)
            }
            // A lot without bids is not a sale, but its date still tells how far back the page reaches.
            rows.filter { it.endedOn >= since }
                .mapNotNullTo(sales) { row ->
                    row.bid?.let { PriceListing(perCard(it, row.title, cardName), row.title, row.url) }
                }
            // The newest come first: once a page reaches back past the date, the rest is older.
            if (rows.isEmpty() || rows.any { it.endedOn < since }) break
            if (page == MAX_AUCTION_PAGES) return@priceCall SalesResult(sales, isIncomplete = true)
            page++
        }
        SalesResult(sales)
    }

    /** The bid is for the whole lot; its title starts with the number of copies (`4x`, `4 `, `4*`). */
    private fun perCard(bid: Int, title: String, cardName: String): Int {
        // A number that is a part of the card's own name is not a count.
        if (title.startsWith(cardName.take(1)) && cardName.first().isDigit()) return bid
        val copies = LOT_COPIES.find(title)?.groupValues?.get(1)?.toInt()?.takeIf { it > 1 } ?: return bid
        return (bid.toDouble() / copies).roundToInt()
    }

    /** The front face of a card with two faces: the site lists such a card under either name. */
    private fun searchText(cardName: String): String = cardName.substringBefore(" // ").trim()

    private fun pageUrl(path: String, cardName: String): String =
        TopdeckApi.BASE_URL.toHttpUrl().newBuilder()
            .addPathSegments(path)
            .addQueryParameter("q", searchText(cardName))
            .build()
            .toString()

    private suspend fun ResponseBody.text(): String = withContext(Dispatchers.IO) { use { string() } }

    /** Like [remoteCall], but HTTP 429 carries the wait the site asked for. */
    private suspend fun <T> priceCall(block: suspend () -> T): AppResult<T> = try {
        AppResult.Success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        AppResult.Failure(
            if (e.code() == HTTP_TOO_MANY_REQUESTS) {
                AppError.RateLimited(
                    e.response()?.headers()?.get("Retry-After")?.toLongOrNull() ?: DEFAULT_RETRY_SECONDS,
                )
            } else {
                e.toRemoteAppError()
            },
        )
    } catch (e: Exception) {
        AppResult.Failure(e.toRemoteAppError())
    }

    private companion object {
        val LOT_COPIES = Regex("""^\s*(\d{1,2})(?:\s*[xXхХ*]|\s)""")

        const val HTTP_TOO_MANY_REQUESTS = 429

        /** When the site asks to slow down without a time, keep calm for a minute. */
        const val DEFAULT_RETRY_SECONDS = 60L

        /** The search of auctions takes no shorter query. */
        const val MIN_AUCTION_QUERY = 4

        /** 300 auctions; a card sold more often than this in the period is reported as incomplete. */
        const val MAX_AUCTION_PAGES = 10
    }
}
