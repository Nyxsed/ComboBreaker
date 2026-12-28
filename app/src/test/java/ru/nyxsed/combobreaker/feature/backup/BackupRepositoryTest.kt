package ru.nyxsed.combobreaker.feature.backup

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.data.repository.OfflineDeckRepository
import ru.nyxsed.combobreaker.core.data.repository.OfflineMatchGameRepository
import ru.nyxsed.combobreaker.core.data.repository.OfflineMatchupRepository
import ru.nyxsed.combobreaker.core.data.repository.OfflineMetagameRepository
import ru.nyxsed.combobreaker.core.database.ComboBreakerDatabase
import ru.nyxsed.combobreaker.core.domain.deck.DeckFaceCardSelector
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.error.map
import ru.nyxsed.combobreaker.core.domain.integration.ImportedCardData
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.domain.repository.DeckContent
import ru.nyxsed.combobreaker.core.domain.repository.MatchupContent
import ru.nyxsed.combobreaker.core.domain.repository.SideboardEntry
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.model.GameResult
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.core.model.WishlistItem
import ru.nyxsed.combobreaker.core.data.repository.OfflineWishlistRepository
import ru.nyxsed.combobreaker.feature.backup.data.RoomBackupRepository
import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupContents
import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupProblem
import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupResult
import ru.nyxsed.combobreaker.feature.backup.domain.model.DuplicateDecks
import ru.nyxsed.combobreaker.feature.backup.domain.model.ImportReport
import ru.nyxsed.combobreaker.feature.deckcoach.CoachFixtures
import ru.nyxsed.combobreaker.feature.deckcoach.data.repository.OfflineDeckCoachRepository
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CardMention
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.KeyCard
import ru.nyxsed.combobreaker.core.data.repository.OfflineMatchupCommentRepository
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.repository.OfflineAiMatchupRepository
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ChangeExplanation
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.GenerationInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardAssistantMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotSection
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SourceOrigin
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveDeckSnapshotUseCase
import ru.nyxsed.combobreaker.testutil.TestData

/** A backup written from one real database and added to another, where the ids differ. */
@RunWith(RobolectricTestRunner::class)
class BackupRepositoryTest {

    /** The repositories of one device. */
    private inner class Device {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ComboBreakerDatabase::class.java,
        ).allowMainThreadQueries().build()
        val decks = OfflineDeckRepository(db, TestData.CLOCK, DeckFaceCardSelector())
        val matchups = OfflineMatchupRepository(db, TestData.CLOCK)
        val ai = OfflineAiMatchupRepository(db)
        val coach = OfflineDeckCoachRepository(db)
        val metagames = OfflineMetagameRepository(db, TestData.CLOCK)
        val wishlist = OfflineWishlistRepository(db)
        val backup = RoomBackupRepository(db, TestData.CLOCK)
        val snapshot = ObserveDeckSnapshotUseCase(decks)

        suspend fun deck(name: String, cards: List<ImportedDeckCard>, externalId: String? = null): Long =
            decks.createDeck(
                DeckContent(
                    name, DeckFormat.PAUPER, "About", DeckSource(
                        if (externalId == null) DeckSourceType.TEXT else DeckSourceType.MOXFIELD,
                        externalId = externalId,
                    ),
                    cards, DeckBoard.entries.toSet(),
                ),
            ).value()

        suspend fun cardId(deckId: Long, name: String) =
            decks.observeDeckCards(deckId).first().first { it.card.name == name }.card.id

        suspend fun deckNames() = decks.observeDeckSummaries().first().map { it.deck.name }.sorted()
    }

    private lateinit var source: Device
    private lateinit var target: Device

    @Before
    fun setUp() {
        source = Device()
        target = Device()
    }

    @After
    fun tearDown() {
        source.db.close()
        target.db.close()
    }

    @Test
    fun `metagames are added only to formats that have none`() = runBlocking {
        source.metagames.saveMetagame(DeckFormat.PAUPER, "  Many Elves \n").value()
        source.metagames.saveMetagame(DeckFormat.MODERN, "Tron").value()
        target.metagames.saveMetagame(DeckFormat.PAUPER, "My own").value()

        val file = (source.backup.create() as BackupResult.Success).value
        val report = (target.backup.import(file.text, DuplicateDecks.SKIP) as BackupResult.Success).value

        assertEquals(BackupContents(metagames = 2), file.contents)
        assertEquals(ImportReport(BackupContents(metagames = 1), skippedDecks = 0, skippedMetagames = 1), report)
        assertEquals(
            mapOf(DeckFormat.MODERN to "Tron", DeckFormat.PAUPER to "My own"),
            target.metagames.observeMetagames().first().associate { it.format to it.text },
        )
    }

    @Test
    fun `the wish list travels with the file and the cards already listed are left alone`() = runBlocking {
        source.wishlist.add("Opt")
        source.wishlist.add("Shock")
        source.wishlist.setQuantity("Shock", 3)
        target.wishlist.add("Opt")

        val created = source.backup.create().success()
        assertEquals(BackupContents(wishlist = 2), created.contents)

        val report = target.backup.import(created.text, DuplicateDecks.SKIP).success()

        assertEquals(ImportReport(BackupContents(wishlist = 1), skippedDecks = 0, skippedWishlist = 1), report)
        assertEquals(
            listOf(WishlistItem("Opt", 1), WishlistItem("Shock", 3)),
            target.wishlist.items.first(),
        )
    }

    private val cards = listOf(
        ImportedDeckCard("Lava Spike", 4, DeckBoard.MAIN, cardData = ImportedCardData(typeLine = "Sorcery")),
        ImportedDeckCard("Mountain", 56, DeckBoard.MAIN),
        ImportedDeckCard("Pyroblast", 3, DeckBoard.SIDEBOARD),
    )

    /** A deck with notes, an AI matchup and an analysis, all made for its current version. */
    private suspend fun fill(device: Device): Long {
        val deckId = device.deck("Burn", cards, externalId = "abc")
        device.decks.updateNotes(deckId, "My notes").value()
        val version = device.snapshot(deckId).first().fingerprint
        val spike = device.cardId(deckId, "Lava Spike")
        val blast = device.cardId(deckId, "Pyroblast")
        val info = MatchupAiInfo(
            matchupId = 0,
            generation = GenerationInfo(
                AIInteractionMode.MANUAL, generatedAtMillis = 5, promptVersion = 1, deckFingerprint = version,
                mode = SideboardAssistantMode.DIRECT_MATCHUP, knowledgeMode = KnowledgeMode.MODEL_KNOWLEDGE,
            ),
            explanations = listOf(ChangeExplanation(blast, "Pyroblast", true, 2, "Counters.")),
            assumptions = listOf("An assumption"),
            warnings = emptyList(),
            sources = emptyList(),
            sourceOrigin = SourceOrigin.NONE,
        )
        device.ai.saveWithInfo(info) {
            device.matchups.createMatchup(
                MatchupContent(
                    deckId, "Mono Blue", DeckFormat.PAUPER, "Be patient",
                    listOf(
                        SideboardEntry(blast, SideboardAction.IN, 2),
                        SideboardEntry(spike, SideboardAction.OUT, 2),
                        SideboardEntry(blast, SideboardAction.IN, 3, PlayOrder.ON_THE_DRAW),
                        SideboardEntry(spike, SideboardAction.OUT, 3, PlayOrder.ON_THE_DRAW),
                    ),
                    notesOnTheDraw = "Be faster",
                ),
            )
        }.value()
        val base = CoachFixtures.validate(CoachFixtures.json()).report!!
        val mention = CardMention("MB_001", spike, "Lava Spike", SnapshotSection.MAINBOARD, 4)
        device.coach.save(
            base.copy(
                deckId = deckId,
                deckFingerprint = version,
                keyCards = listOf(KeyCard(mention, 4, "Burn", "Reach", "Late")),
                winConditions = emptyList(),
                goodHands = emptyList(),
                badHands = emptyList(),
                mulligan = base.mulligan.copy(valuableCards = listOf(mention)),
                generation = base.generation.copy(deckFingerprint = version),
            ),
        ).value()
        val matchupId = device.matchups.observeDeckMatchups(deckId).first().single().matchup.id
        OfflineMatchupCommentRepository(device.db, TestData.CLOCK).addComment(matchupId, "Close game").value()
        return deckId
    }

    private suspend fun commentTexts(device: Device, deckId: Long): List<String> {
        val matchupId = device.matchups.observeDeckMatchups(deckId).first().single().matchup.id
        return OfflineMatchupCommentRepository(device.db, TestData.CLOCK).observeComments(matchupId).first()
            .map { it.text }
    }

    private suspend fun export(device: Device): String = device.backup.create().success().text

    @Test
    fun `everything arrives on another device and stays current there`() = runBlocking {
        fill(source)
        // The other device already has cards, so the same cards get different ids.
        val own = target.deck("Own", listOf(ImportedDeckCard("Island", 60, DeckBoard.MAIN)))
        target.decks.updateNotes(own, "Keep").value()

        val created = source.backup.create().success()
        val report = target.backup.import(created.text, DuplicateDecks.SKIP).success()

        assertEquals(BackupContents(1, 1, 1), created.contents)
        assertEquals(ImportReport(BackupContents(1, 1, 1), 0), report)
        assertEquals(listOf("Burn", "Own"), target.deckNames())
        val deckId = target.decks.observeDeckSummaries().first().first { it.deck.name == "Burn" }.deck.id
        val deck = target.decks.observeDeck(deckId).first()!!
        assertEquals("My notes", deck.notes)
        assertEquals(listOf("Close game"), commentTexts(target, deckId))
        assertEquals("abc", deck.source.externalId)
        assertEquals("Sorcery", target.decks.observeDeckCards(deckId).first()
            .first { it.card.name == "Lava Spike" }.card.typeLine)

        val spike = target.cardId(deckId, "Lava Spike")
        val blast = target.cardId(deckId, "Pyroblast")
        assertNotEquals(source.cardId(1, "Lava Spike"), spike)
        val matchup = target.matchups.observeDeckMatchups(deckId).first().single()
        assertEquals("Mono Blue", matchup.matchup.opponentName)
        assertEquals("Be patient", matchup.matchup.notes)
        assertEquals("Be faster", matchup.matchup.notesOnTheDraw)
        assertEquals(2 to 2, matchup.totalIn(PlayOrder.ON_THE_PLAY) to matchup.totalOut(PlayOrder.ON_THE_PLAY))
        assertEquals(3 to 3, matchup.totalIn(PlayOrder.ON_THE_DRAW) to matchup.totalOut(PlayOrder.ON_THE_DRAW))

        val version = target.snapshot(deckId).first().fingerprint
        val info = target.ai.observeDeckInfo(deckId).first().values.single()
        assertEquals(version, info.generation.deckFingerprint)
        assertEquals(blast, info.explanations.single().cardId)

        val analysis = target.coach.observeReports(deckId).first().single().report
        assertEquals(deckId, analysis.deckId)
        assertEquals(version, analysis.deckFingerprint)
        assertEquals(version, analysis.generation.deckFingerprint)
        assertEquals(spike, analysis.keyCards.single().card.cardId)
        assertEquals(spike, analysis.mulligan.valuableCards.single().cardId)

        // What the device had is as it was.
        assertEquals("Keep", target.decks.observeDeck(own).first()!!.notes)
        assertEquals(60, target.decks.observeDeckCards(own).first().single().quantity)
    }

    @Test
    fun `all AI generations travel with remapped cards and the active one stays active`() = runBlocking {
        val deckId = fill(source)
        val matchupId = source.matchups.observeDeckMatchups(deckId).first().single().matchup.id
        val blast = source.cardId(deckId, "Pyroblast")
        val spike = source.cardId(deckId, "Lava Spike")
        val activeInfo = source.ai.observeDeckInfo(deckId).first().getValue(matchupId)
        val second = activeInfo.copy(
            generation = activeInfo.generation.copy(generatedAtMillis = 9),
            explanations = listOf(ChangeExplanation(blast, "Pyroblast", true, 1, "New reason")),
        )
        source.ai.saveWithInfo(second, replaceMatchupId = matchupId) {
            source.matchups.updateMatchup(
                matchupId,
                MatchupContent(
                    deckId, "Mono Blue", DeckFormat.PAUPER, "Be patient",
                    listOf(
                        SideboardEntry(blast, SideboardAction.IN, 1),
                        SideboardEntry(spike, SideboardAction.OUT, 1),
                    ),
                    notesOnTheDraw = "Be faster",
                ),
            ).map { matchupId }
        }.value()

        // The other device already has cards, so the imported cards get different ids.
        target.deck("Own", listOf(ImportedDeckCard("Island", 60, DeckBoard.MAIN)))
        val created = source.backup.create().success()
        val report = target.backup.import(created.text, DuplicateDecks.SKIP).success()
        assertEquals(1, report.added.matchups)

        val importedDeck = target.decks.observeDeckSummaries().first().first { it.deck.name == "Burn" }.deck.id
        val importedMatchup = target.matchups.observeDeckMatchups(importedDeck).first().single().matchup.id
        val targetBlast = target.cardId(importedDeck, "Pyroblast")
        val versions = target.ai.observeVersions(importedMatchup).first()
        assertEquals(2, versions.size)
        assertEquals(1, versions.count { it.isActive })
        fun entry(version: ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiVersion) =
            version.plan!!.entries.first {
                it.action == SideboardAction.IN && it.playOrder == PlayOrder.ON_THE_PLAY
            }
        assertEquals(1, entry(versions.first()).quantity)
        assertEquals(2, entry(versions.last()).quantity)
        assertEquals(targetBlast, versions.first().info!!.explanations.single().cardId)
        assertEquals(targetBlast, entry(versions.first()).cardId)
        assertEquals(targetBlast, entry(versions.last()).cardId)
        assertEquals(1, target.ai.observeDeckInfo(importedDeck).first().getValue(importedMatchup).explanations.single().quantity)
    }

    @Test
    fun `the game log travels with the file and is added to the imported matchup`() = runBlocking {
        val deckId = fill(source)
        val matchupId = source.matchups.observeDeckMatchups(deckId).first().single().matchup.id
        val sourceGames = OfflineMatchGameRepository(source.db, TestData.CLOCK)
        sourceGames.addGame(
            deckId,
            matchupId,
            2,
            GameResult.WIN,
            PlayOrder.ON_THE_DRAW,
            listOf("Relic of Progenitus", "Bojuka Bog"),
        ).value()

        val created = source.backup.create().success()
        assertEquals(1, created.contents.games)
        val report = target.backup.import(created.text, DuplicateDecks.SKIP).success()
        assertEquals(1, report.added.games)

        val targetDeck = target.decks.observeDeckSummaries().first().single().deck.id
        val targetMatchup = target.matchups.observeDeckMatchups(targetDeck).first().single().matchup.id
        val games = OfflineMatchGameRepository(target.db, TestData.CLOCK).observeGames(targetMatchup).first()
        assertEquals(1, games.size)
        assertEquals(2, games.single().gameNumber)
        assertEquals(GameResult.WIN, games.single().result)
        assertEquals(PlayOrder.ON_THE_DRAW, games.single().playOrder)
        assertEquals(listOf("Relic of Progenitus", "Bojuka Bog"), games.single().seenCards)
    }

    @Test
    fun `an analysis made for an older version stays outdated`() = runBlocking {
        val deckId = fill(source)
        source.decks.updateDeckContent(
            deckId,
            DeckContent(
                null, null, null, DeckSource(DeckSourceType.MOXFIELD, externalId = "abc"),
                cards + ImportedDeckCard("Shock", 1, DeckBoard.MAIN), setOf(DeckBoard.MAIN, DeckBoard.SIDEBOARD),
            ),
        ).value()
        val old = source.coach.observeReports(deckId).first().single().report.deckFingerprint

        target.backup.import(export(source), DuplicateDecks.SKIP).success()

        val imported = target.decks.observeDeckSummaries().first().single().deck.id
        val report = target.coach.observeReports(imported).first().single().report
        assertEquals(old, report.deckFingerprint)
        assertNotEquals(target.snapshot(imported).first().fingerprint, report.deckFingerprint)
    }

    @Test
    fun `decks the library has are skipped or added beside it, as chosen`() = runBlocking {
        val deckId = fill(source)
        source.deck("Typed", listOf(ImportedDeckCard("Opt", 4, DeckBoard.MAIN)))
        val text = export(source)
        // The deck of the service is known by its id there, the typed one by its content.
        assertEquals(2, source.backup.preview(text).success().duplicateDecks)

        val skipped = source.backup.import(text, DuplicateDecks.SKIP).success()
        assertEquals(ImportReport(BackupContents(), 2), skipped)
        assertEquals(listOf("Burn", "Typed"), source.deckNames())

        val copied = source.backup.import(text, DuplicateDecks.ADD_COPY).success()
        assertEquals(ImportReport(BackupContents(2, 1, 1), 0), copied)
        assertEquals(listOf("Burn", "Burn", "Typed", "Typed"), source.deckNames())
        assertEquals(1, source.matchups.observeDeckMatchups(deckId).first().size)
    }

    @Test
    fun `data of a card that the device knows wins over the file, and gaps are filled`() = runBlocking {
        source.deck(
            "A",
            listOf(ImportedDeckCard("Elf", 4, DeckBoard.MAIN, cardData = ImportedCardData(typeLine = "Old", power = "1"))),
        )
        val own = target.deck(
            "B",
            listOf(ImportedDeckCard("Elf", 1, DeckBoard.MAIN, cardData = ImportedCardData(typeLine = "New"))),
        )

        target.backup.import(export(source), DuplicateDecks.SKIP).success()

        val card = target.decks.observeDeckCards(own).first().single().card
        assertEquals("New", card.typeLine)
        assertEquals("1", card.power)
    }

    @Test
    fun `a file that cannot be used changes nothing`() = runBlocking {
        fill(source)
        val good = export(source)

        suspend fun problem(text: String) =
            (target.backup.import(text, DuplicateDecks.SKIP) as BackupResult.Failure).problem

        assertEquals(BackupProblem.NotABackup, problem("hello"))
        assertEquals(BackupProblem.NotABackup, problem("""{"decks":[]}"""))
        assertEquals(BackupProblem.NewerVersion(3), problem(good.replaceFirst("\"version\":2", "\"version\":3")))
        assertEquals(BackupProblem.Damaged, problem(good.dropLast(20)))
        assertEquals(BackupProblem.Damaged, problem(good.replace("\"board\":\"MAIN\"", "\"board\":\"NOWHERE\"")))
        assertEquals(BackupProblem.Damaged, problem(good.replace("\"quantity\":56", "\"quantity\":0")))
        assertEquals(emptyList<String>(), target.deckNames())
    }

    @Test
    fun `the file holds only the cards it speaks of`() = runBlocking {
        val removed = source.deck("Gone", listOf(ImportedDeckCard("Forgotten Card", 1, DeckBoard.MAIN)))
        source.decks.deleteDeck(removed).value()
        fill(source)

        val text = export(source)

        assertTrue(text.contains("Lava Spike"))
        assertTrue(!text.contains("Forgotten Card"))
    }

    private fun <T> AppResult<T>.value(): T = (this as AppResult.Success).data

    private fun <T> BackupResult<T>.success(): T {
        assertTrue("$this", this is BackupResult.Success)
        return (this as BackupResult.Success).value
    }
}
