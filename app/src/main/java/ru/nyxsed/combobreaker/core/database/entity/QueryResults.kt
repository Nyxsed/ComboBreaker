package ru.nyxsed.combobreaker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Relation
import ru.nyxsed.combobreaker.core.model.DeckBoard

/** Deck row plus the number of cards in its main deck. */
data class DeckSummaryRow(
    @Embedded
    val deck: DeckEntity,
    @ColumnInfo(name = "mainboard_count")
    val mainboardCount: Int,
)

/** Card joined with its quantity and board inside one deck. */
data class DeckCardRow(
    @Embedded
    val card: CardEntity,
    val quantity: Int,
    val board: DeckBoard,
)

data class SideboardChangeWithCard(
    @Embedded
    val change: MatchupSideboardChangeEntity,
    @Relation(parentColumn = "card_id", entityColumn = "id")
    val card: CardEntity,
)
