package ru.nyxsed.combobreaker.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import ru.nyxsed.combobreaker.core.database.dao.CardDao
import ru.nyxsed.combobreaker.core.database.dao.DeckCardDao
import ru.nyxsed.combobreaker.core.database.dao.DeckDao
import ru.nyxsed.combobreaker.core.database.dao.MatchupDao
import ru.nyxsed.combobreaker.core.database.entity.CardEntity
import ru.nyxsed.combobreaker.core.database.entity.DeckCardEntity
import ru.nyxsed.combobreaker.core.database.entity.DeckEntity
import ru.nyxsed.combobreaker.core.database.entity.MatchupEntity
import ru.nyxsed.combobreaker.core.database.entity.MatchupSideboardChangeEntity

/**
 * Local database with all user data.
 *
 * Schema changes: bump [version], let Room export the new schema to `app/schemas`, add a
 * migration to [DatabaseMigrations.ALL] (or an `@AutoMigration`) and cover it with a test.
 * Destructive migration is deliberately not enabled — user data must survive app updates.
 */
@Database(
    entities = [
        DeckEntity::class,
        CardEntity::class,
        DeckCardEntity::class,
        MatchupEntity::class,
        MatchupSideboardChangeEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(InstantConverter::class)
abstract class ComboBreakerDatabase : RoomDatabase() {
    abstract fun deckDao(): DeckDao
    abstract fun cardDao(): CardDao
    abstract fun deckCardDao(): DeckCardDao
    abstract fun matchupDao(): MatchupDao

    companion object {
        const val NAME = "combobreaker.db"
    }
}
