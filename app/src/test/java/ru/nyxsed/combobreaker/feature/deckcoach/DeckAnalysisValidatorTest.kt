package ru.nyxsed.combobreaker.feature.deckcoach

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.feature.deckcoach.CoachFixtures.badHand
import ru.nyxsed.combobreaker.feature.deckcoach.CoachFixtures.goodHand
import ru.nyxsed.combobreaker.feature.deckcoach.CoachFixtures.json
import ru.nyxsed.combobreaker.feature.deckcoach.CoachFixtures.named
import ru.nyxsed.combobreaker.feature.deckcoach.CoachFixtures.ref
import ru.nyxsed.combobreaker.feature.deckcoach.CoachFixtures.refs
import ru.nyxsed.combobreaker.feature.deckcoach.CoachFixtures.sideboardCard
import ru.nyxsed.combobreaker.feature.deckcoach.CoachFixtures.suggestion
import ru.nyxsed.combobreaker.feature.deckcoach.CoachFixtures.swap
import ru.nyxsed.combobreaker.feature.deckcoach.CoachFixtures.validate
import ru.nyxsed.combobreaker.feature.deckcoach.data.parser.DeckAnalysisParser
import ru.nyxsed.combobreaker.feature.deckcoach.data.validator.DeckAnalysisValidator
import ru.nyxsed.combobreaker.feature.deckcoach.data.validator.OpeningHandValidator
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachError
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachIssue
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachPart
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachWarning
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CopyLimits
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.ExternalCheck
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.SuggestionKind
import ru.nyxsed.combobreaker.feature.sideboardassistant.AssistantFixtures
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.AiResponseParser
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ParseResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SourceOrigin
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.DeckSnapshotFactory
import ru.nyxsed.combobreaker.testutil.TestData

class DeckAnalysisValidatorTest {

    @Test
    fun `a good answer becomes a report bound to the version of the deck`() {
        val validation = validate(json())

        assertTrue(validation.isValid)
        assertEquals(emptyList<Any>(), validation.rejected)
        assertEquals(emptyList<Any>(), validation.warnings)
        val report = validation.report!!
        assertEquals(CoachFixtures.snapshot.deckId, report.deckId)
        assertEquals(CoachFixtures.snapshot.fingerprint, report.deckFingerprint)
        assertEquals(DeckFormat.PAUPER, report.format)
        assertEquals(3, report.goodHands.size)
        assertEquals(7, report.goodHands.first().cards.size)
        assertEquals(listOf("Lava Spike", "Lightning Bolt"), report.winConditions.single().cards.map { it.name })
    }

    @Test
    fun `an answer about another version or format of the deck is rejected as a whole`() {
        val validation = validate(json(fingerprint = "old", format = "modern"))

        assertNull(validation.report)
        assertEquals(
            setOf(
                CoachError.FingerprintMismatch(CoachFixtures.snapshot.fingerprint, "old"),
                CoachError.FormatMismatch("pauper", "modern"),
            ),
            validation.errors.toSet(),
        )
    }

    @Test
    fun `another schema version or an empty description does not pass the schema`() {
        val parser = DeckAnalysisParser(AiResponseParser())

        listOf(json(schemaVersion = 2), json(summary = " "), json(gamePlan = "")).forEach {
            assertTrue(parser.parse(it) is ParseResult.Failure)
        }
    }

    /** The checks behind the schema, should an answer ever get past it. */
    @Test
    fun `the validator itself also blocks a wrong version and empty texts`() {
        val dto = (DeckAnalysisParser(AiResponseParser()).parse(json()) as ParseResult.Success).value

        val validation = DeckAnalysisValidator().validate(
            dto.copy(schemaVersion = 2, summary = " ", gamePlan = dto.gamePlan.copy(overview = "")),
            CoachFixtures.snapshot,
            CoachFixtures.generation,
            emptyList(),
            SourceOrigin.NONE,
        )

        assertEquals(
            listOf(CoachError.UnsupportedSchemaVersion(2), CoachError.EmptySummary, CoachError.EmptyGamePlan),
            validation.errors,
        )
    }

    @Test
    fun `a card is referred to by its ref and counted over the whole deck`() {
        val key = validate(json()).report!!.keyCards.single()

        assertEquals("Lightning Bolt", key.card.name)
        assertEquals(4, key.card.copies)
        // Four in the main deck and one in the sideboard.
        assertEquals(5, key.copies)
    }

    @Test
    fun `references written into the texts become card names`() {
        val report = validate(
            json(keyCards = """{"cardRef":"MB_002","role":"r","importance":"With MB_001","usage":"u"}"""),
        ).report!!

        assertEquals("With Lava Spike", report.keyCards.single().importance)
        assertEquals("MB_002", report.keyCards.single().card.ref)
    }

    @Test
    fun `an invented reference is left out and never replaced by another card`() {
        val validation = validate(
            json(keyCards = """{"cardRef":"MB_099","role":"r","importance":"i","usage":"u"}"""),
        )

        assertEquals(emptyList<Any>(), validation.report!!.keyCards)
        assertEquals(CoachIssue.UnknownCard("MB_099"), validation.rejected.single().issue)
        assertTrue(CoachWarning.NoKeyCards in validation.warnings)
    }

    @Test
    fun `a hand may not use more copies than the main deck has`() {
        val fiveSpikes = refs("MB_001", "MB_001", "MB_001", "MB_001", "MB_001", "MB_003", "MB_003")

        val validation = validate(json(goodHands = goodHand(fiveSpikes)))

        assertEquals(emptyList<Any>(), validation.report!!.goodHands)
        assertEquals(CoachIssue.TooManyInHand("Lava Spike", 5, 4), validation.rejected.single().issue)
        assertTrue(CoachWarning.FewGoodHands(0) in validation.warnings)
    }

    @Test
    fun `a hand has seven cards of the main deck only`() {
        val short = refs("MB_001", "MB_003")
        val sideboarded = refs("SB_002", "MB_001", "MB_001", "MB_002", "MB_003", "MB_003", "MB_003")

        assertEquals(
            OpeningHandValidator.Result.Invalid(CoachIssue.HandSize(2)),
            OpeningHandValidator.check(listOf("MB_001", "MB_003"), CoachFixtures.snapshot),
        )
        val validation = validate(json(goodHands = goodHand(short), badHands = badHand(sideboarded)))

        assertEquals(
            listOf(CoachPart.GOOD_HAND to CoachIssue.HandSize(2), CoachPart.BAD_HAND to CoachIssue.NotInMainDeck("Pyroblast")),
            validation.rejected.map { it.part to it.issue },
        )
    }

    @Test
    fun `main deck ideas must fit where the card is and what the format allows`() {
        val validation = validate(
            json(
                main = listOf(
                    suggestion("add", ref("SB_002"), 2),
                    suggestion("cut", ref("MB_001"), null),
                    suggestion("decrease", ref("MB_003"), 2),
                    // A fifth copy in a deck of four, then a card the sideboard does not have.
                    suggestion("increase", ref("MB_001"), 1),
                    suggestion("add", ref("MB_001"), 1),
                    suggestion("decrease", ref("MB_001"), 5),
                    suggestion("add", named("Lava Spike"), 1),
                ).joinToString(","),
            ),
        )

        val kept = validation.report!!.mainboardSuggestions
        assertEquals(listOf(SuggestionKind.ADD, SuggestionKind.CUT, SuggestionKind.DECREASE), kept.map { it.kind })
        // A cut without a number takes every copy.
        assertEquals(4, kept[1].quantity)
        assertEquals(
            listOf(
                CoachIssue.OverCopyLimit("Lava Spike", 4),
                CoachIssue.WrongSection("Lava Spike"),
                CoachIssue.TooManyCopies("Lava Spike", 5, 4),
                CoachIssue.AlreadyInDeck("Lava Spike"),
            ),
            validation.rejected.map { it.issue },
        )
    }

    @Test
    fun `sideboard ideas and cards from outside the deck are told apart`() {
        val validation = validate(
            json(
                side = listOf(
                    suggestion("add", named("Red Elemental Blast"), 2),
                    suggestion("missing_answers", null, null, "No graveyard hate."),
                    suggestion("rarely_useful", ref("SB_003"), null),
                    suggestion("rarely_useful", ref("MB_001"), null),
                    suggestion("add", null, 1),
                ).joinToString(","),
            ),
        )

        val kept = validation.report!!.sideboardSuggestions
        assertEquals(3, kept.size)
        val external = kept.first().card!!
        assertNull(external.inDeck)
        // Nothing is verified before the card database is asked.
        assertEquals(ExternalCheck.UNVERIFIED, external.external!!.check)
        assertNull(kept[1].card)
        assertEquals(
            listOf(CoachIssue.WrongSection("Lava Spike"), CoachIssue.UnclearCard),
            validation.rejected.map { it.issue },
        )
    }

    @Test
    fun `swaps take out cards of the deck and keep the copy limit`() {
        val validation = validate(
            json(
                swaps = listOf(
                    swap(ref("MB_001"), ref("SB_002"), 2),
                    swap(ref("MB_001"), ref("MB_001"), 1),
                    swap(named("Fireblast"), ref("SB_002"), 1),
                    swap(ref("MB_001"), ref("SB_002"), 5),
                    // One Bolt can come from the sideboard; the second would be a new sixth copy.
                    swap(ref("MB_001"), ref("MB_002"), 2),
                ).joinToString(","),
            ),
        )

        assertEquals(1, validation.report!!.swaps.size)
        assertEquals(
            listOf(
                CoachIssue.SameCard("Lava Spike"),
                CoachIssue.WrongSection("Fireblast"),
                CoachIssue.TooManyCopies("Lava Spike", 5, 4),
                CoachIssue.OverCopyLimit("Lightning Bolt", 4),
            ),
            validation.rejected.map { it.issue },
        )
    }

    @Test
    fun `a short description and percentages without sources are warned about`() {
        val validation = validate(json(summary = "A burn deck.", notes = "\"It wins 70% of games.\""))

        assertTrue(validation.isValid)
        assertTrue(CoachWarning.SummaryLength(1) in validation.warnings)
        assertTrue(CoachWarning.UnverifiedPercentages in validation.warnings)
    }

    @Test
    fun `a deck of less than seven cards is warned about instead of asking for hands`() {
        val tiny = DeckSnapshotFactory.create(
            TestData.deck(1, "Tiny", DeckFormat.PAUPER),
            listOf(AssistantFixtures.card(1, "Lava Spike", 3, DeckBoard.MAIN)),
        )

        val validation = validate(
            json(fingerprint = tiny.fingerprint, goodHands = "", badHands = "", keyCards = ""),
            tiny,
        )

        assertTrue(CoachWarning.SmallMainDeck(3) in validation.warnings)
        assertTrue(validation.warnings.none { it is CoachWarning.FewGoodHands })
    }

    private fun alternative(vararg cards: Pair<String, Int>) =
        json(alternative = cards.joinToString(",") { sideboardCard(it.first, it.second) })

    @Test
    fun `an alternative sideboard keeps the limits with the unchanged main deck`() {
        // The main deck has four Lava Spikes and four Lightning Bolts; Mountain has no limit.
        val validation = validate(
            alternative(
                ref("SB_002") to 4,
                named("Duress") to 3,
                ref("MB_003") to 2,
                ref("MB_001") to 1,
                ref("SB_001") to 1,
                ref("SB_002") to 1,
                ref("SB_099") to 1,
            ),
        )

        val sideboard = validation.report!!.alternativeSideboard!!
        assertEquals(
            listOf("Pyroblast" to 4, "Duress" to 3, "Mountain" to 2),
            sideboard.cards.map { it.card.name to it.quantity },
        )
        assertEquals(listOf(3, 0, 0), sideboard.cards.map { it.copiesInSideboard })
        assertEquals(9, sideboard.cardCount)
        assertEquals(15, sideboard.size)
        assertEquals(
            listOf(
                CoachIssue.OverCopyLimit("Lava Spike", 4),
                CoachIssue.OverCopyLimit("Lightning Bolt", 4),
                CoachIssue.DuplicateCard,
                CoachIssue.UnknownCard("SB_099"),
            ),
            validation.rejected.map { it.issue },
        )
        assertTrue(validation.rejected.all { it.part == CoachPart.ALTERNATIVE_SIDEBOARD })
    }

    @Test
    fun `a too large alternative sideboard is left out as a whole`() {
        val validation = validate(alternative(ref("MB_003") to 13, ref("SB_002") to 3))

        assertNull(validation.report!!.alternativeSideboard)
        assertEquals(listOf(CoachIssue.SideboardTooLarge(16, 15)), validation.rejected.map { it.issue })
        assertTrue(validation.isValid)
    }

    @Test
    fun `an alternative sideboard is sized by the format and none is made for singleton ones`() {
        assertEquals(15, CopyLimits.alternativeSideboardSize(DeckFormat.MODERN, 0))
        assertNull(CopyLimits.alternativeSideboardSize(DeckFormat.COMMANDER, 10))
        assertNull(CopyLimits.alternativeSideboardSize(DeckFormat.DUEL_COMMANDER, 10))
        // The rules of other formats are unknown: the sideboard of the deck sets the size.
        assertEquals(7, CopyLimits.alternativeSideboardSize(DeckFormat.HISTORIC, 7))
        assertNull(CopyLimits.alternativeSideboardSize(DeckFormat.HISTORIC, 0))
    }

    @Test
    fun `copy limits follow the format and the card`() {
        fun limit(format: DeckFormat, name: String = "Card", type: String? = null, text: String? = null) =
            CopyLimits.of(format, name, type, text)

        assertEquals(4, limit(DeckFormat.MODERN))
        assertEquals(1, limit(DeckFormat.COMMANDER))
        assertNull(limit(DeckFormat.MODERN, "Mountain", "Basic Land — Mountain"))
        assertNull(limit(DeckFormat.COMMANDER, "Mountain"))
        assertNull(limit(DeckFormat.MODERN, "Relentless Rats", text = "A deck can have any number of cards named Relentless Rats."))
        assertNull(limit(DeckFormat.OTHER))
    }
}
