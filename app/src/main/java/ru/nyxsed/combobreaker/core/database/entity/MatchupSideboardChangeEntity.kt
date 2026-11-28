package ru.nyxsed.combobreaker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.model.SideboardAction

/**
 * One IN/OUT step of a matchup sideboard plan. At most one row per (matchup, play order, card, action).
 * Deleting a matchup (or its deck) deletes the plan; a card used in a plan cannot be deleted.
 */
@Entity(
    tableName = "matchup_sideboard_changes",
    foreignKeys = [
        ForeignKey(
            entity = MatchupEntity::class,
            parentColumns = ["id"],
            childColumns = ["matchup_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = CardEntity::class,
            parentColumns = ["id"],
            childColumns = ["card_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["matchup_id", "play_order", "card_id", "action"], unique = true),
        Index("card_id"),
    ],
)
data class MatchupSideboardChangeEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "matchup_id")
    val matchupId: Long,
    @ColumnInfo(name = "card_id")
    val cardId: Long,
    val action: SideboardAction,
    val quantity: Int,
    @ColumnInfo(name = "play_order", defaultValue = "ON_THE_PLAY")
    val playOrder: PlayOrder = PlayOrder.ON_THE_PLAY,
)
