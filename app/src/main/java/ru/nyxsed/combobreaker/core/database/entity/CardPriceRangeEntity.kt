package ru.nyxsed.combobreaker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.Instant

/**
 * The price ranges last read from the shop for one card: the lowest and the highest mean price of
 * its non-foil printings and of its foil ones. The key is the normalized card name, so the row is
 * the same whichever way the name is written.
 */
@Entity(tableName = "card_price_ranges")
data class CardPriceRangeEntity(
    @PrimaryKey
    @ColumnInfo(name = "card_key")
    val cardKey: String,
    @ColumnInfo(name = "nonfoil_min")
    val nonfoilMin: Int?,
    @ColumnInfo(name = "nonfoil_max")
    val nonfoilMax: Int?,
    @ColumnInfo(name = "foil_min")
    val foilMin: Int?,
    @ColumnInfo(name = "foil_max")
    val foilMax: Int?,
    /** When the ranges were received from the shop; `null` for rows saved before v23. */
    @ColumnInfo(name = "fetched_at")
    val fetchedAt: Instant? = null,
    /** The shop the ranges came from, e.g. `TOPdeck`. */
    val source: String? = null,
    /** Cheapest single position of any printing and finish. */
    @ColumnInfo(name = "best_price")
    val bestPrice: Int? = null,
    @ColumnInfo(name = "best_seller")
    val bestSeller: String? = null,
    @ColumnInfo(name = "best_url")
    val bestUrl: String? = null,
)
