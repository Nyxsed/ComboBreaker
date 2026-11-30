package ru.nyxsed.combobreaker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import ru.nyxsed.combobreaker.core.model.DeckFormat

/** The local metagame of a format. It belongs to no deck and outlives all of them. */
@Entity(tableName = "format_metagames")
data class FormatMetagameEntity(
    @PrimaryKey
    val format: DeckFormat,
    val text: String,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)
