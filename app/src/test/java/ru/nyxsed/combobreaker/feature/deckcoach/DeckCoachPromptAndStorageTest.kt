package ru.nyxsed.combobreaker.feature.deckcoach

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.nyxsed.combobreaker.core.database.ComboBreakerDatabase
import ru.nyxsed.combobreaker.core.database.entity.DeckCoachReportEntity
import ru.nyxsed.combobreaker.core.database.entity.DeckEntity
import ru.nyxsed.combobreaker.core.database.entity.DeckSourceEmbedded
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.feature.deckcoach.data.parser.DeckAnalysisDto
import ru.nyxsed.combobreaker.feature.deckcoach.data.parser.DeckAnalysisParser
import ru.nyxsed.combobreaker.feature.deckcoach.data.parser.DeckAnalysisSchema
import ru.nyxsed.combobreaker.feature.deckcoach.data.prompt.DeckCoachPromptBuilder
import ru.nyxsed.combobreaker.feature.deckcoach.data.repository.OfflineDeckCoachRepository
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.DeckAnalysisParameters
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.RequestedSideboards
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.AiResponseParser
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.JsonSchema
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ParseResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.PromptBuilder
import java.time.Instant

class DeckCoachPromptAndParserTest {

    private val builder = DeckCoachPromptBuilder(PromptBuilder())
    private val parser = DeckAnalysisParser(AiResponseParser())

    @Test
    fun `the prompt has the deck, its version, the format rules and the schema`() {
        val prompt = builder.analyzeDeck(CoachFixtures.snapshot, DeckAnalysisParameters(answerLanguage = "Russian"), null)

        assertTrue(prompt.content.contains("MB_002"))
        // The sideboard is not sent, neither its references nor its cards.
        assertFalse(prompt.taskMessage.contains("SB_002"))
        assertFalse(prompt.taskMessage.contains("Pyroblast"))
        assertFalse(prompt.taskMessage.contains("SIDEBOARD ("))
        assertTrue(prompt.content.contains(CoachFixtures.snapshot.fingerprint))
        assertTrue(prompt.content.contains("London mulligan"))
        assertTrue(prompt.content.contains("Write the texts in Russian"))
        assertTrue(prompt.content.contains("\"goodHands\""))
        assertTrue(prompt.instructions.contains("Never invent cards"))
        assertTrue(prompt.instructions.contains("whoever the opponent is"))
    }

    @Test
    fun `the player's notes are sent only when asked to`() {
        val notes = "Keep one-landers with two Bolts."

        val sent = builder.analyzeDeck(CoachFixtures.snapshot, DeckAnalysisParameters(), notes)
        val kept = builder.analyzeDeck(CoachFixtures.snapshot, DeckAnalysisParameters(includeUserNotes = false), notes)

        assertTrue(sent.content.contains(notes))
        assertFalse(kept.taskMessage.contains(notes))
        assertFalse(kept.schemaMessage.contains(notes))
    }

    @Test
    fun `without a local metagame only the sideboard for an open one is asked for`() {
        val prompt = builder.analyzeDeck(CoachFixtures.snapshot, DeckAnalysisParameters(), null, " ")

        assertTrue("\"openSideboard\": for an open metagame" in prompt.instructions)
        assertTrue("exactly 15 cards" in prompt.instructions)
        assertFalse("localSideboard" in prompt.taskMessage + prompt.schemaMessage)
        assertFalse("LOCAL METAGAME" in prompt.content)
    }

    @Test
    fun `a local metagame adds a second sideboard and is for that one only`() {
        val prompt = builder.analyzeDeck(CoachFixtures.snapshot, DeckAnalysisParameters(), null, "Many Elves")

        assertTrue("\"localSideboard\": against the decks" in prompt.instructions)
        assertTrue("Build \"openSideboard\" as if you had not read it" in prompt.instructions)
        assertTrue("\nMany Elves" in prompt.content)
        assertTrue("\"localSideboard\"" in prompt.schemaMessage)
    }

    @Test
    fun `a format without a sideboard gets no sideboard task and no metagame`() {
        val deck = CoachFixtures.snapshot.copy(format = DeckFormat.COMMANDER)

        val prompt = builder.analyzeDeck(deck, DeckAnalysisParameters(), null, "Many Elves")

        assertTrue("do not give any advice about a sideboard" in prompt.instructions)
        val text = prompt.taskMessage + prompt.schemaMessage
        assertFalse("openSideboard" in text)
        assertFalse("localSideboard" in text)
        assertFalse("Many Elves" in text)
    }

    /** The schema and the DTOs are written separately: this keeps them in step. */
    @Test
    fun `the schema describes exactly the fields of the DTOs and uses only supported keywords`() {
        fun check(descriptor: SerialDescriptor, schema: JsonObject, path: String) {
            assertTrue(path, schema.keys.all { it in JsonSchema.SUPPORTED_KEYWORDS || it == "const" })
            if (descriptor.kind.toString() == "CLASS") {
                val properties = schema.getValue("properties").jsonObject
                val names = (0 until descriptor.elementsCount).map { descriptor.getElementName(it) }
                assertEquals(path, names.toSet(), properties.keys)
                val required = (schema["required"] as JsonArray).map { it.jsonPrimitive.content }.toSet()
                (0 until descriptor.elementsCount).filterNot { descriptor.isElementOptional(it) }.forEach {
                    assertTrue("$path.${names[it]} must be required", names[it] in required)
                }
                (0 until descriptor.elementsCount).forEach {
                    check(descriptor.getElementDescriptor(it), properties.getValue(names[it]).jsonObject, "$path.${names[it]}")
                }
            }
            if (descriptor.kind.toString() == "LIST") {
                check(descriptor.getElementDescriptor(0), schema.getValue("items").jsonObject, "$path[]")
            }
        }
        val schema = DeckAnalysisSchema.of(RequestedSideboards(open = true, local = true))
        check(DeckAnalysisDto.serializer().descriptor, schema, "analysis")
    }

    @Test
    fun `an answer inside a code block is read, and a broken or foreign one is not`() {
        val sideboards = RequestedSideboards(open = true, local = false)
        fun parse(text: String) = parser.parse(text, sideboards)

        assertTrue(parse("Here you go:\n```json\n${CoachFixtures.json()}\n```") is ParseResult.Success)
        assertTrue(parse("I cannot help with that.") is ParseResult.Failure)
        assertTrue(parse("""{"schemaVersion":2}""") is ParseResult.Failure)
        val broken = CoachFixtures.json().replace("\"mainboardSuggestions\":[]", "\"mainboardSuggestions\":{}")
        assertTrue(parse(broken) is ParseResult.Failure)
    }
}

/** Saved analyses on a real SQLite database. */
@RunWith(RobolectricTestRunner::class)
class DeckCoachRepositoryTest {

    private lateinit var db: ComboBreakerDatabase
    private lateinit var repository: OfflineDeckCoachRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ComboBreakerDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = OfflineDeckCoachRepository(db)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun createDeck(): Long = db.deckDao().insert(
        DeckEntity(
            name = "Deck",
            format = DeckFormat.PAUPER,
            notes = "My notes",
            source = DeckSourceEmbedded(type = DeckSourceType.MANUAL),
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        ),
    )

    private fun report(deckId: Long, createdAt: Long, summary: String) =
        CoachFixtures.validate(CoachFixtures.json(summary = summary)).report!!.let {
            it.copy(deckId = deckId, generation = it.generation.copy(createdAtMillis = createdAt))
        }

    @Test
    fun `each analysis is kept beside the earlier ones, newest first`() = runBlocking {
        val deckId = createDeck()
        val first = report(deckId, 1_000, "First.")
        val second = report(deckId, 2_000, "Second.")

        assertTrue(repository.save(first) is AppResult.Success)
        assertTrue(repository.save(second) is AppResult.Success)

        assertEquals(listOf(second, first), repository.observeReports(deckId).first().map { it.report })
        assertEquals("My notes", db.deckDao().observeDeck(deckId).first()!!.notes)
    }

    @Test
    fun `a deleted analysis is gone and the others and the deck stay`() = runBlocking {
        val deckId = createDeck()
        val first = report(deckId, 1_000, "First.")
        val second = report(deckId, 2_000, "Second.")
        repository.save(first)
        repository.save(second)
        val newest = repository.observeReports(deckId).first().first()

        assertTrue(repository.delete(newest.id) is AppResult.Success)

        assertEquals(listOf(first), repository.observeReports(deckId).first().map { it.report })
        assertEquals("My notes", db.deckDao().observeDeck(deckId).first()!!.notes)
    }

    @Test
    fun `an unreadable row is skipped and the others stay`() = runBlocking {
        val deckId = createDeck()
        repository.save(report(deckId, 1_000, "Kept."))
        db.deckCoachDao().insert(
            DeckCoachReportEntity(deckId = deckId, deckFingerprint = "f", createdAt = 2_000, payload = "{broken"),
        )

        assertEquals(listOf("Kept."), repository.observeReports(deckId).first().map { it.report.summary })
    }

    @Test
    fun `analyses are removed with their deck only`() = runBlocking {
        val deckId = createDeck()
        val other = createDeck()
        repository.save(report(deckId, 1_000, "Gone."))
        repository.save(report(other, 1_000, "Stays."))

        db.deckDao().delete(deckId)

        assertEquals(0, repository.observeReports(deckId).first().size)
        assertEquals(1, repository.observeReports(other).first().size)
    }

    @Test
    fun `an analysis of a missing deck is not saved`() = runBlocking {
        assertTrue(repository.save(report(999, 1_000, "Orphan.")) is AppResult.Failure)
    }
}
