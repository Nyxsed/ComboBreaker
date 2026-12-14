package ru.nyxsed.combobreaker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import ru.nyxsed.combobreaker.core.model.CardFinish
import ru.nyxsed.combobreaker.core.model.DeckBoard

/**
 * Card in a deck. One row per (deck, card, board): the same card may be both in the main deck
 * and in the sideboard. Deleting a deck deletes its rows; a card used by a deck cannot be deleted.
 */
@Entity(
    tableName = "deck_cards",
    primaryKeys = ["deck_id", "card_id", "board"],
    foreignKeys = [
        ForeignKey(
            entity = DeckEntity::class,
            parentColumns = ["id"],
            childColumns = ["deck_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = CardEntity::class,
            parentColumns = ["id"],
            childColumns = ["card_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("card_id")],
)
data class DeckCardEntity(
    @ColumnInfo(name = "deck_id")
    val deckId: Long,
    @ColumnInfo(name = "card_id")
    val cardId: Long,
    val board: DeckBoard,
    val quantity: Int,
    /** The card must stay in the main deck: sideboard plans never take it out. */
    @ColumnInfo(name = "is_protected", defaultValue = "0")
    val isProtected: Boolean = false,
    @Embedded
    val printing: PrintingEmbedded = PrintingEmbedded(),
)

/** Source-provided identifiers of the concrete card entry (all optional). */
data class PrintingEmbedded(
    @ColumnInfo(name = "source_card_id")
    val sourceCardId: String? = null,
    @ColumnInfo(name = "printing_id")
    val printingId: String? = null,
    @ColumnInfo(name = "set_code")
    val setCode: String? = null,
    @ColumnInfo(name = "set_name")
    val setName: String? = null,
    @ColumnInfo(name = "collector_number")
    val collectorNumber: String? = null,
    val rarity: String? = null,
    val finish: CardFinish? = null,
    @ColumnInfo(name = "flavor_text")
    val flavorText: String? = null,
)
