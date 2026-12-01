package ru.nyxsed.combobreaker.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Manual migrations between schema versions, registered in the database builder.
 * Simple schema additions use `@AutoMigration` in [ComboBreakerDatabase] instead.
 */
object DatabaseMigrations {

    /**
     * v14 -> v15: there is no maybeboard any more. The tables stay as they are; the cards of that
     * section are deleted, as nothing could read them.
     */
    val REMOVE_MAYBEBOARD = object : Migration(14, 15) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("DELETE FROM deck_cards WHERE board = 'MAYBEBOARD'")
        }
    }

    val ALL: Array<Migration> = arrayOf(REMOVE_MAYBEBOARD)
}
