package ru.nyxsed.combobreaker.core.data.price

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import java.time.LocalDate

/**
 * The fixtures in `resources/topdeck` are real pages of the TOPTrade search for Field of the Dead
 * (1 December 2026) cut down to what the parsers read, with the names of the users removed:
 * `singles.html` holds the 48 real offers and three rows added to try the filters (another card,
 * a token and a price of 0); `auctions_page1/2.html` are the first two pages of the table of
 * finished auctions.
 */
class TopdeckPagesTest {

    private val AUCTIONS = "https://topdeck.ru/apps/toptrade/auctions"

    private fun fixture(name: String): String =
        requireNotNull(javaClass.classLoader?.getResource("topdeck/$name")).readText()

    private fun assertInvalid(block: () -> Unit) {
        try {
            block()
            fail("expected InvalidData")
        } catch (e: AppException) {
            assertEquals(AppError.InvalidData, e.error)
        }
    }

    // --- offers

    @Test
    fun `reads the offers of sellers and shops for exactly this card`() {
        val offers = TopdeckPages.parseOffers(fixture("singles.html"), "Field of the Dead")

        // 48 real offers, 30 of the forum's sellers and 18 of shops. The added Island, the token
        // and the offer without a price are dropped.
        assertEquals(48, offers.size)
        assertTrue(offers.none { "Island" in it.description || "token" in it.description })
    }

    @Test
    fun `keeps the text of the offer for reading its set and finish`() {
        val offers = TopdeckPages.parseOffers(fixture("singles.html"), "Field of the Dead")

        val cheapest = offers.first { it.rubles == 1140 }
        assertEquals("1 Field of the Dead || Поле Мертвецов (M20,NM,RU) 1140", cheapest.description)
        // Escapes of the script's string and of JSON are undone: Cyrillic, tabs and slashes.
        assertTrue(offers.any { "Поле Мертвецов / Field of the Dead (M20, #247) RU (l/r) - 1200" == it.description })
    }

    @Test
    fun `a card is found by its front face and any case`() {
        assertEquals(48, TopdeckPages.parseOffers(fixture("singles.html"), "FIELD OF THE DEAD").size)
        assertEquals(48, TopdeckPages.parseOffers(fixture("singles.html"), "Field of the Dead // Back").size)
        assertTrue(TopdeckPages.parseOffers(fixture("singles.html"), "Field of").isEmpty())
    }

    @Test
    fun `a search without offers is empty`() {
        assertTrue(TopdeckPages.parseOffers(fixture("singles_empty.html"), "Field of the Dead").isEmpty())
    }

    @Test
    fun `a page without the data of the script is an unexpected page`() {
        assertInvalid { TopdeckPages.parseOffers("<html><body>Maintenance</body></html>", "Field of the Dead") }
        assertInvalid { TopdeckPages.parseOffers("""new SinglesSearchVM(JSON.parse("{not a list"))""", "Field of the Dead") }
    }

    @Test
    fun `a shop's offer links to the shop's page over https only`() {
        fun urlOf(url: String): String? {
            val html = """new SinglesSearchVM(JSON.parse("[{\u0022eng_name\u0022: \u0022Opt\u0022, """ +
                """\u0022source\u0022: \u0022shop\u0022, \u0022cost\u0022: 5, \u0022url\u0022: \u0022$url\u0022}]"))"""
            return TopdeckPages.parseOffers(html, "Opt").single().url
        }

        assertEquals("https://example.com/card", urlOf("https://example.com/card"))
        assertNull(urlOf("http://example.com/card"))
        assertNull(urlOf("javascript:alert(1)"))
    }

    @Test
    fun `a forum seller's offer links only to a page of the site`() {
        fun urlOf(url: String): String? {
            val html = """new SinglesSearchVM(JSON.parse("[{\u0022eng_name\u0022: \u0022Opt\u0022, """ +
                """\u0022source\u0022: \u0022topdeck\u0022, \u0022cost\u0022: 5, \u0022url\u0022: \u0022$url\u0022}]"))"""
            return TopdeckPages.parseOffers(html, "Opt").single().url
        }

        assertEquals("https://topdeck.ru/forums/topic/1/", urlOf("https://topdeck.ru/forums/topic/1/"))
        assertNull(urlOf("https://example.com/forums/topic/1/"))
        assertNull(urlOf("javascript:alert(1)"))
        assertNull(urlOf(""))
    }

    // --- active auctions

    @Test
    fun `reads active auction lots with their current price, buyout, seller and links`() {
        val lots = TopdeckPages.parseActiveAuctions(fixture("auctions_active.html"))

        assertEquals(2, lots.size)
        val first = lots[0]
        assertEquals("556066", first.id)
        assertEquals("Leeching Sliver ENG FOIL Extended Art (SLD, #632)", first.title)
        assertEquals("$AUCTIONS/556066", first.url)
        assertEquals(600, first.price)
        assertEquals(2, first.bidCount)
        assertNull(first.buyNowPrice)
        assertEquals("SellerOne", first.sellerName)
        val second = lots[1]
        assertEquals("Opt (M20, #1) NM", second.title)
        assertEquals(100, second.price)
        assertEquals(250, second.buyNowPrice)
        assertEquals("ShopName", second.sellerName)
    }

    @Test
    fun `active auctions without the script data are an unexpected page`() {
        assertInvalid { TopdeckPages.parseActiveAuctions("<html><body>Maintenance</body></html>") }
        assertInvalid { TopdeckPages.parseActiveAuctions("""new ActiveAuctionsVM(JSON.parse("{oops"))""") }
    }

    @Test
    fun `sellers and shops of offers are read, the shop keeps its name`() {
        val offers = TopdeckPages.parseOffers(fixture("singles.html"), "Field of the Dead")
        assertTrue(offers.any { it.seller == "MtgRussia.com" })
        // This fixture has the seller names of the forum removed, so those positions have none.
        assertTrue(offers.any { it.seller == null })
    }

    @Test
    fun `a forum seller name is read from its object in the script data`() {
        val html = """new SinglesSearchVM(JSON.parse("[{\"eng_name\":\"Opt\",\"source\":\"topdeck\",""" +
            """\"seller\":{\"id\":\"1\",\"name\":\"SellerOne\"},\"cost\":5,\"url\":\"https://topdeck.ru/forums/topic/1/\"}]"))"""
        val offer = TopdeckPages.parseOffers(html, "Opt").single()
        assertEquals("SellerOne", offer.seller)
        assertEquals("https://topdeck.ru/forums/topic/1/", offer.url)
    }

    @Test
    fun `a plain string seller of a shop is read as its name`() {
        val html = """new SinglesSearchVM(JSON.parse("[{\"eng_name\":\"Opt\",\"source\":\"Shop\",""" +
            """\"seller\":\"ShopName\",\"cost\":5}]"))"""
        assertEquals("ShopName", TopdeckPages.parseOffers(html, "Opt").single().seller)
    }

    // --- auctions

    @Test
    fun `reads the lot the final bid and the day of every auction of a page`() {
        val page = TopdeckPages.parseAuctions(fixture("auctions_page1.html"), expectTable = true)

        assertEquals(30, page.rows.size)
        assertEquals(AuctionRow("Field of the dead spg 0028", 1565, LocalDate.of(2026, 11, 29), "$AUCTIONS/552098"), page.rows[0])
        assertEquals(
            AuctionRow("Поле Мертвецов // Field of the Dead [M20#247]", 730, LocalDate.of(2026, 11, 18), "$AUCTIONS/550294"),
            page.rows[1],
        )
        assertEquals(LocalDate.of(2025, 12, 17), page.rows.last().endedOn)
    }

    @Test
    fun `the newest auctions come first on a page and on the next one`() {
        val first = TopdeckPages.parseAuctions(fixture("auctions_page1.html"), expectTable = true).rows
        val second = TopdeckPages.parseAuctions(fixture("auctions_page2.html"), expectTable = true).rows

        assertEquals(first.map { it.endedOn }.sortedDescending(), first.map { it.endedOn })
        assertEquals(second.map { it.endedOn }.sortedDescending(), second.map { it.endedOn })
        assertTrue(second.first().endedOn <= first.last().endedOn)
    }

    @Test
    fun `a lot that ended without bids has no bid`() {
        // The cells as the site writes them: the one with the words has no label.
        val html = """<table><thead><tr><th>Лот</th></tr></thead><tbody><tr>
            <td data-linebreak="true"><a href="/apps/toptrade/auctions/367895">4 Balustrade Spy JP Foil</a></td>
            <td >
                без ставок
            </td>
            <td data-before="завершился "> 7 января 2023</td></tr></tbody></table>"""

        val row = TopdeckPages.parseAuctions(html, expectTable = true).rows.single()

        assertNull(row.bid)
        assertEquals(LocalDate.of(2023, 1, 7), row.endedOn)
    }

    @Test
    fun `a table without rows is empty`() {
        assertTrue(TopdeckPages.parseAuctions(fixture("auctions_empty.html"), expectTable = true).rows.isEmpty())
    }

    @Test
    fun `no table is empty where it is expected to be missing and unexpected where it is not`() {
        assertTrue(TopdeckPages.parseAuctions(fixture("auctions_no_table.html"), expectTable = false).rows.isEmpty())
        assertInvalid { TopdeckPages.parseAuctions(fixture("auctions_no_table.html"), expectTable = true) }
    }

    @Test
    fun `a row whose bid or date cannot be read is an unexpected page`() {
        val broken = fixture("auctions_page1.html").replaceFirst("29 ноября 2026", "в прошлую пятницу")

        assertInvalid { TopdeckPages.parseAuctions(broken, expectTable = true) }
    }

    @Test
    fun `entities and tags of a title are turned into text`() {
        val html = """<table><thead><tr><th>Лот</th></tr></thead><tbody><tr>
            <td data-linebreak="true"><a href="/apps/toptrade/auctions/1">Field &amp; <b>Dead</b> &#x41; &#66; &bogus; &#9999999999;</a></td>
            <td data-before="ставка " data-after="р." >
                1 565
            </td>
            <td data-before="завершился "> 1 июля 2026</td></tr></tbody></table>"""

        val row = TopdeckPages.parseAuctions(html, expectTable = true).rows.single()

        assertEquals("Field & Dead A B &bogus; &#9999999999;", row.title)
        assertEquals(1565, row.bid)
        assertEquals(LocalDate.of(2026, 7, 1), row.endedOn)
    }

    @Test
    fun `dates are read in every month and refused when they are not dates`() {
        val months = listOf(
            "января", "февраля", "марта", "апреля", "мая", "июня",
            "июля", "августа", "сентября", "октября", "ноября", "декабря",
        )
        months.forEachIndexed { index, name ->
            assertEquals(LocalDate.of(2026, index + 1, 5), RussianDates.parse("5 $name 2026"))
        }
        assertEquals(LocalDate.of(2025, 12, 17), RussianDates.parse("17 Декабря 2025"))
        assertNull(RussianDates.parse("31 июня 2026"))
        assertNull(RussianDates.parse("5 smarch 2026"))
        assertNull(RussianDates.parse("скоро"))
        assertFalse(RussianDates.parse("1 июля 2026") == null)
    }
}
