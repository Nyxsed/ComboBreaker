package ru.nyxsed.combobreaker.core.database

import androidx.room.migration.Migration

/**
 * Manual migrations between schema versions, registered in the database builder.
 * Currently empty: the schema is at version 1.
 */
object DatabaseMigrations {
    val ALL: Array<Migration> = emptyArray()
}
