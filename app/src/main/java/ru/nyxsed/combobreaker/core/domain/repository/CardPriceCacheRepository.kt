package ru.nyxsed.combobreaker.core.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.price.CardPriceInfo
import ru.nyxsed.combobreaker.core.domain.price.CardPriceRanges

/**
 * The price ranges the app has already shown, kept so a card page can show them before a new
 * search and the wish list can refresh them without opening every card.
 */
interface CardPriceCacheRepository {
    /** The saved ranges of the card; `null` while nothing is saved. */
    fun observeRanges(cardName: String): Flow<CardPriceRanges?>

    /** All saved ranges by normalized card name; one query for a list of cards. */
    fun observeAllRanges(): Flow<Map<String, CardPriceRanges>>

    /** When and from which shop each saved card came, by normalized card name. */
    suspend fun info(): AppResult<Map<String, CardPriceInfo>>

    /**
     * Saves the ranges of the offers of the card. A finish without offers is kept as no range;
     * `null` (the shop found no offers) removes what was saved. [source] is the shop's name.
     */
    suspend fun saveRanges(cardName: String, ranges: CardPriceRanges?, source: String? = null): AppResult<Unit>
}
