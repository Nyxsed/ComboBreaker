package ru.nyxsed.combobreaker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import androidx.room.Relation
import ru.nyxsed.combobreaker.core.model.ComboCategory
import java.time.Instant

/** The cached combo search of a deck (at most one per deck). A cache: safe to drop. */
@Entity(
    tableName = "combo_searches",
    foreignKeys = [
        ForeignKey(
            entity = DeckEntity::class,
            parentColumns = ["id"],
            childColumns = ["deck_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ComboSearchEntity(
    @PrimaryKey
    @ColumnInfo(name = "deck_id")
    val deckId: Long,
    val provider: String,
    /** Version of the payload format; rows of another version are ignored. */
    @ColumnInfo(name = "format_version")
    val formatVersion: Int,
    @ColumnInfo(name = "deck_fingerprint")
    val deckFingerprint: String,
    @ColumnInfo(name = "fetched_at")
    val fetchedAt: Instant,
    @ColumnInfo(name = "is_complete")
    val isComplete: Boolean,
    @ColumnInfo(name = "total_available")
    val totalAvailable: Int?,
)

/**
 * One combo of a cached search. Each combo is its own row: a whole result can be several megabytes,
 * more than SQLite can return in a single row on Android.
 */
@Entity(
    tableName = "combo_matches",
    primaryKeys = ["deck_id", "combo_id"],
    foreignKeys = [
        ForeignKey(
            entity = ComboSearchEntity::class,
            parentColumns = ["deck_id"],
            childColumns = ["deck_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ComboMatchEntity(
    @ColumnInfo(name = "deck_id")
    val deckId: Long,
    @ColumnInfo(name = "combo_id")
    val comboId: String,
    /** Order of the provider's result. */
    val position: Int,
    val category: ComboCategory,
    /** JSON of the combo and the missing pieces. */
    val payload: String,
)

data class ComboSearchWithMatches(
    @Embedded
    val search: ComboSearchEntity,
    @Relation(parentColumn = "deck_id", entityColumn = "deck_id")
    val matches: List<ComboMatchEntity>,
)
