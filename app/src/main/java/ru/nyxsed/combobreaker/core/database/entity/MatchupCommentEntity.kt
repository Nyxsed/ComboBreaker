package ru.nyxsed.combobreaker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** A comment of the player about a played match; deleted with its matchup. */
@Entity(
    tableName = "matchup_comments",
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
data class MatchupCommentEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "matchup_id")
    val matchupId: Long,
    val text: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
)
