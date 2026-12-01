package ru.nyxsed.combobreaker.core.domain.usecase

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.DeckImportSource
import ru.nyxsed.combobreaker.core.domain.integration.ImportInputKind
import ru.nyxsed.combobreaker.core.domain.integration.ImportWarning
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeck
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository
import ru.nyxsed.combobreaker.testutil.FakeMatchupRepository
import ru.nyxsed.combobreaker.testutil.TestData

class ImportDeckUseCaseTest {

    private class StubSource(
        override val kind: ImportInputKind,
        override val type: DeckSourceType,
        private val prefix: String,
        private val result: AppResult<ImportedDeck>,
    ) : DeckImportSource {
        var calls = 0
        override fun canHandle(input: String) = input.startsWith(prefix)
        override suspend fun import(input: String): AppResult<ImportedDeck> {
            calls++
            return result
        }
    }

    private val repository = FakeDeckRepository()
    private val matchups = FakeMatchupRepository()

    private fun useCaseOf(vararg sources: DeckImportSource) =
        ImportDeckUseCase(sources.toSet(), repository, ObserveMatchupOverviewsUseCase(repository, matchups))

    private fun imported(
        cards: List<ImportedDeckCard>,
        name: String? = null,
        boards: Set<DeckBoard> = setOf(DeckBoard.MAIN),
        warnings: List<ImportWarning> = emptyList(),
    ) = ImportedDeck(
        source = DeckSource(DeckSourceType.TEXT),
        cards = cards,
        providedBoards = boards,
        name = name,
        warnings = warnings,
    )

    private fun request(input: String, name: String = "My deck", target: Long? = null, kind: ImportInputKind = ImportInputKind.TEXT) =
        DeckImportRequest(kind = kind, input = input, name = name, format = DeckFormat.MODERN, targetDeckId = target)

    @Test
    fun `duplicates are merged per section, sections are never mixed`() {
        val cards = ImportDeckUseCase.normalizeCards(
            listOf(
                ImportedDeckCard("Opt", 2, DeckBoard.MAIN, CardPrinting(setCode = "XLN")),
                ImportedDeckCard(" opt ", 2, DeckBoard.MAIN),
                ImportedDeckCard("Opt", 1, DeckBoard.SIDEBOARD),
                ImportedDeckCard("Island", 0, DeckBoard.MAIN),
            ),
        )

        assertEquals(
            listOf(Triple("Opt", 4, DeckBoard.MAIN), Triple("Opt", 1, DeckBoard.SIDEBOARD)),
            cards.map { Triple(it.cardName, it.quantity, it.board) },
        )
        assertEquals("XLN", cards.first().printing.setCode)
    }

    @Test
    fun `new deck is created with user name and format and warnings are returned`() = runTest {
        val warning = ImportWarning.UnrecognizedLines(listOf("???"))
        val source = StubSource(
            ImportInputKind.TEXT, DeckSourceType.TEXT, "",
            AppResult.Success(imported(listOf(ImportedDeckCard("Opt", 4, DeckBoard.MAIN)), name = "From text", warnings = listOf(warning))),
        )

        val result = useCaseOf(source)(request("4 Opt"))

        assertEquals(AppResult.Success(DeckImportOutcome(100, listOf(warning))), result)
        val content = repository.created.single()
        assertEquals("My deck", content.name)
        assertEquals(DeckFormat.MODERN, content.format)
    }

    @Test
    fun `blank user name falls back to source name, otherwise is required`() = runTest {
        val withName = StubSource(
            ImportInputKind.TEXT, DeckSourceType.TEXT, "",
            AppResult.Success(imported(listOf(ImportedDeckCard("Opt", 1, DeckBoard.MAIN)), name = "Arena name")),
        )
        useCaseOf(withName)(request("1 Opt", name = "  "))
        assertEquals("Arena name", repository.created.single().name)

        val withoutName = StubSource(
            ImportInputKind.TEXT, DeckSourceType.TEXT, "",
            AppResult.Success(imported(listOf(ImportedDeckCard("Opt", 1, DeckBoard.MAIN)))),
        )
        assertEquals(
            AppResult.Failure(AppError.DeckNameRequired),
            useCaseOf(withoutName)(request("1 Opt", name = "")),
        )
    }

    @Test
    fun `re-import updates the target deck and replaces only provided sections`() = runTest {
        val source = StubSource(
            ImportInputKind.LINK, DeckSourceType.MOXFIELD, "https://moxfield.com/",
            AppResult.Success(
                imported(listOf(ImportedDeckCard("Opt", 1, DeckBoard.MAIN)), boards = setOf(DeckBoard.MAIN, DeckBoard.COMMANDER)),
            ),
        )

        val result = useCaseOf(source)(
            request("https://moxfield.com/decks/a", target = 7, kind = ImportInputKind.LINK),
        )

        assertEquals(AppResult.Success(DeckImportOutcome(7, emptyList())), result)
        val (deckId, content) = repository.updated.single()
        assertEquals(7L, deckId)
        assertEquals(setOf(DeckBoard.MAIN, DeckBoard.COMMANDER), content.replacedBoards)
        assertTrue(repository.created.isEmpty())
    }

    @Test
    fun `source is chosen by input kind and link support`() = runTest {
        val link = StubSource(ImportInputKind.LINK, DeckSourceType.MOXFIELD, "https://moxfield.com/", AppResult.Failure(AppError.Network))
        val text = StubSource(ImportInputKind.TEXT, DeckSourceType.TEXT, "", AppResult.Failure(AppError.EmptyDeckList))
        val useCase = useCaseOf(link, text)

        assertEquals(
            AppResult.Failure(AppError.UnsupportedLink),
            useCase(request("https://example.org/deck", kind = ImportInputKind.LINK)),
        )
        assertEquals(0, link.calls)

        assertEquals(AppResult.Failure(AppError.Network), useCase(request("https://moxfield.com/decks/a", kind = ImportInputKind.LINK)))
        assertEquals(1, link.calls)
        assertEquals(0, text.calls)
    }

    @Test
    fun `link import takes name and format from the source`() = runTest {
        val source = StubSource(
            ImportInputKind.LINK, DeckSourceType.MOXFIELD, "https://moxfield.com/",
            AppResult.Success(
                imported(listOf(ImportedDeckCard("Opt", 1, DeckBoard.MAIN)), name = "Moxfield name")
                    .copy(format = DeckFormat.PAUPER),
            ),
        )

        useCaseOf(source)(
            DeckImportRequest(kind = ImportInputKind.LINK, input = "https://moxfield.com/decks/a"),
        )

        val content = repository.created.single()
        assertEquals("Moxfield name", content.name)
        assertEquals(DeckFormat.PAUPER, content.format)
    }

    @Test
    fun `source without name - new deck uses external id, update keeps stored values`() = runTest {
        val source = StubSource(
            ImportInputKind.LINK, DeckSourceType.MOXFIELD, "https://moxfield.com/",
            AppResult.Success(
                imported(listOf(ImportedDeckCard("Opt", 1, DeckBoard.MAIN)))
                    .copy(source = DeckSource(DeckSourceType.MOXFIELD, externalId = "abc")),
            ),
        )
        val useCase = useCaseOf(source)

        useCase(DeckImportRequest(kind = ImportInputKind.LINK, input = "https://moxfield.com/decks/abc"))
        assertEquals("abc", repository.created.single().name)
        assertEquals(DeckFormat.OTHER, repository.created.single().format)

        useCase(DeckImportRequest(kind = ImportInputKind.LINK, input = "https://moxfield.com/decks/abc", targetDeckId = 3))
        val (_, update) = repository.updated.single()
        assertEquals(null, update.name)
        assertEquals(null, update.format)
    }

    @Test
    fun `re-import reports matchup plans that no longer fit the deck`() = runTest {
        // The fake repository keeps these cards as the deck contents after the update.
        repository.cards.value = mapOf(7L to listOf(TestData.deckCard(1, "Pyroblast", 1, DeckBoard.SIDEBOARD)))
        matchups.plans.value = listOf(
            TestData.plan(1, deckId = 7, opponent = "Fine", changes = listOf(TestData.change(1, "Pyroblast", SideboardAction.IN, 1))),
            TestData.plan(2, deckId = 7, opponent = "Broken", changes = listOf(TestData.change(1, "Pyroblast", SideboardAction.IN, 2))),
            TestData.plan(3, deckId = 8, opponent = "Other deck", changes = listOf(TestData.change(9, "Gone", SideboardAction.OUT, 1))),
        )
        val source = StubSource(
            ImportInputKind.TEXT, DeckSourceType.TEXT, "",
            AppResult.Success(imported(listOf(ImportedDeckCard("Pyroblast", 1, DeckBoard.SIDEBOARD)))),
        )

        val result = useCaseOf(source)(request("1 Pyroblast", target = 7)) as AppResult.Success

        assertEquals(listOf("Broken"), result.data.matchupsNeedingReview)
    }

    @Test
    fun `storage failure is propagated`() = runTest {
        repository.writeFailure = AppError.Storage
        val source = StubSource(
            ImportInputKind.TEXT, DeckSourceType.TEXT, "",
            AppResult.Success(imported(listOf(ImportedDeckCard("Opt", 1, DeckBoard.MAIN)))),
        )

        assertEquals(AppResult.Failure(AppError.Storage), useCaseOf(source)(request("1 Opt")))
    }

    @Test
    fun `preparing an update tells what it changes and saves nothing until it is applied`() = runTest {
        repository.decks.value = mapOf(7L to TestData.deck(7, "Burn"))
        repository.cards.value = mapOf(7L to listOf(TestData.deckCard(1, "Opt", 4, DeckBoard.MAIN)))
        val source = StubSource(
            ImportInputKind.LINK, DeckSourceType.MOXFIELD, "https://moxfield.com/",
            AppResult.Success(
                imported(
                    listOf(ImportedDeckCard("Opt", 3, DeckBoard.MAIN), ImportedDeckCard("Shock", 1, DeckBoard.MAIN)),
                    boards = setOf(DeckBoard.MAIN),
                ),
            ),
        )
        val useCase = useCaseOf(source)

        val prepared = (useCase.prepare(request("https://moxfield.com/decks/a", target = 7, kind = ImportInputKind.LINK)) as AppResult.Success).data

        assertEquals(listOf("Shock"), prepared.diff!!.added.map { it.cardName })
        assertEquals(listOf("Opt"), prepared.diff!!.changed.map { it.cardName })
        assertTrue(repository.updated.isEmpty())

        useCase.apply(prepared)
        assertEquals(7L, repository.updated.single().first)
    }

    @Test
    fun `a new deck has nothing to compare with`() = runTest {
        val source = StubSource(
            ImportInputKind.TEXT, DeckSourceType.TEXT, "",
            AppResult.Success(imported(listOf(ImportedDeckCard("Opt", 1, DeckBoard.MAIN)), name = "New")),
        )

        val prepared = (useCaseOf(source).prepare(request("1 Opt")) as AppResult.Success).data

        assertEquals(null, prepared.diff)
        assertTrue(repository.created.isEmpty())
    }
}
