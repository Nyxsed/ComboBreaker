package ru.nyxsed.combobreaker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Relation
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat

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
    /** The color identity letters of the playing deck's cards, repeated, or `null`. */
    @ColumnInfo(name = "identity_letters")
    val identityLetters: String?,
    /** Whether any of those cards has more than a name. */
    @ColumnInfo(name = "has_card_data")
    val hasCardData: Boolean,
)

/** One printing of a face card of a deck. */
data class DeckFaceRow(
    @ColumnInfo(name = "deck_id")
    val deckId: Long,
    @ColumnInfo(name = "card_id")
    val cardId: Long,
    val name: String,
    val board: DeckBoard,
    @Embedded
    val printing: PrintingEmbedded,
)

/** Card joined with its quantity, board and printing inside one deck. */
data class DeckCardRow(
    @Embedded
    val card: CardEntity,
    val quantity: Int,
    val board: DeckBoard,
    /** The card must stay in the main deck: sideboard plans never take it out. */
    @ColumnInfo(name = "is_protected", defaultValue = "0")
    val isProtected: Boolean = false,
    @Embedded
    val printing: PrintingEmbedded,
)

/**
 * One card of one deck, or a deck without any card in the requested sections (then the card
 * columns are `null`). The deck columns are prefixed to not clash with card columns.
 */
data class DecklistRow(
    @ColumnInfo(name = "deck_id")
    val deckId: Long,
    @ColumnInfo(name = "deck_name")
    val deckName: String,
    @ColumnInfo(name = "deck_format")
    val deckFormat: DeckFormat,
    @Embedded
    val card: CardEntity?,
    val quantity: Int?,
    val board: DeckBoard?,
    @Embedded
    val printing: PrintingEmbedded?,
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
