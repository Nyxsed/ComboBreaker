package ru.nyxsed.combobreaker.core.data.price

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.ResponseBody
import ru.nyxsed.combobreaker.core.data.error.remoteCall
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.CardPriceSource
import ru.nyxsed.combobreaker.core.domain.integration.SalesResult
import ru.nyxsed.combobreaker.core.model.PriceListing
import ru.nyxsed.combobreaker.core.network.topdeck.TopdeckApi
import java.time.LocalDate
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/**
 * TOPTrade of topdeck.ru: the offers of its sellers and its finished auctions. The offers page
 * also lists other shops; only the forum's sellers are read here.
 *
 * Auctions are read page by page, the newest first, until a page reaches back past the start date.
 */
class TopdeckPriceSource @Inject constructor(
    private val api: TopdeckApi,
) : CardPriceSource {

    override val shopName: String = "TOPdeck"

    override fun offersPageUrl(cardName: String): String = pageUrl("apps/toptrade/singles/search", cardName)

    override fun salesPageUrl(cardName: String): String = pageUrl("apps/toptrade/auctions/search", cardName)

    override suspend fun findOffers(cardName: String): AppResult<List<PriceListing>> = remoteCall {
        val html = api.singles(searchText(cardName)).text()
        TopdeckPages.parseOffers(html, cardName)
    }

    override suspend fun findSales(cardName: String, since: LocalDate): AppResult<SalesResult> = remoteCall {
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
                return@remoteCall SalesResult(sales, isIncomplete = true)
            }
            // A lot without bids is not a sale, but its date still tells how far back the page reaches.
            rows.filter { it.endedOn >= since }
                .mapNotNullTo(sales) { row -> row.bid?.let { PriceListing(it, row.title, row.url) } }
            // The newest come first: once a page reaches back past the date, the rest is older.
            if (rows.isEmpty() || rows.any { it.endedOn < since }) break
            if (page == MAX_AUCTION_PAGES) return@remoteCall SalesResult(sales, isIncomplete = true)
            page++
        }
        SalesResult(sales)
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

    private companion object {
        /** The search of auctions takes no shorter query. */
        const val MIN_AUCTION_QUERY = 4

        /** 300 auctions; a card sold more often than this in the period is reported as incomplete. */
        const val MAX_AUCTION_PAGES = 10
    }
}
