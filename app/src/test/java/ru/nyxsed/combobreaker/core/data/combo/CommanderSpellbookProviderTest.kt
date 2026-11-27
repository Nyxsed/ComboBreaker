package ru.nyxsed.combobreaker.core.data.combo

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ComboProviderResult
import ru.nyxsed.combobreaker.core.domain.integration.ComboQuery
import ru.nyxsed.combobreaker.core.domain.integration.ComboQueryCard
import ru.nyxsed.combobreaker.core.domain.integration.IncompleteReason
import ru.nyxsed.combobreaker.core.model.ComboCategory
import ru.nyxsed.combobreaker.core.model.ComboZone
import ru.nyxsed.combobreaker.core.network.di.NetworkModule
import ru.nyxsed.combobreaker.core.network.spellbook.CommanderSpellbookApi
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit

/**
 * The fixture `resources/spellbook/find_my_combos.json` is a real `POST /find-my-combos` response
 * (schema 7.4.4) cut down to three combos; their fields are unchanged.
 */
class CommanderSpellbookProviderTest {

    private class MutableClock(var now: Instant = Instant.parse("2026-01-01T10:00:00Z")) : Clock() {
        override fun instant() = now
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId) = this
    }

    private lateinit var server: MockWebServer
    private val clock = MutableClock()

    private val fixture: String =
        requireNotNull(javaClass.classLoader?.getResource("spellbook/find_my_combos.json")).readText()

    private val query = ComboQuery(
        commanders = listOf(ComboQueryCard("Thrasios, Triton Hero", 1)),
        main = listOf(ComboQueryCard("Demonic Consultation", 1), ComboQueryCard("Forest", 12)),
    )

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() = server.close()

    private fun provider(pageSize: Int = 1000, maxPages: Int = 6): CommanderSpellbookProvider {
        val json = NetworkModule.provideJson()
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient.Builder().readTimeout(500, TimeUnit.MILLISECONDS).build())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(CommanderSpellbookApi::class.java)
        return CommanderSpellbookProvider(api, clock, pageSize, maxPages)
    }

    private fun respond(code: Int, body: String, vararg headers: Pair<String, String>) {
        val response = MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body)
        headers.forEach { (name, value) -> response.addHeader(name, value) }
        server.enqueue(response.build())
    }

    private fun page(next: Boolean, includedIds: List<String>, count: Int? = null): String {
        val variants = includedIds.joinToString(",") { """{"id":"$it","uses":[{"card":{"name":"Card $it"}}]}""" }
        val nextUrl = if (next) "\"https://example.org/next\"" else "null"
        return """{"count":${count ?: "null"},"next":$nextUrl,"previous":null,"results":{"identity":"U",
            "included":[$variants],"includedByChangingCommanders":[],"almostIncluded":[],
            "almostIncludedByAddingColors":[],"almostIncludedByChangingCommanders":[],
            "almostIncludedByAddingColorsAndChangingCommanders":[]}}"""
    }

    private suspend fun CommanderSpellbookProvider.search(): ComboProviderResult =
        (findCombos(query) as AppResult.Success).data

    @Test
    fun `sends commanders and main deck with quantities as POST`() = runTest {
        respond(200, fixture)

        provider().findCombos(query)

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/find-my-combos", request.url.encodedPath)
        assertEquals("1000", request.url.queryParameter("limit"))
        assertEquals("0", request.url.queryParameter("offset"))
        assertEquals("true", request.url.queryParameter("count"))
        val body = NetworkModule.provideJson().parseToJsonElement(request.body!!.utf8()).jsonObject
        fun JsonObject.cards(key: String) = (getValue(key) as JsonArray).map {
            it.jsonObject.getValue("card").jsonPrimitive.content to
                it.jsonObject.getValue("quantity").jsonPrimitive.int
        }
        assertEquals(setOf("main", "commanders"), body.keys)
        assertEquals(listOf("Thrasios, Triton Hero" to 1), body.cards("commanders"))
        assertEquals(listOf("Demonic Consultation" to 1, "Forest" to 12), body.cards("main"))
    }

    @Test
    fun `parses a real response keeping the API categories apart`() = runTest {
        respond(200, fixture)

        val result = provider().search()

        assertEquals(
            listOf(
                "742-1295" to ComboCategory.INCLUDED,
                "513-5034--46" to ComboCategory.ALMOST_INCLUDED,
                "2713-4131" to ComboCategory.ALMOST_INCLUDED_BY_ADDING_COLORS,
            ),
            result.entries.map { it.combo.id to it.category },
        )
        // The recorded request did not ask for a count.
        assertNull(result.totalAvailable)
        assertNull(result.incompleteReason)
    }

    @Test
    fun `maps combo details of a real response`() = runTest {
        respond(200, fixture)

        val entries = provider().search().entries.associateBy { it.combo.id }

        val oracle = entries.getValue("742-1295").combo
        assertEquals(listOf("Demonic Consultation", "Thassa's Oracle"), oracle.cards.map { it.name })
        assertEquals(listOf(ComboZone.HAND), oracle.cards.first().zones)
        // Identifiers and the picture of each card, as the real response gives them.
        val consultation = oracle.cards.first()
        assertEquals("9a1412db-45ad-46ea-8f12-a85d203113d8", consultation.oracleId)
        assertEquals("Instant", consultation.typeLine)
        assertTrue(consultation.imageUrl!!.startsWith("https://cards.scryfall.io/"))
        // Standalone results come before helper ones.
        assertEquals(listOf("Win the game", "Exile your library"), oracle.results)
        assertEquals("{U}{U}{B}", oracle.manaNeeded)
        assertEquals("UB", oracle.colorIdentity)
        assertEquals(3, oracle.steps.lines().size)
        assertEquals(2, oracle.requiredCardCount)
        assertEquals("https://commanderspellbook.com/combo/742-1295", oracle.url)
        assertTrue(oracle.isLegalInCommander)

        val template = entries.getValue("513-5034--46").combo
        assertEquals(listOf("Permanent Castable for {C}"), template.templates.map { it.name })
        assertEquals(3, template.requiredCardCount)
    }

    @Test
    fun `utility features are not results`() = runTest {
        respond(
            200,
            page(next = false, includedIds = listOf("1")).replace(
                """"uses":[{"card":{"name":"Card 1"}}]""",
                """"uses":[{"card":{"name":"A"}}],"produces":[
                    {"feature":{"name":"Hidden","status":"HU"}},{"feature":{"name":"Public","status":"PU"}},
                    {"feature":{"name":"Infinite mana","status":"S"},"quantity":2}]""",
            ),
        )

        assertEquals(listOf("2 × Infinite mana"), provider().search().entries.single().combo.results)
    }

    @Test
    fun `loads every page by offset and drops repeated combos`() = runTest {
        respond(200, page(next = true, includedIds = listOf("a", "b"), count = 4))
        respond(200, page(next = true, includedIds = listOf("b", "c")))
        respond(200, page(next = false, includedIds = listOf("d")))

        val result = provider(pageSize = 2).search()

        assertEquals(listOf("a", "b", "c", "d"), result.entries.map { it.combo.id })
        assertEquals(4, result.totalAvailable)
        assertNull(result.incompleteReason)
        assertEquals(listOf("0", "2", "4"), List(3) { server.takeRequest().url.queryParameter("offset") })
    }

    @Test
    fun `stops at the page limit and reports a partial result`() = runTest {
        respond(200, page(next = true, includedIds = listOf("a"), count = 100))
        respond(200, page(next = true, includedIds = listOf("b")))

        val result = provider(pageSize = 1, maxPages = 2).search()

        assertEquals(IncompleteReason.TooManyResults, result.incompleteReason)
        assertEquals(2, result.entries.size)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `failure of a later page keeps the loaded part`() = runTest {
        respond(200, page(next = true, includedIds = listOf("a")))
        respond(503, "")

        val result = provider(pageSize = 1).search()

        assertEquals(IncompleteReason.Failed(AppError.Remote(503)), result.incompleteReason)
        assertEquals(listOf("a"), result.entries.map { it.combo.id })
    }

    @Test
    fun `empty result is a success`() = runTest {
        respond(200, page(next = false, includedIds = emptyList(), count = 0))

        assertTrue(provider().search().entries.isEmpty())
    }

    @Test
    fun `429 backs off for Retry-After without calling the server again`() = runTest {
        respond(429, "", "Retry-After" to "30")
        val provider = provider()

        assertEquals(AppResult.Failure(AppError.RateLimited(30)), provider.findCombos(query))

        clock.now = clock.now.plusSeconds(10)
        assertEquals(AppResult.Failure(AppError.RateLimited(20)), provider.findCombos(query))
        assertEquals(1, server.requestCount)

        clock.now = clock.now.plusSeconds(25)
        respond(200, fixture)
        assertTrue(provider.findCombos(query) is AppResult.Success)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `429 without Retry-After waits a minute`() = runTest {
        respond(429, "")

        assertEquals(AppResult.Failure(AppError.RateLimited(60)), provider().findCombos(query))
    }

    @Test
    fun `server error, bad request and changed format are mapped`() = runTest {
        respond(500, "")
        assertEquals(AppResult.Failure(AppError.Remote(500)), provider().findCombos(query))

        respond(400, """{"main":{"0":{"quantity":["Ensure this value is greater than or equal to 1."]}}}""")
        assertEquals(AppResult.Failure(AppError.Remote(400)), provider().findCombos(query))

        // The result lists are required by the schema: their absence is not an empty result.
        respond(200, """{"results":{"identity":"U","included":[]}}""")
        assertEquals(AppResult.Failure(AppError.InvalidData), provider().findCombos(query))
    }

    @Test
    fun `timeout and lost connection are told apart`() = runTest {
        server.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.Stall).build())
        assertEquals(AppResult.Failure(AppError.Timeout), provider().findCombos(query))

        val offline = provider()
        server.close()
        assertEquals(AppResult.Failure(AppError.Network), offline.findCombos(query))
    }

    @Test
    fun `deck over the API limits is not sent`() = runTest {
        val huge = ComboQuery(emptyList(), List(601) { ComboQueryCard("Card $it", 1) })

        assertEquals(AppResult.Failure(AppError.DeckTooLarge), provider().findCombos(huge))
        assertEquals(0, server.requestCount)
    }
}
