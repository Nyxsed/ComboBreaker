package ru.nyxsed.combobreaker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.PrimaryKey
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import java.time.Instant

@Entity(tableName = "decks")
data class DeckEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val format: DeckFormat,
    val description: String? = null,
    /** User's own notes, never overwritten by re-import. */
    val notes: String? = null,
    @ColumnInfo(name = "is_active", defaultValue = "0")
    val isActive: Boolean = false,
    /** Chosen face card of the deck; cards are never deleted, so there is no foreign key. */
    @ColumnInfo(name = "face_card_id")
    val faceCardId: Long? = null,
    /** Second face card: the other commander of a pair. */
    @ColumnInfo(name = "second_face_card_id")
    val secondFaceCardId: Long? = null,
    @Embedded(prefix = "source_")
    val source: DeckSourceEmbedded,
    @ColumnInfo(name = "created_at")
    val createdAt: Instant,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Instant,
)

/** Columns `source_*` of the `decks` table: where the deck was imported from. */
data class DeckSourceEmbedded(
    val type: DeckSourceType,
    @ColumnInfo(name = "external_url")
    val externalUrl: String? = null,
    @ColumnInfo(name = "external_id")
    val externalId: String? = null,
    val author: String? = null,
    @ColumnInfo(name = "external_updated_at")
    val externalUpdatedAt: Instant? = null,
    @ColumnInfo(name = "last_synced_at")
    val lastSyncedAt: Instant? = null,
)
