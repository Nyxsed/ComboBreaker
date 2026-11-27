package ru.nyxsed.combobreaker.testutil

import ru.nyxsed.combobreaker.core.data.importer.moxfield.MoxfieldDeckImportSource
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.DeckImportSource
import ru.nyxsed.combobreaker.core.domain.integration.ImportInputKind
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeck
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType

/** A link source that reads Moxfield links like the real one and answers without a network. */
class FakeLinkImportSource : DeckImportSource {
    override val type = DeckSourceType.MOXFIELD
    override val kind = ImportInputKind.LINK

    val imported = mutableListOf<String>()
    var failure: AppError? = null

    override fun canHandle(input: String): Boolean = externalDeckId(input) != null

    override fun externalDeckId(input: String): String? = MoxfieldDeckImportSource.parseDeckId(input)

    override suspend fun import(input: String): AppResult<ImportedDeck> {
        imported += input
        failure?.let { return AppResult.Failure(it) }
        return AppResult.Success(
            ImportedDeck(
                source = DeckSource(type, externalUrl = input, externalId = externalDeckId(input)),
                cards = listOf(ImportedDeckCard("Opt", 4, DeckBoard.MAIN)),
                providedBoards = DeckBoard.entries.toSet(),
                name = "From a link",
                format = DeckFormat.PAUPER,
            ),
        )
    }
}
