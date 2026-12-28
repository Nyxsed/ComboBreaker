package ru.nyxsed.combobreaker.core.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSummary
import ru.nyxsed.combobreaker.core.model.Decklist

/**
 * Local deck library. Flows emit the current data and every later change;
 * failures are delivered as [ru.nyxsed.combobreaker.core.domain.error.AppException].
 */
interface DeckRepository {
    /** Most recently updated first. */
    fun observeDeckSummaries(): Flow<List<DeckSummary>>

    /** Emits `null` when the deck does not exist (or was deleted). */
    fun observeDeck(deckId: Long): Flow<Deck?>

    fun observeDeckCards(deckId: Long): Flow<List<DeckCard>>

    /**
     * Every saved deck (also ones without cards) with its cards of [boards]. Each emission is a
     * consistent snapshot of the whole library.
     */
    fun observeDecklists(boards: Set<DeckBoard>): Flow<List<Decklist>>

    /** Saves a new deck with all its cards in one transaction; returns the new deck id. */
    suspend fun createDeck(content: DeckContent): AppResult<Long>

    /**
     * Updates an existing deck from a new import in one transaction.
     * Replaces name, format, description, source and the cards of [DeckContent.replacedBoards];
     * keeps notes, creation date, matchups and all other sections.
     */
    suspend fun updateDeckContent(deckId: Long, content: DeckContent): AppResult<Unit>

    /**
     * Saves the cards of [replacedBoards] after the user edited them, in one transaction: the
     * deck's name, format, source, notes and matchups stay as they are. Cards that carry
     * [ImportedDeckCard.cardData] (found by search) also store it.
     */
    suspend fun updateDeckCards(
        deckId: Long,
        cards: List<ImportedDeckCard>,
        replacedBoards: Set<DeckBoard>,
    ): AppResult<Unit>

    /** Deletes the deck with its cards, matchups and sideboard plans. */
    suspend fun deleteDeck(deckId: Long): AppResult<Unit>

    suspend fun updateNotes(deckId: Long, notes: String?): AppResult<Unit>

    /**
     * Sets the deck's face card by hand in one transaction; `null` chooses it again by the usual
     * rules. The card must belong to the deck and not be a token. The deck's date does not change.
     */
    suspend fun setFaceCard(deckId: Long, cardId: Long?): AppResult<Unit>

    /**
     * Chooses face cards for decks that have none (decks saved before face cards existed).
     * Stored choices are not touched. Saving a deck chooses its face by itself.
     */
    suspend fun assignMissingFaceCards(): AppResult<Unit>
}

/** Validated deck data ready to be stored. */
data class DeckContent(
    /** Required for a new deck; `null` on update keeps the stored name. */
    val name: String?,
    /** Required for a new deck; `null` on update keeps the stored format. */
    val format: DeckFormat?,
    val description: String?,
    val source: DeckSource,
    /** Cards with unique (name, board) pairs and positive quantities. */
    val cards: List<ImportedDeckCard>,
    val replacedBoards: Set<DeckBoard>,
)
