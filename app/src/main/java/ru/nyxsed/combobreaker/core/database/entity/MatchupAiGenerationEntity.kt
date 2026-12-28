package ru.nyxsed.combobreaker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One AI generation of a matchup. Old generations are kept so the plan can be compared and
 * restored; at most one row per matchup has [isActive]. Deleted with the matchup.
 */
@Entity(
    tableName = "matchup_ai_generations",
    foreignKeys = [
        ForeignKey(
            entity = MatchupEntity::class,
            parentColumns = ["id"],
            childColumns = ["matchup_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("matchup_id")],
)
data class MatchupAiGenerationEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "matchup_id")
    val matchupId: Long,
    /** Version of the deck composition the plan was made for. */
    @ColumnInfo(name = "deck_fingerprint")
    val deckFingerprint: String,
    @ColumnInfo(name = "generated_at")
    val generatedAt: Long,
    @ColumnInfo(name = "is_active")
    val isActive: Boolean,
    /** JSON of the generation details, plan snapshot, explanations, assumptions, warnings and sources. */
    val payload: String,
)
