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

    /**
     * v23 -> v24: the last state of the linked Moxfield wish list. Source cards that were not
     * changed in the app become the snapshot; cards added in the app stay outside it.
     */
    val ADD_WISHLIST_SOURCE_ITEMS = object : Migration(23, 24) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `wishlist_source_items` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`card_name` TEXT NOT NULL COLLATE NOCASE, " +
                    "`quantity` INTEGER NOT NULL)",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_wishlist_source_items_card_name` " +
                    "ON `wishlist_source_items` (`card_name`)",
            )
            db.execSQL(
                "INSERT INTO `wishlist_source_items` (`card_name`, `quantity`) " +
                    "SELECT `card_name`, `quantity` FROM `wishlist_items` " +
                    "WHERE `is_manual` = 0 AND EXISTS (SELECT 1 FROM `wishlist_source`)",
            )
        }
    }

    /**
     * v24 -> v25: a linked wish list reads Moxfield once on the next open, so the snapshot of
     * the source cards is corrected after the migration that could only fill it partially.
     */
    val REFRESH_WISHLIST_SOURCE_AFTER_SNAPSHOT = object : Migration(24, 25) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("UPDATE `wishlist_source` SET `last_attempt_at` = NULL")
        }
    }

    val ALL: Array<Migration> = arrayOf(
        REMOVE_MAYBEBOARD,
        ADD_WISHLIST_SOURCE_ITEMS,
        REFRESH_WISHLIST_SOURCE_AFTER_SNAPSHOT,
    )
}
