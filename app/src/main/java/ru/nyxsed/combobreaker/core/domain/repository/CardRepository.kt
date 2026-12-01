package ru.nyxsed.combobreaker.core.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ImportedCardData
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.CardRuling

/** What the library knows about cards beyond their place in a deck. */
interface CardRepository {

    /** Newest first. Empty both for a card without rulings and for one whose rulings were never loaded. */
    fun observeRulings(cardId: Long): Flow<List<CardRuling>>

    /** The cards some deck uses outside its tokens. */
    suspend fun getCardsInDecks(): AppResult<List<Card>>

    /** Stores data a card database gave, by card id; values the data lacks keep what is stored. */
    suspend fun saveCardData(data: Map<Long, ImportedCardData>): AppResult<Unit>

    /** Replaces the rulings of a card and remembers that they were loaded. */
    suspend fun saveRulings(cardId: Long, rulings: List<CardRuling>): AppResult<Unit>
}
