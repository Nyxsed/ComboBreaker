package ru.nyxsed.combobreaker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Relation
import ru.nyxsed.combobreaker.core.model.DeckBoard

/** Deck row plus aggregates for the library list. */
data class DeckSummaryRow(
    @Embedded
    val deck: DeckEntity,
    @ColumnInfo(name = "deck_card_count")
    val deckCardCount: Int,
    @ColumnInfo(name = "sideboard_count")
    val sideboardCount: Int,
    /** Commander names separated by a line feed, or `null` if there is no commander. */
    @ColumnInfo(name = "commander_names")
    val commanderNames: String?,
)

/** Card joined with its quantity, board and printing inside one deck. */
data class DeckCardRow(
    @Embedded
    val card: CardEntity,
    val quantity: Int,
    val board: DeckBoard,
    @Embedded
    val printing: PrintingEmbedded,
)

data class SideboardChangeWithCard(
    @Embedded
    val change: MatchupSideboardChangeEntity,
    @Relation(parentColumn = "card_id", entityColumn = "id")
    val card: CardEntity,
)

data class MatchupWithChanges(
    @Embedded
    val matchup: MatchupEntity,
    @Relation(entity = MatchupSideboardChangeEntity::class, parentColumn = "id", entityColumn = "matchup_id")
    val changes: List<SideboardChangeWithCard>,
)
