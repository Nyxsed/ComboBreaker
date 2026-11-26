package ru.nyxsed.combobreaker.core.database

import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase

/** v3 -> v4: existing matchups get the format of the deck they belong to. */
class MatchupFormatMigration : AutoMigrationSpec {
    override fun onPostMigrate(db: SupportSQLiteDatabase) {
        db.execSQL("UPDATE matchups SET format = (SELECT decks.format FROM decks WHERE decks.id = matchups.deck_id)")
    }
}
