package ru.nyxsed.combobreaker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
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
)
