package ru.nyxsed.combobreaker.core.model

import java.time.Instant

/**
 * A Moxfield wish list the local shopping list is kept in step with.
 *
 * @param publicId the id of the deck in `https://moxfield.com/decks/{publicId}`.
 * @param url the public (usually unlisted) link used for reading the list.
 * @param name the name Moxfield gives the wish list.
 * @param externalUpdatedAt when the wish list was last changed on Moxfield.
 * @param lastSyncedAt when the app last read it successfully.
 * @param lastAttemptAt when the app last tried to read it, successfully or not.
 */
data class WishlistSource(
    val publicId: String,
    val url: String,
    val name: String? = null,
    val externalUpdatedAt: Instant? = null,
    val lastSyncedAt: Instant,
    val lastAttemptAt: Instant? = null,
) {
    /** The Moxfield page where the owner can add the cards that are only in the app. */
    val editUrl: String get() = "https://moxfield.com/decks/$publicId/edit"
}
