package ru.nyxsed.combobreaker.core.domain.price

import java.time.Instant

/** A saved range of a wish list card's prices at one moment. */
data class CardPriceHistoryPoint(
    val recordedAt: Instant,
    val ranges: CardPriceRanges,
    val source: String?,
)

/**
 * The lowest price the app tracks for the card: the cheapest position of any printing. History
 * points saved before v27 have no such position and return `null`.
 */
fun CardPriceRanges.lowestPrice(): Int? = bestOffer?.price
