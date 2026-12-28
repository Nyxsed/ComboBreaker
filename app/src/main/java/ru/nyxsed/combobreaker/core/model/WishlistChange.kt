package ru.nyxsed.combobreaker.core.model

/** One card whose number of copies differs from the linked Moxfield wish list. */
data class WishlistChange(
    val name: String,
    /** How many copies were added or removed; always positive. */
    val copies: Int,
)

/** What the app added to or removed from the linked Moxfield wish list. */
data class WishlistChanges(
    val added: List<WishlistChange> = emptyList(),
    val removed: List<WishlistChange> = emptyList(),
) {
    val isEmpty: Boolean get() = added.isEmpty() && removed.isEmpty()
}
