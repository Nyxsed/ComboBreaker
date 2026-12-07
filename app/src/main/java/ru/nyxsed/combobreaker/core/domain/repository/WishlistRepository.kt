package ru.nyxsed.combobreaker.core.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.model.WishlistItem

/** The cards the user wants to buy, kept between app starts. */
interface WishlistRepository {
    /** What the wish list holds, in the order the cards were added. */
    val items: Flow<List<WishlistItem>>

    /** Adds one copy: a new line for a card that is not listed, one more copy otherwise. */
    suspend fun add(cardName: String): AppResult<Unit>

    /** Sets how many copies are needed; zero or less removes the card from the list. */
    suspend fun setQuantity(cardName: String, quantity: Int): AppResult<Unit>

    /** Replaces the whole list with [items], in their order; the names must not repeat. */
    suspend fun replaceAll(items: List<WishlistItem>): AppResult<Unit>
}
