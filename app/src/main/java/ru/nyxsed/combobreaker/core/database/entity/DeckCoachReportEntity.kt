package ru.nyxsed.combobreaker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A saved general analysis of a deck. Every analysis is a new row, so earlier ones stay
 * readable; they are deleted only with their deck.
 */
@Entity(
    tableName = "deck_coach_reports",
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
data class DeckCoachReportEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "deck_id")
    val deckId: Long,
    /** The version of the deck that was analysed. */
    @ColumnInfo(name = "deck_fingerprint")
    val deckFingerprint: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    /** The report as JSON. */
    val payload: String,
)
