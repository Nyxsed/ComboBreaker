package ru.nyxsed.combobreaker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant

/**
 * Card shared by all decks. The name is unique (case-insensitive): deck lists reference
 * cards by name, so the same card from different imports maps to one row.
 */
@Entity(
    tableName = "cards",
    indices = [Index(value = ["name"], unique = true)],
)
data class CardEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(collate = ColumnInfo.NOCASE)
    val name: String,
    /** Scryfall Oracle ID, if a source provided it. */
    @ColumnInfo(name = "oracle_id")
    val oracleId: String? = null,
    /** Printing-independent identifier of an import source, e.g. `moxfield:YnN3B`. */
    @ColumnInfo(name = "source_key")
    val sourceKey: String? = null,
    @ColumnInfo(name = "mana_cost")
    val manaCost: String? = null,
    @ColumnInfo(name = "mana_value")
    val manaValue: Double? = null,
    @ColumnInfo(name = "type_line")
    val typeLine: String? = null,
    @ColumnInfo(name = "oracle_text")
    val oracleText: String? = null,
    /** Color identity as mana symbols in WUBRG order, e.g. `"UG"`; empty for colorless. */
    @ColumnInfo(name = "color_identity", defaultValue = "")
    val colorIdentity: String = "",
    /** Colors as mana symbols in WUBRG order. */
    @ColumnInfo(defaultValue = "")
    val colors: String = "",
    /** Scryfall layout, e.g. `normal`, `transform`. */
    val layout: String? = null,
    val power: String? = null,
    val toughness: String? = null,
    /** Legality by format as `FORMAT=STATUS` pairs joined by commas; `null` until Scryfall gave it. */
    val legalities: String? = null,
    @ColumnInfo(name = "scryfall_synced_at")
    val scryfallSyncedAt: Instant? = null,
    @ColumnInfo(name = "rulings_synced_at")
    val rulingsSyncedAt: Instant? = null,
)
