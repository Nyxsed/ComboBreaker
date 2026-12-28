package ru.nyxsed.combobreaker.core.network.topdeck

import okhttp3.ResponseBody
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * TOPTrade, the trading section of topdeck.ru. It has no API: these are the pages of its public
 * search, read as the site sends them (checked against real answers; the layout may change at any
 * time, so the parsers report an unexpected page as such instead of "nothing found").
 *
 * - `singles/search?q=` lists what sellers offer. The rows are not in the HTML: the page hands
 *   them to its script as JSON (`new SinglesSearchVM(JSON.parse("..."))`). The list also holds the
 *   offers of other shops (`source` of a row), and has no paging.
 * - `auctions/search[/{page}]?q=` is a table of finished auctions, 30 a page, the newest first.
 *   A query must have 4 characters or more; with fewer the page has no table.
 *
 * `robots.txt` of the site disallows only `/calendar/` for ordinary clients.
 */
interface TopdeckApi {

    @GET("apps/toptrade/singles/search")
    suspend fun singles(@Query("q") query: String): ResponseBody

    /** Every active auction lot of the site; the whole list is in the page's script data. */
    @GET("apps/toptrade/auctions")
    suspend fun activeAuctions(): ResponseBody

    @GET("apps/toptrade/auctions/search")
    suspend fun auctions(@Query("q") query: String): ResponseBody

    @GET("apps/toptrade/auctions/search/{page}")
    suspend fun auctions(@Path("page") page: Int, @Query("q") query: String): ResponseBody

    companion object {
        const val BASE_URL = "https://topdeck.ru/"
        const val HOST = "topdeck.ru"
    }
}
