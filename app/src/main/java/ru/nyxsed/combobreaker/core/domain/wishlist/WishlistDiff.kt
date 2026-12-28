package ru.nyxsed.combobreaker.core.domain.wishlist

import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.model.WishlistChange
import ru.nyxsed.combobreaker.core.model.WishlistChanges
import ru.nyxsed.combobreaker.core.model.WishlistItem

/** Compares the local wish list with the last read state of the linked Moxfield list. */
object WishlistDiff {

    fun between(items: List<WishlistItem>, source: List<WishlistItem>): WishlistChanges {
        val sourceByKey = source.associateBy { CardNames.identityKey(it.name) }
        val itemKeys = items.mapTo(mutableSetOf()) { CardNames.identityKey(it.name) }
        val added = mutableListOf<WishlistChange>()
        val removed = mutableListOf<WishlistChange>()

        items.forEach { item ->
            val remote = sourceByKey[CardNames.identityKey(item.name)]
            val delta = item.quantity - (remote?.quantity ?: 0)
            if (delta > 0) {
                added += WishlistChange(item.name, delta)
            } else if (delta < 0) {
                removed += WishlistChange(item.name, -delta)
            }
        }
        source.forEach { item ->
            if (CardNames.identityKey(item.name) !in itemKeys) {
                removed += WishlistChange(item.name, item.quantity)
            }
        }
        return WishlistChanges(added = added, removed = removed)
    }
}
