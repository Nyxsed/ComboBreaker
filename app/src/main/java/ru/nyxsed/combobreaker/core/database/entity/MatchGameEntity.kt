package ru.nyxsed.combobreaker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One played game of a matchup: its number in the match, result, play order and the opponent's
 * cards the player saw. Deleted with its matchup (and deck).
 */
@Entity(
    tableName = "match_games",
    foreignKeys = [
        ForeignKey(
            entity = DeckEntity::class,
            parentColumns = ["id"],
            childColumns = ["deck_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = MatchupEntity::class,
            parentColumns = ["id"],
            childColumns = ["matchup_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("deck_id"), Index("matchup_id")],
)
data class MatchGameEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "deck_id")
    val deckId: Long,
    @ColumnInfo(name = "matchup_id")
    val matchupId: Long,
    /** 1, 2 or 3 in a best-of-three match. */
    @ColumnInfo(name = "game_number")
    val gameNumber: Int,
    /** `WIN`, `LOSS` or `DRAW` (`GameResult`). */
    val result: String,
    /** `ON_THE_PLAY` or `ON_THE_DRAW` (`PlayOrder`). */
    @ColumnInfo(name = "play_order")
    val playOrder: String,
    /** Opponent cards seen by the player, one name per line. */
    @ColumnInfo(name = "seen_cards", defaultValue = "")
    val seenCards: String = "",
    @ColumnInfo(name = "played_at")
    val playedAt: Long,
)
