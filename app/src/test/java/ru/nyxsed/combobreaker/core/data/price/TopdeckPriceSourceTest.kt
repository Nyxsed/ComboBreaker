package ru.nyxsed.combobreaker.core.data.price

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.SalesResult
import ru.nyxsed.combobreaker.core.network.topdeck.TopdeckApi
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** The requests to TOPTrade and what is made of its answers; the pages are those of [TopdeckPagesTest]. */
class TopdeckPriceSourceTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() = server.close()

    private fun fixture(name: String): String =
        requireNotNull(javaClass.classLoader?.getResource("topdeck/$name")).readText()

    private fun source(): TopdeckPriceSource {
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient.Builder().readTimeout(500, TimeUnit.MILLISECONDS).build())
            .build()
            .create(TopdeckApi::class.java)
        return TopdeckPriceSource(api)
    }

    private fun respond(code: Int = 200, body: String = "") {
        server.enqueue(MockResponse.Builder().code(code).addHeader("Content-Type", "text/html; charset=UTF-8").body(body).build())
    }

    private suspend fun TopdeckPriceSource.sales(since: LocalDate, name: String = "Field of the Dead"): SalesResult =
        (findSales(name, since) as AppResult.Success).data

    @Test
    fun `asks the offers page for the name of the card`() = runTest {
        respond(body = fixture("singles.html"))

        val offers = (source().findOffers("Field of the Dead") as AppResult.Success).data

        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/apps/toptrade/singles/search", request.url.encodedPath)
        assertEquals("Field of the Dead", request.url.queryParameter("q"))
        assertEquals(48, offers.size)
    }

    @Test
    fun `asks for the front face of a card with two faces`() = runTest {
        respond(body = fixture("singles_empty.html"))

        source().findOffers("Delver of Secrets // Insectile Aberration")

        assertEquals("Delver of Secrets", server.takeRequest().url.queryParameter("q"))
    }

    @Test
    fun `an error status of the site is a remote error`() = runTest {
        respond(code = 503)

        assertEquals(AppResult.Failure(AppError.Remote(503)), source().findOffers("Field of the Dead"))
    }

    @Test
    fun `too many requests carries the retry after time`() = runTest {
        server.enqueue(MockResponse.Builder().code(429).addHeader("Retry-After", "120").build())

        assertEquals(AppResult.Failure(AppError.RateLimited(120)), source().findOffers("Field of the Dead"))
    }

    @Test
    fun `an unexpected page is an invalid answer`() = runTest {
        respond(body = "<html>Maintenance</html>")

        assertEquals(AppResult.Failure(AppError.InvalidData), source().findOffers("Field of the Dead"))
    }

    @Test
    fun `asks the active auctions page and returns the lots`() = runTest {
        respond(body = fixture("auctions_active.html"))

        val lots = (source().findActiveAuctions() as AppResult.Success).data

        assertEquals("/apps/toptrade/auctions", server.takeRequest().url.encodedPath)
        assertEquals(2, lots.size)
        assertEquals("556066", lots.first().id)
        assertEquals(600, lots.first().price)
    }

    @Test
    fun `reads the next page of auctions until one reaches back past the date`() = runTest {
        respond(body = fixture("auctions_page1.html"))
        respond(body = fixture("auctions_page2.html"))

        // Page 1 holds auctions from 29 Nov 2026 to 17 Dec 2025, page 2 from 16 Dec 2025 to 17 Nov 2024.
        val result = source().sales(since = LocalDate.of(2025, 6, 1))

        assertEquals("/apps/toptrade/auctions/search", server.takeRequest().url.encodedPath)
        val second = server.takeRequest()
        assertEquals("/apps/toptrade/auctions/search/2", second.url.encodedPath)
        assertEquals("Field of the Dead", second.url.queryParameter("q"))
        assertEquals(2, server.requestCount)
        assertFalse(result.isIncomplete)
        // All of page 1 (30) and the 21 auctions of page 2 that are not older than the date.
        assertEquals(51, result.sales.size)
        assertEquals(730, result.sales[1].rubles)
        assertEquals("Поле Мертвецов // Field of the Dead [M20#247]", result.sales[1].description)
    }

    @Test
    fun `stops at the first page when it already reaches back past the date`() = runTest {
        respond(body = fixture("auctions_page1.html"))

        // Page 1 has auctions of 29 Nov, 18 Nov and 27 Oct 2026, then 27 Aug 2026 and older ones.
        val result = source().sales(since = LocalDate.of(2026, 9, 1))

        assertEquals(1, server.requestCount)
        assertEquals(listOf(1565, 730, 1500), result.sales.map { it.rubles })
        assertFalse(result.isIncomplete)
    }

    @Test
    fun `an auction of the very day of the date still counts`() = runTest {
        respond(body = fixture("auctions_page1.html"))

        val result = source().sales(since = LocalDate.of(2026, 10, 27))

        assertEquals(listOf(1565, 730, 1500), result.sales.map { it.rubles })
    }

    @Test
    fun `the bid of a lot of several copies is divided by their number`() = runTest {
        fun row(title: String) = """<tr><td data-linebreak="true"><a href="/apps/toptrade/auctions/1">$title</a></td>""" +
            """<td data-before="ставка " data-after="р." >540</td><td data-before="завершился "> 19 июля 2026</td></tr>"""
        val titles = listOf("4x Sagu Wildling", "4 Sagu Wildling", "4*Sagu Wildling", "4 х Sagu Wildling", "1xSagu Wildling", "Sagu Wildling 4")
        respond(body = "<table><tr><th>Лот</th></tr>" + titles.joinToString("") { row(it) } + "</table>")
        respond(body = fixture("auctions_no_table.html"))

        val result = source().sales(since = LocalDate.of(2026, 1, 1), name = "Sagu Wildling")

        assertEquals(listOf(135, 135, 135, 135, 540, 540), result.sales.map { it.rubles })
    }

    @Test
    fun `a card nobody sold has no sales and takes one request`() = runTest {
        respond(body = fixture("auctions_empty.html"))

        val result = source().sales(since = LocalDate.of(2026, 9, 1))

        assertTrue(result.sales.isEmpty())
        assertFalse(result.isIncomplete)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `a page past the end is the end`() = runTest {
        respond(body = fixture("auctions_page1.html"))
        respond(body = fixture("auctions_no_table.html"))

        val result = source().sales(since = LocalDate.of(2000, 1, 1))

        assertEquals(2, server.requestCount)
        assertEquals(30, result.sales.size)
        assertFalse(result.isIncomplete)
    }

    @Test
    fun `a failing later page keeps what was read and says it is incomplete`() = runTest {
        respond(body = fixture("auctions_page1.html"))
        respond(code = 500)

        val result = source().sales(since = LocalDate.of(2000, 1, 1))

        assertEquals(30, result.sales.size)
        assertTrue(result.isIncomplete)
    }

    @Test
    fun `a failing first page is an error`() = runTest {
        respond(code = 500)

        assertEquals(AppResult.Failure(AppError.Remote(500)), source().findSales("Field of the Dead", LocalDate.of(2026, 9, 1)))
    }

    @Test
    fun `a missing table on the first page is an invalid answer`() = runTest {
        respond(body = fixture("auctions_no_table.html"))

        assertEquals(AppResult.Failure(AppError.InvalidData), source().findSales("Field of the Dead", LocalDate.of(2026, 9, 1)))
    }

    @Test
    fun `a name the auction search refuses finds no sales without an error`() = runTest {
        respond(body = fixture("auctions_no_table.html"))

        val result = source().sales(since = LocalDate.of(2026, 9, 1), name = "Opt")

        assertTrue(result.sales.isEmpty())
        assertEquals("Opt", server.takeRequest().url.queryParameter("q"))
    }

    @Test
    fun `stops at the page limit and says the sales may be incomplete`() = runTest {
        repeat(12) { respond(body = fixture("auctions_page1.html")) }

        val result = source().sales(since = LocalDate.of(2000, 1, 1))

        assertEquals(10, server.requestCount)
        assertEquals(300, result.sales.size)
        assertTrue(result.isIncomplete)
    }
}
