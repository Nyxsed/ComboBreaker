package ru.nyxsed.combobreaker.core.database

import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v10 -> v11: a matchup has a plan for each play order. The existing plan becomes the plan on the
 * play (the column default) and is copied, together with the advice, as the plan on the draw.
 */
class PlayOrderMigration : AutoMigrationSpec {
    override fun onPostMigrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "INSERT INTO matchup_sideboard_changes (matchup_id, card_id, action, quantity, play_order) " +
                "SELECT matchup_id, card_id, action, quantity, 'ON_THE_DRAW' FROM matchup_sideboard_changes " +
                "WHERE play_order = 'ON_THE_PLAY'",
        )
        db.execSQL("UPDATE matchups SET notes_on_the_draw = notes")
    }
}
