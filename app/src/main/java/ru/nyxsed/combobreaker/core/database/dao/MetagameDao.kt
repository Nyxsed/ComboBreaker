package ru.nyxsed.combobreaker.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.database.entity.FormatMetagameEntity
import ru.nyxsed.combobreaker.core.model.DeckFormat

@Dao
interface MetagameDao {

    @Query("SELECT * FROM format_metagames ORDER BY format")
    fun observeAll(): Flow<List<FormatMetagameEntity>>

    @Upsert
    suspend fun upsert(metagame: FormatMetagameEntity)

    @Query("DELETE FROM format_metagames WHERE format = :format")
    suspend fun delete(format: DeckFormat)
}
