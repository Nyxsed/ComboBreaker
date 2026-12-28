package ru.nyxsed.combobreaker.core.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.model.WishlistChanges
import ru.nyxsed.combobreaker.core.model.WishlistItem
import ru.nyxsed.combobreaker.core.model.WishlistSource
import java.time.Instant

/** The cards the user wants to buy, kept between app starts. */
interface WishlistRepository {
    /** What the wish list holds, in the order the cards were added. */
    val items: Flow<List<WishlistItem>>

    /** The Moxfield wish list this list is kept in step with, or `null` for a text list. */
    val source: Flow<WishlistSource?>

    /** What differs from the linked Moxfield wish list as it was last read. */
    val changes: Flow<WishlistChanges>

    /** Adds one copy: a new line for a card that is not listed, one more copy otherwise. */
    suspend fun add(cardName: String): AppResult<Unit>

    /** Sets how many copies are needed; zero or less removes the card from the list. */
    suspend fun setQuantity(cardName: String, quantity: Int): AppResult<Unit>

    /** Replaces the whole list with [items], in their order; the names must not repeat. */
    suspend fun replaceAll(items: List<WishlistItem>): AppResult<Unit>

    /**
     * Links [source] and merges [items] into the list: cards that came from the previous source
     * are replaced, cards added in the app stay. A manual card that is now in the source becomes
     * a source card. With [expectedSource], discard the response if the link or attempt changed.
     */
    suspend fun applySource(
        source: WishlistSource,
        items: List<WishlistItem>,
        expectedSource: WishlistSource? = null,
    ): AppResult<Unit>

    /**
     * Replaces the whole list with [items] of [source]: local additions and changes are dropped
     * and the cards become source cards again.
     */
    suspend fun overwriteFromSource(source: WishlistSource, items: List<WishlistItem>): AppResult<Unit>

    /** Forgets the source link; every card stays and becomes a manual one. */
    suspend fun unlinkSource(): AppResult<Unit>

    /** Returns false if the source changed before the attempt could be recorded. */
    suspend fun markSourceAttempt(at: Instant, expectedSource: WishlistSource): AppResult<Boolean>
}
