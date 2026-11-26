package ru.nyxsed.combobreaker.core.data.importer.text

import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.DeckImportSource
import ru.nyxsed.combobreaker.core.domain.integration.ImportInputKind
import ru.nyxsed.combobreaker.core.domain.integration.ImportWarning
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeck
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import java.time.Clock
import javax.inject.Inject

/** Offline import of a pasted deck list. Always available, needs no network. */
class TextDeckImportSource @Inject constructor(
    private val clock: Clock,
) : DeckImportSource {

    override val type = DeckSourceType.TEXT
    override val kind = ImportInputKind.TEXT

    override fun canHandle(input: String): Boolean = input.isNotBlank()

    override suspend fun import(input: String): AppResult<ImportedDeck> {
        val parsed = DeckListTextParser.parse(input)
        if (parsed.cards.isEmpty()) return AppResult.Failure(AppError.EmptyDeckList)
        return AppResult.Success(
            ImportedDeck(
                source = DeckSource(type = DeckSourceType.TEXT, lastSyncedAt = clock.instant()),
                cards = parsed.cards,
                // A text list is the whole deck: on re-import every section is replaced.
                providedBoards = DeckBoard.entries.toSet(),
                name = parsed.name,
                warnings = buildList {
                    if (parsed.unrecognizedLines.isNotEmpty()) {
                        add(ImportWarning.UnrecognizedLines(parsed.unrecognizedLines))
                    }
                },
            ),
        )
    }
}
