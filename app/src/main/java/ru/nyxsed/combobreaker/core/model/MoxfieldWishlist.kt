package ru.nyxsed.combobreaker.core.model

/** A wish list read from Moxfield together with the link it was read from. */
data class MoxfieldWishlist(
    val source: WishlistSource,
    val items: List<WishlistItem>,
)
