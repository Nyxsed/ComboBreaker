package ru.nyxsed.combobreaker.core.data.symbol

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import ru.nyxsed.combobreaker.core.network.di.NetworkJson
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.ConcurrentLinkedQueue

class CachedExtraSymbolSourceTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val requests = ConcurrentLinkedQueue<String>()
    private var listResponse: () -> MockResponse = { ok(list()) }
    private var svgResponse: () -> MockResponse = { ok(SVG) }

    private var now = Instant.parse("2026-01-01T00:00:00Z")
    private val clock = object : Clock() {
        override fun instant() = now
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId) = this
    }

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.url.encodedPath
                requests += path
                assertNotNull("the API asks for Accept", request.headers["Accept"])
                return if (path == "/symbology") listResponse() else svgResponse()
            }
        }
        server.start()
    }

    @After
    fun tearDown() = server.close()

    private fun ok(body: String) = MockResponse.Builder().code(200).body(body).build()

    private fun error(code: Int) = MockResponse.Builder().code(code).build()

    /** Shaped like the real response, with its fields. */
    private fun list(svgHost: String = server.url("/").toString()) = """
        {"object":"list","has_more":false,"data":[
          {"object":"card_symbol","symbol":"{HW}","svg_uri":"${svgHost}card-symbols/HW.svg",
           "english":"one-half white mana","represents_mana":true,"appears_in_mana_costs":true,
           "mana_value":0.5,"colors":["W"]},
          {"object":"card_symbol","symbol":"{C/P}","svg_uri":"${svgHost}card-symbols/CP.svg",
           "english":"one colorless mana or two life","colors":[]}
        ]}
    """.trimIndent()

    /** A new object is like a new start of the app: only the files remain. */
    private fun source() = CachedExtraSymbolSource(
        cache = SymbolCache(folder.root.resolve("symbols")),
        provider = ScryfallSymbolProvider(
            client = OkHttpClient(),
            json = NetworkJson,
            listUrl = server.url("/symbology"),
            isPictureAddress = { it.host == server.hostName && it.port == server.port },
            dispatcher = Dispatchers.IO,
        ),
        clock = clock,
    )

    @Test
    fun `a symbol is downloaded once, however often it is asked for`() = runBlocking {
        val source = source()

        val loaded = (1..5).map { async(Dispatchers.Default) { source.load("{HW}") } }.awaitAll()
        source.load("{HW}")

        assertEquals("one-half white mana", loaded.first()!!.description)
        assertEquals(SVG, loaded.first()!!.file.readText())
        assertEquals(listOf("/symbology", "/card-symbols/HW.svg"), requests.toList())
    }

    @Test
    fun `after a restart without network the stored picture is used`() = runBlocking {
        source().load("{HW}")
        requests.clear()
        server.close()

        val offline = source().load("{HW}")

        assertEquals("one-half white mana", offline!!.description)
        assertEquals(SVG, offline.file.readText())
    }

    @Test
    fun `a second symbol reuses the stored list`() = runBlocking {
        source().load("{HW}")
        requests.clear()

        assertNotNull(source().load("{C/P}"))

        assertEquals(listOf("/card-symbols/CP.svg"), requests.toList())
    }

    @Test
    fun `an unknown notation asks for the list only`() = runBlocking {
        val source = source()

        assertNull(source.load("{NOPE}"))
        assertNull(source.load("{NOPE}"))

        assertEquals(listOf("/symbology"), requests.toList())
    }

    @Test
    fun `an old list is refreshed after a week`() = runBlocking {
        source().load("{HW}")
        requests.clear()
        now += Duration.ofDays(8)
        // The stored file is as old as the real clock says, which is "now" of this test or earlier.
        folder.root.resolve("symbols/symbology.json").setLastModified(now.minus(Duration.ofDays(8)).toEpochMilli())

        source().load("{NOPE}")

        assertEquals(listOf("/symbology"), requests.toList())
    }

    @Test
    fun `without the list nothing is shown, and the network is left alone for a while`() = runBlocking {
        listResponse = { error(500) }
        val source = source()

        repeat(5) { assertNull(source.load("{HW}")) }
        assertEquals(1, requests.size)

        now += Duration.ofMinutes(11)
        listResponse = { ok(list()) }
        assertNotNull(source.load("{HW}"))
    }

    @Test
    fun `a failed or malformed picture is not stored and is retried only later`() = runBlocking {
        val source = source()
        svgResponse = { error(404) }
        assertNull(source.load("{HW}"))
        svgResponse = { ok("<html>not a picture</html>") }
        assertNull(source.load("{HW}"))
        assertEquals(listOf("/symbology", "/card-symbols/HW.svg"), requests.toList())

        now += Duration.ofMinutes(11)
        assertNull(source.load("{HW}"))
        now += Duration.ofMinutes(11)
        svgResponse = { ok(SVG) }
        assertNotNull(source.load("{HW}"))
    }

    @Test
    fun `a discarded broken picture is removed and not downloaded again right away`() = runBlocking {
        val source = source()
        val file = source.load("{HW}")!!.file
        requests.clear()

        source.discard("{HW}")

        assertEquals(false, file.exists())
        assertNull(source.load("{HW}"))
        assertEquals(emptyList<String>(), requests.toList())
    }

    @Test
    fun `pictures are not taken from other addresses and oversized ones are refused`() = runBlocking {
        listResponse = { ok(list(svgHost = "http://example.invalid/")) }
        assertNull(source().load("{HW}"))
        assertEquals(listOf("/symbology"), requests.toList())

        folder.root.resolve("symbols").deleteRecursively()
        listResponse = { ok(list()) }
        svgResponse = { ok("<svg>" + " ".repeat(200_000) + "</svg>") }
        assertNull(source().load("{HW}"))
    }

    private companion object {
        const val SVG = "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 10 10'/>"
    }
}
