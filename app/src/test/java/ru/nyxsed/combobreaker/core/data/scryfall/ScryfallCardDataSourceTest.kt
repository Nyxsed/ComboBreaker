package ru.nyxsed.combobreaker.core.data.scryfall

import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.PrintingRef
import ru.nyxsed.combobreaker.core.model.CardRuling
import ru.nyxsed.combobreaker.core.model.CardSet
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.Legality
import ru.nyxsed.combobreaker.core.model.MtgColor

/** The Scryfall API: fields as seen in real answers (checked against api.scryfall.com). */
class ScryfallCardDataSourceTest {

    private val server = MockWebServer()

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.close()

    private fun RecordedRequest.text(): String = body?.utf8().orEmpty()

    private fun source() = ScryfallCardDataSource(OkHttpClient(), server.url("/"))

    private fun respond(code: Int, body: String, vararg headers: Pair<String, String>) = server.enqueue(
        MockResponse.Builder().code(code).body(body).apply { headers.forEach { addHeader(it.first, it.second) } }.build(),
    )

    private val solRing = """
        {"object":"card","id":"fc817e07-c1f3-469f-9cf7-0945dea7400f","oracle_id":"6ad8011d-3471-4369-9d68-b264cc027487",
         "name":"Sol Ring","layout":"normal","mana_cost":"{1}","cmc":1.0,"type_line":"Artifact","oracle_text":"{T}: Add {C}{C}.",
         "colors":[],"color_identity":[],"legalities":{"standard":"not_legal","modern":"not_legal","legacy":"banned",
         "vintage":"restricted","commander":"legal","predh":"legal","tlr":"banned","explorer":"legal"},
         "set":"trc","set_name":"Star Trek Commander","collector_number":"499","rarity":"uncommon",
         "flavor_text":"  Actually, warp core.  "}
    """.trimIndent()

    private val delver = """
        {"object":"card","id":"d1","name":"Delver of Secrets // Insectile Aberration","layout":"transform","cmc":1.0,
         "type_line":"Creature — Human Wizard // Creature — Human Insect","color_identity":["U"],
         "legalities":{"modern":"legal"},
         "card_faces":[
           {"name":"Delver of Secrets","oracle_id":"o1","mana_cost":"{U}","oracle_text":"Flip it.","colors":["U"],"power":"1","toughness":"1"},
           {"name":"Insectile Aberration","oracle_id":"o1","mana_cost":"","oracle_text":"Flying","colors":["U"],"power":"3","toughness":"2"}]}
    """.trimIndent()

    @Test
    fun `cards are asked for by name in one request and read`() = runBlocking {
        respond(200, """{"object":"list","not_found":[],"data":[$solRing]}""")

        val batch = (source().findByNames(listOf("sol ring")) as AppResult.Success).data

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/cards/collection", request.url.encodedPath)
        assertEquals("application/json", request.headers["Accept"])
        assertEquals("""{"identifiers":[{"name":"sol ring"}]}""", request.text())
        val card = batch.found.single()
        assertEquals("Sol Ring", card.name)
        assertEquals("fc817e07-c1f3-469f-9cf7-0945dea7400f", card.id)
        assertEquals("6ad8011d-3471-4369-9d68-b264cc027487", card.data.oracleId)
        assertEquals("{1}", card.data.manaCost)
        assertEquals(1.0, card.data.manaValue)
        assertEquals("Artifact", card.data.typeLine)
        assertEquals("TRC", card.printing.setCode)
        assertEquals("fc817e07-c1f3-469f-9cf7-0945dea7400f", card.printing.printingId)
        assertEquals("Actually, warp core.", card.printing.flavorText)
        assertTrue(batch.notFound.isEmpty())
    }

    @Test
    fun `legalities are read for the formats the app knows`() = runBlocking {
        respond(200, """{"object":"list","data":[$solRing]}""")

        val legalities = (source().findByNames(listOf("Sol Ring")) as AppResult.Success).data.found.single().data.legalities

        assertEquals(Legality.NOT_LEGAL, legalities[DeckFormat.MODERN])
        assertEquals(Legality.BANNED, legalities[DeckFormat.LEGACY])
        assertEquals(Legality.RESTRICTED, legalities[DeckFormat.VINTAGE])
        assertEquals(Legality.LEGAL, legalities[DeckFormat.COMMANDER])
        // Scryfall's own formats the app has no use for, and a format it has no key for, are left out.
        assertFalse(legalities.containsKey(DeckFormat.EXPLORER))
        assertFalse(legalities.containsKey(DeckFormat.OTHER))
    }

    @Test
    fun `a card with two faces takes its figures from the faces and a card is asked for by its front face`() = runBlocking {
        respond(200, """{"object":"list","data":[$delver]}""")

        val batch = (source().findByNames(listOf("Delver of Secrets // Insectile Aberration", "Missing Card")) as AppResult.Success).data

        assertEquals(
            """{"identifiers":[{"name":"Delver of Secrets"},{"name":"Missing Card"}]}""",
            server.takeRequest().text(),
        )
        val card = batch.found.single()
        assertEquals("o1", card.data.oracleId)
        assertEquals("{U}", card.data.manaCost)
        assertEquals("1 // 3", card.data.power)
        assertEquals("1 // 2", card.data.toughness)
        assertEquals(setOf(MtgColor.BLUE), card.data.colors)
        assertEquals("Delver of Secrets\nFlip it.\n\nInsectile Aberration\nFlying", card.data.oracleText)
        assertEquals(listOf("Missing Card"), batch.notFound)
    }

    @Test
    fun `cards are asked for by set and number, and a foreign printing gives way to the English card`() = runBlocking {
        respond(
            200,
            """{"object":"list","not_found":[],"data":[
                {"id":"ru-1","oracle_id":"o1","lang":"ru","name":"Абсолютная благодать","set":"mh2","collector_number":"1"},
                {"id":"en-2","oracle_id":"o2","lang":"en","name":"Sol Ring","set":"cmm","collector_number":"400"}]}""",
        )
        respond(
            200,
            """{"object":"list","data":[
                {"id":"en-1","oracle_id":"o1","lang":"en","name":"Abiding Grace","set":"mh2","collector_number":"1"}]}""",
        )

        val batch = (
            source().findByPrintings(
                listOf(PrintingRef("MH2", "1"), PrintingRef("CMM", "400"), PrintingRef("XXX", "9")),
            ) as AppResult.Success
            ).data

        assertEquals(
            """{"identifiers":[{"set":"mh2","collector_number":"1"},{"set":"cmm","collector_number":"400"},{"set":"xxx","collector_number":"9"}]}""",
            server.takeRequest().text(),
        )
        assertEquals(setOf(PrintingRef("MH2", "1"), PrintingRef("CMM", "400")), batch.found.keys)
        // The Russian printing is still named by the reference it was asked for.
        assertEquals("Abiding Grace", batch.found[PrintingRef("MH2", "1")]?.name)
        assertEquals("en-1", batch.found[PrintingRef("MH2", "1")]?.id)
        assertEquals("Sol Ring", batch.found[PrintingRef("CMM", "400")]?.name)
        assertEquals(listOf(PrintingRef("XXX", "9")), batch.notFound)
    }

    @Test
    fun `search sends the text as the query and reads the page`() = runBlocking {
        respond(200, """{"object":"list","total_cards":465,"has_more":true,"next_page":"https://x","data":[$solRing]}""")

        val page = (source().search("o:\"draw a card\" f:commander", page = 2) as AppResult.Success).data

        val request = server.takeRequest()
        assertEquals("/cards/search", request.url.encodedPath)
        assertEquals("o:\"draw a card\" f:commander", request.url.queryParameter("q"))
        assertEquals("cards", request.url.queryParameter("unique"))
        assertEquals("2", request.url.queryParameter("page"))
        assertEquals(null, request.url.queryParameter("include_multilingual"))
        assertEquals(465, page.totalCards)
        assertTrue(page.hasMore)
        assertEquals(listOf("Sol Ring"), page.cards.map { it.name })
    }

    @Test
    fun `a search in Russian looks through all languages and answers with English cards`() = runBlocking {
        respond(
            200,
            """{"object":"list","total_cards":2,"has_more":false,"data":[
                {"id":"ru-b","oracle_id":"b","lang":"ru","name":"Ball Lightning"},
                {"id":"ru-a","oracle_id":"a","lang":"ru","name":"Arc Lightning"}]}""",
        )
        respond(
            200,
            """{"object":"list","data":[
                {"id":"en-a","oracle_id":"a","lang":"en","name":"Arc Lightning"},
                {"id":"en-b","oracle_id":"b","lang":"en","name":"Ball Lightning"}]}""",
        )

        val page = (source().search("молния") as AppResult.Success).data

        assertEquals("true", server.takeRequest().url.queryParameter("include_multilingual"))
        assertEquals("""{"identifiers":[{"oracle_id":"b"},{"oracle_id":"a"}]}""", server.takeRequest().text())
        assertEquals(listOf("en-b", "en-a"), page.cards.map { it.id })
        assertEquals(2, page.totalCards)
    }

    @Test
    fun `a search that matches nothing is an empty page, a query Scryfall rejects is an error`() = runBlocking {
        respond(404, """{"object":"error","code":"not_found","status":404,"details":"No cards"}""")
        val empty = (source().search("zzzqqq") as AppResult.Success).data
        assertTrue(empty.cards.isEmpty())
        assertFalse(empty.hasMore)

        respond(400, """{"object":"error","code":"bad_request","status":400,"details":"Invalid expression"}""")
        assertEquals(AppResult.Failure(AppError.InvalidQuery), source().search("o:("))
    }

    @Test
    fun `pictures come from the card's own addresses, a two faced card's from its front face`() = runBlocking {
        respond(
            200,
            """{"object":"list","data":[
                {"id":"a","name":"Sol Ring","image_uris":{"small":"https://cards.scryfall.io/small/a.jpg","normal":"https://cards.scryfall.io/normal/a.jpg"}},
                {"id":"b","name":"Fire // Ice","card_faces":[
                    {"name":"Fire","image_uris":{"small":"https://cards.scryfall.io/small/f.jpg","normal":"https://cards.scryfall.io/normal/f.jpg"}},
                    {"name":"Ice","image_uris":{"small":"https://cards.scryfall.io/small/i.jpg","normal":"https://cards.scryfall.io/normal/i.jpg"}}]}]}""",
        )

        val cards = (source().search("x") as AppResult.Success).data.cards

        assertEquals("https://cards.scryfall.io/small/a.jpg", cards[0].smallImageUrl)
        assertEquals("https://cards.scryfall.io/normal/a.jpg", cards[0].imageUrl)
        assertEquals("https://cards.scryfall.io/small/f.jpg", cards[1].smallImageUrl)
    }

    @Test
    fun `a card is read by its id, an unknown id is NotFound`() = runBlocking {
        respond(200, solRing)
        val card = (source().card("fc817e07-c1f3-469f-9cf7-0945dea7400f") as AppResult.Success).data
        assertEquals("/cards/fc817e07-c1f3-469f-9cf7-0945dea7400f", server.takeRequest().url.encodedPath)
        assertEquals("Sol Ring", card.name)

        respond(404, """{"object":"error","status":404}""")
        assertEquals(AppResult.Failure(AppError.NotFound), source().card("zzz"))
    }

    @Test
    fun `rulings are read for a card id`() = runBlocking {
        respond(
            200,
            """{"object":"list","has_more":false,"data":[
                {"object":"ruling","oracle_id":"x","source":"wotc","published_at":"2024-11-08","comment":"Doubled."},
                {"object":"ruling","oracle_id":"x","source":"scryfall","published_at":"2020-01-01","comment":""}]}""",
        )

        val rulings = (source().rulings("abc") as AppResult.Success).data

        assertEquals("/cards/abc/rulings", server.takeRequest().url.encodedPath)
        // A ruling without text says nothing.
        assertEquals(listOf(CardRuling("wotc", "2024-11-08", "Doubled.")), rulings)
    }

    @Test
    fun `the sets of a card are all its printings once each`() = runBlocking {
        // `cards/search?q=!"Field of the Dead"&unique=prints`: seven real printings in six sets.
        respond(
            200,
            """{"object":"list","total_cards":7,"has_more":false,"data":[
                {"object":"card","id":"1","name":"Field of the Dead","set":"slc","set_name":"Secret Lair Countdown","collector_number":"33"},
                {"object":"card","id":"2","name":"Field of the Dead","set":"slc","set_name":"Secret Lair Countdown","collector_number":"6"},
                {"object":"card","id":"3","name":"Field of the Dead","set":"spg","set_name":"Special Guests","collector_number":"28"},
                {"object":"card","id":"4","name":"Field of the Dead","set":"sld","set_name":"Secret Lair Drop","collector_number":"1356"},
                {"object":"card","id":"5","name":"Field of the Dead","set":"pm20","set_name":"Core Set 2020 Promos","collector_number":"247s"},
                {"object":"card","id":"6","name":"Field of the Dead","set":"pm20","set_name":"Core Set 2020 Promos","collector_number":"247p"},
                {"object":"card","id":"7","name":"Field of the Dead","set":"m20","set_name":"Core Set 2020","collector_number":"247"}]}""",
        )

        val sets = (source().setsOf("Field of the Dead") as AppResult.Success).data

        val request = server.takeRequest()
        assertEquals("/cards/search", request.url.encodedPath)
        assertEquals("!\"Field of the Dead\"", request.url.queryParameter("q"))
        assertEquals("prints", request.url.queryParameter("unique"))
        assertEquals(
            listOf(
                CardSet("slc", "Secret Lair Countdown"),
                CardSet("spg", "Special Guests"),
                CardSet("sld", "Secret Lair Drop"),
                CardSet("pm20", "Core Set 2020 Promos"),
                CardSet("m20", "Core Set 2020"),
            ),
            sets,
        )
    }

    @Test
    fun `the sets are read from every page of printings`() = runBlocking {
        respond(200, """{"object":"list","has_more":true,"data":[{"id":"1","name":"Island","set":"lea","set_name":"Limited Edition Alpha"}]}""")
        respond(200, """{"object":"list","has_more":false,"data":[{"id":"2","name":"Island","set":"leb","set_name":"Limited Edition Beta"}]}""")

        val sets = (source().setsOf("Island") as AppResult.Success).data

        assertEquals(listOf("lea", "leb"), sets.map { it.code })
        assertEquals("1", server.takeRequest().url.queryParameter("page"))
        assertEquals("2", server.takeRequest().url.queryParameter("page"))
    }

    @Test
    fun `a card Scryfall does not know has no sets and an error is an error`() = runBlocking {
        respond(404, "{}")
        assertEquals(AppResult.Success(emptyList<CardSet>()), source().setsOf("No Such Card"))

        respond(503, "{}")
        assertEquals(AppResult.Failure(AppError.Remote(503)), source().setsOf("Island"))
    }

    @Test
    fun `errors of the service are told apart`() = runBlocking {
        respond(429, "{}", "Retry-After" to "7")
        assertEquals(AppResult.Failure(AppError.RateLimited(7)), source().rulings("a"))

        respond(503, "{}")
        assertEquals(AppResult.Failure(AppError.Remote(503)), source().rulings("a"))

        respond(200, "not json")
        assertNotNull((source().rulings("a") as AppResult.Failure).error)
    }
}
