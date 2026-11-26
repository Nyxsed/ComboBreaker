package ru.nyxsed.combobreaker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import ru.nyxsed.combobreaker.core.database.entity.CardEntity

@Dao
interface CardDao {

    /** Returns the new row id, or -1 if a card with the same name already exists. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOrIgnore(card: CardEntity): Long

    @Query("SELECT * FROM cards WHERE id = :cardId")
    suspend fun getById(cardId: Long): CardEntity?

    /** Case-insensitive thanks to the NOCASE collation of the column. */
    @Query("SELECT * FROM cards WHERE name = :name")
    suspend fun getByName(name: String): CardEntity?

    @Query("DELETE FROM cards WHERE id = :cardId")
    suspend fun delete(cardId: Long)
}
