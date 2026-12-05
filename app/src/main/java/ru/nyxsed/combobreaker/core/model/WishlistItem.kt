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
)
