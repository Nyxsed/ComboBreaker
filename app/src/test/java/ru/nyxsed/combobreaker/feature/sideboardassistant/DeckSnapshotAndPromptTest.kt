package ru.nyxsed.combobreaker.feature.sideboardassistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.feature.sideboardassistant.AssistantFixtures.card
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.Prompt
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.PromptBuilder
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestParameters
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardAssistantMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotSection
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.DeckSnapshotFactory

class DeckSnapshotAndPromptTest {

    private val snapshot = AssistantFixtures.snapshot
    private val prompts = PromptBuilder()

    @Test
    fun `the snapshot has the playing sections with their data and no maybeboard`() {
        assertEquals(1L, snapshot.deckId)
        assertEquals(DeckFormat.PAUPER, snapshot.format)
        assertEquals(
            listOf(
                "MB_001 4 Lava Spike", "MB_002 4 Lightning Bolt", "MB_003 52 Mountain",
                "SB_001 1 Lightning Bolt", "SB_002 3 Pyroblast", "SB_003 2 Smash to Smithereens",
            ),
            snapshot.cards.map { "${it.ref} ${it.quantity} ${it.name}" },
        )
        assertFalse(snapshot.cards.any { it.name == "Fireblast" })
        val bolt = snapshot.card("MB_002")!!
        assertEquals("Instant", bolt.typeLine)
        // Unknown data stays unknown.
        assertNull(bolt.manaCost)
        assertNull(snapshot.card("SB_003")!!.typeLine)
    }

    @Test
    fun `commanders have their own references`() {
        val withCommander = DeckSnapshotFactory.create(
            AssistantFixtures.deck,
            listOf(card(1, "Krenko", 1, DeckBoard.COMMANDER), card(2, "Goblin", 1, DeckBoard.MAIN)),
        )

        assertEquals(listOf("CMD_001", "MB_001"), withCommander.cards.map { it.ref })
    }

    @Test
    fun `references are unique and do not depend on the order of the list`() {
        val reversed = DeckSnapshotFactory.create(AssistantFixtures.deck, AssistantFixtures.cards.reversed())

        assertEquals(snapshot.cards.size, snapshot.cards.map { it.ref }.distinct().size)
        assertEquals(snapshot.cards.map { it.ref to it.cardId }, reversed.cards.map { it.ref to it.cardId })
        assertEquals(snapshot.fingerprint, reversed.fingerprint)
    }

    private fun fingerprint(cards: List<ru.nyxsed.combobreaker.core.model.DeckCard>, format: DeckFormat = DeckFormat.PAUPER) =
        DeckSnapshotFactory.fingerprint(format, cards)

    @Test
    fun `the fingerprint changes with the composition and the format only`() {
        val cards = AssistantFixtures.cards
        val original = fingerprint(cards)

        assertEquals(original, snapshot.fingerprint)
        assertEquals(original, fingerprint(cards.shuffled()))
        // Maybeboard edits and added card data are not a new composition.
        assertEquals(original, fingerprint(cards.filter { it.board != DeckBoard.MAYBEBOARD }))
        assertEquals(original, fingerprint(cards.map { it.copy(card = it.card.copy(oracleId = "o", manaCost = "{R}")) }))

        assertNotEquals(original, fingerprint(cards, DeckFormat.MODERN))
        assertNotEquals(original, fingerprint(cards.map { if (it.card.id == 2L) it.copy(quantity = 3) else it }))
        assertNotEquals(original, fingerprint(cards.map { if (it.card.id == 2L) it.copy(board = DeckBoard.SIDEBOARD) else it }))
        assertNotEquals(original, fingerprint(cards.map { if (it.card.id == 2L) it.copy(card = it.card.copy(id = 77)) else it }))
    }

    @Test
    fun `the opponent list gets references made by the app`() {
        val request = AssistantFixtures.request(
            RequestParameters(
                opponentName = "Faeries",
                opponentDecklist = "4 Spellstutter Sprite\n3 Counterspell\n\nSideboard\n2 Blue Elemental Blast\nnot a card line",
            ),
        )

        assertEquals(listOf("OPP_001", "OPP_002", "OPP_003"), request.opponentCards.map { it.ref })
        assertEquals(listOf(false, false, true), request.opponentCards.map { it.isSideboard })
        assertEquals(listOf("not a card line"), request.unreadOpponentLines)
    }

    @Test
    fun `the saved metagame is sent with both scenarios unless it is switched off`() {
        SideboardAssistantMode.entries.forEach { mode ->
            val parameters = RequestParameters(mode = mode, opponentName = "Elves", localMetaNotes = "Tonight: flyers")

            val sent = prompts.build(AssistantFixtures.request(parameters), "Many Elves").content
            val kept = prompts.build(
                AssistantFixtures.request(parameters.copy(includeLocalMeta = false)),
                "Many Elves",
            ).content

            assertTrue(sent.contains("=== LOCAL METAGAME (from the player) ===\nMany Elves\n\nTonight: flyers"))
            assertFalse(kept.contains("Many Elves"))
            assertTrue(kept.contains("=== LOCAL METAGAME (from the player) ===\nTonight: flyers"))
        }
    }

    @Test
    fun `a direct matchup prompt has the deck, the parameters, the rules and the schema`() {
        val prompt = prompts.build(
            AssistantFixtures.request(
                RequestParameters(
                    opponentName = "Mono Blue Faeries",
                    localMetaNotes = "Many flyers",
                    additionalInstructions = "Keep it short",
                    answerLanguage = "Russian",
                ),
            ),
        )
        val text = prompt.text

        listOf(
            "experienced Magic: The Gathering strategist and sideboarding specialist",
            "with the cards already in our sideboard",
            "MB_002 | 4 x Lightning Bolt | Instant", "Lightning Bolt deals 3 damage to any target.",
            "SB_002 | 3 x Pyroblast", "SB_003 | 2 x Smash to Smithereens | (no card data)",
            "Never invent cards or card references", "\"in\" may only use references starting with SB_",
            "Format code: pauper", "main deck needs at least 60 cards",
            "Archetype or deck: Mono Blue Faeries", "do not\ninvent a specific list", "we are on the draw",
            "Many flyers", "Keep it short", "Write the texts in Russian",
            "why that number of copies", "Do not include your step by step reasoning",
            "Do not invent tournament results, metagame percentages or win rates",
            "do not claim to have searched", "\"deckFingerprint\" to \"${snapshot.fingerprint}\"",
            "JSON Schema:", "\"cardRef\"", "\"onThePlay\"", "\"onTheDraw\"",
        ).forEach { expected ->
            val normalized = text.replace(Regex("\\s+"), " ")
            assertTrue(expected, normalized.contains(expected.replace(Regex("\\s+"), " "), ignoreCase = true))
        }
        assertFalse("maybeboard is not sent", "Fireblast" in text)
    }

    @Test
    fun `the prompt is split into the task and the answer schema, the API gets it whole`() {
        val prompt = prompts.build(AssistantFixtures.request())

        assertTrue(prompt.taskMessage.startsWith(prompt.instructions))
        assertTrue(prompt.taskMessage.endsWith(Prompt.WAIT_FOR_SCHEMA))
        assertFalse("JSON Schema:" in prompt.taskMessage)
        assertFalse("\"onThePlay\"" in prompt.taskMessage)
        assertTrue(prompt.schemaMessage.startsWith(Prompt.SCHEMA_FOLLOWS))
        assertTrue("JSON Schema:" in prompt.schemaMessage)
        assertFalse("OUR DECK" in prompt.schemaMessage)
        assertEquals(prompt.body + "\n\n" + prompt.answerFormat, prompt.content)
    }

    @Test
    fun `the opponent's list is used when given`() {
        val text = prompts.build(
            AssistantFixtures.request(RequestParameters(opponentName = "X", opponentDecklist = "4 Delver of Secrets")),
        ).text

        assertTrue("OPP_001 | 4 x Delver of Secrets" in text)
        assertTrue("base the analysis on it" in text)
        assertFalse("No deck list of the opponent is given" in text)
    }

    @Test
    fun `web research is asked only in that mode, without pretending`() {
        val text = prompts.build(
            AssistantFixtures.request(RequestParameters(opponentName = "X", knowledgeMode = KnowledgeMode.WEB_RESEARCH)),
        ).text

        assertTrue("=== WEB RESEARCH ===" in text)
        assertTrue("never present\nyour own knowledge as search results" in text)
        assertFalse("=== KNOWLEDGE ===" in text)
    }

    @Test
    fun `a discovery prompt asks for opponents, not for plans`() {
        val request = AssistantFixtures.request(
            RequestParameters(mode = SideboardAssistantMode.MATCHUP_DISCOVERY, localMetaNotes = "Elves are popular here"),
        )
        val text = prompts.build(request).text

        assertTrue("Do not write sideboard plans yet" in text)
        assertTrue("not a\nmeasured share of the metagame" in text)
        assertTrue("Elves are popular here" in text)
        assertTrue("\"candidates\"" in text)
        assertTrue(SnapshotSection.MAINBOARD.name in text)
        assertFalse("=== OPPONENT ===" in text)
        assertEquals(prompts.schemaOf(SideboardAssistantMode.MATCHUP_DISCOVERY), prompts.build(request).schema)
    }

    @Test
    fun `formats without known rules are said to be unknown`() {
        val gladiator = DeckSnapshotFactory.create(AssistantFixtures.deck.copy(format = DeckFormat.GLADIATOR), AssistantFixtures.cards)
        val text = prompts.build(DeckSnapshotFactory.request(gladiator, RequestParameters(opponentName = "X"))).text

        assertTrue("does not know the sideboarding rules" in text)
    }
}
