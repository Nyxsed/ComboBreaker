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

    /**
     * v27 -> v28: one AI plan information row per matchup becomes a history of generations.
     * Existing rows stay as the active generation; their payload is read as before (a plan
     * snapshot is absent until the next generation or a restore).
     */
    val REPLACE_MATCHUP_AI_INFO_WITH_GENERATIONS = object : Migration(27, 28) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `matchup_ai_generations` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`matchup_id` INTEGER NOT NULL, " +
                    "`deck_fingerprint` TEXT NOT NULL, " +
                    "`generated_at` INTEGER NOT NULL, " +
                    "`is_active` INTEGER NOT NULL, " +
                    "`payload` TEXT NOT NULL, " +
                    "FOREIGN KEY(`matchup_id`) REFERENCES `matchups`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_matchup_ai_generations_matchup_id` " +
                    "ON `matchup_ai_generations` (`matchup_id`)",
            )
            db.execSQL(
                "INSERT INTO `matchup_ai_generations` " +
                    "(`matchup_id`, `deck_fingerprint`, `generated_at`, `is_active`, `payload`) " +
                    "SELECT `matchup_id`, `deck_fingerprint`, `generated_at`, 1, `payload` " +
                    "FROM `matchup_ai_info`",
            )
            db.execSQL("DROP TABLE `matchup_ai_info`")
        }
    }

    val ALL: Array<Migration> = arrayOf(
        REMOVE_MAYBEBOARD,
        ADD_WISHLIST_SOURCE_ITEMS,
        REFRESH_WISHLIST_SOURCE_AFTER_SNAPSHOT,
        REPLACE_MATCHUP_AI_INFO_WITH_GENERATIONS,
    )
}
