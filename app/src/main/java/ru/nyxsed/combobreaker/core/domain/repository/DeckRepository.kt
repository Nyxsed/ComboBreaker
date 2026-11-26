package ru.nyxsed.combobreaker.core.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.DeckSummary

/**
 * Local deck library. Flows emit the current data and every later change;
 * failures are delivered as [ru.nyxsed.combobreaker.core.domain.error.AppException].
 */
interface DeckRepository {
    fun observeDeckSummaries(): Flow<List<DeckSummary>>

    /** Emits `null` when the deck does not exist (or was deleted). */
    fun observeDeck(deckId: Long): Flow<Deck?>

    fun observeDeckCards(deckId: Long): Flow<List<DeckCard>>
}
