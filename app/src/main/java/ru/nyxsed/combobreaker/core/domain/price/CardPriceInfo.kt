package ru.nyxsed.combobreaker.core.domain.price

import java.time.Instant

/** When and from which shop the saved price ranges of a card came. */
data class CardPriceInfo(
    val fetchedAt: Instant?,
    val source: String?,
)
