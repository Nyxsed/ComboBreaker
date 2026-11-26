package ru.nyxsed.combobreaker.core.domain.integration

import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType

/**
 * Contract of a deck import integration (text list, Moxfield, ...).
 *
 * Implementations will be bound into a Hilt `Set<DeckImportSource>` (`@IntoSet`); the import
 * feature picks a source by [type] or [canHandle], so adding a source touches neither screens
 * nor use cases. No implementations exist yet: import is a separate stage.
 */
interface DeckImportSource {
    val type: DeckSourceType

    /** Quick check whether [input] (a URL, a pasted list, ...) looks like something this source understands. */
    fun canHandle(input: String): Boolean

    suspend fun import(input: String): AppResult<ImportedDeck>
}

/** Deck data produced by an import source, before it is saved to the local library. */
data class ImportedDeck(
    val name: String,
    val format: DeckFormat,
    val source: DeckSource,
    val cards: List<ImportedDeckCard>,
    val description: String? = null,
)

data class ImportedDeckCard(
    val cardName: String,
    val quantity: Int,
    val board: DeckBoard,
)
