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
    @ColumnInfo(name = "last_synced_at")
    val lastSyncedAt: Instant? = null,
)
