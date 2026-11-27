package ru.nyxsed.combobreaker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/**
 * How an AI-assisted matchup was produced. At most one row per matchup; deleted with it. The
 * matchup and its plan live in their own tables like any other, so nothing here changes them.
 */
@Entity(
    tableName = "matchup_ai_info",
    foreignKeys = [
        ForeignKey(
            entity = MatchupEntity::class,
            parentColumns = ["id"],
            childColumns = ["matchup_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class MatchupAiInfoEntity(
    @PrimaryKey
    @ColumnInfo(name = "matchup_id")
    val matchupId: Long,
    /** Version of the deck composition the plan was made for. */
    @ColumnInfo(name = "deck_fingerprint")
    val deckFingerprint: String,
    @ColumnInfo(name = "generated_at")
    val generatedAt: Long,
    /** JSON of the generation details, explanations, assumptions, warnings and sources. */
    val payload: String,
)
