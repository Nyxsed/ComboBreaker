package ru.nyxsed.combobreaker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import ru.nyxsed.combobreaker.core.database.entity.ComboMatchEntity
import ru.nyxsed.combobreaker.core.database.entity.ComboSearchEntity
import ru.nyxsed.combobreaker.core.database.entity.ComboSearchWithMatches

@Dao
interface ComboDao {

    @Transaction
    @Query("SELECT * FROM combo_searches WHERE deck_id = :deckId")
    fun observeSearch(deckId: Long): Flow<ComboSearchWithMatches?>

    @Transaction
    @Query("SELECT * FROM combo_searches WHERE deck_id = :deckId")
    suspend fun getSearch(deckId: Long): ComboSearchWithMatches?

    @Query("SELECT * FROM combo_matches WHERE deck_id = :deckId AND combo_id = :comboId")
    fun observeMatch(deckId: Long, comboId: String): Flow<ComboMatchEntity?>

    @Insert
    suspend fun insertSearch(search: ComboSearchEntity)

    @Insert
    suspend fun insertMatches(matches: List<ComboMatchEntity>)

    /** Matches are removed by the cascade. */
    @Query("DELETE FROM combo_searches WHERE deck_id = :deckId")
    suspend fun deleteSearch(deckId: Long)
}
