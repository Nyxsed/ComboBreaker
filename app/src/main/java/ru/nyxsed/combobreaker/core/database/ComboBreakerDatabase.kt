package ru.nyxsed.combobreaker.core.database

import androidx.room.AutoMigration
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
 * Schema changes: bump [version], let Room export the new schema to `app/schemas`, add an
 * `@AutoMigration` (simple additions) or a manual migration to [DatabaseMigrations.ALL],
 * and cover it with a test in `DatabaseMigrationTest`.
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
    version = 4,
    exportSchema = true,
    autoMigrations = [
        // v2: deck notes and active flag, card oracle id, printing identifiers of deck cards.
        AutoMigration(from = 1, to = 2),
        // v3: Moxfield data — deck author and remote update time, card colors/mana value/layout,
        // printing set name, rarity and finish.
        AutoMigration(from = 2, to = 3),
        // v4: matchup format, initialised from the format of the matchup's deck.
        AutoMigration(from = 3, to = 4, spec = MatchupFormatMigration::class),
    ],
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
