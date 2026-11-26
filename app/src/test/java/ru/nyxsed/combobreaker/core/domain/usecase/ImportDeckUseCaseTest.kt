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
import ru.nyxsed.combobreaker.testutil.FakeDeckRepository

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

        val result = ImportDeckUseCase(setOf(source), repository)(request("4 Opt"))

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
        ImportDeckUseCase(setOf(withName), repository)(request("1 Opt", name = "  "))
        assertEquals("Arena name", repository.created.single().name)

        val withoutName = StubSource(
            ImportInputKind.TEXT, DeckSourceType.TEXT, "",
            AppResult.Success(imported(listOf(ImportedDeckCard("Opt", 1, DeckBoard.MAIN)))),
        )
        assertEquals(
            AppResult.Failure(AppError.DeckNameRequired),
            ImportDeckUseCase(setOf(withoutName), repository)(request("1 Opt", name = "")),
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

        val result = ImportDeckUseCase(setOf(source), repository)(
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
        val useCase = ImportDeckUseCase(setOf(link, text), repository)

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

        ImportDeckUseCase(setOf(source), repository)(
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
        val useCase = ImportDeckUseCase(setOf(source), repository)

        useCase(DeckImportRequest(kind = ImportInputKind.LINK, input = "https://moxfield.com/decks/abc"))
        assertEquals("abc", repository.created.single().name)
        assertEquals(DeckFormat.OTHER, repository.created.single().format)

        useCase(DeckImportRequest(kind = ImportInputKind.LINK, input = "https://moxfield.com/decks/abc", targetDeckId = 3))
        val (_, update) = repository.updated.single()
        assertEquals(null, update.name)
        assertEquals(null, update.format)
    }

    @Test
    fun `storage failure is propagated`() = runTest {
        repository.writeFailure = AppError.Storage
        val source = StubSource(
            ImportInputKind.TEXT, DeckSourceType.TEXT, "",
            AppResult.Success(imported(listOf(ImportedDeckCard("Opt", 1, DeckBoard.MAIN)))),
        )

        assertEquals(AppResult.Failure(AppError.Storage), ImportDeckUseCase(setOf(source), repository)(request("1 Opt")))
    }
}
