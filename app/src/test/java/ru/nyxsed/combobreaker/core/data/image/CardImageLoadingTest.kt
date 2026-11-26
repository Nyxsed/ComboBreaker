package ru.nyxsed.combobreaker.core.data.image

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Test
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.network.image.RequestSpacingInterceptor

class CardImageLoadingTest {

    private val source = ScryfallCardImageSource()
    private val id = "7df94d2c-7c1f-4461-8f70-c2bd4ebb95be"

    @Test
    fun `exact printing comes first, the card by name is the fallback`() {
        assertEquals(
            listOf(
                "https://api.scryfall.com/cards/$id?format=image&version=normal",
                "https://api.scryfall.com/cards/named?exact=Faerie%20Macabre&format=image&version=normal",
            ),
            source.imageUrls("Faerie Macabre", CardPrinting(printingId = id)),
        )
    }

    @Test
    fun `without a Scryfall id only the exact name is used`() {
        val urls = source.imageUrls(
            "Fire // Ice & Co",
            CardPrinting(printingId = "not-an-id", setCode = "MH2", collectorNumber = "290"),
        )

        assertEquals("Fire // Ice & Co", urls.single().toHttpUrl().queryParameter("exact"))
    }

    @Test
    fun `requests to the limited host are spaced out`() {
        var now = 1_000L
        val interceptor = RequestSpacingInterceptor("api.example", 500, now = { now })

        assertEquals(0, interceptor.reserveSlot())
        assertEquals(500, interceptor.reserveSlot())
        assertEquals(1_000, interceptor.reserveSlot())
        now = 10_000
        assertEquals(0, interceptor.reserveSlot())
    }

    @Test
    fun `other hosts are not delayed`() {
        val sleeps = mutableListOf<Long>()
        MockWebServer().use { server ->
            server.start()
            repeat(4) { server.enqueue(MockResponse.Builder().code(200).build()) }
            fun clientLimiting(host: String) = OkHttpClient.Builder()
                .addInterceptor(RequestSpacingInterceptor(host, 500, now = { 0 }, sleep = { sleeps += it }))
                .build()
            val request = Request.Builder().url(server.url("/")).build()

            val unrelated = clientLimiting("api.example")
            repeat(2) { unrelated.newCall(request).execute().close() }
            assertEquals(emptyList<Long>(), sleeps)

            val limited = clientLimiting(server.url("/").host)
            repeat(2) { limited.newCall(request).execute().close() }
            assertEquals(listOf(500L), sleeps)
        }
    }
}
