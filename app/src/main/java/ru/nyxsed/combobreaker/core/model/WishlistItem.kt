package ru.nyxsed.combobreaker.core.model

import kotlinx.serialization.Serializable

/**
 * A card the user wants to buy: the card and how many copies are needed. Stored on the device
 * as JSON in the app's data store, so the field names of the serialized form are permanent.
 */
@Serializable
data class WishlistItem(
    /** The exact name of the card, as Scryfall writes it. */
    val name: String,
    val quantity: Int = 1,
    /** The printing as a text list writes it, `(RTR) 141 *F*`; `null` when any printing will do. */
    val printing: String? = null,
    /**
     * `true` for a card the user added in the app; `false` for a card kept in step with a linked
     * Moxfield wish list. Manual cards are never removed by a refresh.
     */
    val manual: Boolean = true,
)
