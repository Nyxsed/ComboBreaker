package ru.nyxsed.combobreaker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import ru.nyxsed.combobreaker.core.model.DeckFormat
import java.time.Instant

@Entity(
    tableName = "matchups",
    foreignKeys = [
        ForeignKey(
            entity = DeckEntity::class,
            parentColumns = ["id"],
            childColumns = ["deck_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("deck_id")],
)
data class MatchupEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "deck_id")
    val deckId: Long,
    @ColumnInfo(name = "opponent_name")
    val opponentName: String,
    @ColumnInfo(defaultValue = "OTHER")
    val format: DeckFormat,
    /** Advice when we are on the play. */
    val notes: String? = null,
    @ColumnInfo(name = "notes_on_the_draw")
    val notesOnTheDraw: String? = null,
    @ColumnInfo(name = "created_at")
    val createdAt: Instant,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Instant,
)
