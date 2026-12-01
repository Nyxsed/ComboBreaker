package ru.nyxsed.combobreaker.feature.deckcoach

import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.MtgColor
import ru.nyxsed.combobreaker.feature.deckcoach.CoachFixtures.json
import ru.nyxsed.combobreaker.feature.deckcoach.CoachFixtures.named
import ru.nyxsed.combobreaker.feature.deckcoach.CoachFixtures.sideboardCard
import ru.nyxsed.combobreaker.feature.deckcoach.CoachFixtures.suggestion
import ru.nyxsed.combobreaker.feature.deckcoach.CoachFixtures.validate
import ru.nyxsed.combobreaker.feature.deckcoach.data.repository.ScryfallCardCatalog
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachIssue
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachWarning
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.ExternalCheck
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachPart
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardLegality
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardLookup
import ru.nyxsed.combobreaker.feature.deckcoach.domain.usecase.ExternalCardRules
import ru.nyxsed.combobreaker.feature.deckcoach.domain.usecase.VerifyExternalCardsUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.DeckSnapshotFactory
import ru.nyxsed.combobreaker.testutil.FakeCardCatalog
import ru.nyxsed.combobreaker.testutil.TestData

/** Cards suggested from outside the deck, and the card database that checks them. */
class ExternalCardsTest {

    private val server = MockWebServer()

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.close()

    private fun found(
        name: String,
        legality: CardLegality = CardLegality.LEGAL,
        colors: Set<MtgColor> = setOf(MtgColor.RED),
        format: DeckFormat = DeckFormat.PAUPER,
    ) = CardLookup.Found(name, "oracle", "Instant", colors, mapOf(format to legality), "https://scryfall.com/card/x")

    private fun adding(vararg cards: Pair<String, Int>) = validate(
        json(main = cards.joinToString(",") { suggestion("add", named(it.first), it.second) }),
    )

    private fun apply(vararg lookups: Pair<String, CardLookup>, cards: List<Pair<String, Int>>) =
        ExternalCardRules.apply(
            adding(*cards.toTypedArray()),
            CoachFixtures.snapshot,
            lookups.associate { ExternalCardRules.key(it.first) to it.second },
        )

    @Test
    fun `a found card is shown as verified with its page`() {
        val result = apply("Duress" to found("Duress"), cards = listOf("Duress" to 2))

        val card = result.report!!.mainboardSuggestions.single().card.external!!
        assertEquals(ExternalCheck.VERIFIED, card.check)
        assertEquals("https://scryfall.com/card/x", card.pageUrl)
    }

    @Test
    fun `invented, banned, excess and already owned cards are left out`() {
        val result = apply(
            "Invented Card" to CardLookup.NotFound,
            "Banned" to found("Banned", CardLegality.ILLEGAL),
            "Many" to found("Many"),
            "Pyroblaster" to found("Pyroblast"),
            cards = listOf("Invented Card" to 1, "Banned" to 1, "Many" to 5, "Pyroblaster" to 1),
        )

        assertEquals(emptyList<Any>(), result.report!!.mainboardSuggestions)
        assertEquals(
            listOf(
                // Five copies are already too many before the card is looked up.
                CoachIssue.OverCopyLimit("Many", 4),
                CoachIssue.CardNotFound("Invented Card"),
                CoachIssue.NotLegal("Banned"),
                CoachIssue.AlreadyInDeck("Pyroblast"),
            ),
            result.rejected.map { it.issue },
        )
    }

    @Test
    fun `outside cards of the proposed sideboards are checked like any other`() {
        val validation = validate(
            json(
                open = sideboardCard(named("Duress"), 2),
                local = sideboardCard(named("Banned"), 1),
            ),
            usedLocalMeta = true,
        )
        assertEquals(listOf("Duress", "Banned"), ExternalCardRules.names(validation.report!!))

        val result = ExternalCardRules.apply(
            validation,
            CoachFixtures.snapshot,
            mapOf(
                ExternalCardRules.key("Duress") to found("Duress"),
                ExternalCardRules.key("Banned") to found("Banned", CardLegality.ILLEGAL),
            ),
        )

        val card = result.report!!.openSideboard!!.cards.single().card.external!!
        // Its only card is gone, so there is nothing left of the second sideboard.
        assertNull(result.report!!.localSideboard)
        assertTrue(CoachWarning.IncompleteSideboard(CoachPart.LOCAL_SIDEBOARD, 0, 15) in result.warnings)
        assertEquals("Duress" to ExternalCheck.VERIFIED, card.name to card.check)
        assertEquals(listOf(CoachIssue.NotLegal("Banned")), result.rejected.map { it.issue })
    }

    @Test
    fun `a card that could not be checked stays unverified, with a warning`() {
        val result = apply("Duress" to CardLookup.Unavailable, cards = listOf("Duress" to 1))

        assertEquals(ExternalCheck.UNVERIFIED, result.report!!.mainboardSuggestions.single().card.external!!.check)
        assertEquals(listOf(CoachWarning.UnverifiedCards(1)), result.warnings.filterIsInstance<CoachWarning.UnverifiedCards>())
    }

    @Test
    fun `a card outside the commander's colors is left out`() {
        val cards = listOf(
            DeckCard(
                Card(1, "Krenko", typeLine = "Legendary Creature", colorIdentity = setOf(MtgColor.RED)),
                1,
                DeckBoard.COMMANDER,
            ),
            DeckCard(Card(2, "Mountain", typeLine = "Basic Land — Mountain"), 99, DeckBoard.MAIN),
        )
        val deck = DeckSnapshotFactory.create(
            TestData.deck(1, "Goblins", DeckFormat.COMMANDER),
            cards,
        )
        val validation = validate(
            json(
                fingerprint = deck.fingerprint, format = "commander", keyCards = "", goodHands = "", badHands = "",
                open = null,
                main = suggestion("add", named("Counterspell"), 1, replaces = CoachFixtures.replaced("MB_001" to 1)),
            ).replace(""""cardRefs":["MB_001","MB_002"]""", """"cardRefs":[]""")
                .replace(""""valuableCardRefs":["MB_002"]""", """"valuableCardRefs":[]"""),
            deck,
        )

        val result = ExternalCardRules.apply(
            validation,
            deck,
            mapOf(
                ExternalCardRules.key("Counterspell") to
                    found("Counterspell", colors = setOf(MtgColor.BLUE), format = DeckFormat.COMMANDER),
            ),
        )

        assertEquals(CoachIssue.OutsideColorIdentity("Counterspell"), result.rejected.single().issue)
    }

    @Test
    fun `each name is looked up once and an unreachable one again later`() = runBlocking {
        val catalog = FakeCardCatalog(found("Duress"))
        val verify = VerifyExternalCardsUseCase(catalog)
        val report = adding("Duress" to 1, "Duress" to 2).report!!

        catalog.isUnavailable = true
        val offline = verify.lookUp(report, emptyMap())
        catalog.isUnavailable = false
        val online = verify.lookUp(report, offline)
        verify.lookUp(report, online)

        assertEquals(listOf("Duress", "Duress"), catalog.requests)
        assertEquals(CardLookup.Unavailable, offline.values.single())
        assertEquals("Duress", (online.values.single() as CardLookup.Found).name)
    }

    private fun catalog() = ScryfallCardCatalog(OkHttpClient(), server.url("/"))

    private fun respond(code: Int, body: String) = server.enqueue(MockResponse.Builder().code(code).body(body).build())

    @Test
    fun `Scryfall is asked for the exact name and its answer read`() = runBlocking {
        respond(
            200,
            """{"object":"card","name":"Duress","oracle_id":"abc","type_line":"Sorcery","color_identity":["B"],
               "legalities":{"pauper":"legal","modern":"not_legal","vintage":"restricted","legacy":"banned"},
               "scryfall_uri":"https://scryfall.com/card/x/1/duress?utm_source=api"}""",
        )

        val card = catalog().find("Duress") as CardLookup.Found

        val request = server.takeRequest()
        assertEquals("/cards/named", request.url.encodedPath)
        assertEquals("Duress", request.url.queryParameter("exact"))
        assertEquals("application/json", request.headers["Accept"])
        assertEquals(setOf(MtgColor.BLACK), card.colorIdentity)
        assertEquals(CardLegality.LEGAL, card.legalities[DeckFormat.PAUPER])
        assertEquals(CardLegality.ILLEGAL, card.legalities[DeckFormat.MODERN])
        assertEquals(CardLegality.RESTRICTED, card.legalities[DeckFormat.VINTAGE])
        assertEquals(CardLegality.ILLEGAL, card.legalities[DeckFormat.LEGACY])
        assertNull(card.legalities[DeckFormat.OTHER])
        assertEquals("https://scryfall.com/card/x/1/duress", card.pageUrl)
    }

    @Test
    fun `only a 404 means there is no such card`() = runBlocking {
        respond(404, """{"object":"error","code":"not_found","status":404}""")
        respond(500, "oops")
        respond(200, "not json")

        assertEquals(CardLookup.NotFound, catalog().find("Nope"))
        assertEquals(CardLookup.Unavailable, catalog().find("Duress"))
        assertEquals(CardLookup.Unavailable, catalog().find("Duress"))
    }
}
