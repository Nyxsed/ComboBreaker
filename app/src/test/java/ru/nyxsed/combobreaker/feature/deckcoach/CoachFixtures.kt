package ru.nyxsed.combobreaker.feature.deckcoach

import ru.nyxsed.combobreaker.feature.deckcoach.data.parser.DeckAnalysisParser
import ru.nyxsed.combobreaker.feature.deckcoach.data.validator.DeckAnalysisValidator
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachValidation
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.DeckCoachGeneration
import ru.nyxsed.combobreaker.feature.sideboardassistant.AssistantFixtures
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.AiResponseParser
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ParseResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SourceOrigin
import org.junit.Assert.assertTrue

/**
 * Answers about the deck of [AssistantFixtures]:
 * MB_001 Lava Spike (4), MB_002 Lightning Bolt (4), MB_003 Mountain (52);
 * SB_001 Lightning Bolt (1), SB_002 Pyroblast (3), SB_003 Smash to Smithereens (2).
 */
object CoachFixtures {

    val snapshot: DeckSnapshot = AssistantFixtures.snapshot

    /** Seven cards of the main deck, as a JSON array. */
    const val HAND = """["MB_001","MB_001","MB_002","MB_002","MB_003","MB_003","MB_003"]"""

    fun refs(vararg refs: String) = refs.joinToString(",", "[", "]") { "\"$it\"" }

    fun goodHand(cards: String = HAND) =
        """{"cardRefs":$cards,"explanation":"Burn and lands.","firstTurns":"Land, {R} spell.","keepReason":"Fast."}"""

    fun badHand(cards: String = refs("MB_003", "MB_003", "MB_003", "MB_003", "MB_003", "MB_003", "MB_003")) =
        """{"cardRefs":$cards,"problem":"No spells.","keepIf":""}"""

    fun suggestion(type: String, card: String?, quantity: Int?, reason: String = "Worth testing.") =
        """{"type":"$type","card":${card ?: "null"},"quantity":${quantity ?: "null"},"reason":"$reason","tradeoffs":""}"""

    fun ref(ref: String) = """{"cardRef":"$ref","name":null}"""

    fun named(name: String) = """{"cardRef":null,"name":"$name"}"""

    fun swap(remove: String, add: String, quantity: Int) =
        """{"remove":$remove,"add":$add,"quantity":$quantity,"reason":"Try it.","benefit":"Reach.","drawbacks":"Slower."}"""

    fun json(
        fingerprint: String = snapshot.fingerprint,
        schemaVersion: Int = 1,
        format: String = "pauper",
        summary: String = "A burn deck. It wins with direct damage to the face.",
        gamePlan: String = "Deal damage early and often.",
        keyCards: String = """{"cardRef":"MB_002","role":"Burn","importance":"Reach","usage":"Hold for the last points."}""",
        goodHands: String = listOf(goodHand(), goodHand(), goodHand()).joinToString(","),
        badHands: String = badHand(),
        main: String = "",
        side: String = "",
        swaps: String = "",
        alternative: String = "",
        notes: String = "\"Count the damage.\"",
        sources: String = "",
    ) = """
        {"schemaVersion":$schemaVersion,"deckFingerprint":"$fingerprint","format":"$format",
         "summary":"$summary","archetype":{"name":"Burn","isCertain":true},
         "gamePlan":{"overview":"$gamePlan","stages":[{"title":"Early","text":"Creatures first."}]},
         "winConditions":[{"title":"Damage","description":"Burn them out.","cardRefs":["MB_001","MB_002"]}],
         "keyCards":[$keyCards],
         "openingHands":{"landCount":"2-3","principles":["A cheap spell"]},
         "goodHands":[$goodHands],"badHands":[$badHands],
         "mulligan":{"keep":["Two lands and burn"],"mulligan":["No lands"],"valuableCardRefs":["MB_002"],"riskyKeeps":[]},
         "mainboardSuggestions":[$main],"sideboardSuggestions":[$side],"swaps":[$swaps],
         "alternativeSideboard":{"overview":"Against the field.","cards":[$alternative]},
         "notes":[$notes],"assumptions":["A usual metagame"],"warnings":[],"sources":[$sources]}
    """.trimIndent()

    fun sideboardCard(card: String, quantity: Int) = """{"card":$card,"quantity":$quantity,"reason":"For {R}."}"""

    val generation = DeckCoachGeneration(
        interaction = AIInteractionMode.MANUAL,
        createdAtMillis = 1_000,
        promptVersion = 1,
        deckFingerprint = snapshot.fingerprint,
        knowledgeMode = KnowledgeMode.MODEL_KNOWLEDGE,
    )

    fun validate(text: String, deck: DeckSnapshot = snapshot): CoachValidation {
        val parsed = DeckAnalysisParser(AiResponseParser()).parse(text)
        assertTrue("$parsed", parsed is ParseResult.Success)
        return DeckAnalysisValidator()
            .validate((parsed as ParseResult.Success).value, deck, generation, emptyList(), SourceOrigin.NONE)
    }
}
