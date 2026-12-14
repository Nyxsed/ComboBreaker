package ru.nyxsed.combobreaker.core.data.importer.moxfield

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ImportWarning
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeck
import ru.nyxsed.combobreaker.core.model.CardFinish
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.model.MtgColor
import ru.nyxsed.combobreaker.core.network.di.NetworkModule
import ru.nyxsed.combobreaker.core.network.moxfield.MoxfieldApi
import ru.nyxsed.combobreaker.core.network.spellbook.CommanderSpellbookApi
import ru.nyxsed.combobreaker.testutil.TestData
import java.time.Instant

/**
 * The Moxfield fixture (`resources/moxfield/deck_v3.json`) is synthetic but follows the structure
 * of real `api2.moxfield.com/v3/decks/all/{id}` responses. Spellbook responses follow its OpenAPI schema.
 */
class MoxfieldDeckImportSourceTest {

    private lateinit var server: MockWebServer
    private lateinit var source: MoxfieldDeckImportSource

    private val fixture: String =
        requireNotNull(javaClass.classLoader?.getResource("moxfield/deck_v3.json")).readText()

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        val json = NetworkModule.provideJson()
        val retrofit = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
        source = MoxfieldDeckImportSource(
            moxfieldApi = retrofit.create(MoxfieldApi::class.java),
            spellbookApi = retrofit.create(CommanderSpellbookApi::class.java),
            json = json,
            clock = TestData.CLOCK,
        )
    }

    @After
    fun tearDown() = server.close()

    private fun respond(code: Int, body: String) {
        server.enqueue(MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build())
    }

    private suspend fun importedCardNames(): List<String> {
        respond(200, fixture)
        return importOk().cards.map { it.cardName }
    }

    private suspend fun importOk(): ImportedDeck =
        (source.import("https://www.moxfield.com/decks/TestDeck_01") as AppResult.Success).data

    @Test
    fun `recognizes moxfield deck links only`() {
        assertEquals("AbC-12_x", MoxfieldDeckImportSource.parseDeckId("https://www.moxfield.com/decks/AbC-12_x"))
        assertEquals("abc", MoxfieldDeckImportSource.parseDeckId("  https://moxfield.com/decks/abc/  "))
        assertEquals("abc", MoxfieldDeckImportSource.parseDeckId("https://moxfield.com/decks/abc/edit"))
        assertNull(MoxfieldDeckImportSource.parseDeckId("https://moxfield.com/users/abc"))
        assertNull(MoxfieldDeckImportSource.parseDeckId("https://archidekt.com/decks/123"))
        assertFalse(source.canHandle("4 Lightning Bolt"))
    }

    @Test
    fun `requests the v3 deck endpoint`() = runTest {
        respond(200, fixture)

        importOk()

        assertEquals("/v3/decks/all/TestDeck_01", server.takeRequest().url.encodedPath)
    }

    @Test
    fun `maps deck metadata`() = runTest {
        respond(200, fixture)

        val deck = importOk()

        assertEquals("Synthetic Test Deck", deck.name)
        assertEquals(DeckFormat.PAUPER_COMMANDER, deck.format)
        assertEquals("Built for tests", deck.description)
        assertEquals(DeckSourceType.MOXFIELD, deck.source.type)
        assertEquals("TestDeck_01", deck.source.externalId)
        assertEquals("https://moxfield.com/decks/TestDeck_01", deck.source.externalUrl)
        assertEquals("Test User", deck.source.author)
        assertEquals(Instant.parse("2026-11-25T18:30:40.707Z"), deck.source.externalUpdatedAt)
        assertEquals(TestData.NOW, deck.source.lastSyncedAt)
        assertEquals(DeckBoard.entries.toSet(), deck.providedBoards)
    }

    @Test
    fun `maps every section without mixing them`() = runTest {
        respond(200, fixture)

        val sections = importOk().cards.groupBy({ it.board }, { it.cardName to it.quantity })

        assertEquals(listOf("Forest" to 8, "Sagu Wildling // Roost Seek" to 1), sections[DeckBoard.MAIN])
        assertEquals(listOf("Faerie Macabre" to 2), sections[DeckBoard.SIDEBOARD])
        assertEquals(listOf("Myr Battlesphere" to 1), sections[DeckBoard.COMMANDER])
        assertEquals(listOf("Jegantha, the Wellspring" to 1), sections[DeckBoard.COMPANION])
        // Listed token keeps its quantity; generated tokens missing from the board are added once;
        // related non-token cards from the root `tokens` list (Alchemy versions etc.) are not tokens.
        assertEquals(
            listOf("Myr" to 3, "Food" to 1, "Undercity // The Initiative" to 1),
            sections[DeckBoard.TOKENS],
        )
        assertTrue(importedCardNames().none { it.startsWith("Related Alchemy") })
    }

    @Test
    fun `unknown boards are skipped with a warning`() = runTest {
        respond(200, fixture)

        val deck = importOk()

        assertEquals(listOf(ImportWarning.UnsupportedSections(listOf("futureBoard"))), deck.warnings)
        assertTrue(deck.cards.none { it.cardName == "Unknown Board Card" })
    }

    @Test
    fun `maps printing and card data`() = runTest {
        respond(200, fixture)

        val cards = importOk().cards.associateBy { it.cardName }

        val forest = cards.getValue("Forest")
        assertEquals(
            CardPrinting(
                sourceCardId = "mox-forest",
                printingId = "sf-forest",
                setCode = "J25",
                setName = "Foundations Jumpstart",
                collectorNumber = "95",
                rarity = "common",
                finish = CardFinish.NONFOIL,
            ),
            forest.printing,
        )
        // Moxfield's printing-independent card id; it provides no Oracle ID.
        assertEquals("moxfield:u1", forest.cardData?.sourceKey)
        assertNull(forest.cardData?.oracleId)
        assertEquals(0.0, forest.cardData?.manaValue)
        assertNull("blank mana cost is not stored", forest.cardData?.manaCost)
        assertEquals(setOf(MtgColor.GREEN), forest.cardData?.colorIdentity)
        assertEquals(emptySet<MtgColor>(), forest.cardData?.colors)

        val sagu = cards.getValue("Sagu Wildling // Roost Seek")
        assertEquals(CardFinish.FOIL, sagu.printing.finish)
        assertEquals("{4}{G} // {G}", sagu.cardData?.manaCost)
        assertEquals(
            "Sagu Wildling\nTrample\n\nRoost Seek\nSearch your library for a basic land card.",
            sagu.cardData?.oracleText,
        )
        assertEquals("adventure", sagu.cardData?.layout)
        assertEquals(CardFinish.ETCHED, cards.getValue("Faerie Macabre").printing.finish)
    }

    @Test
    fun `power, toughness and flavor text are read, of the faces when the card has none`() = runTest {
        // Field names as in real responses of the v3 endpoint.
        respond(
            200,
            """{"publicId":"x","name":"Deck","boards":{"mainboard":{"cards":{
              "a":{"quantity":1,"card":{"name":"Elf","power":"1","toughness":"*","flavor_text":" A story. "}},
              "b":{"quantity":1,"card":{"name":"Two // Faces","card_faces":[
                {"name":"Two","power":"2","toughness":"3"},{"name":"Faces","power":"4","toughness":"5"}]}},
              "c":{"quantity":1,"card":{"name":"Spell"}}}}}}""",
        )

        val cards = importOk().cards.associateBy { it.cardName }

        val elf = cards.getValue("Elf")
        assertEquals("1" to "*", elf.cardData?.power to elf.cardData?.toughness)
        assertEquals("A story.", elf.printing.flavorText)
        val faces = cards.getValue("Two // Faces").cardData
        assertEquals("2 // 4" to "3 // 5", faces?.power to faces?.toughness)
        assertNull(cards.getValue("Spell").cardData?.power)
        assertNull(cards.getValue("Spell").printing.flavorText)
    }

    @Test
    fun `private or missing deck is DeckNotAvailable without fallback`() = runTest {
        respond(404, """{"title":"Not Found","status":404}""")

        assertEquals(AppResult.Failure(AppError.DeckNotAvailable), source.import("https://moxfield.com/decks/x"))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `refused request falls back to Commander Spellbook`() = runTest {
        respond(403, "")
        respond(200, """{"main":[{"card":"Forest","quantity":30}],"commanders":[{"card":"Myr Battlesphere","quantity":1}]}""")

        val deck = (source.import("https://moxfield.com/decks/abc") as AppResult.Success).data

        server.takeRequest()
        val fallbackRequest = server.takeRequest()
        assertEquals("/card-list-from-url", fallbackRequest.url.encodedPath)
        assertEquals("https://moxfield.com/decks/abc", fallbackRequest.url.queryParameter("url"))
        assertEquals(setOf(DeckBoard.COMMANDER, DeckBoard.MAIN), deck.providedBoards)
        assertNull(deck.name)
        assertNull(deck.format)
        assertTrue(ImportWarning.LimitedFallbackUsed in deck.warnings)
        assertEquals("abc", deck.source.externalId)
    }

    @Test
    fun `server error and changed response format also fall back`() = runTest {
        respond(503, "")
        respond(200, """{"main":[{"card":"Opt","quantity":1}],"commanders":[]}""")
        assertTrue(source.import("https://moxfield.com/decks/a") is AppResult.Success)

        respond(200, """{"unexpected":true}""")
        respond(200, """{"main":[{"card":"Opt","quantity":1}],"commanders":[]}""")
        assertTrue(source.import("https://moxfield.com/decks/a") is AppResult.Success)
    }

    @Test
    fun `fallback errors are mapped`() = runTest {
        respond(429, "")
        respond(400, """{"detail":"Decklist not available"}""")
        assertEquals(AppResult.Failure(AppError.DeckNotAvailable), source.import("https://moxfield.com/decks/x"))

        respond(429, "")
        respond(400, """{"detail":"Something went wrong"}""")
        assertEquals(AppResult.Failure(AppError.Remote(400)), source.import("https://moxfield.com/decks/x"))
    }

    @Test
    fun `other client errors are reported without fallback`() = runTest {
        respond(400, "")

        assertEquals(AppResult.Failure(AppError.Remote(400)), source.import("https://moxfield.com/decks/x"))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `deck without real cards is reported`() = runTest {
        respond(200, """{"publicId":"x","name":"Empty","boards":{"mainboard":{"count":0,"cards":{}}},"tokens":[{"name":"Food"}]}""")

        assertEquals(AppResult.Failure(AppError.EmptyDeckList), source.import("https://moxfield.com/decks/x"))
    }

    @Test
    fun `non moxfield link is rejected without a request`() = runTest {
        assertEquals(AppResult.Failure(AppError.UnsupportedLink), source.import("https://example.org/decks/1"))
        assertEquals(0, server.requestCount)
    }
}
