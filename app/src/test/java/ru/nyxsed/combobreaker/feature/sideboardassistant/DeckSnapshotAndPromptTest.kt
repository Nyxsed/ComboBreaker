package ru.nyxsed.combobreaker.feature.sideboardassistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ArchetypeNames
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.feature.sideboardassistant.AssistantFixtures.card
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.Prompt
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.PromptBuilder
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupRevision
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestParameters
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardAssistantMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotSection
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.DeckSnapshotFactory

class DeckSnapshotAndPromptTest {

    private val snapshot = AssistantFixtures.snapshot
    private val prompts = PromptBuilder()

    @Test
    fun `the snapshot has the playing sections with their data and nothing else`() {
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
        // Edits of other sections and added card data are not a new composition.
        assertEquals(original, fingerprint(cards.filter { it.board != DeckBoard.TOKENS }))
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
        val prompt = prompts.build(request)
        assertTrue("Choose likely side-ins from the marked cards" in prompt.content)
        assertTrue("Blue Elemental Blast | their sideboard" in prompt.taskMessage)
        assertFalse("Estimate typical hate" in prompt.content)
        assertEquals(listOf("not a card line"), request.unreadOpponentLines)
    }

    @Test
    fun `a plan against a named opponent never gets the local metagame`() {
        val prompt = prompts.build(
            AssistantFixtures.request(RequestParameters(opponentName = "Elves")),
            "Many Elves",
            listOf("Faeries"),
        )

        assertFalse("Many Elves" in prompt.taskMessage)
        assertFalse("LOCAL METAGAME" in prompt.taskMessage)
        assertFalse("Faeries" in prompt.taskMessage)
    }

    @Test
    fun `discovery uses the local metagame only when told to, otherwise the metagame is open`() {
        val parameters = RequestParameters(mode = SideboardAssistantMode.MATCHUP_DISCOVERY)
        fun text(meta: String?, include: Boolean = true) =
            prompts.build(AssistantFixtures.request(parameters.copy(includeLocalMeta = include)), meta).taskMessage

        val local = text("Many Elves")
        assertTrue("\nMany Elves" in local)
        assertTrue("choose the archetypes by the decks of \"LOCAL METAGAME\"" in local)
        assertFalse("treat it as open" in local)
        listOf(text("Many Elves", include = false), text(null), text("  ")).forEach {
            assertTrue("treat it as open" in it)
            assertFalse("Many Elves" in it)
            assertFalse("=== LOCAL METAGAME" in it)
        }
    }

    @Test
    fun `discovery names the matchups the player already has`() {
        val request = AssistantFixtures.request(RequestParameters(mode = SideboardAssistantMode.MATCHUP_DISCOVERY))

        val text = prompts.build(request, preparedOpponents = listOf("Elves", "Tron")).taskMessage

        assertTrue("=== MATCHUPS THE PLAYER ALREADY HAS ===\n- Elves\n- Tron" in text)
        assertTrue("Do not propose these archetypes again" in text)
        assertFalse("ALREADY HAS" in prompts.build(request).taskMessage)
    }

    @Test
    fun `archetype names are compared without case, spaces and punctuation`() {
        assertEquals(ArchetypeNames.key("Mono-Red  Burn"), ArchetypeNames.key(" mono red burn"))
        assertNotEquals(ArchetypeNames.key("Mono Red"), ArchetypeNames.key("Mono Red Burn"))
        assertNotEquals(ArchetypeNames.key("???"), ArchetypeNames.key("!!!"))
    }

    @Test
    fun `a direct matchup prompt has the deck, the parameters, the rules and the schema`() {
        val prompt = prompts.build(
            AssistantFixtures.request(
                RequestParameters(
                    opponentName = "Mono Blue Faeries",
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
            "Keep it short", "Write the texts in Russian",
            "why that number of copies", "Do not include your step by step reasoning",
            "Do not invent tournament results, metagame percentages or win rates",
            "do not claim to have searched", "\"deckFingerprint\" to \"${snapshot.fingerprint}\"",
            "JSON Schema:", "\"cardRef\"", "\"onThePlay\"", "\"onTheDraw\"",
        ).forEach { expected ->
            val normalized = text.replace(Regex("\\s+"), " ")
            assertTrue(expected, normalized.contains(expected.replace(Regex("\\s+"), " "), ignoreCase = true))
        }
        assertFalse("tokens are not sent", "Fireblast" in text)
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
        assertFalse("Their sideboard is listed too" in text)
        assertTrue("Estimate typical hate" in text)
        assertFalse("No deck list of the opponent is given" in text)
    }

    @Test
    fun `the plan takes the opponent's own sideboard into account`() {
        val text = prompts.build(AssistantFixtures.request(RequestParameters(opponentName = "X"))).text
        val normalized = text.replace(Regex("\\s+"), " ")

        assertTrue("The opponent sideboards too" in text)
        assertTrue("graveyard hate" in normalized)
        assertTrue("land destruction" in normalized)
        assertTrue("Choose them for the games after the opponent's sideboard" in normalized)
        assertTrue("it belongs in \"in\" with its own reason" in normalized)
        assertTrue("the matching cuts belong in \"out\"" in normalized)
        assertTrue("Describing such a card only in \"gamePlan\" is not enough" in normalized)
        assertTrue("never put them into \"in\"" in text)
        assertTrue("Assume also the typical sideboard cards" in text)
        assertTrue("the cards they are likely to bring in against us after sideboarding" in normalized)
        assertTrue("If the input lists cards the player saw" in normalized)
        assertTrue("mulligan priorities and timing" in normalized)
        assertTrue("visible permanents from hidden or instant-speed" in normalized)
    }

    @Test
    fun `a revision prompt carries all cards the player saw in the matchup`() {
        val revision = MatchupRevision(
            matchupId = 1,
            seenCards = listOf("Relic of Progenitus", "Bojuka Bog"),
        )
        val text = prompts.build(
            AssistantFixtures.request(RequestParameters(opponentName = "X", revision = revision)),
        ).text

        assertTrue("=== OPPONENT CARDS THE PLAYER SAW (from the game log) ===" in text)
        assertTrue("- Relic of Progenitus" in text)
        assertTrue("- Bojuka Bog" in text)
        assertFalse("IN GAME 2" in text)
    }

    @Test
    fun `a protected card is marked in the deck list and may never go out`() {
        val cards = AssistantFixtures.cards.map {
            if (it.card.name == "Lava Spike" && it.board == DeckBoard.MAIN) it.copy(isProtected = true) else it
        }
        val snapshot = DeckSnapshotFactory.create(AssistantFixtures.deck, cards)
        val text = prompts.build(DeckSnapshotFactory.request(snapshot, RequestParameters(opponentName = "X"))).text

        assertTrue("MB_001 | 4 x Lava Spike [never sideboard out]" in text)
        assertTrue("Never list such a card in \"out\"" in text)
        assertFalse("MB_002 | 4 x Lightning Bolt [never sideboard out]" in text)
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
        val request = AssistantFixtures.request(RequestParameters(mode = SideboardAssistantMode.MATCHUP_DISCOVERY))
        val text = prompts.build(request).text

        assertTrue("Do not write sideboard plans yet" in text)
        assertTrue("not a\nmeasured share of the metagame" in text)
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
