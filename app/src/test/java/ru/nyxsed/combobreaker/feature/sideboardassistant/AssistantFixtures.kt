package ru.nyxsed.combobreaker.feature.sideboardassistant

import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.Prompt
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestParameters
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardRecommendationRequest
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.DeckSnapshotFactory
import ru.nyxsed.combobreaker.testutil.TestData

/** A small pauper deck: 60 cards in the main deck. Used by the assistant's tests only. */
object AssistantFixtures {

    val deck = TestData.deck(1, "Burn", DeckFormat.PAUPER)

    fun card(id: Long, name: String, quantity: Int, board: DeckBoard, type: String? = null, text: String? = null) =
        DeckCard(Card(id, name, typeLine = type, oracleText = text), quantity, board)

    val cards = listOf(
        card(1, "Lightning Bolt", 4, DeckBoard.MAIN, "Instant", "Lightning Bolt deals 3 damage to any target."),
        card(2, "Lava Spike", 4, DeckBoard.MAIN, "Sorcery — Arcane"),
        card(3, "Mountain", 52, DeckBoard.MAIN, "Basic Land — Mountain"),
        card(4, "Pyroblast", 3, DeckBoard.SIDEBOARD, "Instant"),
        card(5, "Smash to Smithereens", 2, DeckBoard.SIDEBOARD),
        // Also in the sideboard: it gets a reference of its own there.
        card(1, "Lightning Bolt", 1, DeckBoard.SIDEBOARD, "Instant"),
        card(9, "Fireblast", 4, DeckBoard.MAYBEBOARD),
    )

    val snapshot = DeckSnapshotFactory.create(deck, cards)

    fun request(parameters: RequestParameters = RequestParameters(opponentName = "Mono Blue")): SideboardRecommendationRequest =
        DeckSnapshotFactory.request(snapshot, parameters)

    // SB_001 Lightning Bolt (1), SB_002 Pyroblast (3), SB_003 Smash to Smithereens (2);
    // MB_001 Lava Spike (4), MB_002 Lightning Bolt (4), MB_003 Mountain (52).
    fun planJson(
        fingerprint: String = snapshot.fingerprint,
        name: String = "Mono Blue",
        format: String = "pauper",
        cardsIn: String = """{"cardRef":"SB_002","quantity":2,"reason":"Counters their {U} spells."}""",
        cardsOut: String = """{"cardRef":"MB_001","quantity":2,"reason":"Too slow here."}""",
        gamePlan: String = "Hold {R} up for their key spell.",
        sources: String = "",
        drawIn: String = """{"cardRef":"SB_003","quantity":1,"reason":"Their artifacts matter more on the draw."}""",
        drawOut: String = """{"cardRef":"MB_001","quantity":1,"reason":"Too slow on the draw."}""",
        drawGamePlan: String = "On the draw, keep hands with early answers.",
    ) = """
        {"schemaVersion":2,"deckFingerprint":"$fingerprint","matchup":{"name":"$name","format":"$format"},
         "onThePlay":{"in":[$cardsIn],"out":[$cardsOut],"gamePlan":"$gamePlan"},
         "onTheDraw":{"in":[$drawIn],"out":[$drawOut],"gamePlan":"$drawGamePlan"},
         "assumptions":["A usual build"],"warnings":[],"sources":[$sources]}
    """.trimIndent()

    fun discoveryJson(fingerprint: String = snapshot.fingerprint) = """
        {"schemaVersion":1,"deckFingerprint":"$fingerprint","format":"pauper","candidates":[
          {"name":"Mono Blue Faeries","description":"Counters and flyers","whyPrepare":"Tough","deckReason":"Slow burn",
           "priority":"high","basis":"General knowledge","sources":[]},
          {"name":"Elves","description":"Go wide","whyPrepare":"Fast","deckReason":"No sweepers",
           "priority":"low","basis":"General knowledge",
           "sources":[{"title":"Page","url":"https://example.org/a","publishedAt":"2026-01-02"}]}
        ],"assumptions":[],"warnings":["No tournament data"]}
    """.trimIndent()
}

/** Both messages of a prompt for an external chat, as one text to search in. */
val Prompt.text: String get() = "$taskMessage\n\n$schemaMessage"
