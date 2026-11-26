package ru.nyxsed.combobreaker.core.model

import java.time.Instant

/**
 * Where a deck came from. Remembering the origin allows re-importing (syncing) a deck later.
 * A new import integration adds a new [DeckSourceType] entry.
 */
data class DeckSource(
    val type: DeckSourceType,
    /** Link to the deck on an external service, if any. */
    val externalUrl: String? = null,
    /** Identifier of the deck on an external service, if any (Moxfield public id). */
    val externalId: String? = null,
    /** Author of the deck on the external service, if known. */
    val author: String? = null,
    /** When the deck was last changed on the external service, if known. */
    val externalUpdatedAt: Instant? = null,
    /** When the deck was last imported/synced from the source. */
    val lastSyncedAt: Instant? = null,
) {
    companion object {
        val Manual = DeckSource(type = DeckSourceType.MANUAL)
    }
}

/** Stored in the database by [name]: never rename existing entries without a Room migration. */
enum class DeckSourceType {
    /** Created in the app by hand. */
    MANUAL,

    /** Imported from a plain-text deck list. */
    TEXT,

    /** Imported from Moxfield. */
    MOXFIELD,
}
